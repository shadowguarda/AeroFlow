package com.aeroflow.accessibility

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.app.NotificationManagerCompat
import com.aeroflow.core.model.MediaNowPlaying
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Abstraction over active media session inspection and transport controls.
 * Enables pure JVM unit testing of [MediaSessionController] without Robolectric.
 */
interface MediaTransportBridge {
    fun isListenerGranted(): Boolean
    fun getSnapshot(): MediaNowPlaying
    fun seekTo(positionMs: Long): Boolean
    fun playPause(): Boolean
    fun skipToNext(): Boolean
    fun skipToPrevious(): Boolean
    fun refresh() {}
    fun release() {}
}

/**
 * Controls the currently active Android media session via [MediaSessionManager] when
 * Notification Listener access is granted, and automatically falls back to standard
 * [KeyEvent] media buttons when access is denied or no compatible session exists.
 */
class MediaSessionController(
    private val bridge: MediaTransportBridge,
    private val mediaKeyFallback: (keyCode: Int) -> Boolean = { false }
) {
    private val _nowPlaying = MutableStateFlow(safeSnapshot())
    val nowPlaying: StateFlow<MediaNowPlaying> = _nowPlaying.asStateFlow()

    constructor(
        context: Context,
        mediaKeyFallback: (keyCode: Int) -> Boolean = { keyCode ->
            dispatchMediaKeyViaAudioManager(context.applicationContext, keyCode)
        }
    ) : this(
        bridge = AndroidMediaTransportBridge(context.applicationContext),
        mediaKeyFallback = mediaKeyFallback
    ) {
        if (bridge is AndroidMediaTransportBridge) {
            bridge.setOnSnapshotChangedListener { snapshot ->
                _nowPlaying.value = snapshot
            }
            bridge.refresh()
        }
        MediaListenerBridge.onConnectionChanged = {
            refresh()
        }
    }

    /**
     * Re-queries active media session metadata and playback state.
     */
    fun refresh() {
        bridge.refresh()
        _nowPlaying.value = safeSnapshot()
    }

    /**
     * Seeks the active media session by [deltaSeconds] (e.g., ±5, ±10, ±15, ±30 s).
     * Target position is clamped to `0..durationMs` when duration is known, or `>= 0` otherwise.
     * Falls back to `KEYCODE_MEDIA_FAST_FORWARD` / `KEYCODE_MEDIA_REWIND` when listener access
     * is not granted, no active session exists, or the session does not advertise seek support.
     */
    fun seekBySeconds(deltaSeconds: Int): Boolean {
        if (deltaSeconds == 0) return false
        val fallbackKey = if (deltaSeconds > 0) {
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
        } else {
            KeyEvent.KEYCODE_MEDIA_REWIND
        }

        val snapshot = safeSnapshot()
        _nowPlaying.value = snapshot

        if (!snapshot.listenerGranted || !snapshot.hasSession || !snapshot.canSeek) {
            return mediaKeyFallback(fallbackKey)
        }

        val targetPositionMs = computeClampedSeekPosition(
            currentPositionMs = snapshot.positionMs,
            durationMs = snapshot.durationMs,
            deltaSeconds = deltaSeconds
        )

        val sought = runCatching { bridge.seekTo(targetPositionMs) }.getOrDefault(false)
        return if (sought) {
            _nowPlaying.value = snapshot.copy(positionMs = targetPositionMs)
            true
        } else {
            mediaKeyFallback(fallbackKey)
        }
    }

    /**
     * Toggles play/pause on the active session, falling back to `KEYCODE_MEDIA_PLAY_PAUSE`.
     */
    fun playPause(): Boolean {
        val snapshot = safeSnapshot()
        _nowPlaying.value = snapshot
        if (snapshot.listenerGranted && snapshot.hasSession) {
            val handled = runCatching { bridge.playPause() }.getOrDefault(false)
            if (handled) {
                _nowPlaying.value = snapshot.copy(isPlaying = !snapshot.isPlaying)
                return true
            }
        }
        return mediaKeyFallback(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    }

    /**
     * Skips to the next track on the active session, falling back to `KEYCODE_MEDIA_NEXT`.
     */
    fun next(): Boolean {
        val snapshot = safeSnapshot()
        _nowPlaying.value = snapshot
        if (snapshot.listenerGranted && snapshot.hasSession) {
            val handled = runCatching { bridge.skipToNext() }.getOrDefault(false)
            if (handled) {
                refresh()
                return true
            }
        }
        return mediaKeyFallback(KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    /**
     * Skips to the previous track on the active session, falling back to `KEYCODE_MEDIA_PREVIOUS`.
     */
    fun previous(): Boolean {
        val snapshot = safeSnapshot()
        _nowPlaying.value = snapshot
        if (snapshot.listenerGranted && snapshot.hasSession) {
            val handled = runCatching { bridge.skipToPrevious() }.getOrDefault(false)
            if (handled) {
                refresh()
                return true
            }
        }
        return mediaKeyFallback(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    /**
     * Releases listeners registered by the underlying bridge.
     */
    fun release() {
        bridge.release()
    }

    private fun safeSnapshot(): MediaNowPlaying {
        return runCatching { bridge.getSnapshot() }
            .getOrElse { MediaNowPlaying(listenerGranted = false) }
    }

    companion object {
        /**
         * Pure helper computing the clamped seek position in milliseconds.
         */
        fun computeClampedSeekPosition(
            currentPositionMs: Long,
            durationMs: Long,
            deltaSeconds: Int
        ): Long {
            val deltaMs = deltaSeconds.toLong() * 1000L
            val rawTarget = currentPositionMs + deltaMs
            return if (durationMs > 0L) {
                rawTarget.coerceIn(0L, durationMs)
            } else {
                rawTarget.coerceAtLeast(0L)
            }
        }

        /**
         * Returns `true` when the user has granted Notification Listener access to AeroFlow.
         */
        fun isListenerAccessGranted(context: Context): Boolean {
            return runCatching {
                val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
                enabledPackages.contains(context.packageName)
            }.getOrDefault(false)
        }

        /**
         * Builds an intent opening the system Notification Listener access settings screen.
         */
        fun buildNotificationListenerSettingsIntent(): Intent {
            return Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        /**
         * Sends a down/up media key event via [AudioManager.dispatchMediaKeyEvent].
         */
        fun dispatchMediaKeyViaAudioManager(context: Context, keyCode: Int): Boolean {
            return try {
                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                    ?: return false
                audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                audioManager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
                true
            } catch (_: Throwable) {
                false
            }
        }
    }
}

/**
 * Android framework implementation of [MediaTransportBridge] backed by [MediaSessionManager].
 */
private class AndroidMediaTransportBridge(
    private val context: Context
) : MediaTransportBridge {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val mediaSessionManager: MediaSessionManager? =
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    private val listenerComponent: ComponentName =
        AeroFlowMediaListenerService.componentName(context)

    @Volatile
    private var activeController: MediaController? = null

    @Volatile
    private var onSnapshotChanged: ((MediaNowPlaying) -> Unit)? = null

    private var activeSessionsListenerRegistered = false

    private val sessionCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            emitSnapshot()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            emitSnapshot()
        }

        override fun onSessionDestroyed() {
            refresh()
        }
    }

    private val activeSessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        bindBestController(controllers.orEmpty())
        emitSnapshot()
    }

    fun setOnSnapshotChangedListener(listener: (MediaNowPlaying) -> Unit) {
        onSnapshotChanged = listener
    }

    override fun isListenerGranted(): Boolean =
        MediaSessionController.isListenerAccessGranted(context)

    override fun refresh() {
        val granted = isListenerGranted()
        if (!granted) {
            unregisterActiveSessionsListener()
            clearActiveController()
            emitSnapshot()
            return
        }

        val manager = mediaSessionManager ?: run {
            clearActiveController()
            emitSnapshot()
            return
        }

        try {
            if (!activeSessionsListenerRegistered) {
                manager.addOnActiveSessionsChangedListener(
                    activeSessionsListener,
                    listenerComponent,
                    mainHandler
                )
                activeSessionsListenerRegistered = true
            }
            val sessions = manager.getActiveSessions(listenerComponent)
            bindBestController(sessions)
        } catch (_: SecurityException) {
            unregisterActiveSessionsListener()
            clearActiveController()
        } catch (_: Throwable) {
            clearActiveController()
        }
        emitSnapshot()
    }

    override fun getSnapshot(): MediaNowPlaying {
        val granted = isListenerGranted()
        if (!granted) {
            return MediaNowPlaying(listenerGranted = false)
        }

        val controller = activeController ?: tryQuerySingleBestController()
        if (controller == null) {
            return MediaNowPlaying(
                hasSession = false,
                listenerGranted = true
            )
        }

        val playbackState = controller.playbackState
        val metadata = controller.metadata
        val stateCode = playbackState?.state ?: PlaybackState.STATE_NONE
        val isPlaying = stateCode == PlaybackState.STATE_PLAYING ||
            stateCode == PlaybackState.STATE_BUFFERING ||
            stateCode == PlaybackState.STATE_FAST_FORWARDING ||
            stateCode == PlaybackState.STATE_REWINDING

        val durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)
            ?.coerceAtLeast(0L)
            ?: 0L

        val basePositionMs = playbackState?.position?.coerceAtLeast(0L) ?: 0L
        val estimatedPositionMs = if (
            playbackState != null &&
            stateCode == PlaybackState.STATE_PLAYING &&
            playbackState.lastPositionUpdateTime > 0L
        ) {
            val elapsedMs = (SystemClock.elapsedRealtime() - playbackState.lastPositionUpdateTime)
                .coerceAtLeast(0L)
            val speed = if (playbackState.playbackSpeed > 0f) playbackState.playbackSpeed else 1f
            val advanced = basePositionMs + (elapsedMs * speed).toLong()
            if (durationMs > 0L) advanced.coerceIn(0L, durationMs) else advanced.coerceAtLeast(0L)
        } else {
            if (durationMs > 0L) basePositionMs.coerceIn(0L, durationMs) else basePositionMs
        }

        val actions = playbackState?.actions ?: 0L
        val canSeek = (actions and PlaybackState.ACTION_SEEK_TO) != 0L

        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""

        return MediaNowPlaying(
            hasSession = true,
            isPlaying = isPlaying,
            title = title,
            artist = artist,
            packageName = controller.packageName ?: "",
            positionMs = estimatedPositionMs,
            durationMs = durationMs,
            canSeek = canSeek,
            listenerGranted = true
        )
    }

    override fun seekTo(positionMs: Long): Boolean {
        val controller = activeController ?: return false
        return try {
            controller.transportControls.seekTo(positionMs.coerceAtLeast(0L))
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun playPause(): Boolean {
        val controller = activeController ?: return false
        return try {
            val state = controller.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                controller.transportControls.pause()
            } else {
                controller.transportControls.play()
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun skipToNext(): Boolean {
        val controller = activeController ?: return false
        return try {
            controller.transportControls.skipToNext()
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun skipToPrevious(): Boolean {
        val controller = activeController ?: return false
        return try {
            controller.transportControls.skipToPrevious()
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun release() {
        unregisterActiveSessionsListener()
        clearActiveController()
        onSnapshotChanged = null
    }

    private fun tryQuerySingleBestController(): MediaController? {
        val manager = mediaSessionManager ?: return null
        return try {
            val sessions = manager.getActiveSessions(listenerComponent)
            pickBestController(sessions).also { chosen ->
                if (chosen != null) {
                    bindController(chosen)
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun bindBestController(controllers: List<MediaController>) {
        val chosen = pickBestController(controllers)
        if (chosen == null) {
            clearActiveController()
            return
        }
        bindController(chosen)
    }

    private fun bindController(chosen: MediaController) {
        val current = activeController
        if (current != null && current.sessionToken == chosen.sessionToken) {
            return
        }
        clearActiveController()
        activeController = chosen
        runCatching {
            chosen.registerCallback(sessionCallback, mainHandler)
        }
    }

    private fun clearActiveController() {
        val current = activeController
        activeController = null
        if (current != null) {
            runCatching { current.unregisterCallback(sessionCallback) }
        }
    }

    private fun unregisterActiveSessionsListener() {
        if (!activeSessionsListenerRegistered) return
        activeSessionsListenerRegistered = false
        runCatching {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(activeSessionsListener)
        }
    }

    private fun pickBestController(controllers: List<MediaController>): MediaController? {
        if (controllers.isEmpty()) return null
        return controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_BUFFERING
        } ?: controllers.first()
    }

    private fun emitSnapshot() {
        val listener = onSnapshotChanged ?: return
        listener(getSnapshot())
    }
}
