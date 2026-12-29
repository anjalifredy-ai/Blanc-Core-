package dev.blanc.core.runtime

import dev.blanc.core.model.Library

data class RemoteFile(val name: String, val url: String, val sha1: String)

/** One LWJGL release: Java jars plus the arm64 natives, installed in runtime/<dirName>. */
class LwjglPack(
    val version: String,
    val dirName: String,
    val jars: List<RemoteFile>,
    val nativesAar: RemoteFile,
    val nativesPrefix: String,
    val nativeLibs: Set<String>,
) {
    /** Written into <dir>/.installed so a changed pin triggers a re-download. */
    val marker: String get() = "$version@9423d60+openal+mg"
}

/**
 * Everything the app downloads by itself on first install, so users never fetch Java or LWJGL.
 *
 * - Java: AngelAuraMC/angelauramc-openjdk-build public release assets (Android arm64 builds).
 *   SHA-1 values are pinned; if upstream replaces an asset, the download is rejected and these
 *   values must be updated.
 * - LWJGL, OpenAL and MobileGlues: jars and arm64 natives from AngelAuraMC/Amethyst-Android at a
 *   pinned commit. Those components are LGPL-3.0 licensed (MobileGlues: see its own license).
 */
object DefaultRuntime {
    private const val JRE_BASE = "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download"
    private const val AMETHYST_COMMIT = "9423d6054115767b56de7ed0b83ed18fc1eba3c2"
    private const val AMETHYST_RAW =
        "https://raw.githubusercontent.com/AngelAuraMC/Amethyst-Android/$AMETHYST_COMMIT/app_pojavlauncher"
    private const val JARS_333 = "$AMETHYST_RAW/src/main/assets/components/lwjgl3/3.3.3"
    private const val JARS_341 = "$AMETHYST_RAW/src/main/assets/components/lwjgl3/3.4.1"

    /** Java major version -> Android arm64 JRE archive. */
    val java: Map<Int, RemoteFile> = mapOf(
        8 to RemoteFile(
            "jre8-android-arm64.tar.xz",
            "$JRE_BASE/download_jre8/jre8-android-arm64.tar.xz",
            "5353956ab129f5386fe35d9f354e75b62a0f573a",
        ),
        17 to RemoteFile(
            "jre17-android-arm64.tar.xz",
            "$JRE_BASE/download_jre17/jre17-android-arm64.tar.xz",
            "2eba66a232014ef3f0aa3b4ca0905d1f105ef027",
        ),
        21 to RemoteFile(
            "jre21-android-arm64.tar.xz",
            "$JRE_BASE/download_jre21/jre21-android-arm64.tar.xz",
            "524b8e71aa39dbceedfa4c24149886607aa19387",
        ),
        25 to RemoteFile(
            "jre25-android-arm64.tar.xz",
            "$JRE_BASE/download_jre25/jre25-android-arm64.tar.xz",
            "d790e2a32f2108d322fb429eb4980eeb8cb3167a",
        ),
    )

    /** LWJGL 3.3.3: Minecraft 1.13 - 1.21.x (the Java GLFW implementation is in the merged-modules jar). */
    val lwjgl333 = LwjglPack(
        version = "3.3.3",
        dirName = "lwjgl",
        jars = listOf(
            RemoteFile("lwjgl.jar", "$JARS_333/lwjgl.jar", "b28e401c6821a8e3bf6f1b4e5ddb4f2883a57e72"),
            RemoteFile(
                "lwjgl-3.3.3-merged-modules.jar",
                "$JARS_333/lwjgl-3.3.3-merged-modules.jar",
                "3052c5438a17d27c86f0f0ffc03f916eac39c3ac",
            ),
            RemoteFile("lwjgl-stb.jar", "$JARS_333/lwjgl-stb.jar", "51b7ed1c5562b481ccff97d72e1538321ffeb094"),
            RemoteFile("lwjgl-openal.jar", "$JARS_333/lwjgl-openal.jar", "67705192e742439abde4f849669f8a02e7cd532f"),
            RemoteFile("lwjgl-tinyfd.jar", "$JARS_333/lwjgl-tinyfd.jar", "0ec571306ddbd94499c30eff563c439247088927"),
            RemoteFile("lwjgl-freetype.jar", "$JARS_333/lwjgl-freetype.jar", "57376abd983f30b33c03bad14e8be5ed8c7eb2f1"),
            RemoteFile("jsr305.jar", "$JARS_333/jsr305.jar", "25ea2e8b0c338a877313bd4672d3fe056ea78f0d"),
        ),
        nativesAar = RemoteFile(
            "lwjgl-3.3.3-natives-release.aar",
            "$AMETHYST_RAW/libs/lwjgl-3.3.3-natives-release.aar",
            "943c3e8139ad52f9ce3e5d6916b0c3a279e134f7",
        ),
        nativesPrefix = "assets/components/lwjgl-3.3.3-natives/arm64-v8a/",
        nativeLibs = setOf("liblwjgl.so", "liblwjgl_opengl.so", "liblwjgl_stb.so", "liblwjgl_tinyfd.so", "libfreetype.so"),
    )

