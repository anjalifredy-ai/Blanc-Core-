package dev.blanc.core.runtime

import dev.blanc.core.install.ProgressListener
import dev.blanc.core.net.Downloader
import java.io.File
import java.util.zip.ZipInputStream

/** Downloads and installs the Java runtime and LWJGL on demand (see [DefaultRuntime]). */
class RuntimeSetup(
    private val layout: RuntimeLayout,
    private val dl: Downloader = Downloader(),
) {
    private val packs = RuntimePackManager(layout, dl)

    fun hasLwjgl(pack: LwjglPack): Boolean {
        val marker = File(layout.lwjglDirFor(pack.dirName), ".installed")
        return marker.isFile && marker.readText() == pack.marker
    }

    /**
     * Makes sure a Java runtime that satisfies [required] is installed (downloads it if not).
     * The exact bucket is preferred: Java 8 for <= 8, 17 for 9..17, 21 for 18..21, 25 for 22..25.
     * Returns the installed Java major version.
     */
    fun ensureJava(required: Int, progress: ProgressListener = ProgressListener.None): Int {
        val major = JavaSelector.pick(required, DefaultRuntime.java.keys)
            ?: error("No Java runtime is available for Java $required")
        if (layout.libJvm(major) != null) return major

        val spec = DefaultRuntime.java.getValue(major)
        val file = File(layout.base, "downloads/${spec.name}")
        progress.onProgress("java $major", 0, 1)
        dl.download(spec.url, file, spec.sha1)
        try {
            val got = packs.installJreArchive(file)
            check(got == major) { "Downloaded runtime is Java $got, expected Java $major" }
        } finally {
            file.delete()
        }
        progress.onProgress("java $major", 1, 1)
        return major
    }

    /** Downloads the LWJGL jars, the arm64 natives, OpenAL and MobileGlues of [pack] into its folder. */
    fun ensureLwjgl(pack: LwjglPack, progress: ProgressListener = ProgressListener.None) {
        if (hasLwjgl(pack)) return
        val dir = layout.lwjglDirFor(pack.dirName)
        dir.mkdirs()
        val total = pack.jars.size + 3
        pack.jars.forEachIndexed { i, f ->
            dl.download(f.url, File(dir, f.name), f.sha1)
            progress.onProgress("lwjgl ${pack.version}", i + 1, total)
        }

        val wantedNatives = pack.nativeLibs.associate { (pack.nativesPrefix + it) to it }
        fromAar(pack.nativesAar, wantedNatives, dir)
        progress.onProgress("lwjgl ${pack.version}", pack.jars.size + 1, total)

        fromAar(DefaultRuntime.openalAar, mapOf(DefaultRuntime.OPENAL_ENTRY to "libopenal.so"), dir)
        progress.onProgress("lwjgl ${pack.version}", pack.jars.size + 2, total)

        fromAar(DefaultRuntime.mobileGluesAar, mapOf(DefaultRuntime.MOBILEGLUES_ENTRY to "libmobileglues.so"), dir)

        File(dir, ".installed").writeText(pack.marker)
        progress.onProgress("lwjgl ${pack.version}", total, total)
    }

    private fun fromAar(spec: RemoteFile, wanted: Map<String, String>, dir: File) {
        val file = File(layout.base, "downloads/${spec.name}")
        dl.download(spec.url, file, spec.sha1)
        try {
            extractFlat(file, wanted, dir)
        } finally {
            file.delete()
        }
    }

    /**
     * Extracts the given zip entries into [dir] under fixed, flat names ([wanted] maps
     * entry name -> file name), so there is no path traversal. Fails if one is missing.
     */
    private fun extractFlat(archive: File, wanted: Map<String, String>, dir: File) {
        val found = mutableSetOf<String>()
        ZipInputStream(archive.inputStream().buffered()).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                val target = wanted[e.name]
                if (!e.isDirectory && target != null) {
                    File(dir, target).outputStream().use { zis.copyTo(it) }
                    found += e.name
                }
                e = zis.nextEntry
            }
        }
        val missing = wanted.keys - found
        check(missing.isEmpty()) { "Missing in package: $missing" }
    }
}
