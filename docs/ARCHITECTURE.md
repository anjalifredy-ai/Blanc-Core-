# Blanc Core - Architecture

Goal: run Minecraft Java Edition on Android (Vanilla, Fabric, Quilt, Forge, NeoForge, OptiFine-class performance mods) full screen, with the best FPS the device can give.

Blanc Core never redistributes Minecraft. Everything official is downloaded from Mojang's servers at runtime.

## Layers

```
Launcher UI (Android, Kotlin)        <- phase 3
   |
core/  (pure Kotlin/JVM)             <- done in v0.1 (untested)
   - version manifest, libraries, assets, SHA-1 verified downloads
   - loaders: Fabric, Quilt (meta API), Forge, NeoForge (installer)
   - launch plan builder (jvm args, main class, game args)
   |
native/ (C, JNI)                     <- v0.1 skeleton
   - dlopen libjvm.so, create JVM, run main()
   |
Runtime pack (assets shipped/downloaded) <- phase 2
   - aarch64 OpenJDK 8 / 17 / 21 builds usable on Android
   - Android LWJGL3 build + GLFW shim (touch/keyboard/gamepad -> GLFW events)
   - OpenGL translation library
```

## Why LWJGL is excluded from the classpath

Mojang ships desktop LWJGL natives. On Android these are replaced by the runtime pack's LWJGL3 (see `LibraryPolicy.exclude`) and passed in through `LaunchConfig.extraClasspath`.

## Renderer options (phase 2)

| Option | Notes |
|---|---|
| gl4es | OpenGL 2.1 -> GLES. Best for old versions, very compatible. |
| MobileGL | Newer GL -> GLES 3, aimed at modern versions with better speed. |
| Zink / Vulkan | GL on Vulkan. Compatible but slower on many mobile GPUs. |

The renderer will be selectable per instance. Real FPS depends on device, Minecraft version, render distance and mods, so no FPS number is promised. Recommended performance mods: Sodium/Iris on Fabric, Embeddium on Forge/NeoForge.

## OptiFine

OptiFine is distributed by its authors only and is not redistributed here. Plan: support the user-provided OptiFine installer/jar, and recommend Fabric/Forge alternatives for performance.

## Process model

The game runs in a dedicated process (`android:process=":game"`), because a JVM cannot be created twice in one process. The launcher UI lives in the main process.

## Roadmap

- [x] Phase 1: version/library/asset installer, loaders, launch plan, JNI launcher skeleton
- [ ] Phase 2: runtime pack (JRE), LWJGL3 + GLFW shim, renderer, run vanilla on a real device
- [ ] Phase 3: Android launcher UI (instances, loaders, settings)
- [ ] Phase 4: Microsoft login, mod browser, performance tuning, controls editor

## Status

v0.1 has not been compiled or run on a device yet. CI will report build errors.
