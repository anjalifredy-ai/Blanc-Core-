package net.kdt.pojavlaunch.utils;

/** Native entry points implemented by libpojavexec (names are fixed by the library). */
public final class JREUtils {
    private JREUtils() {
    }

    public static native int chdir(String path);

    public static native boolean dlopen(String libPath);

    public static native void setLdLibraryPath(String ldLibraryPath);

    public static native void setupBridgeWindow(Object surface);

    public static native void releaseBridgeWindow();
}
