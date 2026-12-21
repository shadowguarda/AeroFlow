package com.aeroflow.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraMetricsTrackerTest {

    @Test
    fun `rolling window calculates accurate FPS at 20 fps`() {
        val tracker = CameraMetricsTracker(fpsWindowMs = 1_000L)

        // 21 frames spaced 50ms apart = 1000ms span = 20.0 FPS
        for (i in 0..20) {
            tracker.recordFrameProcessed(
                timestampMs = i * 50L,
                width = 480,
                height = 360,
                luminance = 130f
            )
        }

        val fps = tracker.currentFps(nowMs = 1_000L)
        assertEquals(20.0f, fps, 0.05f)
    }

    @Test
    fun `rolling window prunes stale timestamps outside window`() {
        val tracker = CameraMetricsTracker(fpsWindowMs = 1_000L)

        tracker.recordFrameProcessed(timestampMs = 0L)
        tracker.recordFrameProcessed(timestampMs = 100L)
        tracker.recordFrameProcessed(timestampMs = 2_000L)

        // Only timestamp 2000L remains within [1000L, 2000L]
        assertEquals(1.0f, tracker.currentFps(nowMs = 2_000L), 0.01f)
    }

    @Test
    fun `inference latency uses exponential moving average`() {
        val tracker = CameraMetricsTracker(latencyEmaAlpha = 0.25f)

        tracker.recordInferenceLatency(40L)
        assertEquals(40L, tracker.currentInferenceLatencyMs())

        // EMA = 0.25 * 80 + 0.75 * 40 = 50
        tracker.recordInferenceLatency(80L)
        assertEquals(50L, tracker.currentInferenceLatencyMs())
    }

    @Test
    fun `snapshot exposes resolution, dropped frames, and hand visibility`() {
        val tracker = CameraMetricsTracker()

        tracker.recordFrameProcessed(timestampMs = 100L, width = 640, height = 480, luminance = 140f)
        tracker.recordInferenceLatency(28L)
        tracker.recordHandsDetected(2)
        tracker.setDroppedFrames(7L)

        assertTrue(tracker.isHandVisible())
        val snapshot = tracker.snapshot(nowMs = 100L, thermalStatus = "LIGHT")

        assertEquals(640, snapshot.frameWidth)
        assertEquals(480, snapshot.frameHeight)
        assertEquals(28L, snapshot.inferenceTimeMs)
        assertEquals(2, snapshot.handsDetected)
        assertEquals(7L, snapshot.droppedFrames)
        assertEquals("LIGHT", snapshot.thermalStatus)
        assertEquals(LightingStatus.GOOD, tracker.currentLightingStatus())
    }

    @Test
    fun `latency percentiles compute accurate p50 and p95 on unsorted distribution`() {
        val tracker = CameraMetricsTracker(latencyWindowSize = 60)

        // Samples 10..100 step 10 (10 values) inserted unsorted
        val samples = listOf(90L, 20L, 100L, 10L, 50L, 70L, 40L, 80L, 30L, 60L)
        samples.forEach { tracker.recordInferenceLatency(it) }

        assertEquals(10, tracker.currentLatencySampleCount())
        // Sorted: [10,20,30,40,50,60,70,80,90,100]
        // p50 index = 0.5 * 9 = 4.5 -> 55.0
        // p95 index = 0.95 * 9 = 8.55 -> 90 + 0.55 * 10 = 95.5
        assertEquals(55.0f, tracker.currentLatencyP50Ms(), 0.05f)
        assertEquals(95.5f, tracker.currentLatencyP95Ms(), 0.05f)
    }

    @Test
    fun `circular latency buffer overwrites oldest samples on wraparound`() {
        val tracker = CameraMetricsTracker(latencyWindowSize = 5)

        // First 5 slow samples should be fully evicted after 5 fast samples arrive.
        repeat(5) { tracker.recordInferenceLatency(200L) }
        assertEquals(200f, tracker.currentLatencyP50Ms(), 0.01f)

        listOf(10L, 20L, 30L, 40L, 50L).forEach { tracker.recordInferenceLatency(it) }
        assertEquals(5, tracker.currentLatencySampleCount())
        assertEquals(30f, tracker.currentLatencyP50Ms(), 0.05f)
        assertEquals(48f, tracker.currentLatencyP95Ms(), 0.05f)
    }

    @Test
    fun `snapshot exposes Phase 2 latency percentiles, GPU delegate, and low-light flags`() {
        val tracker = CameraMetricsTracker()

        tracker.recordFrameProcessed(timestampMs = 100L, width = 480, height = 360, luminance = 35f)
        tracker.recordInferenceLatency(20L)
        tracker.recordInferenceLatency(40L)

        assertTrue(tracker.isLowLightDetected())
        val snap = tracker.snapshot(
            nowMs = 100L,
            gpuDelegateActive = true,
            exposureCompensationActive = true
        )

        assertEquals(30f, snap.latencyP50Ms, 0.05f)
        assertEquals(39f, snap.latencyP95Ms, 0.05f)
        assertTrue(snap.gpuDelegateActive)
        assertTrue(snap.lowLightDetected)
        assertTrue(snap.exposureCompensationActive)
    }

    @Test
    fun `gpu fallback helper requires probe count and sustained EMA above 120ms`() {
        assertFalse(HandLandmarkerRunner.shouldFallbackFromGpu(gpuFramesObserved = 5, gpuEmaLatencyMs = 200f))
        assertFalse(HandLandmarkerRunner.shouldFallbackFromGpu(gpuFramesObserved = 10, gpuEmaLatencyMs = 120f))
        assertTrue(HandLandmarkerRunner.shouldFallbackFromGpu(gpuFramesObserved = 10, gpuEmaLatencyMs = 120.5f))
    }

    @Test
    fun `reset clears all tracked metrics`() {
        val tracker = CameraMetricsTracker()
        tracker.recordFrameProcessed(timestampMs = 500L, width = 320, height = 240, luminance = 100f)
        tracker.recordInferenceLatency(35L)
        tracker.recordHandsDetected(1)
        tracker.recordFrameDropped(4L)

        tracker.reset()

        assertFalse(tracker.isHandVisible())
        assertEquals(0L, tracker.currentInferenceLatencyMs())
        assertEquals(0, tracker.currentLatencySampleCount())
        assertEquals(0f, tracker.currentLatencyP50Ms(), 0.001f)
        assertEquals(0f, tracker.currentLatencyP95Ms(), 0.001f)
        assertEquals(0f, tracker.currentLuminance(), 0.001f)
        val snap = tracker.snapshot(nowMs = 500L)
        assertEquals(0L, snap.droppedFrames)
        assertEquals(0, snap.handsDetected)
    }
}
