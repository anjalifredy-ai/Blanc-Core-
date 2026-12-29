package dev.blanc.core.runtime

import java.io.File

/** Where the runtime pack lives on disk: <root>/runtime/... */
class RuntimeLayout(root: File) {
    val base = File(root, "runtime")

    /** LWJGL 3.3.3 pack (the default one). */
    val lwjglDir = File(base, "lwjgl")

    fun lwjglDirFor(dirName: String) = File(base, dirName)

    fun javaHome(major: Int) = File(base, "java-$major")
    fun rendererDir(id: String) = File(base, "renderers/$id")

    /** libjvm.so location differs between JDK 8 and 9+ layouts. */
    fun libJvm(major: Int): File? {
        val h = javaHome(major)
        return listOf(
            "lib/server/libjvm.so",
            "lib/aarch64/server/libjvm.so",
            "jre/lib/aarch64/server/libjvm.so",
            "jre/lib/server/libjvm.so",
        ).map { File(h, it) }.firstOrNull { it.isFile }
    }

    /** Java majors that are actually installed (have a libjvm.so). */
    fun installedMajors(): List<Int> = JavaSelector.supported.filter { libJvm(it) != null }

    /** Shared libs the Android linker must load before libjvm (in order). */
    fun preloadLibs(major: Int): List<File> {
        val h = javaHome(major)
        val jli = listOf(
            "lib/libjli.so",
            "lib/jli/libjli.so",
            "lib/aarch64/jli/libjli.so",
            "jre/lib/aarch64/jli/libjli.so",
        ).map { File(h, it) }.firstOrNull { it.isFile }
        return listOfNotNull(jli)
    }

    /** Android-compatible LWJGL3 jars in [dir]. */
    fun lwjglJars(dir: File = lwjglDir): List<File> =
        dir.listFiles { f -> f.extension == "jar" }?.sortedBy { it.name } ?: emptyList()
}

object JavaSelector {
    /** Java versions the runtime pack can ship. */
    val supported = listOf(8, 17, 21, 25)

    /**
     * Smallest available runtime that is at least [required], or null if none.
     * Newer Java can run most older vanilla versions, but old Forge needs the exact Java 8.
     */
    fun pick(required: Int, available: Collection<Int> = supported): Int? =
        available.sorted().firstOrNull { it >= required }
}
