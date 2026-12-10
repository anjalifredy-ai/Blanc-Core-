package dev.blanc.core.install

import dev.blanc.core.model.BlancJson
import dev.blanc.core.model.VersionJson
import dev.blanc.core.model.VersionManifest
import dev.blanc.core.net.Downloader
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

fun interface ProgressListener {
    fun onProgress(stage: String, done: Int, total: Int)

    companion object {
        val None = ProgressListener { _, _, _ -> }
    }
}

class GameInstaller(
    private val dirs: GameDirs,
    private val dl: Downloader,
    private val policy: LibraryPolicy,
) {
    fun manifest(): VersionManifest =
        BlancJson.decodeFromString(dl.getString(MANIFEST_URL))

    /** Downloads version json, client jar, libraries and assets for an official release/snapshot. */
    fun installVanilla(gameVersion: String, progress: ProgressListener = ProgressListener.None) {
        val entry = manifest().versions.firstOrNull { it.id == gameVersion }
            ?: error("Unknown Minecraft version: $gameVersion")
        dl.download(entry.url, dirs.versionJson(gameVersion), entry.sha1)
        val v = VersionResolver(dirs).load(gameVersion)
        val client = v.downloads?.client ?: error("No client download for $gameVersion")
        dl.download(client.url, dirs.versionJar(gameVersion), client.sha1)
        installDependencies(gameVersion, progress)
    }

    /** Libraries + assets for any installed version id (vanilla or loader profile). */
    fun installDependencies(versionId: String, progress: ProgressListener = ProgressListener.None) {
        val rv = VersionResolver(dirs).resolve(versionId)
        val libs = LibraryResolver.collect(rv.json, dirs, policy).filter { it.url.isNotBlank() }
        libs.forEachIndexed { i, l ->
            dl.download(l.url, l.file, l.sha1)
            progress.onProgress("libraries", i + 1, libs.size)
        }
        installAssets(rv.json, progress)
    }

    private fun installAssets(v: VersionJson, progress: ProgressListener) {
        val idx = v.assetIndex ?: return
        val idxFile = File(dirs.assets, "indexes/${idx.id}.json")
        dl.download(idx.url, idxFile, idx.sha1)
        val objects = BlancJson.parseToJsonElement(idxFile.readText()).jsonObject["objects"]!!.jsonObject
        val hashes = objects.values.map { it.jsonObject["hash"]!!.jsonPrimitive.content }.distinct()
        val done = AtomicInteger()
        val pool = Executors.newFixedThreadPool(8)
        try {
            val futures = hashes.map { h ->
                pool.submit(Runnable {
                    val p = h.substring(0, 2)
                    dl.download("$ASSET_URL/$p/$h", File(dirs.assets, "objects/$p/$h"), h)
                    progress.onProgress("assets", done.incrementAndGet(), hashes.size)
                })
            }
            futures.forEach { it.get() }
        } finally {
            pool.shutdown()
        }
    }

    companion object {
        const val MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
        const val ASSET_URL = "https://resources.download.minecraft.net"
    }
}
