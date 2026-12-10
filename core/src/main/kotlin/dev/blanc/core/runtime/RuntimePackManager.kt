package dev.blanc.core.runtime

import dev.blanc.core.install.ProgressListener
import dev.blanc.core.model.BlancJson
import dev.blanc.core.net.Downloader
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Runtime pack manifest (hosted by you):
 * { "version": "1", "components": [ { "id": "java-17", "url": "...zip", "sha1": "...", "dest": "java-17" } ] }
 * `dest` is relative to <root>/runtime. Components are zip files.
 */
@Serializable
data class RuntimeManifest(val version: String, val components: List<RuntimeComponent>)

@Serializable
data class RuntimeComponent(val id: String, val url: String, val sha1: String, val dest: String)

class RuntimePackManager(
    private val layout: RuntimeLayout,
    private val dl: Downloader = Downloader(),
) {
    fun install(manifestUrl: String, progress: ProgressListener = ProgressListener.None) {
        val manifest = BlancJson.decodeFromString<RuntimeManifest>(dl.getString(manifestUrl))
        val marker = File(layout.base, "installed.json")
        val installed: MutableMap<String, String> =
            if (marker.exists()) BlancJson.decodeFromString<Map<String, String>>(marker.readText()).toMutableMap()
            else mutableMapOf()

        manifest.components.forEachIndexed { i, c ->
            if (installed[c.id] != c.sha1) {
                val zip = File(layout.base, "downloads/${c.id}.zip")
                dl.download(c.url, zip, c.sha1)
                unzip(zip, File(layout.base, c.dest))
                zip.delete()
                installed[c.id] = c.sha1
                marker.parentFile?.mkdirs()
                marker.writeText(BlancJson.encodeToString<Map<String, String>>(installed))
            }
            progress.onProgress("runtime", i + 1, manifest.components.size)
        }
    }

    private fun unzip(zip: File, dest: File) {
        dest.mkdirs()
        val destPath = dest.canonicalPath + File.separator
        ZipInputStream(zip.inputStream().buffered()).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                val out = File(dest, e.name)
                check(out.canonicalPath.startsWith(destPath)) { "Blocked unsafe zip entry: ${e.name}" }
                if (e.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { zis.copyTo(it) }
                }
                e = zis.nextEntry
            }
        }
    }
}
