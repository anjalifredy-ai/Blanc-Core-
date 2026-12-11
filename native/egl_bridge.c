// Blanc Core - EGL bridge (v0.1, untested skeleton). See egl_bridge.h.

#include "egl_bridge.h"

#include <jni.h>
#include <dlfcn.h>
#include <pthread.h>
#include <EGL/egl.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>

#define TAG "BlancEGL"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
static ANativeWindow *g_window = NULL;
static unsigned g_window_gen = 0;   // bumped whenever the Android Surface changes
static unsigned g_surface_gen = 0;  // generation the current EGLSurface was created for
static EGLDisplay g_display = EGL_NO_DISPLAY;
static EGLConfig g_config = NULL;
static EGLContext g_context = EGL_NO_CONTEXT;
static EGLSurface g_surface = EGL_NO_SURFACE;
static EGLint g_format = 0;
static void *g_renderer = NULL;

/* Called from the Android UI thread (ART). */
JNIEXPORT void JNICALL
Java_dev_blanc_app_RenderBridge_nativeSetSurface(JNIEnv *env, jobject thiz, jobject surface) {
    pthread_mutex_lock(&g_lock);
    ANativeWindow *next = surface ? ANativeWindow_fromSurface(env, surface) : NULL;
    if (next != NULL && next == g_window) {
        ANativeWindow_release(next);  // same window, drop the extra reference
    } else {
        if (g_window) ANativeWindow_release(g_window);
        g_window = next;
        g_window_gen++;
    }
    pthread_mutex_unlock(&g_lock);
}

/* Display, config and context are created once. Caller holds g_lock. */
static int init_display_locked(void) {
    if (g_context != EGL_NO_CONTEXT) return 1;

    g_display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (g_display == EGL_NO_DISPLAY || !eglInitialize(g_display, NULL, NULL)) {
        LOGE("eglInitialize failed: 0x%x", eglGetError());
        g_display = EGL_NO_DISPLAY;
        return 0;
    }
    eglBindAPI(EGL_OPENGL_ES_API);

    // gl4es runs on GLES 2.0 (LIBGL_ES=2).
    const EGLint attribs[] = {
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
        EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
        EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8,
        EGL_DEPTH_SIZE, 24, EGL_STENCIL_SIZE, 8,
        EGL_NONE
    };
    EGLint count = 0;
    if (!eglChooseConfig(g_display, attribs, &g_config, 1, &count) || count < 1) {
        LOGE("eglChooseConfig failed: 0x%x", eglGetError());
        return 0;
    }
    eglGetConfigAttrib(g_display, g_config, EGL_NATIVE_VISUAL_ID, &g_format);

    const EGLint ctxAttribs[] = { EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE };
    g_context = eglCreateContext(g_display, g_config, EGL_NO_CONTEXT, ctxAttribs);
    if (g_context == EGL_NO_CONTEXT) {
        LOGE("eglCreateContext failed: 0x%x", eglGetError());
        return 0;
    }
    LOGI("EGL context created");
    return 1;
}

/* (Re)creates the window surface when the Android Surface changed. Caller holds g_lock. */
static int ensure_surface_locked(void) {
    if (g_window == NULL) return 0;
    if (g_surface != EGL_NO_SURFACE && g_surface_gen == g_window_gen) return 1;

    if (g_surface != EGL_NO_SURFACE) {
        eglMakeCurrent(g_display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        eglDestroySurface(g_display, g_surface);
        g_surface = EGL_NO_SURFACE;
    }
    ANativeWindow_setBuffersGeometry(g_window, 0, 0, g_format);
    g_surface = eglCreateWindowSurface(g_display, g_config, g_window, NULL);
    if (g_surface == EGL_NO_SURFACE) {
        LOGE("eglCreateWindowSurface failed: 0x%x", eglGetError());
        return 0;
    }
    g_surface_gen = g_window_gen;
    return 1;
}

int blanc_egl_load_renderer(const char *path) {
    void *h = dlopen(path, RTLD_NOW | RTLD_GLOBAL);
    if (!h) {
        LOGE("dlopen renderer failed: %s (%s)", path, dlerror());
        return 0;
    }
    pthread_mutex_lock(&g_lock);
    g_renderer = h;
    pthread_mutex_unlock(&g_lock);
    return 1;
}

int blanc_egl_make_current(void) {
    pthread_mutex_lock(&g_lock);
    int ok = init_display_locked() && ensure_surface_locked();
    EGLDisplay d = g_display;
    EGLSurface s = g_surface;
    EGLContext c = g_context;
    pthread_mutex_unlock(&g_lock);
    if (!ok) return 0;
    if (!eglMakeCurrent(d, s, s, c)) {
        LOGE("eglMakeCurrent failed: 0x%x", eglGetError());
        return 0;
    }
    return 1;
}

int blanc_egl_swap(void) {
    pthread_mutex_lock(&g_lock);
    EGLDisplay d = g_display;
    EGLSurface s = g_surface;
    pthread_mutex_unlock(&g_lock);
    if (s == EGL_NO_SURFACE) return 0;
    if (!eglSwapBuffers(d, s)) {
        LOGE("eglSwapBuffers failed: 0x%x", eglGetError());
        return 0;  // caller should call blanc_egl_make_current() again if the Surface changed
    }
    return 1;
}

void *blanc_egl_get_proc(const char *name) {
    pthread_mutex_lock(&g_lock);
    void *renderer = g_renderer;
    pthread_mutex_unlock(&g_lock);
    void *p = renderer ? dlsym(renderer, name) : NULL;
    if (!p) p = (void *)eglGetProcAddress(name);
    return p;
}

void blanc_egl_get_size(int *width, int *height) {
    pthread_mutex_lock(&g_lock);
    *width = g_window ? ANativeWindow_getWidth(g_window) : 0;
    *height = g_window ? ANativeWindow_getHeight(g_window) : 0;
    pthread_mutex_unlock(&g_lock);
}

void blanc_egl_set_swap_interval(int interval) {
    pthread_mutex_lock(&g_lock);
    EGLDisplay d = g_display;
    pthread_mutex_unlock(&g_lock);
    if (d != EGL_NO_DISPLAY) eglSwapInterval(d, interval);
}
