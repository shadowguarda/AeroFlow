/*
 * Adapted from qpst4/XGesture (AGPL-3.0)
 * Source: OhoQuickToolsPanelState.kt
 * Upstream commit: 4a9e8e16bc5a7e2bea10947d7c7f4f8b860acf8d
 *
 * All Shizuku, root, mobile-data, flashlight, and task-manager helpers removed.
 * Retains:
 *  - startLiveSync() / stopLiveSync() lifecycle
 *  - MEDIA_EMPTY_GRACE_MS = 1_500L debounce
 *  - brightnessUserAdjusting + generation-counter feedback-loop guard
 *  - API 33+ Context.RECEIVER_NOT_EXPORTED receiver registration
 */
package com.aeroflow.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import com.aeroflow.core.model.MediaNowPlaying
import com.aeroflow.core.model.TrackingMode
import kotlin.math.roundToInt

/**
 * Callback interface decoupling [QuickToolsPanelState] / [QuickToolsOverlayView]
 * from Accessibility, MediaSession, and Camera services.
 */
interface QuickToolsCallbacks {
    fun onMediaPlayPause() {}
    fun onMediaSeekBackward(seconds: Int) {}
    fun onMediaSeekForward(seconds: Int) {}
    fun onQuickScreenshot() {}
    fun onSelectTrackingMode(mode: TrackingMode) {}
    fun onToggleAirMouse() {}
    fun onClose() {}
}

/**
 * State controller for [QuickToolsOverlayView] managing Volume, Brightness (with loop guard),
 * debounced Media Now Playing state, and live broadcast/observer sync lifecycle.
 */
