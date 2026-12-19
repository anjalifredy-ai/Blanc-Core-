package dev.blanc.app

import android.content.Context
import android.system.Os
import android.view.Surface
import com.oracle.dalvik.VMLauncher
import dev.blanc.core.launch.PreparedGame
import dev.blanc.core.runtime.RuntimeLayout
import net.kdt.pojavlaunch.ExitActivity
import net.kdt.pojavlaunch.Logger
import net.kdt.pojavlaunch.utils.JREUtils
import org.lwjgl.glfw.CallbackBridge
import java.io.File

/** OpenGL renderer used by the game. */
enum class GlRenderer(val libName: String, val amethystId: String) {
    /** Old GLSL only: Minecraft 1.13 - 1.16.x. */
    GL4ES("libgl4es.so", "opengles2"),

    /** Modern GLSL (150+) on GLES 3: Minecraft 1.17 and newer. */
    MOBILEGLUES("libmobileglues.so", "opengles_mobileglues");

    companion object {
        /** [id] is a game version (1.20.1) or a loader profile id (fabric-loader-0.16.9-1.20.1). */
        fun forVersion(id: String): GlRenderer {
            val mc = Regex("(\\d+\\.\\d+(?:\\.\\d+)?)$").find(id)?.value ?: id
            val parts = mc.split('.')
            val major = parts[0].toIntOrNull() ?: return MOBILEGLUES
            val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
            return if (major == 1 && minor <= 16) GL4ES else MOBILEGLUES
        }
    }
}

/**
 * Starts the game through libpojavexec (the Amethyst/PojavLauncher native bridge), following the
 * same order as Amethyst's JREUtils.launchJavaVM:
 * env -> LD_LIBRARY_PATH -> dlopen JRE libs + renderer -> bridge window -> chdir -> JLI_Launch.
 *
 * Not covered yet: exit hooks (bytehook), MioLibPatcher agent.
 */
object PojavRuntime {
    /** Extra diagnostics in the game log (LWJGL library loading, shader errors). Turn off for release. */
    private const val DEBUG = true

    /** Loads libpojavexec into this (Android) VM. Its JNI_OnLoad needs org.lwjgl.glfw.CallbackBridge. */
    fun loadNative() {
        System.loadLibrary("pojavexec")
    }

    /** Extra JVM arguments the bridge needs, on top of what GameLauncher already generates. */
    fun bridgeJvmArgs(layout: RuntimeLayout, width: Int, height: Int, renderer: GlRenderer): List<String> {
        val args = mutableListOf(
            "-Dos.name=Linux",
            "-Dorg.lwjgl.opengl.libname=${renderer.libName}",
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
        if (DEBUG) {
            args += "-Dorg.lwjgl.util.Debug=true"
            args += "-Dorg.lwjgl.util.DebugLoader=true"
        }
        return args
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
        renderer: GlRenderer,
        lwjglDir: File,
        onStarting: () -> Unit = {},
    ): Int {
        loadNative()
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val jre = prepared.javaHome
        val tmp = File(context.cacheDir, "tmp").also { it.mkdirs() }
        val home = File(gameDir, "home").also { it.mkdirs() }

        // Java 8 keeps its libraries in lib/aarch64, Java 9+ directly in lib.
        val libDir = File(jre, "lib/aarch64").takeIf { File(it, "server/libjvm.so").isFile } ?: File(jre, "lib")
        val ldPath = listOf(
            "${libDir.path}/server",
            "${libDir.path}/jli",
            libDir.path,
            "$jre/lib",
            lwjglDir.path, // libmobileglues.so, libopenal.so, LWJGL natives
            nativeDir,
        ).joinToString(":")

        val env = mutableMapOf(
            "POJAV_NATIVEDIR" to nativeDir,
            "JAVA_HOME" to jre,
            "HOME" to home.absolutePath,
            "TMPDIR" to tmp.absolutePath,
            "LD_LIBRARY_PATH" to ldPath,
            "PATH" to "$jre/bin:" + (Os.getenv("PATH") ?: ""),
            "AMETHYST_RENDERER" to renderer.amethystId,
            "FORCE_VSYNC" to "false",
        )
        when (renderer) {
            GlRenderer.GL4ES -> {
                env += mapOf(
                    "LIBGL_ES" to "2",
                    "LIBGL_MIPMAP" to "3",
                    "LIBGL_NOERROR" to "1",
                    "LIBGL_NOINTOVLHACK" to "1",
                    "LIBGL_NORMALIZE" to "1",
                )
                if (DEBUG) env["LIBGL_LOGSHADERERROR"] = "1"
            }
            GlRenderer.MOBILEGLUES -> {
                val mgDir = File(context.filesDir, "MobileGlues")
                MobileGluesConfig.writeIfMissing(mgDir)
                env += mapOf(
                    "LIBGL_ES" to "3",
                    "MG_DIR_PATH" to mgDir.absolutePath,
                    // MobileGlues also acts as the EGL library for the bridge
                    "POJAVEXEC_EGL" to "libmobileglues.so",
                )
            }
        }
        for ((k, v) in env) Os.setenv(k, v, true)
        for (e in prepared.envVars) {
            val i = e.indexOf('=')
            if (i > 0) Os.setenv(e.substring(0, i), e.substring(i + 1), true)
        }

        JREUtils.setLdLibraryPath(ldPath)

        // Same order as Amethyst's initJavaRuntime. Libraries that do not exist in this JRE layout are skipped.
        val preload = listOf("libjli.so", "jli/libjli.so", "server/libjvm.so", "libverify.so", "libjava.so", "libnet.so", "libnio.so")
        for (rel in preload) {
            val f = File(libDir, rel)
            if (f.isFile) JREUtils.dlopen(f.absolutePath)
        }
        val rendererPath = when (renderer) {
            GlRenderer.GL4ES -> "$nativeDir/${renderer.libName}"
            GlRenderer.MOBILEGLUES -> File(lwjglDir, renderer.libName).absolutePath
        }
        if (!JREUtils.dlopen(rendererPath)) {
            logFile.appendText("WARNING: could not load renderer $rendererPath\n")
        }

        // Game output goes to latest.log (the file must exist before begin()).
        logFile.parentFile?.mkdirs()
        if (!logFile.exists()) logFile.createNewFile()
        Logger.begin(logFile.absolutePath)
        logFile.appendText("Renderer: ${renderer.name}\n")

        // Without this, a JVM abort (SIGABRT) makes libpojavexec dereference a null exit handler.
        ExitActivity.logPath = logFile.absolutePath
        JREUtils.setupExitMethod(context.applicationContext)

        JREUtils.setupBridgeWindow(surface)
        CallbackBridge.sendScreenSize(width, height)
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
