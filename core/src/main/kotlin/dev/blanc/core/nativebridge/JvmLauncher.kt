package dev.blanc.core.nativebridge

/**
 * Bridge to native/jvm_launcher.c. Only usable on Android (the native lib is not built for desktop).
 *
 * Must be called from a thread with a large stack (>= 8 MB), in a dedicated process
 * (android:process=":game") because a JVM cannot be created twice in one process.
 */
object JvmLauncher {
    private var loaded = false

    @Synchronized
    private fun ensureLoaded() {
        if (!loaded) {
            System.loadLibrary("blanccore")
            loaded = true
        }
    }

    /**
     * [envVars] are "KEY=VALUE" strings set before the JVM starts (e.g. LIBGL_ES=2).
     * Returns 0 when the game's main() returned normally, negative on launcher errors.
     */
    fun launch(
        libJvm: String,
        preloadLibs: List<String>,
        envVars: List<String>,
        jvmArgs: List<String>,
        mainClass: String,
        gameArgs: List<String>,
    ): Int {
        ensureLoaded()
        return nativeLaunch(
            libJvm,
            preloadLibs.toTypedArray(),
            envVars.toTypedArray(),
            jvmArgs.toTypedArray(),
            mainClass,
            gameArgs.toTypedArray(),
        )
    }

    private external fun nativeLaunch(
        libJvm: String,
        preloadLibs: Array<String>,
        envVars: Array<String>,
        jvmArgs: Array<String>,
        mainClass: String,
        gameArgs: Array<String>,
    ): Int
}
