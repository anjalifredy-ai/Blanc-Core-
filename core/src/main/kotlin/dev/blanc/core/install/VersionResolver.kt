package dev.blanc.core.install

import dev.blanc.core.model.Arguments
import dev.blanc.core.model.BlancJson
import dev.blanc.core.model.Library
import dev.blanc.core.model.VersionJson
import kotlinx.serialization.decodeFromString

/** [jarId] is the version whose client jar goes on the classpath (the vanilla parent for loader profiles). */
data class ResolvedVersion(val json: VersionJson, val jarId: String)

class VersionResolver(private val dirs: GameDirs) {

    fun load(id: String): VersionJson =
        BlancJson.decodeFromString(dirs.versionJson(id).readText())

    /** Follows inheritsFrom (Fabric, Quilt, Forge profiles) and merges into one version. */
    fun resolve(id: String): ResolvedVersion {
        val child = load(id)
        val parentId = child.inheritsFrom ?: return ResolvedVersion(child, id)
        val parent = resolve(parentId)
        val p = parent.json
        val merged = child.copy(
            assets = child.assets ?: p.assets,
            assetIndex = child.assetIndex ?: p.assetIndex,
            downloads = child.downloads ?: p.downloads,
            libraries = dedupe(child.libraries + p.libraries),
            arguments = mergeArgs(p.arguments, child.arguments),
            minecraftArguments = child.minecraftArguments ?: p.minecraftArguments,
            javaVersion = child.javaVersion ?: p.javaVersion,
            inheritsFrom = null,
        )
        return ResolvedVersion(merged, parent.jarId)
    }

    private fun dedupe(libs: List<Library>): List<Library> {
        val seen = HashSet<String>()
        return libs.filter { seen.add(key(it.name)) }
    }

    private fun key(name: String): String {
        val p = name.split(':')
        return p[0] + ":" + p[1] + (p.getOrNull(3)?.let { ":$it" } ?: "")
    }

    private fun mergeArgs(a: Arguments?, b: Arguments?): Arguments? = when {
        a == null -> b
        b == null -> a
        else -> Arguments(game = a.game + b.game, jvm = a.jvm + b.jvm)
    }
}
