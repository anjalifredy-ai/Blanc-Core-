package net.kdt.pojavlaunch.utils;

import android.content.Context;

/** Native entry points implemented by libpojavexec (names are fixed by the library). */
public final class JREUtils {
    private JREUtils() {
    }

    public static native int chdir(String path);

    public static native boolean dlopen(String libPath);

    public static native void setLdLibraryPath(String ldLibraryPath);

    public static native void setupBridgeWindow(Object surface);

    public static native void releaseBridgeWindow();

    /** Registers net.kdt.pojavlaunch.ExitActivity.showExitMessage as the exit/abort handler. */
    public static native void setupExitMethod(Context context);
}
