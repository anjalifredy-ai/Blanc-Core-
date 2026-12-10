package dev.blanc.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

internal val BlancJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

// ---- Mojang version manifest ----

@Serializable
data class VersionManifest(val latest: Latest, val versions: List<VersionEntry>)

@Serializable
data class Latest(val release: String, val snapshot: String)

@Serializable
data class VersionEntry(
    val id: String,
    val type: String,
    val url: String,
    val sha1: String? = null,
)

// ---- Version JSON (vanilla and loader profiles) ----

@Serializable
data class VersionJson(
    val id: String,
    val inheritsFrom: String? = null,
    val mainClass: String,
    val type: String? = null,
    val assets: String? = null,
    val assetIndex: AssetIndexRef? = null,
    val downloads: VersionDownloads? = null,
    val libraries: List<Library> = emptyList(),
    val arguments: Arguments? = null,
    val minecraftArguments: String? = null,
    val javaVersion: JavaVersion? = null,
)

@Serializable
data class AssetIndexRef(
    val id: String,
    val sha1: String,
    val size: Long = 0,
    val url: String,
)

@Serializable
data class VersionDownloads(val client: Artifact? = null)

@Serializable
data class Artifact(
    val path: String? = null,
    val sha1: String? = null,
    val size: Long = 0,
    val url: String = "",
)

@Serializable
data class Library(
    val name: String,
    val url: String? = null,
    val downloads: LibraryDownloads? = null,
    val rules: List<Rule>? = null,
    val natives: Map<String, String>? = null,
)

@Serializable
data class LibraryDownloads(
    val artifact: Artifact? = null,
    val classifiers: Map<String, Artifact>? = null,
)

@Serializable
data class Rule(
    val action: String,
    val os: OsRule? = null,
    val features: Map<String, Boolean>? = null,
)

@Serializable
data class OsRule(val name: String? = null, val arch: String? = null)

/** game/jvm entries are either plain strings or {rules, value} objects, so keep them raw. */
@Serializable
data class Arguments(
    val game: List<JsonElement> = emptyList(),
    val jvm: List<JsonElement> = emptyList(),
)

@Serializable
data class JavaVersion(val component: String? = null, val majorVersion: Int = 8)
