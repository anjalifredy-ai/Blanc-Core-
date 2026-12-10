package dev.blanc.core.runtime

import java.io.File

enum class DeviceTier { LOW, MID, HIGH }

/**
 * Starting-point JVM settings per device class. These are sensible defaults, not benchmarked
 * numbers: tune them with on-device profiling.
 *
 * Note: -XX:+DisableExplicitGC is intentionally NOT used, because LWJGL direct buffers rely on
 * System.gc() to release native memory when the direct-memory limit is hit.
 */
data class PerformanceProfile(val tier: DeviceTier, val maxRamMb: Int, val jvmFlags: List<String>) {
    companion object {
        fun forDevice(totalRamMb: Int, cores: Int): PerformanceProfile {
            val tier = when {
                totalRamMb < 4500 -> DeviceTier.LOW
                totalRamMb < 8000 -> DeviceTier.MID
                else -> DeviceTier.HIGH
            }
            val wanted = when (tier) {
                DeviceTier.LOW -> 1024
                DeviceTier.MID -> 2048
                DeviceTier.HIGH -> 3072
            }
            // Android needs headroom for the OS, graphics memory and native buffers.
            val heap = wanted.coerceAtMost(totalRamMb / 2)

            val flags = mutableListOf(
                "-Dfile.encoding=UTF-8",
                "-Djava.awt.headless=true",
                "-Xms${(heap / 2).coerceAtMost(512)}M",
            )
            if (tier == DeviceTier.LOW || cores <= 4) {
                flags += "-XX:+UseSerialGC"
            } else {
                flags += listOf(
                    "-XX:+UseG1GC",
                    "-XX:MaxGCPauseMillis=50",
                    "-XX:+ParallelRefProcEnabled",
                    "-XX:ParallelGCThreads=${(cores / 2).coerceIn(2, 4)}",
                    "-XX:ConcGCThreads=1",
                )
            }
            return PerformanceProfile(tier, heap, flags)
        }
    }
}

/** Which OpenGL translation library the game uses. Library files come from the runtime pack. */
enum class Renderer(val id: String, val libName: String) {
    GL4ES("gl4es", "libgl4es.so"),
    MOBILEGL("mobilegl", "libmobilegl.so"),
    ZINK("zink", "libzink.so"),
}

object RendererConfig {
    fun jvmArgs(layout: RuntimeLayout, renderer: Renderer): List<String> {
        val lib = File(layout.rendererDir(renderer.id), renderer.libName)
        return listOf("-Dorg.lwjgl.opengl.libname=${lib.absolutePath}")
    }
}
