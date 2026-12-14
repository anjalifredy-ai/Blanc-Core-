package dev.blanc.core

import dev.blanc.core.install.ProgressListener
import dev.blanc.core.install.VersionResolver
import dev.blanc.core.model.VersionEntry
import dev.blanc.core.runtime.JavaSelector
import dev.blanc.core.runtime.RuntimeLayout
import dev.blanc.core.runtime.RuntimeSetup
import java.io.File

/** Which Minecraft versions the current engine can run. */
object SupportedVersions {
    /**
     * The gl4es renderer only understands old GLSL (up to 1.20), so Minecraft 1.17+ (GLSL 150
     * shaders) cannot render yet: that needs a modern renderer such as MobileGlues. Versions up to
     * 1.12 use LWJGL 2, which is not supported either. That leaves 1.13 - 1.16.x.
     */
    fun isSupported(id: String): Boolean {
        val parts = id.split('.')
        if (parts.size < 2 || parts[0] != "1") return false
        val minor = parts[1].toIntOrNull() ?: return false
        return minor in 13..16
    }
}

/**
 * Launcher-style facade: pick a version, press install, everything needed (game files, the right
 * Java, LWJGL) is downloaded automatically.
 */
class BlancLauncher(root: File) {
    val core = BlancCore(root)
    val layout = RuntimeLayout(root)
    private val setup = RuntimeSetup(layout)

    /** Official releases the engine can run, newest first. */
    fun releases(): List<VersionEntry> =
        core.versions().filter { it.type == "release" && SupportedVersions.isSupported(it.id) }

    fun isInstalled(versionId: String): Boolean {
        if (!core.dirs.versionJar(versionId).isFile || !core.dirs.versionJson(versionId).isFile) return false
        val required = runCatching {
            VersionResolver(core.dirs).load(versionId).javaVersion?.majorVersion ?: 8
        }.getOrNull() ?: return false
        return JavaSelector.pick(required, layout.installedMajors()) != null && setup.hasLwjgl()
    }

    /** Downloads game files, then the Java version this game needs, then LWJGL. Safe to re-run. */
    fun install(versionId: String, progress: ProgressListener = ProgressListener.None) {
        core.install(versionId, progress = progress)
        val required = VersionResolver(core.dirs).load(versionId).javaVersion?.majorVersion ?: 8
        setup.ensureJava(required, progress)
        setup.ensureLwjgl(progress)
    }
}
