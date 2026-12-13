package dev.blanc.core.launch

import dev.blanc.core.install.GameDirs
import dev.blanc.core.install.LibraryPolicy
import dev.blanc.core.install.LibraryResolver
import dev.blanc.core.install.Rules
import dev.blanc.core.install.VersionResolver
import dev.blanc.core.model.BlancJson
import dev.blanc.core.model.Rule
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import java.io.File
import java.util.UUID

data class Account(
    val username: String,
    val uuid: String,
    val accessToken: String = "0",
    val userType: String = "legacy",
) {
    companion object {
        /** Local/offline profile. Microsoft sign-in is planned in a later phase. */
        fun offline(name: String) = Account(
            username = name,
            uuid = UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray()).toString().replace("-", ""),
        )
    }
}

data class LaunchConfig(
    val gameDir: File,
    val nativesDir: File,
    val account: Account,
    val width: Int,
    val height: Int,
    val maxRamMb: Int = 2048,
    val extraJvmArgs: List<String> = emptyList(),
    /** Jars supplied by the runtime pack (Android LWJGL3, GLFW shim, ...). */
    val extraClasspath: List<File> = emptyList(),
    val launcherName: String = "BlancCore",
    val launcherVersion: String = "0.1.0",
)

data class LaunchPlan(val jvmArgs: List<String>, val mainClass: String, val gameArgs: List<String>)

class LaunchCommandBuilder(
    private val dirs: GameDirs,
    private val policy: LibraryPolicy = LibraryPolicy(),
) {
    fun build(versionId: String, cfg: LaunchConfig): LaunchPlan {
        val rv = VersionResolver(dirs).resolve(versionId)
        val v = rv.json

        val classpath = (
            LibraryResolver.collect(v, dirs, policy).map { it.file } +
                cfg.extraClasspath +
                dirs.versionJar(rv.jarId)
            ).joinToString(File.pathSeparator) { it.absolutePath }

        val vars = mapOf(
            "auth_player_name" to cfg.account.username,
            "auth_uuid" to cfg.account.uuid,
            "auth_access_token" to cfg.account.accessToken,
            "auth_xuid" to "0",
            "clientid" to "0",
            "user_type" to cfg.account.userType,
            "user_properties" to "{}",
            "version_name" to versionId,
            "version_type" to (v.type ?: "release"),
            "game_directory" to cfg.gameDir.absolutePath,
            "assets_root" to dirs.assets.absolutePath,
            "game_assets" to dirs.assets.absolutePath,
            "assets_index_name" to (v.assetIndex?.id ?: v.assets ?: "legacy"),
            "natives_directory" to cfg.nativesDir.path,
            "launcher_name" to cfg.launcherName,
            "launcher_version" to cfg.launcherVersion,
            "classpath" to classpath,
            "resolution_width" to cfg.width.toString(),
            "resolution_height" to cfg.height.toString(),
        )
        val features = policy.features

        val jvm = mutableListOf("-Xmx${cfg.maxRamMb}M")
        jvm += cfg.extraJvmArgs
        val jvmFromJson = process(v.arguments?.jvm.orEmpty(), vars, features)
        if (jvmFromJson.isEmpty()) {
            // Pre-1.13 versions have no jvm arguments section.
            jvm += listOf("-Djava.library.path=${cfg.nativesDir.path}", "-cp", classpath)
        } else {
            jvm += jvmFromJson
        }

        val game = if (v.arguments != null) {
            process(v.arguments.game, vars, features)
        } else {
            v.minecraftArguments.orEmpty().split(" ").filter { it.isNotBlank() }.map { substitute(it, vars) }
        }

        return LaunchPlan(jvm, v.mainClass, game)
    }

    private fun process(items: List<JsonElement>, vars: Map<String, String>, features: Set<String>): List<String> {
        val out = mutableListOf<String>()
        for (item in items) {
            when (item) {
                is JsonPrimitive -> out += substitute(item.content, vars)
                is JsonObject -> {
                    val rules = item["rules"]?.let { BlancJson.decodeFromJsonElement<List<Rule>>(it) }
                    if (!Rules.allowed(rules, policy.os, policy.arch, features)) continue
                    when (val value = item["value"]) {
                        is JsonPrimitive -> out += substitute(value.content, vars)
                        is JsonArray -> value.forEach { out += substitute((it as JsonPrimitive).content, vars) }
                        else -> {}
                    }
                }
                else -> {}
            }
        }
        return out
    }

    private fun substitute(s: String, vars: Map<String, String>): String =
        VAR.replace(s) { vars[it.groupValues[1]] ?: it.value }

    private companion object {
        // Both braces are escaped: Android's regex engine (ICU) rejects an unescaped closing brace.
        val VAR = Regex("\\$\\{([^}]+)\\}")
    }
}
