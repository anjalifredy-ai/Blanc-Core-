package dev.blanc.core.runtime

import dev.blanc.core.install.ProgressListener
import dev.blanc.core.model.BlancJson
import dev.blanc.core.net.Downloader
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Runtime pack manifest (optional, for downloading packs from a URL):
 * { "version": "1", "components": [ { "id": "java-17-arm64", "url": "...", "sha1": "...", "dest": "java-17" } ] }
 *
 * `dest` is relative to <root>/runtime. `sha1` is the SHA-1 of the downloaded archive.
 * Components may be .zip or .tar.xz (detected by content, not by file name).
 * Packs can also be installed from a local file with [installArchive] or [installJreArchive].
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
                val pack = File(layout.base, "downloads/${c.id}.pack")
                dl.download(c.url, pack, c.sha1)
                extract(pack, File(layout.base, c.dest))
                pack.delete()
                installed[c.id] = c.sha1
                marker.parentFile?.mkdirs()
                marker.writeText(BlancJson.encodeToString<Map<String, String>>(installed))
            }
            progress.onProgress("runtime", i + 1, manifest.components.size)
        }
    }

    /** Extracts a local .zip or .tar.xz into <root>/runtime/[dest] (e.g. "java-17"). */
    fun installArchive(archive: File, dest: String) {
        extract(archive, File(layout.base, dest))
    }

    /**
     * Installs a JRE archive without knowing its version in advance: extracts it, reads the
     * `release` file, rejects non-arm64 builds, and moves it to runtime/java-<major>.
     * Returns the Java major version.
     */
    fun installJreArchive(archive: File): Int {
        val tmp = File(layout.base, "java-incoming")
        tmp.deleteRecursively()
        try {
            extract(archive, tmp)
            val release = File(tmp, "release").takeIf { it.isFile }?.readText()
                ?: error("This is not a JRE archive (no 'release' file inside)")
            val arch = Regex("OS_ARCH=\"([^\"]+)\"").find(release)?.groupValues?.get(1)
            check(arch == "aarch64") { "Wrong CPU type '$arch': need the arm64 (aarch64) build" }
            val version = Regex("JAVA_VERSION=\"([^\"]+)\"").find(release)?.groupValues?.get(1)
                ?: error("No JAVA_VERSION in the archive's release file")
            val major = if (version.startsWith("1.")) {
                version.removePrefix("1.").substringBefore('.').toInt()
            } else {
                version.substringBefore('.').toInt()
            }
            val target = layout.javaHome(major)
            target.deleteRecursively()
            check(tmp.renameTo(target)) { "Cannot move the runtime into place" }
            return major
        } finally {
            tmp.deleteRecursively()
        }
    }

    private fun extract(archive: File, dest: File) {
        val magic = ByteArray(6)
        archive.inputStream().use { it.read(magic) }
        val isXz = magic[0] == 0xFD.toByte() && magic[1] == 0x37.toByte() && magic[2] == 0x7A.toByte()
        val isZip = magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()
        when {
            isXz -> untarXz(archive, dest)
            isZip -> unzip(archive, dest)
            else -> error("Unsupported runtime pack format: ${archive.name}")
        }
    }

    /** Symlinks are skipped (the known JRE packs only link license files under legal/). */
    private fun untarXz(archive: File, dest: File) {
        dest.mkdirs()
        val destPath = dest.canonicalPath + File.separator
        TarArchiveInputStream(XZCompressorInputStream(BufferedInputStream(archive.inputStream()))).use { tar ->
            var e = tar.nextEntry
            while (e != null) {
                val out = File(dest, e.name)
                check((out.canonicalPath + File.separator).startsWith(destPath)) { "Blocked unsafe entry: ${e.name}" }
                when {
                    e.isDirectory -> out.mkdirs()
                    e.isSymbolicLink || e.isLink -> {}
                    else -> {
                        out.parentFile?.mkdirs()
                        out.outputStream().use { tar.copyTo(it) }
                        if ((e.mode and 0b001_001_001) != 0) out.setExecutable(true, false)
                    }
                }
                e = tar.nextEntry
            }
        }
    }

    private fun unzip(zip: File, dest: File) {
        dest.mkdirs()
        val destPath = dest.canonicalPath + File.separator
        ZipInputStream(zip.inputStream().buffered()).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                val out = File(dest, e.name)
                check((out.canonicalPath + File.separator).startsWith(destPath)) { "Blocked unsafe zip entry: ${e.name}" }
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