class QuickToolsPanelState(
    private val context: Context,
    private val onStateChanged: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    var volumeFraction: Float = 0.5f
        private set
    var brightnessFraction: Float = 0.5f
        private set
    var airMouseEnabled: Boolean = false
        private set
    var trackingMode: TrackingMode = TrackingMode.HAND
        private set
    var mediaSeekStepSeconds: Int = 10
        private set
    var nowPlaying: MediaNowPlaying = MediaNowPlaying()
        private set

    var canWriteSettings: Boolean = Settings.System.canWrite(context)
        private set

    // Feedback-loop prevention for brightness slider drags
    private var brightnessUserAdjusting: Boolean = false
    private var brightnessAccurateSyncGeneration: Int = 0
    private var brightnessSuppressUntilUptimeMs: Long = 0L

    // Debounce empty media snapshots to prevent UI flicker on transient session resets
    private var lastNonEmptyMediaPackage: String = ""
    private var lastNonEmptyMediaUptimeMs: Long = 0L

    private var isLiveSyncing: Boolean = false

    private val clearBrightnessUserAdjustRunnable = Runnable {
        brightnessUserAdjusting = false
        syncBrightnessFromSystem()
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            syncVolumeFromSystem()
        }
    }

    private val brightnessObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            if (brightnessUserAdjusting) return
            if (SystemClock.uptimeMillis() < brightnessSuppressUntilUptimeMs) return
            syncBrightnessFromSystem()
        }
    }

    fun refresh() {
        canWriteSettings = Settings.System.canWrite(context)
        syncVolumeFromSystem()
        syncBrightnessFromSystem()
        onStateChanged()
    }

    fun startLiveSync() {
        if (isLiveSyncing) return
        isLiveSyncing = true
        refresh()

        val filter = IntentFilter(ACTION_VOLUME_CHANGED)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(volumeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(volumeReceiver, filter)
            }
        } catch (_: Throwable) {
            // Safe guard if context is already tearing down.
        }

        try {
            context.contentResolver.registerContentObserver(
                Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS),
                false,
                brightnessObserver
            )
        } catch (_: Throwable) {
            // Ignore registration failures on restricted devices.
        }
    }

    fun stopLiveSync() {
        if (!isLiveSyncing) return
        isLiveSyncing = false
        mainHandler.removeCallbacks(clearBrightnessUserAdjustRunnable)
        brightnessUserAdjusting = false
        brightnessAccurateSyncGeneration++
        try {
            context.unregisterReceiver(volumeReceiver)
        } catch (_: Throwable) {
            // Receiver may not be registered.
        }
        try {
            context.contentResolver.unregisterContentObserver(brightnessObserver)
        } catch (_: Throwable) {
            // Observer may not be registered.
        }
    }

    fun setVolumeFraction(fraction: Float, previewOnly: Boolean) {
        val clamped = fraction.coerceIn(0f, 1f)
        volumeFraction = clamped
        if (!previewOnly) {
            val am = audioManager ?: return
            val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val targetVol = (clamped * maxVol).roundToInt().coerceIn(0, maxVol)
            try {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
            } catch (_: Throwable) {
                // Ignore Do-Not-Disturb or policy errors.
            }
        }
        onStateChanged()
    }

    fun setBrightnessFraction(fraction: Float, previewOnly: Boolean) {
        val clamped = fraction.coerceIn(0.02f, 1f)
        brightnessFraction = clamped
        brightnessUserAdjusting = true
        brightnessAccurateSyncGeneration++
        mainHandler.removeCallbacks(clearBrightnessUserAdjustRunnable)

        if (Settings.System.canWrite(context)) {
            canWriteSettings = true
            val rawValue = (clamped * 255f).roundToInt().coerceIn(5, 255)
            try {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    rawValue
                )
            } catch (_: Throwable) {
                // Permission may have been revoked externally.
            }
        } else {
            canWriteSettings = false
        }

        if (!previewOnly) {
            brightnessSuppressUntilUptimeMs =
                SystemClock.uptimeMillis() + BRIGHTNESS_AUTO_TOGGLE_SYNC_SUPPRESS_MS
            mainHandler.postDelayed(
                clearBrightnessUserAdjustRunnable,
                BRIGHTNESS_ADJUST_SYNC_DELAY_MS
            )
        }
        onStateChanged()
    }

    fun updateNowPlaying(media: MediaNowPlaying, nowUptimeMs: Long = SystemClock.uptimeMillis()) {
        if (media.hasSession) {
            lastNonEmptyMediaPackage = media.packageName
            lastNonEmptyMediaUptimeMs = nowUptimeMs
            nowPlaying = media
            onStateChanged()
            return
        }

        // Apply MEDIA_EMPTY_GRACE_MS debounce to avoid flickering during track switches
        val elapsed = (nowUptimeMs - lastNonEmptyMediaUptimeMs).coerceAtLeast(0L)
        if (lastNonEmptyMediaPackage.isNotEmpty() && elapsed < MEDIA_EMPTY_GRACE_MS) {
            return
        }
        lastNonEmptyMediaPackage = ""
        nowPlaying = media
        onStateChanged()
    }

    fun updateAirMouseEnabled(enabled: Boolean) {
        if (airMouseEnabled != enabled) {
            airMouseEnabled = enabled
            onStateChanged()
        }
    }

    fun updateTrackingMode(mode: TrackingMode) {
        if (trackingMode != mode) {
            trackingMode = mode
            onStateChanged()
        }
    }

    fun updateMediaSeekStepSeconds(seconds: Int) {
        mediaSeekStepSeconds = seconds.coerceIn(5, 30)
        onStateChanged()
    }

    private fun syncVolumeFromSystem() {
        val am = audioManager ?: return
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, maxVol)
        volumeFraction = curVol.toFloat() / maxVol.toFloat()
        onStateChanged()
    }

    private fun syncBrightnessFromSystem() {
        if (brightnessUserAdjusting) return
        val gen = ++brightnessAccurateSyncGeneration
        val value = try {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        } catch (_: Throwable) {
            128
        }
        if (gen != brightnessAccurateSyncGeneration || brightnessUserAdjusting) return
        brightnessFraction = (value / 255f).coerceIn(0.02f, 1f)
        onStateChanged()
    }

    companion object {
        const val MEDIA_EMPTY_GRACE_MS: Long = 1_500L
        const val BRIGHTNESS_ADJUST_SYNC_DELAY_MS: Long = 350L
        const val BRIGHTNESS_AUTO_TOGGLE_SYNC_SUPPRESS_MS: Long = 450L
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
    }
}
