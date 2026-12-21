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
    fun `reset clears all tracked metrics`() {
        val tracker = CameraMetricsTracker()
        tracker.recordFrameProcessed(timestampMs = 500L, width = 320, height = 240, luminance = 100f)
        tracker.recordInferenceLatency(35L)
        tracker.recordHandsDetected(1)
        tracker.recordFrameDropped(4L)

        tracker.reset()

        assertFalse(tracker.isHandVisible())
        assertEquals(0L, tracker.currentInferenceLatencyMs())
        assertEquals(0f, tracker.currentLuminance(), 0.001f)
        val snap = tracker.snapshot(nowMs = 500L)
        assertEquals(0L, snap.droppedFrames)
        assertEquals(0, snap.handsDetected)
    }
}
