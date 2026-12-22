package com.aeroflow.accessibility

import android.view.KeyEvent
import com.aeroflow.core.model.MediaNowPlaying
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSessionControllerTest {

    private class FakeBridge(
        var currentSnapshot: MediaNowPlaying,
        var seekResult: Boolean = true,
        var playPauseResult: Boolean = true
    ) : MediaTransportBridge {
        var lastSeekToMs: Long? = null
        override fun isListenerGranted(): Boolean = currentSnapshot.listenerGranted
        override fun getSnapshot(): MediaNowPlaying = currentSnapshot
        override fun seekTo(positionMs: Long): Boolean {
            lastSeekToMs = positionMs
            return seekResult
        }
        override fun playPause(): Boolean = playPauseResult
        override fun skipToNext(): Boolean = true
        override fun skipToPrevious(): Boolean = true
    }

    @Test
    fun seekBySecondsClampsAndUsesSessionWhenGranted() {
        val bridge = FakeBridge(
            MediaNowPlaying(
                hasSession = true,
                isPlaying = true,
                title = "Track",
                positionMs = 5_000L,
                durationMs = 20_000L,
                canSeek = true,
                listenerGranted = true
            )
        )
        val controller = MediaSessionController(bridge)
        assertTrue(controller.seekBySeconds(10))
        assertEquals(15_000L, bridge.lastSeekToMs)

        assertTrue(controller.seekBySeconds(30))
        assertEquals(20_000L, bridge.lastSeekToMs)

        assertTrue(controller.seekBySeconds(-60))
        assertEquals(0L, bridge.lastSeekToMs)
    }

    @Test
    fun seekFallsBackToMediaKeyWhenListenerDenied() {
        val bridge = FakeBridge(
            MediaNowPlaying(hasSession = false, listenerGranted = false)
        )
        val keys = mutableListOf<Int>()
        val controller = MediaSessionController(bridge) { keyCode ->
            keys.add(keyCode)
            true
        }

        assertTrue(controller.seekBySeconds(10))
        assertTrue(controller.seekBySeconds(-10))
        assertEquals(
            listOf(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_REWIND),
            keys
        )
    }

    @Test
    fun playPauseFallsBackToMediaKeyWhenNoSession() {
        val bridge = FakeBridge(MediaNowPlaying(hasSession = false, listenerGranted = false))
        val keys = mutableListOf<Int>()
        val controller = MediaSessionController(bridge) { keyCode ->
            keys.add(keyCode)
            true
        }

        assertTrue(controller.playPause())
        assertEquals(listOf(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE), keys)
    }
}
