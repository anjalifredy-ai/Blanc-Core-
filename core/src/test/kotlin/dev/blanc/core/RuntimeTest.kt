package dev.blanc.core

import dev.blanc.core.runtime.DeviceTier
import dev.blanc.core.runtime.JavaSelector
import dev.blanc.core.runtime.PerformanceProfile
import dev.blanc.core.runtime.RuntimeLayout
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RuntimeTest {
    @Test
    fun javaSelection() {
        assertEquals(8, JavaSelector.pick(8))
        assertEquals(17, JavaSelector.pick(16))
        assertEquals(17, JavaSelector.pick(17))
        assertEquals(21, JavaSelector.pick(21))
    }

    @Test
    fun javaSelectionUsesOnlyInstalled() {
        assertEquals(17, JavaSelector.pick(8, listOf(17)))
        assertNull(JavaSelector.pick(21, listOf(17)))
    }

    @Test
    fun deviceTiers() {
        val low = PerformanceProfile.forDevice(3000, 8)
        assertEquals(DeviceTier.LOW, low.tier)
        assertTrue(low.maxRamMb <= 1500)
        assertEquals(DeviceTier.HIGH, PerformanceProfile.forDevice(12000, 8).tier)
    }

    @Test
    fun missingRuntimeIsNull() {
        val dir = Files.createTempDirectory("blanc").toFile()
        assertNull(RuntimeLayout(dir).libJvm(17))
        assertTrue(RuntimeLayout(dir).installedMajors().isEmpty())
    }
}
