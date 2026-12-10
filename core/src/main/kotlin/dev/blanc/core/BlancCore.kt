package dev.blanc.core

import dev.blanc.core.install.GameDirs
import dev.blanc.core.install.GameInstaller
import dev.blanc.core.install.LibraryPolicy
import dev.blanc.core.install.ProgressListener
import dev.blanc.core.launch.LaunchCommandBuilder
import dev.blanc.core.launch.LaunchConfig
import dev.blanc.core.launch.LaunchPlan
import dev.blanc.core.loader.JavaRunner
import dev.blanc.core.loader.LoaderContext
import dev.blanc.core.loader.ModLoader
import dev.blanc.core.model.VersionEntry
import dev.blanc.core.net.Downloader
import java.io.File

/** Entry point of the core: list/install versions (with loaders) and build launch plans. */
class BlancCore(
    root: File,
    private val policy: LibraryPolicy = LibraryPolicy(),
    private val java: JavaRunner? = null,
    private val dl: Downloader = Downloader(),
) {
    val dirs = GameDirs(root)
    private val installer = GameInstaller(dirs, dl, policy)

    fun versions(): List<VersionEntry> = installer.manifest().versions

    /** Installs [gameVersion] (+ optional [loader]) and returns the version id to launch. */
    fun install(
        gameVersion: String,
        loader: ModLoader? = null,
        loaderVersion: String? = null,
        progress: ProgressListener = ProgressListener.None,
    ): String {
        installer.installVanilla(gameVersion, progress)
        if (loader == null) return gameVersion
        val id = loader.install(LoaderContext(dirs, dl, java), gameVersion, loaderVersion)
        installer.installDependencies(id, progress)
        return id
    }

    fun launchPlan(versionId: String, cfg: LaunchConfig): LaunchPlan =
        LaunchCommandBuilder(dirs, policy).build(versionId, cfg)
}
