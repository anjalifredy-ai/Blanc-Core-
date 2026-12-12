package org.lwjgl.glfw;

/**
 * Android-side half of the GLFW bridge. libpojavexec looks this class up when it is loaded
 * (JNI_OnLoad) and registers the native input methods below on it, so the class name, the
 * method names and the signatures must stay exactly as they are.
 *
 * (The JVM side has its own org.lwjgl.glfw.CallbackBridge inside lwjgl-3.3.3-merged-modules.jar.)
 */
public class CallbackBridge {
    public static volatile int windowWidth = 0;
    public static volatile int windowHeight = 0;
    public static volatile float androidDpi = 160f;
    public static volatile boolean grabbing = false;

    // ---- called from native code; ids are cached in JNI_OnLoad ----

    public static String accessAndroidClipboard(int type, String copy) {
        return null;
    }

    public static boolean notifyLauncher(int type, int... action) {
        return false;
    }

    @SuppressWarnings("unused")
    private static void onDirectInputEnable() {
    }

    @SuppressWarnings("unused")
    private static void onGrabStateChanged(boolean isGrabbing) {
        grabbing = isGrabbing;
    }

    @SuppressWarnings("unused")
    private static float getAndroidDPI() {
        return androidDpi;
    }

    // ---- helpers for touch / keyboard input ----

    public static void sendCursorPos(float x, float y) {
        nativeSendCursorPos(x, y);
    }

    public static void sendMouseButton(int glfwButton, boolean down) {
        nativeSendMouseButton(glfwButton, down ? 1 : 0, 0);
    }

    public static void sendKey(int glfwKey, int scancode, boolean down, int mods) {
        nativeSendKey(glfwKey, scancode, down ? 1 : 0, mods);
    }

    public static boolean sendChar(char c) {
        return nativeSendChar(c);
    }

    public static void sendScroll(double dx, double dy) {
        nativeSendScroll(dx, dy);
    }

    public static void sendScreenSize(int width, int height) {
        windowWidth = width;
        windowHeight = height;
        nativeSendScreenSize(width, height);
    }

    // ---- natives registered by libpojavexec (RegisterNatives) ----

    public static native void nativeSetUseInputStackQueue(boolean useInputStackQueue);

    private static native boolean nativeSendChar(char codepoint);

    private static native boolean nativeSendCharMods(char codepoint, int mods);

    private static native void nativeSendKey(int key, int scancode, int action, int mods);

    private static native void nativeSendCursorPos(float x, float y);

    private static native void nativeSendMouseButton(int button, int action, int mods);

    private static native void nativeSendScroll(double xoffset, double yoffset);

    private static native void nativeSendScreenSize(int width, int height);

    public static native void nativeSetWindowAttrib(int attrib, int value);
}
