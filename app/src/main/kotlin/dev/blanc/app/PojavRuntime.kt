package dev.blanc.app

import android.content.Context
import android.system.Os
import android.view.Surface
import com.oracle.dalvik.VMLauncher
import dev.blanc.core.launch.PreparedGame
import dev.blanc.core.runtime.RuntimeLayout
import net.kdt.pojavlaunch.Logger
import net.kdt.pojavlaunch.utils.JREUtils
import java.io.File

/**
 * Starts the game through libpojavexec (the Amethyst/PojavLauncher native bridge), following the
 * same order as Amethyst's JREUtils.launchJavaVM:
 * env -> LD_LIBRARY_PATH -> dlopen JRE libs + renderer -> bridge window -> chdir -> JLI_Launch.
 *
 * Not covered yet: exit hooks (bytehook), MioLibPatcher agent, sound (libopenal).
 */
object PojavRuntime {
    const val RENDERER_LIB = "libgl4es.so"

    /** Loads libpojavexec into this (Android) VM. Its JNI_OnLoad needs org.lwjgl.glfw.CallbackBridge. */
    fun loadNative() {
        System.loadLibrary("pojavexec")
    }

    /** Extra JVM arguments the bridge needs, on top of what GameLauncher already generates. */
    fun bridgeJvmArgs(layout: RuntimeLayout, width: Int, height: Int): List<String> = listOf(
        "-Dos.name=Linux",
        "-Dorg.lwjgl.opengl.libname=$RENDERER_LIB",
        "-Dorg.lwjgl.vulkan.libname=libvulkan.so",
        "-Dorg.lwjgl.freetype.libname=${File(layout.lwjglDir, "libfreetype.so").absolutePath}",
        "-Dorg.lwjgl.system.allocator=system",
        "-Dglfwstub.windowWidth=$width",
        "-Dglfwstub.windowHeight=$height",
        "-Dglfwstub.initEgl=false",
        "-Djdk.lang.Process.launchMechanism=FORK",
        "-Dlog4j2.formatMsgNoLookups=true",
        "-Dfml.earlyprogresswindow=false",
        "-XX:ActiveProcessorCount=${Runtime.getRuntime().availableProcessors()}",
    )

    /** Send a size update through the Java-side GLFW bridge without a compile-time Kotlin reference. */
    private fun sendBridgeScreenSize(width: Int, height: Int) {
        val bridge = Class.forName("org.lwjgl.glfw.CallbackBridge")
        bridge.getMethod(
            "sendScreenSize",
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
        ).invoke(null, width, height)
    }

    /**
     * Blocks until the JVM exits. Run it on a thread with a big stack, in the :game process.
     * [onStarting] is called right before the JVM starts (used to enable touch controls).
     */
    fun launch(
        context: Context,
        surface: Surface,
        prepared: PreparedGame,
        gameDir: File,
        logFile: File,
        width: Int,
        height: Int,
        onStarting: () -> Unit = {},
    ): Int {
        loadNative()
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val jre = prepared.javaHome
        val tmp = File(context.cacheDir, "tmp").also { it.mkdirs() }
        val home = File(gameDir, "home").also { it.mkdirs() }

        val ldPath = listOf("$jre/lib/server", "$jre/lib/jli", "$jre/lib", nativeDir).joinToString(":")
        val env = mapOf(
            "POJAV_NATIVEDIR" to nativeDir,
            "JAVA_HOME" to jre,
            "HOME" to home.absolutePath,
            "TMPDIR" to tmp.absolutePath,
            "LD_LIBRARY_PATH" to ldPath,
            "PATH" to "$jre/bin:" + (Os.getenv("PATH") ?: ""),
            // Renderer: gl4es on GLES 2.0
            "AMETHYST_RENDERER" to "opengles2",
            "LIBGL_ES" to "2",
            "LIBGL_MIPMAP" to "3",
            "LIBGL_NOERROR" to "1",
            "LIBGL_NOINTOVLHACK" to "1",
            "LIBGL_NORMALIZE" to "1",
            "FORCE_VSYNC" to "false",
        )
        for ((k, v) in env) Os.setenv(k, v, true)
        for (e in prepared.envVars) {
            val i = e.indexOf('=')
            if (i > 0) Os.setenv(e.substring(0, i), e.substring(i + 1), true)
        }

        JREUtils.setLdLibraryPath(ldPath)

        // Same order as Amethyst's initJavaRuntime. Missing optional libs are skipped.
        for (rel in listOf("lib/libjli.so", "lib/server/libjvm.so", "lib/libverify.so", "lib/libjava.so", "lib/libnet.so", "lib/libnio.so")) {
            val f = File(jre, rel)
            if (f.isFile) JREUtils.dlopen(f.absolutePath)
        }
        if (!JREUtils.dlopen("$nativeDir/$RENDERER_LIB")) {
            logFile.appendText("WARNING: could not load renderer $RENDERER_LIB\n")
        }

        // Game output goes to latest.log (the file must exist before begin()).
        logFile.parentFile?.mkdirs()
        if (!logFile.exists()) logFile.createNewFile()
        Logger.begin(logFile.absolutePath)

        JREUtils.setupBridgeWindow(surface)
        sendBridgeScreenSize(width, height)
        JREUtils.chdir(gameDir.absolutePath)

        val args = ArrayList<String>()
        args += "java"
        args += prepared.plan.jvmArgs
        args += prepared.plan.mainClass
        args += prepared.plan.gameArgs
        onStarting()
        return VMLauncher.launchJVM(args.toTypedArray())
    }
}
