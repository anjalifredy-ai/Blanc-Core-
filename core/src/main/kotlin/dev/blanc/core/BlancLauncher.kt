package dev.blanc.core

import dev.blanc.core.install.ProgressListener
import dev.blanc.core.install.VersionResolver
import dev.blanc.core.model.VersionEntry
import dev.blanc.core.runtime.JavaSelector
import dev.blanc.core.runtime.RuntimeLayout
import dev.blanc.core.runtime.RuntimeSetup
import java.io.File

/**
 * Launcher-style facade: pick a version, press install, everything needed (game files, the right
 * Java, LWJGL) is downloaded automatically.
 */
class BlancLauncher(root: File) {
    val core = BlancCore(root)
    val layout = RuntimeLayout(root)
    private val setup = RuntimeSetup(layout)

    /** Official releases, newest first. */
    fun releases(): List<VersionEntry> = core.versions().filter { it.type == "release" }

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
