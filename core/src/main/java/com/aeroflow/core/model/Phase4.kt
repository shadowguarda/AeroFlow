package com.aeroflow.core.model

import kotlinx.serialization.Serializable

/**
 * Visual skin presets for the Pro Air Mouse cursor overlay.
 */
@Serializable
enum class CursorSkin(val displayName: String) {
    NEON_RING("Neon Ring"),
    MINIMAL_DOT("Minimal Dot"),
    PRECISION_CROSSHAIR("Precision Crosshair"),
    GLASS_POINTER("Glass Pointer"),
    CLASSIC_ARROW("Classic Arrow"),
    CUSTOM("Custom Cursor")
}

/**
 * Shape options available when [CursorSkin.CUSTOM] is selected.
 */
@Serializable
enum class CustomCursorShape(val displayName: String) {
    POINTER("Arrow"),
    DIAMOND("Diamond"),
    RING_DOT("Ring + Dot"),
    CROSS_CIRCLE("Cross + Circle"),
    TRIANGLE("Delta")
}

/**
 * Finite-state machine states for the Sleep & Away Auto-Pause Guard.
 */
@Serializable
enum class SleepGuardState {
    AWAKE,
    EYES_CLOSING,
    AWAY,
    AUTO_PAUSED
}

/**
 * Single action slice inside the 8-way concentric Ring Launcher.
 */
@Serializable
data class RingSliceAction(
    val index: Int,
    val label: String,
    val actionType: ActionType,
    val iconKey: String
)

/**
 * Default 8 slices for the concentric Ring Launcher (indices 0..7).
 */
fun defaultRingSlices(): List<RingSliceAction> = listOf(
    RingSliceAction(index = 0, label = "Home", actionType = ActionType.HOME, iconKey = "home"),
    RingSliceAction(index = 1, label = "Back", actionType = ActionType.BACK, iconKey = "back"),
    RingSliceAction(index = 2, label = "Quick Tools", actionType = ActionType.OPEN_QUICK_TOOLS, iconKey = "quick_tools"),
    RingSliceAction(index = 3, label = "Play / Pause", actionType = ActionType.MEDIA_PLAY_PAUSE, iconKey = "play_pause"),
    RingSliceAction(index = 4, label = "Screenshot", actionType = ActionType.SCREENSHOT, iconKey = "screenshot"),
    RingSliceAction(index = 5, label = "Notifications", actionType = ActionType.NOTIFICATIONS, iconKey = "notifications"),
    RingSliceAction(index = 6, label = "Seek Forward", actionType = ActionType.MEDIA_SEEK_FORWARD, iconKey = "seek_forward"),
    RingSliceAction(index = 7, label = "Recents", actionType = ActionType.RECENTS, iconKey = "recents")
)

/**
 * Live overlay state for the concentric Ring Launcher.
 */
@Serializable
data class RingLauncherState(
    val visible: Boolean = false,
    val anchorX: Float = 0.5f,
    val anchorY: Float = 0.5f,
    val highlightedSliceIndex: Int = -1,
    val dwellProgress: Float = 0f,
    val slices: List<RingSliceAction> = defaultRingSlices()
)

/**
 * Snapshot of the currently active media session surfaced by NotificationListenerService.
 */
@Serializable
data class MediaNowPlaying(
    val hasSession: Boolean = false,
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val packageName: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val canSeek: Boolean = false,
    val listenerGranted: Boolean = false
)

/**
 * Single frame stored in the RAM-only 3-second Landmark Replay Debugger ring buffer.
 * Contains only normalized landmark coordinates and metadata — never raw video or images.
 */
@Serializable
data class LandmarkReplayFrame(
    val timestampMs: Long,
    val landmarks: List<NormalizedLandmark3D> = emptyList(),
    val confidence: Float = 0f,
    val stateLabel: String = "",
    val misfireReason: String? = null
)

/**
 * Detected OEM battery/autostart restriction metadata for one-tap survival guidance.
 */
@Serializable
data class VendorBatteryInfo(
    val manufacturer: String,
    val oemFamily: String,
    val guidance: String,
    val supportsAutostart: Boolean,
    val supportsUnrestrictedBattery: Boolean
)
