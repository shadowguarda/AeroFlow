package com.aeroflow.camera

import com.aeroflow.core.model.PerformancePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameThrottlerTest {

    @Test
    fun `intervalForPreset matches target FPS for all presets`() {
        assertEquals(83L, FrameThrottler.intervalForPreset(PerformancePreset.BATTERY_SAVER)) // 1000 / 12
        assertEquals(55L, FrameThrottler.intervalForPreset(PerformancePreset.BALANCED))      // 1000 / 18
        assertEquals(35L, FrameThrottler.intervalForPreset(PerformancePreset.PERFORMANCE))   // 1000 / 28
    }

    @Test
    fun `battery saver drops frames arriving before 83ms interval`() {
        val throttler = FrameThrottler(PerformancePreset.BATTERY_SAVER)

        assertTrue(throttler.shouldProcess(1_000L))
        assertFalse(throttler.shouldProcess(1_040L))
        assertFalse(throttler.shouldProcess(1_082L))
        assertTrue(throttler.shouldProcess(1_083L))
        assertEquals(2L, throttler.totalDroppedFrames)
    }

    @Test
    fun `balanced preset enforces 55ms interval`() {
        val throttler = FrameThrottler(PerformancePreset.BALANCED)

        assertTrue(throttler.shouldProcess(0L))
        assertFalse(throttler.shouldProcess(30L))
        assertFalse(throttler.shouldProcess(54L))
        assertTrue(throttler.shouldProcess(55L))
        assertEquals(2L, throttler.totalDroppedFrames)
    }

    @Test
    fun `performance preset enforces 35ms interval`() {
        val throttler = FrameThrottler(PerformancePreset.PERFORMANCE)

        assertTrue(throttler.shouldProcess(500L))
        assertFalse(throttler.shouldProcess(520L))
        assertTrue(throttler.shouldProcess(535L))
        assertEquals(1L, throttler.totalDroppedFrames)
    }

    @Test
    fun `updatePreset dynamically adjusts throttle interval`() {
        val throttler = FrameThrottler(PerformancePreset.BATTERY_SAVER)
        assertTrue(throttler.shouldProcess(1_000L))
        assertFalse(throttler.shouldProcess(1_040L))

        throttler.updatePreset(PerformancePreset.PERFORMANCE)
        assertEquals(35L, throttler.currentIntervalMs)
        assertTrue(throttler.shouldProcess(1_040L))
    }

    @Test
    fun `backwards timestamp resets anchor instead of stalling`() {
        val throttler = FrameThrottler(PerformancePreset.BALANCED)
        assertTrue(throttler.shouldProcess(5_000L))
        assertTrue(throttler.shouldProcess(100L))
        assertFalse(throttler.shouldProcess(120L))
        assertTrue(throttler.shouldProcess(160L))
    }

    @Test
    fun `reset clears dropped count and timestamp anchor`() {
        val throttler = FrameThrottler(PerformancePreset.BALANCED)
        assertTrue(throttler.shouldProcess(1_000L))
        assertFalse(throttler.shouldProcess(1_010L))
        assertEquals(1L, throttler.totalDroppedFrames)

        throttler.reset()
        assertEquals(0L, throttler.totalDroppedFrames)
        assertTrue(throttler.shouldProcess(1_010L))
    }
}
