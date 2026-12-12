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

    /** Downloads the LWJGL jars and extracts the arm64 natives into runtime/lwjgl. */
    fun ensureLwjgl(progress: ProgressListener = ProgressListener.None) {
        if (hasLwjgl()) return
        layout.lwjglDir.mkdirs()
        val jars = DefaultRuntime.lwjglJars
        val total = jars.size + 1
        jars.forEachIndexed { i, f ->
            dl.download(f.url, File(layout.lwjglDir, f.name), f.sha1)
            progress.onProgress("lwjgl", i + 1, total)
        }
        val aarSpec = DefaultRuntime.lwjglNativesAar
        val aar = File(layout.base, "downloads/${aarSpec.name}")
        dl.download(aarSpec.url, aar, aarSpec.sha1)
        try {
            extractNatives(aar)
        } finally {
            aar.delete()
        }
        File(layout.lwjglDir, ".installed").writeText(DefaultRuntime.LWJGL_VERSION)
        progress.onProgress("lwjgl", total, total)
    }

    /** Only allow-listed flat library names are written, so there is no path traversal. */
    private fun extractNatives(aar: File) {
        val found = mutableSetOf<String>()
        ZipInputStream(aar.inputStream().buffered()).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                val name = e.name
                if (!e.isDirectory && name.startsWith(DefaultRuntime.NATIVES_PREFIX)) {
                    val lib = name.removePrefix(DefaultRuntime.NATIVES_PREFIX)
                    if (lib in DefaultRuntime.nativeLibs) {
                        File(layout.lwjglDir, lib).outputStream().use { zis.copyTo(it) }
                        found += lib
                    }
                }
                e = zis.nextEntry
            }
        }
        val missing = DefaultRuntime.nativeLibs - found
        check(missing.isEmpty()) { "LWJGL natives missing in package: $missing" }
    }
}
