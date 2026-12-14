package dev.blanc.core.runtime

data class RemoteFile(val name: String, val url: String, val sha1: String)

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
    private const val LWJGL_JARS = "$AMETHYST_RAW/src/main/assets/components/lwjgl3/3.3.3"

    /** Written into runtime/lwjgl/.installed so a changed pin triggers a re-download. */
    const val LWJGL_VERSION = "3.3.3@9423d60+openal+mg"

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

    /** Java side of LWJGL, including the GLFW implementation (in the merged-modules jar). */
    val lwjglJars: List<RemoteFile> = listOf(
        RemoteFile("lwjgl.jar", "$LWJGL_JARS/lwjgl.jar", "b28e401c6821a8e3bf6f1b4e5ddb4f2883a57e72"),
        RemoteFile(
            "lwjgl-3.3.3-merged-modules.jar",
            "$LWJGL_JARS/lwjgl-3.3.3-merged-modules.jar",
            "3052c5438a17d27c86f0f0ffc03f916eac39c3ac",
        ),
        RemoteFile("lwjgl-stb.jar", "$LWJGL_JARS/lwjgl-stb.jar", "51b7ed1c5562b481ccff97d72e1538321ffeb094"),
        RemoteFile("lwjgl-openal.jar", "$LWJGL_JARS/lwjgl-openal.jar", "67705192e742439abde4f849669f8a02e7cd532f"),
        RemoteFile("lwjgl-tinyfd.jar", "$LWJGL_JARS/lwjgl-tinyfd.jar", "0ec571306ddbd94499c30eff563c439247088927"),
        RemoteFile("lwjgl-freetype.jar", "$LWJGL_JARS/lwjgl-freetype.jar", "57376abd983f30b33c03bad14e8be5ed8c7eb2f1"),
        RemoteFile("jsr305.jar", "$LWJGL_JARS/jsr305.jar", "25ea2e8b0c338a877313bd4672d3fe056ea78f0d"),
    )

    /** AAR with the prebuilt LWJGL natives for all ABIs; only arm64-v8a is extracted. */
    val lwjglNativesAar = RemoteFile(
        "lwjgl-3.3.3-natives-release.aar",
        "$AMETHYST_RAW/libs/lwjgl-3.3.3-natives-release.aar",
        "943c3e8139ad52f9ce3e5d6916b0c3a279e134f7",
    )
    const val NATIVES_PREFIX = "assets/components/lwjgl-3.3.3-natives/arm64-v8a/"
    val nativeLibs: Set<String> = setOf(
        "liblwjgl.so",
        "liblwjgl_opengl.so",
        "liblwjgl_stb.so",
        "liblwjgl_tinyfd.so",
        "libfreetype.so",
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
