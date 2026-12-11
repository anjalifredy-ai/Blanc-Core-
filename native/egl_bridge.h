#pragma once

/*
 * Blanc Core EGL bridge.
 *
 * Owns the EGL display/context/window-surface for the Android Surface shown by GameActivity.
 * Plain C API so the future GLFW layer (native, loaded by LWJGL) can call it directly.
 *
 * Threading: make_current and swap must be called on the thread that renders (Minecraft's
 * render thread). The Surface is set from the Android UI thread.
 */

#ifdef __cplusplus
extern "C" {
#endif

/* dlopen()s the renderer library (e.g. libgl4es.so) so get_proc can resolve GL symbols from it. */
int blanc_egl_load_renderer(const char *path);

/* Creates display/context/surface if needed and makes the context current on this thread. 1 = ok. */
int blanc_egl_make_current(void);

/* Presents the frame. 1 = ok, 0 = no surface or EGL error. */
int blanc_egl_swap(void);

/* Looks up a GL function in the renderer library first, then via eglGetProcAddress. */
void *blanc_egl_get_proc(const char *name);

/* Current Surface size in pixels (0, 0 when there is no surface). */
void blanc_egl_get_size(int *width, int *height);

void blanc_egl_set_swap_interval(int interval);

#ifdef __cplusplus
}
#endif
