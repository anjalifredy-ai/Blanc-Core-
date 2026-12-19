package dev.blanc.core

import dev.blanc.core.install.ProgressListener
import dev.blanc.core.install.VersionResolver
import dev.blanc.core.loader.Loaders
import dev.blanc.core.model.VersionEntry
import dev.blanc.core.runtime.JavaSelector
import dev.blanc.core.runtime.RuntimeLayout
import dev.blanc.core.runtime.RuntimeSetup
import java.io.File

/** Which Minecraft versions the current engine can run. */
object SupportedVersions {
    /**
     * 1.13 and newer use LWJGL 3 (1.12 and older use LWJGL 2, which is not supported).
     * 1.13-1.16.x render through gl4es; 1.17 and newer need the modern GLSL support of
     * MobileGlues (see GlRenderer in the app).
     */
    fun isSupported(id: String): Boolean {
        val parts = id.split('.')
        val major = parts[0].toIntOrNull() ?: return false
        if (major > 1) return true // year-style versions (26.x and newer)
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: return false
        return minor >= 13
    }
}

/** Mod loader the player can pick. Forge and NeoForge need their installer run in a JVM process: not available yet. */
enum class LoaderChoice(val label: String, val modrinthLoaders: List<String>) {
    VANILLA("Vanilla", emptyList()),
    FABRIC("Fabric", listOf("fabric")),
    QUILT("Quilt", listOf("quilt", "fabric")),
    ;

    /** Folder-name prefix of the installed loader profile, e.g. fabric-loader-0.16.9-1.20.1. */
    val profilePrefix: String?
        get() = when (this) {
            VANILLA -> null
            FABRIC -> "fabric-loader-"
            QUILT -> "quilt-loader-"
        }
}

/**
 * Launcher-style facade: pick a version (and loader), press install, everything needed (game files,
 * the right Java, LWJGL, renderer, loader) is downloaded automatically.
 */
class BlancLauncher(root: File) {
    val core = BlancCore(root)
    val layout = RuntimeLayout(root)
    private val setup = RuntimeSetup(layout)

    /** Official releases the engine can run, newest first. */
    fun releases(): List<VersionEntry> =
        core.versions().filter { it.type == "release" && SupportedVersions.isSupported(it.id) }

    /** Vanilla game files + Java + LWJGL are present. */
    fun isInstalled(versionId: String): Boolean {
        if (!core.dirs.versionJar(versionId).isFile || !core.dirs.versionJson(versionId).isFile) return false
        val required = runCatching {
            VersionResolver(core.dirs).load(versionId).javaVersion?.majorVersion ?: 8
        }.getOrNull() ?: return false
        return JavaSelector.pick(required, layout.installedMajors()) != null && setup.hasLwjgl()
    }

    /** The id to launch for [mc] with [loader] (the vanilla id, or the loader profile), or null if not installed. */
    fun installedLaunchId(mc: String, loader: LoaderChoice): String? {
        if (!isInstalled(mc)) return null
        val prefix = loader.profilePrefix ?: return mc
        return core.dirs.versions.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith(prefix) && it.name.endsWith("-$mc") && core.dirs.versionJson(it.name).isFile }
            ?.maxByOrNull { it.lastModified() }
            ?.name
    }

    /**
     * Downloads game files, the loader profile, the Java version this game needs, and LWJGL.
     * Safe to re-run. Returns the id to launch.
     */
    fun install(mc: String, loader: LoaderChoice = LoaderChoice.VANILLA, progress: ProgressListener = ProgressListener.None): String {
        val loaderImpl = when (loader) {
            LoaderChoice.VANILLA -> null
            LoaderChoice.FABRIC -> Loaders.Fabric
            LoaderChoice.QUILT -> Loaders.Quilt
        }
        val launchId = core.install(mc, loaderImpl, null, progress)
        val required = VersionResolver(core.dirs).resolve(launchId).json.javaVersion?.majorVersion ?: 8
        setup.ensureJava(required, progress)
        setup.ensureLwjgl(progress)
        return launchId
    }
}
