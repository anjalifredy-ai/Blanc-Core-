package com.oracle.dalvik;

/** Starts the JVM through libjli's JLI_Launch (implemented in libpojavexec). */
public final class VMLauncher {
    private VMLauncher() {
    }

    /** args[0] must be the program name ("java"), followed by normal java launcher arguments. */
    public static native int launchJVM(String[] args);
}
