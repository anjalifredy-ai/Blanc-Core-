package dev.blanc.core.loader

import dev.blanc.core.install.GameDirs
import dev.blanc.core.model.BlancJson
import dev.blanc.core.net.Downloader
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/** Runs a Java program with the bundled JVM (implemented by the Android native layer). */
fun interface JavaRunner {
    fun run(args: List<String>, workDir: File): Int
}

class LoaderContext(val dirs: GameDirs, val dl: Downloader, val java: JavaRunner?)

interface ModLoader {
    val id: String

    /** Installs the loader on top of an already installed vanilla [gameVersion]; returns the version id to launch. */
    fun install(ctx: LoaderContext, gameVersion: String, loaderVersion: String?): String
}

/** Fabric and Quilt: the meta server hands out a ready-made version profile json. */
class MetaProfileLoader(override val id: String, private val metaBase: String) : ModLoader {

    override fun install(ctx: LoaderContext, gameVersion: String, loaderVersion: String?): String {
        val lv = loaderVersion ?: latestLoader(ctx, gameVersion)
        val text = ctx.dl.getString("$metaBase/versions/loader/$gameVersion/$lv/profile/json")
        val profileId = BlancJson.parseToJsonElement(text).jsonObject["id"]!!.jsonPrimitive.content
        val f = ctx.dirs.versionJson(profileId)
        f.parentFile?.mkdirs()
        f.writeText(text)
        return profileId
    }

    private fun latestLoader(ctx: LoaderContext, gameVersion: String): String {
        val arr = BlancJson.parseToJsonElement(ctx.dl.getString("$metaBase/versions/loader/$gameVersion")).jsonArray
        check(arr.isNotEmpty()) { "$id has no loader for Minecraft $gameVersion" }
        val loaders = arr.map { it.jsonObject["loader"]!!.jsonObject }
        val pick = loaders.firstOrNull { it["stable"]?.jsonPrimitive?.booleanOrNull == true } ?: loaders.first()
        return pick["version"]!!.jsonPrimitive.content
    }
}

/** Forge and NeoForge: download the official installer and run it headless with the bundled JVM. */
class InstallerLoader(
    override val id: String,
    private val installerUrl: (gameVersion: String, loaderVersion: String) -> String,
    private val versionId: (gameVersion: String, loaderVersion: String) -> String,
) : ModLoader {

    override fun install(ctx: LoaderContext, gameVersion: String, loaderVersion: String?): String {
        val lv = requireNotNull(loaderVersion) { "$id needs an explicit loader version" }
        val runner = requireNotNull(ctx.java) { "$id needs a JavaRunner to execute its installer" }
        val jar = File(ctx.dirs.root, "installers/$id-$gameVersion-$lv.jar")
        ctx.dl.download(installerUrl(gameVersion, lv), jar)
        val profiles = File(ctx.dirs.root, "launcher_profiles.json")
        if (!profiles.exists()) profiles.writeText("{\"profiles\":{}}")
        val code = runner.run(
            listOf("-jar", jar.absolutePath, "--installClient", ctx.dirs.root.absolutePath),
            ctx.dirs.root,
        )
        check(code == 0) { "$id installer exited with code $code" }
        return versionId(gameVersion, lv)
    }
}

object Loaders {
    val Fabric = MetaProfileLoader("fabric", "https://meta.fabricmc.net/v2")
    val Quilt = MetaProfileLoader("quilt", "https://meta.quiltmc.org/v3")

    val Forge = InstallerLoader(
        id = "forge",
        installerUrl = { mc, v -> "https://maven.minecraftforge.net/net/minecraftforge/forge/$mc-$v/forge-$mc-$v-installer.jar" },
        versionId = { mc, v -> "$mc-forge-$v" },
    )

    /** NeoForge 1.20.2+ (versions like 21.1.50). 1.20.1 used different coordinates and is not covered yet. */
    val NeoForge = InstallerLoader(
        id = "neoforge",
        installerUrl = { _, v -> "https://maven.neoforged.net/releases/net/neoforged/neoforge/$v/neoforge-$v-installer.jar" },
        versionId = { _, v -> "neoforge-$v" },
    )
}
