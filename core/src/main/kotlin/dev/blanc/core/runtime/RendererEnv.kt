package dev.blanc.core.runtime

/**
 * Environment variables for the renderer, applied natively before the JVM starts.
 * Names and meanings are from the gl4es 1.1.6 USAGE.md.
 */
object RendererEnv {
    fun envVars(renderer: Renderer): List<String> = when (renderer) {
        Renderer.GL4ES -> listOf(
            "LIBGL_ES=2",       // GLES 2.0 backend
            "LIBGL_NOBANNER=1", // no startup banner
            "LIBGL_NOERROR=1",  // glGetError always returns GL_NO_ERROR: slightly faster, hides GL errors
        )
        else -> emptyList()
    }
}
