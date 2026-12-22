package com.aeroflow.gesture

import com.aeroflow.core.model.LandmarkReplayFrame
import com.aeroflow.core.model.NormalizedLandmark3D
import com.aeroflow.gesture.pipeline.LandmarkReplayBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class LandmarkReplayBufferTest {

    @Test
    fun `prunes frames older than 3 second window`() {
        val buffer = LandmarkReplayBuffer(windowMs = 3000L, maxFrames = 90)
        buffer.record(frame(ts = 1000L, label = "OLD"))
        buffer.record(frame(ts = 2500L, label = "KEEP_1"))
        buffer.record(frame(ts = 4500L, label = "KEEP_2"))

        val snap = buffer.snapshot(nowMs = 4500L)
        assertEquals(listOf("KEEP_1", "KEEP_2"), snap.map { it.stateLabel })

        // At nowMs = 6000L, only KEEP_2 (4500L) is within 3000ms.
        val snapLater = buffer.snapshot(nowMs = 6000L)
        assertEquals(listOf("KEEP_2"), snapLater.map { it.stateLabel })
    }

    @Test
    fun `enforces maxFrames circular cap`() {
        val buffer = LandmarkReplayBuffer(windowMs = 3000L, maxFrames = 5)
        for (i in 1..10) {
            buffer.record(frame(ts = 1000L + i * 50L, label = "F$i"))
        }

        val snap = buffer.snapshot(nowMs = 1500L)
        assertEquals(5, snap.size)
        assertEquals(listOf("F6", "F7", "F8", "F9", "F10"), snap.map { it.stateLabel })
    }

    @Test
    fun `latestMisfire returns most recent non-blank misfire reason`() {
        val buffer = LandmarkReplayBuffer(windowMs = 3000L, maxFrames = 10)
        assertNull(buffer.latestMisfire())

        buffer.record(frame(ts = 100L, label = "IDLE", misfire = "Low confidence"))
        buffer.record(frame(ts = 200L, label = "IDLE", misfire = "   "))
        buffer.record(frame(ts = 300L, label = "ARMED", misfire = null))
        assertEquals("Low confidence", buffer.latestMisfire()?.misfireReason)

        buffer.record(frame(ts = 400L, label = "IDLE", misfire = "Clutch disengaged"))
        val latest = buffer.latestMisfire()
        assertNotNull(latest)
        assertEquals("Clutch disengaged", latest?.misfireReason)
        assertEquals(400L, latest?.timestampMs)
    }

    @Test
    fun `clear removes all frames and misfire`() {
        val buffer = LandmarkReplayBuffer()
        buffer.record(frame(ts = 1000L, label = "ACTIVE", misfire = "Timeout"))
        assertEquals(1, buffer.size)

        buffer.clear()
        assertEquals(0, buffer.size)
        assertTrue(buffer.snapshot(1000L).isEmpty())
        assertNull(buffer.latestMisfire())
    }

    @Test
    fun `thread safe concurrent record and snapshot`() {
        val buffer = LandmarkReplayBuffer(windowMs = 5000L, maxFrames = 90)
        val pool = Executors.newFixedThreadPool(4)
        try {
            repeat(4) { worker ->
                pool.submit {
                    for (i in 0 until 200) {
                        val ts = 1000L + i
                        buffer.record(frame(ts = ts, label = "W${worker}_$i"))
                        if (i % 10 == 0) {
                            assertTrue(buffer.snapshot(nowMs = ts).size <= 90)
                        }
                    }
                }
            }
            pool.shutdown()
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS))
            assertTrue(buffer.size <= 90)
            assertTrue(buffer.size > 0)
        } finally {
            pool.shutdownNow()
        }
    }

    private fun frame(
        ts: Long,
        label: String,
        misfire: String? = null
    ) = LandmarkReplayFrame(
        timestampMs = ts,
        landmarks = listOf(NormalizedLandmark3D(0.5f, 0.5f, 0f)),
        confidence = 0.85f,
        stateLabel = label,
        misfireReason = misfire
    )
}
