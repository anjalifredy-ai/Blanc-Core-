package dev.blanc.app

import java.io.File

/**
 * MobileGlues reads <MG_DIR_PATH>/config.json. Keys and value meanings are taken from Amethyst's
 * LauncherPreferences.writeMGRendererSettings (AngleConfig: 0 = disable if possible, 1 = enable if
 * possible, 2 = force disable, 3 = force enable).
 */
object MobileGluesConfig {
    /**
     * Speed-oriented defaults: no ANGLE (direct GLES driver, less overhead), GL "no error" mode
     * when the driver supports it, extra GL extensions off, shader cache on.
     * Only written when missing, so a file edited by hand is kept. Delete it to get these defaults again.
     */
    fun writeIfMissing(dir: File) {
        dir.mkdirs()
        val f = File(dir, "config.json")
        if (f.exists()) return
        f.writeText(
            """
            {
              "enableANGLE": 2,
              "enableNoError": 1,
              "enableExtComputeShader": 0,
              "angleDepthClearFixMode": 0,
              "enableExtTimerQuery": 0,
              "enableExtDirectStateAccess": 0,
              "maxGlslCacheSize": 128
            }
            """.trimIndent() + "\n",
        )
    }
}
