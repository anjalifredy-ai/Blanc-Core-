package dev.blanc.app

import java.io.File

/** Builds a short, readable summary of the last game run so a crash needs only one screenshot. */
object Diagnostics {
    private val KEY = Regex(
        "(Exception|Error|Caused by|Description:|FATAL|SIGSEGV|SIGABRT|signal \\d+|Failed|could not|Unsatisfied|crash|Incompatible)",
        RegexOption.IGNORE_CASE,
    )
    private val NOISE = listOf("oshi", "jna", "Status: 401", "authentication", "Failed retrieving info", "authlib")

    /** Logs written by MobileGlues (if any) in its config directory. */
    fun mobileGluesLog(filesDir: File): String {
        val dir = File(filesDir, "MobileGlues")
        val logs = dir.listFiles { f -> f.isFile && f.extension == "log" }?.sortedBy { it.name } ?: return ""
        return logs.joinToString("\n") { "[${it.name}]\n" + it.readText().takeLast(4000) }
    }

    fun summary(gameLog: String, mgLog: String): String {
        val lines = gameLog.lines()
        val sb = StringBuilder()
        lines.firstOrNull { it.startsWith("Renderer:") }?.let { sb.appendLine(it) }
        val key = lines
            .filter { line -> KEY.containsMatchIn(line) && !line.trimStart().startsWith("at ") && NOISE.none { line.contains(it) } }
            .map { it.trim().take(180) }
            .distinct()
            .takeLast(14)
        if (key.isNotEmpty()) {
            sb.appendLine("Key lines:")
            key.forEach { sb.appendLine("- $it") }
        }
        lines.lastOrNull { it.contains("Game process ended") || it.startsWith("game exited") }?.let {
            sb.appendLine("\n$it")
        }
        if (mgLog.isNotBlank()) {
            sb.appendLine("\nMobileGlues log (end):")
            sb.appendLine(mgLog.lines().takeLast(12).joinToString("\n") { it.take(180) })
        }
        return sb.toString().ifBlank { "(nothing recorded)" }
    }
}
