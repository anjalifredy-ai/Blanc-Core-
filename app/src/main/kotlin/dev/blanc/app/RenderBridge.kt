package dev.blanc.app

import android.view.Surface

/** Hands the Android Surface to native/egl_bridge.c. */
object RenderBridge {
    init {
        System.loadLibrary("blanccore")
    }

    fun setSurface(surface: Surface?) = nativeSetSurface(surface)

    private external fun nativeSetSurface(surface: Surface?)
}