    /** LWJGL 3.4.1: the newest Minecraft versions (26.x and later) ask for it. Adds lwjgl-spng. */
    val lwjgl341 = LwjglPack(
        version = "3.4.1",
        dirName = "lwjgl-3.4.1",
        jars = listOf(
            RemoteFile("lwjgl.jar", "$JARS_341/lwjgl.jar", "ff1a980d76a2436d011c6a9cf43c646f94669825"),
            RemoteFile(
                "lwjgl-3.4.1-merged-modules.jar",
                "$JARS_341/lwjgl-3.4.1-merged-modules.jar",
                "d8135a43f330bd1af46c75a2eb92032318a76034",
            ),
            RemoteFile("lwjgl-stb.jar", "$JARS_341/lwjgl-stb.jar", "7e1bfca37f28d812cb31256484d027e304deb2b8"),
            RemoteFile("lwjgl-openal.jar", "$JARS_341/lwjgl-openal.jar", "16fb46b76b59c3c0d280123fda635e8ae6fe4d08"),
            RemoteFile("lwjgl-tinyfd.jar", "$JARS_341/lwjgl-tinyfd.jar", "68b05c4264663d729f811e8c151a1a88a60a2837"),
            RemoteFile("lwjgl-freetype.jar", "$JARS_341/lwjgl-freetype.jar", "cf16a8707105363838ddcd8fca57dfb585a73246"),
            RemoteFile("lwjgl-spng.jar", "$JARS_341/lwjgl-spng.jar", "988093802cc4f934c3134a4c7c89089be7b1a29f"),
        ),
        nativesAar = RemoteFile(
            "lwjgl-3.4.1-natives-release.aar",
            "$AMETHYST_RAW/libs/lwjgl-3.4.1-natives-release.aar",
            "e3df1e934ee4d5b391c60ceed5d10331c3cfcca9",
        ),
        nativesPrefix = "assets/components/lwjgl-3.4.1-natives/arm64-v8a/",
        nativeLibs = setOf(
            "liblwjgl.so", "liblwjgl_opengl.so", "liblwjgl_stb.so", "liblwjgl_tinyfd.so", "liblwjgl_spng.so", "libfreetype.so",
        ),
    )

    /** OpenAL Soft (sound) prebuilt for Android; only its arm64-v8a library is used. */
    val openalAar = RemoteFile(
        "openal-soft-release.aar",
        "$AMETHYST_RAW/libs/openal-soft-release.aar",
        "b23bd87f8b5ca6f2c69085536ddfd67820260ed9",
    )
    const val OPENAL_ENTRY = "jni/arm64-v8a/libopenal.so"

    /** MobileGlues: modern OpenGL (GLSL 150+) on top of GLES 3. Needed for Minecraft 1.17 and newer. */
    val mobileGluesAar = RemoteFile(
        "MobileGlues-release.aar",
        "$AMETHYST_RAW/libs/MobileGlues-release.aar",
        "d3a36823a2d7cc700608cafb1b4dbfe5f3451c32",
    )
    const val MOBILEGLUES_ENTRY = "jni/arm64-v8a/libmobileglues.so"
}

/** Chooses the LWJGL pack a game version needs, from the LWJGL version its version JSON declares. */
object LwjglPick {
    /** Same rule as Amethyst: 3.4.1 or newer -> the 3.4.1 pack, everything else -> 3.3.3. */
    fun packFor(libraries: List<Library>): LwjglPack {
        val v = libraries.firstOrNull { it.name.startsWith("org.lwjgl:lwjgl:") }?.name?.split(':')?.getOrNull(2)
        return if (v != null && atLeast341(v)) DefaultRuntime.lwjgl341 else DefaultRuntime.lwjgl333
    }

    private fun atLeast341(version: String): Boolean {
        val p = version.split('.', '-').mapNotNull { it.toIntOrNull() }
        val n = (p.getOrNull(0) ?: 0) * 10000 + (p.getOrNull(1) ?: 0) * 100 + (p.getOrNull(2) ?: 0)
        return n >= 30401
    }
}
