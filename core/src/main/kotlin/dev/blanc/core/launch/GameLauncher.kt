package dev.blanc.core.launch

import dev.blanc.core.BlancCore
import dev.blanc.core.install.VersionResolver
import dev.blanc.core.runtime.JavaSelector
import dev.blanc.core.runtime.PerformanceProfile
import dev.blanc.core.runtime.Renderer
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
    /** Folder with the LWJGL pack (jars + natives) chosen for this game version. */
    val lwjglDir: File? = null,
    /** Overrides the natives directory (can hold several paths joined with ':'). */
    val nativesDir: File? = null,
    /** Extra JVM arguments, added after the generated ones (renderer and bridge settings). */
    val extraJvmArgs: List<String> = emptyList(),
)

/** Everything the native launcher needs. */
data class PreparedGame(
    val libJvm: String,
    val javaHome: String,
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
        logFile(layout).parentFile?.mkdirs()

        val lwjgl = opts.lwjglDir ?: layout.lwjglDir
        val natives = opts.nativesDir ?: lwjgl
        val jvmArgs = listOf(
            "-Djava.home=${layout.javaHome(javaMajor).absolutePath}",
            "-Djava.io.tmpdir=${tmp.absolutePath}",
            "-Dorg.lwjgl.librarypath=${natives.path}",
        ) + opts.profile.jvmFlags + opts.extraJvmArgs

        val cfg = LaunchConfig(
            gameDir = opts.gameDir,
            nativesDir = natives,
            account = opts.account,
            width = opts.width,
            height = opts.height,
            maxRamMb = opts.profile.maxRamMb,
            extraJvmArgs = jvmArgs,
            extraClasspath = layout.lwjglJars(lwjgl),
        )
        return PreparedGame(
            libJvm = libJvm.absolutePath,
            javaHome = layout.javaHome(javaMajor).absolutePath,
            preloadLibs = layout.preloadLibs(javaMajor).map { it.absolutePath },
            envVars = RendererEnv.envVars(opts.renderer),
            plan = core.launchPlan(versionId, cfg),
        )
    }

    companion object {
        fun logFile(layout: RuntimeLayout): File = File(layout.base.parentFile, "logs/latest.log")
    }
}
