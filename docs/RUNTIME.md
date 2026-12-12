# Runtime (Java + LWJGL): downloaded by the app

Users do not download Java or LWJGL themselves. Pressing **Install** for a Minecraft version downloads, in this order:

1. The game files (jar, libraries, assets) from Mojang.
2. The Java runtime that version needs (8, 17 or 21, Android arm64), only if not already installed.
3. LWJGL jars and arm64 natives, once.

## Sources (all pinned, SHA-1 checked)

| What | From |
|---|---|
| Java 8 / 17 / 21 arm64 | `AngelAuraMC/angelauramc-openjdk-build` release assets `download_jre8`, `download_jre17`, `download_jre21` |
| LWJGL 3.3.3 jars (incl. the Java GLFW implementation in `lwjgl-3.3.3-merged-modules.jar`) | `AngelAuraMC/Amethyst-Android` at commit `9423d60` |
| LWJGL arm64 natives | the `lwjgl-3.3.3-natives-release.aar` in the same repo (only arm64-v8a is extracted) |

The values live in `DefaultRuntime.kt`. The JRE17 asset was verified byte-identical (SHA-1 `2eba66a2...`) to the archive uploaded earlier. If upstream replaces a Java asset, the SHA-1 check fails on purpose and the pin must be updated.

## Licenses

OpenJDK is GPLv2 + Classpath Exception. LWJGL (as shipped by Amethyst) and Amethyst/PojavLauncher components are LGPL-3.0. Nothing is copied into this repo: files are downloaded at runtime.

## Still missing: `libpojavexec.so`

The GLFW Java classes call native methods (`org.lwjgl.glfw.CallbackBridge`) that live in Amethyst's native library, built from `app_pojavlauncher/src/main/jni` (EGL/GL bridge, input, environment). Until that native library is built into this app, Minecraft starts but cannot create its window. That port is the next big step; it replaces the hand-written `egl_bridge.c` idea. OpenAL (sound) also needs a `libopenal.so`, which is not in the LWJGL natives package.
