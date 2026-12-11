# gl4es in Blanc Core

Checked against the official `gl4es-1.1.6` release (commit `c9895df`, MIT license, source only, no prebuilt binaries).

## What is wired up

- `native/CMakeLists.txt` builds gl4es as `libgl4es.so` (renamed from upstream's default `libGL.so.1`, which Android packaging would skip).
- `RendererConfig` passes `-Dorg.lwjgl.opengl.libname=<runtime>/renderers/gl4es/libgl4es.so`.
- `RendererEnv` sets `LIBGL_ES=2`, `LIBGL_NOBANNER=1`, `LIBGL_NOERROR=1` natively before the JVM starts.
- The build output must be copied into the runtime pack under `renderers/gl4es/`.

## Not verified

- The CMake integration has **not** been built with a real Android NDK yet.
- Upstream's Android notes say that on Android no `glX` functions exist and **the GLES context must be created by another component** (SDL, or here our own EGL bridge). So gl4es alone does not give a working window: phase 2b still needs the EGL bridge and a GLFW shim whose `glfwGetProcAddress` resolves GL functions from gl4es.
- Upstream gl4es is generic. Minecraft-specific launchers use patched forks; expect some version-specific rendering bugs until the shim and renderer are tested together.

## Tuning knobs (from USAGE.md)

`LIBGL_ES`, `LIBGL_USEVBO`, `LIBGL_NOERROR`, `LIBGL_FASTMATH`, `LIBGL_FPS` (frame counter for benchmarking), `LIBGL_MIPMAP`, `LIBGL_NPOT`, `LIBGL_BATCH` and many more. Use `LIBGL_FPS=1` while profiling real devices before changing defaults.
