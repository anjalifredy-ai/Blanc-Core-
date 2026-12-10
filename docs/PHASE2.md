# Phase 2 status

Phase 2 is split in two. 2a is in this branch; 2b is the hard, device-dependent part.

## 2a - done in code (not compiled, not run on a device)

- `app/`: Android module (arm64), minimal test UI, `GameActivity` in its own `:game` process, immersive full screen, big-stack game thread.
- `core/runtime`: runtime pack layout, zip pack installer (SHA-1 verified, zip-slip safe), Java version picker (8 / 17 / 21).
- `core/runtime/Performance.kt`: device-tier JVM presets (heap, GC choice) and renderer selection (gl4es / MobileGL / Zink).
- `core/launch/GameLauncher`: turns a version + runtime + profile into the exact native launch call.

## 2b - NOT done (needed before the game can draw)

1. **Android JRE builds.** Desktop Temurin builds link against glibc and do not run on Android. An OpenJDK 8/17/21 build for Android (bionic, aarch64) is required, zipped as described in `RuntimeManifest`. Public build scripts exist in the PojavLauncher ecosystem; check each license (OpenJDK is GPLv2 + Classpath Exception).
2. **LWJGL3 for Android + GLFW shim.** Minecraft creates its window via GLFW. A replacement that maps the Android Surface and touch/keyboard/gamepad events to GLFW calls must be written or adapted (watch licenses; PojavLauncher is LGPL-3.0).
3. **EGL bridge.** Native code that creates an EGL context on the `Surface` and implements swap-buffers for the shim.
4. **Renderer libraries.** Build gl4es (MIT) and/or MobileGL and put them in `runtime/renderers/<id>/`.
5. **Host the runtime pack** and its manifest somewhere (e.g. GitHub Releases) and paste the manifest URL in the app.

## Performance

No FPS number is promised. The profile presets are starting points; real gains come from measuring on devices (renderer choice, render distance, Sodium/Embeddium/Iris on Fabric/Forge, GC settings).

## Accounts

Only a local profile exists for now. Microsoft sign-in is planned. Use a purchased copy of Minecraft.
