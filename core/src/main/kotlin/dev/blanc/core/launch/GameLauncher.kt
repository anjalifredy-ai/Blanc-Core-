package dev.blanc.core.launch

import dev.blanc.core.BlancCore
import dev.blanc.core.install.VersionResolver
import dev.blanc.core.runtime.JavaSelector
import dev.blanc.core.runtime.PerformanceProfile
import dev.blanc.core.runtime.Renderer
import dev.blanc.core.runtime.RendererConfig
import dev.blanc.core.runtime.RendererEnv
import dev.blanc.core.runtime.RuntimeLayout
import java.io.File

data class GameOptions(
    val gameDir: File,
    val account: Account,
    val width: Int,
    val height: Int,
    val profile: PerformanceProfile,
    val renderer: Renderer = Renderer.GL4ES,
)

/** Everything the native launcher needs. */
data class PreparedGame(
    val libJvm: String,
    val preloadLibs: List<String>,
    val envVars: List<String>,
    val plan: LaunchPlan,
)

/** Ties together version data, runtime pack, performance profile and renderer. */
class GameLauncher(private val core: BlancCore, private val layout: RuntimeLayout) {

    fun prepare(versionId: String, opts: GameOptions): PreparedGame {
        val rv = VersionResolver(core.dirs).resolve(versionId)
        val required = rv.json.javaVersion?.majorVersion ?: 8
        val installed = layout.installedMajors()
        val javaMajor = JavaSelector.pick(required, installed)
            ?: error("Minecraft $versionId needs Java $required or newer, but installed runtimes are: $installed")
        val libJvm = layout.libJvm(javaMajor) ?: error("Java $javaMajor runtime is not installed")

        val tmp = File(layout.base, "tmp").also { it.mkdirs() }
        opts.gameDir.mkdirs()

        // Game output goes to <root>/logs/latest.log so the app can show it without adb.
        val logFile = logFile(layout)
        logFile.parentFile?.mkdirs()

        val jvmArgs = listOf(
            "-Djava.home=${layout.javaHome(javaMajor).absolutePath}",
            "-Djava.io.tmpdir=${tmp.absolutePath}",
            "-Dorg.lwjgl.librarypath=${layout.lwjglDir.absolutePath}",
        ) + opts.profile.jvmFlags + RendererConfig.jvmArgs(layout, opts.renderer)

        val cfg = LaunchConfig(
            gameDir = opts.gameDir,
            nativesDir = layout.lwjglDir,
            account = opts.account,
            width = opts.width,
            height = opts.height,
            maxRamMb = opts.profile.maxRamMb,
            extraJvmArgs = jvmArgs,
            extraClasspath = layout.lwjglJars(),
        )
        return PreparedGame(
            libJvm = libJvm.absolutePath,
            preloadLibs = layout.preloadLibs(javaMajor).map { it.absolutePath },
            envVars = RendererEnv.envVars(opts.renderer) + "BLANC_LOG=${logFile.absolutePath}",
            plan = core.launchPlan(versionId, cfg),
        )
    }

    companion object {
        fun logFile(layout: RuntimeLayout): File = File(layout.base.parentFile, "logs/latest.log")
    }
}
