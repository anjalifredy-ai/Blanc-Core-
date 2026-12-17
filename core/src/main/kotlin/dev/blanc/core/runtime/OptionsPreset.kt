package dev.blanc.core.runtime

import java.io.File

/** First-run game settings tuned for phones. */
object OptionsPreset {
    /**
     * Writes performance-friendly defaults, only when the game has no options.txt yet, so nothing
     * the player changed is ever overwritten. Unknown keys are ignored by older Minecraft versions.
     * Returns true when the file was created.
     */
    fun writeIfMissing(gameDir: File, tier: DeviceTier): Boolean {
        val file = File(gameDir, "options.txt")
        if (file.exists()) return false
        val distance = when (tier) {
            DeviceTier.LOW -> 6
            DeviceTier.MID -> 8
            DeviceTier.HIGH -> 10
        }
        val lines = listOf(
            "renderDistance:$distance",
            "simulationDistance:$distance",
            "graphicsMode:0", // 1.20: fast
            "fancyGraphics:false", // older versions: fast
            "particles:2", // minimal
            "entityShadows:false",
            "mipmapLevels:2",
            "biomeBlendRadius:1",
            "ao:false",
            "enableVsync:false",
            "maxFps:120",
        )
        file.parentFile?.mkdirs()
        file.writeText(lines.joinToString("\n") + "\n")
        return true
    }
}
