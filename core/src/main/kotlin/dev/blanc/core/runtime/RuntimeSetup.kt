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

    fun hasLwjgl(): Boolean {
        val marker = File(layout.lwjglDir, ".installed")
        return marker.isFile && marker.readText() == DefaultRuntime.LWJGL_VERSION
    }

    /**
     * Makes sure a Java runtime that satisfies [required] is installed (downloads it if not).
     * The exact bucket is preferred: Java 8 for <= 8, 17 for 9..17, 21 for 18..21.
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

    /** Downloads the LWJGL jars, the arm64 natives and OpenAL into runtime/lwjgl. */
    fun ensureLwjgl(progress: ProgressListener = ProgressListener.None) {
        if (hasLwjgl()) return
        layout.lwjglDir.mkdirs()
        val jars = DefaultRuntime.lwjglJars
        val total = jars.size + 2
        jars.forEachIndexed { i, f ->
            dl.download(f.url, File(layout.lwjglDir, f.name), f.sha1)
            progress.onProgress("lwjgl", i + 1, total)
        }

        val natives = DefaultRuntime.lwjglNativesAar
        val nativesFile = File(layout.base, "downloads/${natives.name}")
        dl.download(natives.url, nativesFile, natives.sha1)
        try {
            val wanted = DefaultRuntime.nativeLibs.associate { (DefaultRuntime.NATIVES_PREFIX + it) to it }
            extractFlat(nativesFile, wanted)
        } finally {
            nativesFile.delete()
        }
        progress.onProgress("lwjgl", jars.size + 1, total)

        val openal = DefaultRuntime.openalAar
        val openalFile = File(layout.base, "downloads/${openal.name}")
        dl.download(openal.url, openalFile, openal.sha1)
        try {
            extractFlat(openalFile, mapOf(DefaultRuntime.OPENAL_ENTRY to "libopenal.so"))
        } finally {
            openalFile.delete()
        }

        File(layout.lwjglDir, ".installed").writeText(DefaultRuntime.LWJGL_VERSION)
        progress.onProgress("lwjgl", total, total)
    }

    /**
     * Extracts the given zip entries into runtime/lwjgl under fixed, flat names ([wanted] maps
     * entry name -> file name), so there is no path traversal. Fails if one is missing.
     */
    private fun extractFlat(archive: File, wanted: Map<String, String>) {
        val found = mutableSetOf<String>()
        ZipInputStream(archive.inputStream().buffered()).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                val target = wanted[e.name]
                if (!e.isDirectory && target != null) {
                    File(layout.lwjglDir, target).outputStream().use { zis.copyTo(it) }
                    found += e.name
                }
                e = zis.nextEntry
            }
        }
        val missing = wanted.keys - found
        check(missing.isEmpty()) { "Missing in package: $missing" }
    }
}
