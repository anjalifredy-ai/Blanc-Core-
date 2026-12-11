# Core status

## Done in code (none of it compiled or run on a device yet)

- Installer: versions, libraries, assets, Fabric / Quilt / Forge / NeoForge, launch plan
- Runtime packs: tar.xz / zip, from URL **or bundled in the APK** (`app/src/main/assets/runtime/`)
- JNI JVM launcher with env vars (`native/jvm_launcher.c`)
- Performance presets, renderer selection, gl4es build wiring
- **EGL bridge** (`native/egl_bridge.c/.h`): creates the EGL GLES2 context and window surface for the Android Surface; swap buffers; GL function lookup (renderer lib first, then `eglGetProcAddress`)
- `GameActivity` hands its Surface to the bridge

## Bundling Java without Releases

Put the arm64 archives in `app/src/main/assets/runtime/` (names like `jre17-android-arm64_tar.xz`), use `git` to commit them (the GitHub website upload limit is 25 MB per file, the JRE17 archive is about 27 MB), build the app, then tap **"1. Install bundled runtime"**. This makes the APK about 27 MB bigger per Java version.

## Still missing before Minecraft draws a frame

1. **GLFW layer.** Minecraft opens its window through GLFW. Needed: an Android implementation of the GLFW C API (window, context, swap, input events, cursor, monitors) that calls `blanc_egl_*`, plus LWJGL Android natives (`lwjgl`, `lwjgl_glfw`, `lwjgl_opengl`, ...) built for bionic. Maven's `linux-arm64` LWJGL natives are glibc builds and will not load on Android.
2. **Java 21 arm64 JRE** for Minecraft 1.20.5 and newer.
3. **Touch / keyboard / gamepad input** feeding the GLFW layer.
4. **First on-device test** (NDK build of gl4es + bridge + JVM start).

## Next step

The GLFW layer is the largest piece. It needs the LWJGL Android source or natives as input. If you have them (like the JRE and gl4es zips), upload them and the layer can be built against them.
