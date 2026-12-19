package dev.blanc.core.mods

import dev.blanc.core.model.BlancJson
import dev.blanc.core.net.Downloader
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.URLEncoder

/**
 * Downloads mods from Modrinth (https://modrinth.com) into the game's mods folder.
 * Picks the newest *release* build for the game version and loader. Files this class installed
 * are tracked in mods/.blanc-managed so updated builds replace old ones (no duplicate mods).
 */
class ModrinthMods(private val dl: Downloader = Downloader()) {

    data class Mod(val slug: String, val title: String)

    /**
     * Returns the names of the installed files. Mods that have no build for this version are skipped.
     * [loaders] are Modrinth loader ids, e.g. ["fabric"] or ["quilt", "fabric"].
     */
    fun install(
        gameVersion: String,
        loaders: List<String>,
        slugs: List<String>,
        modsDir: File,
        log: (String) -> Unit = {},
    ): List<String> {
        modsDir.mkdirs()
        val marker = File(modsDir, ".blanc-managed")
        val previous = if (marker.isFile) marker.readLines().filter { it.isNotBlank() } else emptyList()

        val gv = URLEncoder.encode("[\"$gameVersion\"]", "UTF-8")
        val lv = URLEncoder.encode(loaders.joinToString(",", "[", "]") { "\"$it\"" }, "UTF-8")
        val installed = mutableListOf<String>()
        for (slug in slugs) {
            try {
                val json = dl.getString("https://api.modrinth.com/v2/project/$slug/version?game_versions=$gv&loaders=$lv")
                val versions = BlancJson.parseToJsonElement(json).jsonArray.map { it.jsonObject }
                val pick = versions.firstOrNull { it["version_type"]?.jsonPrimitive?.content == "release" }
                    ?: versions.firstOrNull()
                if (pick == null) {
                    log("$slug: no build for $gameVersion")
                    continue
                }
                val files = pick["files"]!!.jsonArray.map { it.jsonObject }
                val file = files.firstOrNull { it["primary"]?.jsonPrimitive?.content == "true" } ?: files.first()
                val name = file["filename"]!!.jsonPrimitive.content
                val sha1 = (file["hashes"] as? JsonObject)?.get("sha1")?.jsonPrimitive?.content
                require(!name.contains('/') && !name.contains('\\')) { "Unsafe file name: $name" }
                dl.download(file["url"]!!.jsonPrimitive.content, File(modsDir, name), sha1)
                installed += name
                log("$slug: $name")
            } catch (t: Throwable) {
                log("$slug failed: ${t.message}")
            }
        }
        // Remove builds that an earlier run installed and that were replaced or deselected.
        previous.filter { it !in installed }.forEach { File(modsDir, it).delete() }
        marker.writeText(installed.joinToString("\n"))
        return installed
    }

    companion object {
        /** Fabric/Quilt mods offered in the app. Lithium and FerriteCore are CPU/RAM only and safe on phones. */
        val CATALOG = listOf(
            Mod("fabric-api", "Fabric API (needed by many mods)"),
            Mod("lithium", "Lithium (faster game logic)"),
            Mod("ferrite-core", "FerriteCore (less RAM)"),
            Mod("sodium", "Sodium (faster rendering, experimental)"),
        )
    }
}
