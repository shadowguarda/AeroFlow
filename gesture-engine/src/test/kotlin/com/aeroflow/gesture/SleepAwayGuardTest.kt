package com.aeroflow.gesture

import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.FaceBlendshapeState
import com.aeroflow.core.model.SleepGuardState
import com.aeroflow.core.model.TrackingFrame
import com.aeroflow.core.model.TrackingMode
import com.aeroflow.gesture.pipeline.SleepAwayGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SleepAwayGuardTest {

    @Test
    fun `stays AWAKE when disabled even with eyes closed or away`() {
        val guard = SleepAwayGuard(enabled = false, eyesClosedTimeoutMs = 4000L, awayTimeoutMs = 2000L)
        val closedEyes = FaceBlendshapeState(leftBlink = 0.9f, rightBlink = 0.9f, timestampMs = 0L)

        assertEquals(SleepGuardState.AWAKE, guard.update(closedEyes, facePresent = true, timestampMs = 0L))
        assertEquals(SleepGuardState.AWAKE, guard.update(closedEyes, facePresent = true, timestampMs = 10_000L))
        assertEquals(SleepGuardState.AWAKE, guard.update(null, facePresent = false, timestampMs = 20_000L))
        assertNull(guard.pauseReason)
    }

    @Test
    fun `clamps timeout bounds on construction and setter`() {
        val guard = SleepAwayGuard(eyesClosedTimeoutMs = 500L, awayTimeoutMs = 100L)
        assertEquals(SleepAwayGuard.MIN_EYES_CLOSED_TIMEOUT_MS, guard.eyesClosedTimeoutMs)
        assertEquals(SleepAwayGuard.MIN_AWAY_TIMEOUT_MS, guard.awayTimeoutMs)

        guard.eyesClosedTimeoutMs = 99_999L
        guard.awayTimeoutMs = 99_999L
        assertEquals(SleepAwayGuard.MAX_EYES_CLOSED_TIMEOUT_MS, guard.eyesClosedTimeoutMs)
        assertEquals(SleepAwayGuard.MAX_AWAY_TIMEOUT_MS, guard.awayTimeoutMs)
    }

    @Test
    fun `eyes closed continuously triggers EYES_CLOSING then AUTO_PAUSED and resumes cleanly`() {
        val guard = SleepAwayGuard(enabled = true, eyesClosedTimeoutMs = 6000L, awayTimeoutMs = 5000L)

        val closedStart = FaceBlendshapeState(leftBlink = 0.8f, rightBlink = 0.85f, timestampMs = 1000L)
        assertEquals(SleepGuardState.EYES_CLOSING, guard.update(closedStart, facePresent = true, timestampMs = 1000L))

        val midClosed = FaceBlendshapeState(leftBlink = 0.7f, rightBlink = 0.7f, timestampMs = 5000L)
        assertEquals(SleepGuardState.EYES_CLOSING, guard.update(midClosed, facePresent = true, timestampMs = 5000L))

        // Hysteresis band (between 0.30 and 0.55) keeps the closing timer running.
        val hysteresis = FaceBlendshapeState(leftBlink = 0.45f, rightBlink = 0.45f, timestampMs = 7000L)
        assertEquals(SleepGuardState.AUTO_PAUSED, guard.update(hysteresis, facePresent = true, timestampMs = 7000L))
        assertEquals(SleepAwayGuard.REASON_EYES_CLOSED, guard.pauseReason)

        // Remains AUTO_PAUSED even if eyes open until explicit resume.
        val openEyes = FaceBlendshapeState(leftBlink = 0.05f, rightBlink = 0.05f, timestampMs = 8000L)
        assertEquals(SleepGuardState.AUTO_PAUSED, guard.update(openEyes, facePresent = true, timestampMs = 8000L))

        // One-tap resume transitions back to AWAKE and clears pause reason.
        assertEquals(SleepGuardState.AWAKE, guard.resume(8500L))
        assertNull(guard.pauseReason)
        assertEquals(SleepGuardState.AWAKE, guard.update(openEyes, facePresent = true, timestampMs = 9000L))
    }

    @Test
    fun `opening eyes before timeout resets back to AWAKE`() {
        val guard = SleepAwayGuard(enabled = true, eyesClosedTimeoutMs = 6000L)

        val closed = FaceBlendshapeState(leftBlink = 0.8f, rightBlink = 0.8f, timestampMs = 0L)
        assertEquals(SleepGuardState.EYES_CLOSING, guard.update(closed, facePresent = true, timestampMs = 0L))
        assertEquals(SleepGuardState.EYES_CLOSING, guard.update(closed, facePresent = true, timestampMs = 4000L))

        // Natural blink ends before 6s -> back to AWAKE.
        val open = FaceBlendshapeState(leftBlink = 0.1f, rightBlink = 0.1f, timestampMs = 4500L)
        assertEquals(SleepGuardState.AWAKE, guard.update(open, facePresent = true, timestampMs = 4500L))

        // Closing again starts a fresh timer.
        assertEquals(SleepGuardState.EYES_CLOSING, guard.update(closed, facePresent = true, timestampMs = 5000L))
        assertEquals(SleepGuardState.EYES_CLOSING, guard.update(closed, facePresent = true, timestampMs = 10_000L))
        assertEquals(SleepGuardState.AUTO_PAUSED, guard.update(closed, facePresent = true, timestampMs = 11_000L))
    }

    @Test
    fun `single eye wink does not trigger EYES_CLOSING`() {
        val guard = SleepAwayGuard(enabled = true, eyesClosedTimeoutMs = 4000L)
        val wink = FaceBlendshapeState(leftBlink = 0.9f, rightBlink = 0.1f, timestampMs = 0L)

        assertEquals(SleepGuardState.AWAKE, guard.update(wink, facePresent = true, timestampMs = 0L))
        assertEquals(SleepGuardState.AWAKE, guard.update(wink, facePresent = true, timestampMs = 10_000L))
    }

    @Test
    fun `absence triggers AWAY then AUTO_PAUSED and reset clears state`() {
        val guard = SleepAwayGuard(enabled = true, awayTimeoutMs = 5000L)

        assertEquals(SleepGuardState.AWAY, guard.update(null, facePresent = false, timestampMs = 1000L))
        assertEquals(SleepGuardState.AWAY, guard.update(null, facePresent = false, timestampMs = 5999L))
        assertEquals(SleepGuardState.AUTO_PAUSED, guard.update(null, facePresent = false, timestampMs = 6000L))
        assertEquals(SleepAwayGuard.REASON_AWAY, guard.pauseReason)

        guard.reset()
        assertEquals(SleepGuardState.AWAKE, guard.state)
        assertNull(guard.pauseReason)
    }

    @Test
    fun `engine wires sleepGuardState and resumeFromSleepGuard`() {
        val engine = AeroFlowGestureEngine()
        engine.updateSettings(AppSettings(sleepGuardEnabled = true, awayTimeoutMs = 3000L))

        val emptyFrame1 = TrackingFrame(mode = TrackingMode.HAND, timestampMs = 1000L)
        val emptyFrame2 = TrackingFrame(mode = TrackingMode.HAND, timestampMs = 4000L)

        engine.processTrackingFrame(emptyFrame1)
        assertEquals(SleepGuardState.AWAY, engine.sleepGuardState.value)

        engine.processTrackingFrame(emptyFrame2)
        assertEquals(SleepGuardState.AUTO_PAUSED, engine.sleepGuardState.value)
        assertNotNull(engine.lastMisfireReason.value)

        engine.resumeFromSleepGuard(4500L)
        assertEquals(SleepGuardState.AWAKE, engine.sleepGuardState.value)

        engine.clearReplayBuffer()
        assertNull(engine.lastMisfireReason.value)
    }
}
