package dev.blanc.core.install

import dev.blanc.core.model.Library
import dev.blanc.core.model.Rule
import dev.blanc.core.model.VersionJson
import java.io.File

object Rules {
    /** Mojang rule semantics: no rules = allowed; otherwise the last matching rule wins. */
    fun allowed(
        rules: List<Rule>?,
        os: String = "linux",
        arch: String = "arm64",
        features: Set<String> = emptySet(),
    ): Boolean {
        if (rules.isNullOrEmpty()) return true
        var result = false
        for (r in rules) {
            val osOk = r.os == null ||
                ((r.os.name == null || r.os.name == os) && (r.os.arch == null || r.os.arch == arch))
            val featOk = r.features == null || r.features.all { (k, v) -> (k in features) == v }
            if (osOk && featOk) result = r.action == "allow"
        }
        return result
    }
}

/**
 * Decides which libraries end up on the classpath.
 * By default LWJGL and legacy natives are excluded: on Android they are supplied by the
 * runtime pack (Android-compatible LWJGL3 + GLFW shim), not by Mojang's desktop builds.
 */
class LibraryPolicy(
    val os: String = "linux",
    val arch: String = "arm64",
    val features: Set<String> = setOf("has_custom_resolution"),
    val exclude: (Library) -> Boolean = { it.name.startsWith("org.lwjgl") || it.natives != null },
)

data class LibFile(val name: String, val url: String, val file: File, val sha1: String?)

object LibraryResolver {
    fun collect(v: VersionJson, dirs: GameDirs, policy: LibraryPolicy = LibraryPolicy()): List<LibFile> =
        v.libraries
            .filter { Rules.allowed(it.rules, policy.os, policy.arch, policy.features) && !policy.exclude(it) }
            .mapNotNull { lib ->
                val art = lib.downloads?.artifact
                when {
                    art != null -> {
                        val path = art.path ?: mavenPath(lib.name)
                        LibFile(lib.name, art.url, dirs.libraryFile(path), art.sha1)
                    }
                    lib.downloads == null -> {
                        // Fabric/Quilt style: only a name and an optional maven base url
                        val path = mavenPath(lib.name)
                        val base = lib.url?.trimEnd('/')
                        LibFile(lib.name, if (base != null) "$base/$path" else "", dirs.libraryFile(path), null)
                    }
                    else -> null
                }
            }
}

/** "group:artifact:version[:classifier][@ext]" -> maven repository path. */
fun mavenPath(name: String): String {
    val ext = if (name.contains('@')) name.substringAfter('@') else "jar"
    val p = name.substringBefore('@').split(':')
    val group = p[0].replace('.', '/')
    val artifact = p[1]
    val version = p[2]
    val classifier = p.getOrNull(3)?.let { "-$it" } ?: ""
    return "$group/$artifact/$version/$artifact-$version$classifier.$ext"
}
