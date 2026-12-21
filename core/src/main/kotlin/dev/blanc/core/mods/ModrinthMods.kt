package dev.blanc.core.mods

import dev.blanc.core.model.BlancJson
import dev.blanc.core.net.Downloader
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.URLEncoder

/**
 * Search and download from Modrinth (https://modrinth.com): mods, resource packs and shaders.
 * Picks the newest *release* build for the game version (and loader, for mods).
 */
class ModrinthMods(private val dl: Downloader = Downloader()) {

    data class Mod(val slug: String, val title: String)

    data class Hit(
        val slug: String,
        val title: String,
        val description: String,
        val iconUrl: String?,
        val author: String,
    )

    /**
     * [projectType] is mod, resourcepack or shader. [categories] are OR-ed (e.g. fabric, quilt).
     * Without a query the most downloaded projects come first.
     */
    fun search(query: String, projectType: String, gameVersion: String?, categories: List<String>, limit: Int = 24): List<Hit> {
        val facets = mutableListOf("[\"project_type:$projectType\"]")
        if (!gameVersion.isNullOrBlank()) facets += "[\"versions:$gameVersion\"]"
        if (categories.isNotEmpty()) facets += categories.joinToString(",", "[", "]") { "\"categories:$it\"" }
        val f = URLEncoder.encode(facets.joinToString(",", "[", "]"), "UTF-8")
        val q = URLEncoder.encode(query, "UTF-8")
        val index = if (query.isBlank()) "downloads" else "relevance"
        val json = dl.getString("https://api.modrinth.com/v2/search?query=$q&facets=$f&limit=$limit&index=$index")
        val hits = BlancJson.parseToJsonElement(json).jsonObject["hits"]!!.jsonArray
        return hits.map { it.jsonObject }.map { h ->
            Hit(
                slug = h["slug"]!!.jsonPrimitive.content,
                title = h["title"]!!.jsonPrimitive.content,
                description = h["description"]?.jsonPrimitive?.contentOrNull ?: "",
                iconUrl = h["icon_url"]?.jsonPrimitive?.contentOrNull,
                author = h["author"]?.jsonPrimitive?.contentOrNull ?: "",
            )
        }
    }

    /** Installs one project into [destDir]; returns the file name, or null when there is no build for [gameVersion]. */
    fun installOne(gameVersion: String, loaders: List<String>, slug: String, destDir: File): String? {
        destDir.mkdirs()
        return downloadBest(gameVersion, loaders, slug, destDir)
    }

    /**
     * Installs several mods at once. Files this call installed are tracked in mods/.blanc-managed so
     * an updated build replaces the old one. Returns the installed file names.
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
        val installed = mutableListOf<String>()
        for (slug in slugs) {
            try {
                val name = downloadBest(gameVersion, loaders, slug, modsDir)
                if (name == null) {
                    log("$slug: no build for $gameVersion")
                } else {
                    installed += name
                    log("$slug: $name")
                }
            } catch (t: Throwable) {
                log("$slug failed: ${t.message}")
            }
        }
        previous.filter { it !in installed }.forEach { File(modsDir, it).delete() }
        marker.writeText(installed.joinToString("\n"))
        return installed
    }

    private fun downloadBest(gameVersion: String, loaders: List<String>, slug: String, destDir: File): String? {
        val gv = URLEncoder.encode("[\"$gameVersion\"]", "UTF-8")
        val lv = if (loaders.isEmpty()) {
            ""
        } else {
            "&loaders=" + URLEncoder.encode(loaders.joinToString(",", "[", "]") { "\"$it\"" }, "UTF-8")
        }
        val json = dl.getString("https://api.modrinth.com/v2/project/$slug/version?game_versions=$gv$lv")
        val versions = BlancJson.parseToJsonElement(json).jsonArray.map { it.jsonObject }
        val pick = versions.firstOrNull { it["version_type"]?.jsonPrimitive?.content == "release" }
            ?: versions.firstOrNull()
            ?: return null
        val files = pick["files"]!!.jsonArray.map { it.jsonObject }
        val file = files.firstOrNull { it["primary"]?.jsonPrimitive?.content == "true" } ?: files.first()
        val name = file["filename"]!!.jsonPrimitive.content
        val sha1 = (file["hashes"] as? JsonObject)?.get("sha1")?.jsonPrimitive?.content
        require(!name.contains('/') && !name.contains('\\')) { "Unsafe file name: $name" }
        dl.download(file["url"]!!.jsonPrimitive.content, File(destDir, name), sha1)
        return name
    }

    companion object {
        /** Fabric/Quilt mods in the one-tap FPS pack. Lithium and FerriteCore are CPU/RAM only and safe on phones. */
        val FPS_PACK = listOf("fabric-api", "lithium", "ferrite-core")

        val CATALOG = listOf(
            Mod("fabric-api", "Fabric API (needed by many mods)"),
            Mod("lithium", "Lithium (faster game logic)"),
            Mod("ferrite-core", "FerriteCore (less RAM)"),
            Mod("sodium", "Sodium (faster rendering, experimental)"),
        )
    }
}
