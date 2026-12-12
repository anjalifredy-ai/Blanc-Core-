// Blanc Core - native JVM launcher (v0.1, untested skeleton).
//
// Loads a HotSpot/OpenJDK libjvm.so that ships inside the app, creates a JVM and runs
// the game's main class. Must run in its own Android process (a JVM cannot be created
// twice in one process) and on a thread with a big stack.

#include <jni.h>
#include <dlfcn.h>
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <android/log.h>

#define TAG "BlancCore"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

typedef jint (JNICALL *CreateJavaVMFn)(JavaVM **pvm, void **penv, void *args);

static char *to_cstr(JNIEnv *env, jstring s) {
    const char *c = (*env)->GetStringUTFChars(env, s, NULL);
    char *out = strdup(c);
    (*env)->ReleaseStringUTFChars(env, s, c);
    return out;
}

static char **to_cstr_array(JNIEnv *env, jobjectArray arr, int n) {
    char **out = calloc(n > 0 ? n : 1, sizeof(char *));
    for (int i = 0; i < n; i++) {
        jstring s = (jstring)(*env)->GetObjectArrayElement(env, arr, i);
        out[i] = to_cstr(env, s);
        (*env)->DeleteLocalRef(env, s);
    }
    return out;
}

JNIEXPORT jint JNICALL
Java_dev_blanc_core_nativebridge_JvmLauncher_nativeLaunch(
        JNIEnv *env, jobject thiz, jstring jLibJvm, jobjectArray jPreload,
        jobjectArray jEnvVars, jobjectArray jJvmArgs, jstring jMain, jobjectArray jGameArgs) {

    char *libjvm = to_cstr(env, jLibJvm);
    char *mainClass = to_cstr(env, jMain);
    int nPre = (*env)->GetArrayLength(env, jPreload);
    int nEnv = (*env)->GetArrayLength(env, jEnvVars);
    int nJvm = (*env)->GetArrayLength(env, jJvmArgs);
    int nGame = (*env)->GetArrayLength(env, jGameArgs);
    char **pre = to_cstr_array(env, jPreload, nPre);
    char **envs = to_cstr_array(env, jEnvVars, nEnv);
    char **jvmArgs = to_cstr_array(env, jJvmArgs, nJvm);
    char **gameArgs = to_cstr_array(env, jGameArgs, nGame);

    // Environment for native libs (e.g. LIBGL_* for gl4es). Entries are "KEY=VALUE".
    for (int i = 0; i < nEnv; i++) {
        char *eq = strchr(envs[i], '=');
        if (eq) {
            *eq = '\0';
            setenv(envs[i], eq + 1, 1);
            *eq = '=';
        }
    }

    // Send the game's stdout/stderr to a file so it can be read in the app without adb.
    const char *logPath = getenv("BLANC_LOG");
    if (logPath && *logPath) {
        int fd = open(logPath, O_WRONLY | O_CREAT | O_APPEND, 0644);
        if (fd >= 0) {
            dup2(fd, 1);
            dup2(fd, 2);
            close(fd);
        } else {
            LOGE("cannot open log file %s", logPath);
        }
    }

    // Android's linker will not search the JRE directory for dependencies,
    // so dependent libs (libjli, libjava, ...) are loaded first, in order.
    for (int i = 0; i < nPre; i++) {
        if (!dlopen(pre[i], RTLD_NOW | RTLD_GLOBAL)) {
            LOGE("preload failed: %s (%s)", pre[i], dlerror());
            dprintf(2, "preload failed: %s\n", pre[i]);
            return -1;
        }
    }
    void *handle = dlopen(libjvm, RTLD_NOW | RTLD_GLOBAL);
    if (!handle) {
        const char *err = dlerror();
        LOGE("dlopen libjvm failed: %s", err ? err : "?");
        dprintf(2, "dlopen libjvm failed: %s\n", err ? err : "?");
        return -1;
    }
    CreateJavaVMFn createVm = (CreateJavaVMFn)dlsym(handle, "JNI_CreateJavaVM");
    if (!createVm) {
        LOGE("JNI_CreateJavaVM not found");
        dprintf(2, "JNI_CreateJavaVM not found\n");
        return -1;
    }

    JavaVMOption *opts = calloc(nJvm > 0 ? nJvm : 1, sizeof(JavaVMOption));
    for (int i = 0; i < nJvm; i++) {
        opts[i].optionString = jvmArgs[i];
        LOGI("jvm arg: %s", jvmArgs[i]);
    }
    JavaVMInitArgs vmArgs;
    vmArgs.version = JNI_VERSION_1_6;
    vmArgs.nOptions = nJvm;
    vmArgs.options = opts;
    vmArgs.ignoreUnrecognized = JNI_TRUE;

    JavaVM *vm = NULL;
    JNIEnv *jenv = NULL;
    if (createVm(&vm, (void **)&jenv, &vmArgs) != JNI_OK) {
        LOGE("JNI_CreateJavaVM failed");
        dprintf(2, "JNI_CreateJavaVM failed\n");
        return -2;
    }

    for (char *p = mainClass; *p; p++) {
        if (*p == '.') *p = '/';
    }
    jclass mc = (*jenv)->FindClass(jenv, mainClass);
    if (!mc) {
        LOGE("main class not found: %s", mainClass);
        (*jenv)->ExceptionDescribe(jenv);
        return -3;
    }
    jmethodID mid = (*jenv)->GetStaticMethodID(jenv, mc, "main", "([Ljava/lang/String;)V");
    if (!mid) {
        LOGE("main(String[]) not found");
        return -3;
    }
    jclass strCls = (*jenv)->FindClass(jenv, "java/lang/String");
    jobjectArray args = (*jenv)->NewObjectArray(jenv, nGame, strCls, NULL);
    for (int i = 0; i < nGame; i++) {
        jstring s = (*jenv)->NewStringUTF(jenv, gameArgs[i]);
        (*jenv)->SetObjectArrayElement(jenv, args, i, s);
        (*jenv)->DeleteLocalRef(jenv, s);
    }

    (*jenv)->CallStaticVoidMethod(jenv, mc, mid, args);
    jint result = 0;
    if ((*jenv)->ExceptionCheck(jenv)) {
        (*jenv)->ExceptionDescribe(jenv);
        result = -4;
    }
    (*vm)->DetachCurrentThread(vm);
    (*vm)->DestroyJavaVM(vm);
    return result;
}
