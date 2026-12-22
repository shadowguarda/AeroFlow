package com.aeroflow.ui

import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.AppIconVariant
import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.CursorSkin
import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.DiagnosticMetrics
import com.aeroflow.core.model.FaceBlendshapeState
import com.aeroflow.core.model.GestureEvent
import com.aeroflow.core.model.GestureMapping
import com.aeroflow.core.model.GestureMode
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.HeadPoseState
import com.aeroflow.core.model.HysteresisState
import com.aeroflow.core.model.IntentClutchMode
import com.aeroflow.core.model.LandmarkReplayFrame
import com.aeroflow.core.model.MediaNowPlaying
import com.aeroflow.core.model.ModelAssetStatus
import com.aeroflow.core.model.OverlayLayerConfig
import com.aeroflow.core.model.PerformancePreset
import com.aeroflow.core.model.Point3D
import com.aeroflow.core.model.PoseFrame
import com.aeroflow.core.model.SleepGuardState
import com.aeroflow.core.model.TrackingMode
import com.aeroflow.core.model.VendorBatteryInfo

enum class AeroFlowTab(val label: String) {
    HOME("Home"),
    GESTURES("Gestures"),
    STUDIO("Studio"),
    PROFILES("Profiles"),
    SETTINGS("Settings")
}

enum class HandsFreePresetType(val label: String, val mode: TrackingMode) {
    COOKING("Cooking / Eating", TrackingMode.HEAD),
    READING("Reading", TrackingMode.FACE_EXPRESSION),
    WORKOUT("Workout", TrackingMode.POSE)
}

@Immutable
data class PermissionStatus(
    val cameraGranted: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val overlayGranted: Boolean = false,
    val notificationsGranted: Boolean = false
) {
    val allGranted: Boolean
        get() = cameraGranted && accessibilityEnabled && overlayGranted && notificationsGranted
}

@Immutable
data class GestureHistoryItem(
    val id: Long,
    val timestampMs: Long,
    val gestureName: String,
    val confidence: Float,
    val actionName: String,
    val appPackage: String
)

@Immutable
data class InstalledAppInfo(
    val packageName: String,
    val label: String
)

@Immutable
data class RecordingStatus(
    val isRecording: Boolean = false,
    val targetGestureId: String? = null,
    val mode: GestureMode = GestureMode.STATIC_POSE,
    val currentStep: Int = 1,
    val totalSteps: Int = 1,
    val progress: Float = 0f,
    val statusMessage: String = ""
)

@Immutable
data class AeroFlowUiState(
    val settings: AppSettings = AppSettings(),
    val permissions: PermissionStatus = PermissionStatus(),
    val isCameraActive: Boolean = false,
    val currentLuminance: Float = 0f,
    val handFrames: List<HandFrame> = emptyList(),
    val latestGesture: GestureEvent? = null,
    val diagnostics: DiagnosticMetrics = DiagnosticMetrics(),
    val profiles: List<AppProfile> = emptyList(),
    val activeProfile: AppProfile? = null,
    val customGestures: List<CustomGestureDefinition> = emptyList(),
    val recentHistory: List<GestureHistoryItem> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val recordingStatus: RecordingStatus = RecordingStatus(),
    val sessionGestureCount: Int = 0,
    val showCalibrationWizard: Boolean = false,
    val statusBannerMessage: String? = null,
    // Phase 2 live signals & optional app icon loader
    val hysteresisState: HysteresisState = HysteresisState.IDLE,
    val fingertipTrail: List<Point3D> = emptyList(),
    val pinchDistanceRatio: Float = 1f,
    val appIconLoader: ((String) -> Drawable?)? = null,
    // Phase 3 multi-modal tracking & Live Monitor
    val headPoseState: HeadPoseState? = null,
    val faceBlendshapeState: FaceBlendshapeState? = null,
    val poseFrame: PoseFrame? = null,
    val modelAssetStatus: ModelAssetStatus = ModelAssetStatus(handReady = true, faceReady = false, poseReady = false),
    val signalQualityScore: Float = 1f,
    val signalQualityHint: String? = null,
    val clutchEngaged: Boolean = true,
    val isLiveMonitorFullscreen: Boolean = false,
    val cameraPreviewSlot: (@Composable () -> Unit)? = null,
    // Phase 4 state
    val mediaNowPlaying: MediaNowPlaying = MediaNowPlaying(),
    val sleepGuardState: SleepGuardState = SleepGuardState.AWAKE,
    val lastMisfireReason: String? = null,
    val replayFrames: List<LandmarkReplayFrame> = emptyList(),
    val vendorBatteryInfo: VendorBatteryInfo? = null,
    val notificationListenerGranted: Boolean = false
)

/**
 * Clean callback interface allowing :app to connect real CameraX, GestureEngine,
 * AccessibilityService, OverlayController, Room, and DataStore with zero circular dependencies.
 */
interface AeroFlowUiActions {
    // Master & quick controls
    fun onToggleMaster(enabled: Boolean)
    fun onUpdateSettings(transform: (AppSettings) -> AppSettings)
    fun onSelectPreset(preset: PerformancePreset)

    // Permissions
    fun onRequestCameraPermission()
    fun onOpenAccessibilitySettings()
    fun onRequestOverlayPermission()
    fun onRequestNotificationPermission()

    // Built-in gesture remapping (updates active profile mapping)
    fun onUpsertProfileMapping(profileId: String, mapping: GestureMapping)
    fun onRemoveProfileMapping(profileId: String, mappingId: String)
    fun onToggleBuiltInGesture(gesture: BuiltInGesture, enabled: Boolean)

    // Custom Gesture Studio
    fun onCreateCustomGesture(name: String, mode: GestureMode, description: String, action: ActionConfig)
    fun onUpdateCustomGesture(definition: CustomGestureDefinition)
    fun onDuplicateCustomGesture(definition: CustomGestureDefinition)
    fun onDeleteCustomGesture(id: String)
    fun onStartRecordingSample(gestureId: String, mode: GestureMode, steps: Int, stepTimeoutMs: Long)
    fun onStopRecordingSample()
    fun onUpdateCustomGestureAction(gestureId: String, action: ActionConfig)

    // Profiles
    fun onCreateProfile(name: String, packages: List<String>)
    fun onUpdateProfile(profile: AppProfile)
    fun onDuplicateProfile(profile: AppProfile)
    fun onDeleteProfile(profileId: String)
    fun onSelectActiveProfile(profileId: String)
    fun onResetStarterProfiles()

    // Backup & data
    fun onExportBackupJson(): String
    fun onImportBackupJson(json: String)
    fun onDeleteAllCustomGestureData()
    fun onClearHistory()

    // Calibration wizard
    fun onOpenCalibrationWizard()
    fun onCloseCalibrationWizard(completed: Boolean)
    fun onDismissBanner()

    // Phase 2 appearance & haptics
    fun onAppIconChanged(variant: AppIconVariant) {}
    fun onHapticsToggled(enabled: Boolean) {}

    // Phase 3 multi-modal tracking, Live Monitor, PiP, & Thermal Guard
    fun onTrackingModeChanged(mode: TrackingMode) {}
    fun onRecenterNeutralPose() {}
    fun onOpenLiveMonitor() {}
    fun onCloseLiveMonitor() {}
    fun onEnterPip() {}
    fun onToggleCameraFacing() {}
    fun onOverlayLayerConfigChanged(config: OverlayLayerConfig) {}
    fun onApplyHandsFreePreset(preset: HandsFreePresetType) {}
    fun onFloatingMonitorToggled(enabled: Boolean) {}
    fun onFloatingMonitorOpacityChanged(opacity: Float) {}
    fun onFloatingMonitorSizeChanged(sizeIndex: Int) {}
    fun onPipAutoEnterToggled(enabled: Boolean) {}
    fun onFaceBlendshapesToggled(enabled: Boolean) {}
    fun onIntentClutchChanged(mode: IntentClutchMode) {}
    fun onThermalGuardToggled(enabled: Boolean) {}
    fun onLowBatteryThresholdChanged(pct: Int) {}
    fun onBlinkRefractoryChanged(ms: Long) {}

    // Phase 4 XGesture integration, Pro Air Cursor, Sleep Guard, Media Session & Replay Debugger
    fun onMediaPlayPause() {}
    fun onMediaSeekBySeconds(seconds: Int) {}
    fun onResumeFromSleepGuard() {}
    fun onTuneThresholdFromReplay() {}
    fun onRefreshReplaySnapshot() {}
    fun onClearReplayBuffer() {}
    fun onOpenUnrestrictedBattery() {}
    fun onOpenAutostartSettings() {}
    fun onOpenNotificationListenerSettings() {}
    fun onOpenRingLauncher() {}
    fun onToggleQuickTools() {}
    fun onSelectCursorSkin(skin: CursorSkin) {}
    fun onToggleOptionalBlur(enabled: Boolean) {}
    fun onToggleSleepGuard(enabled: Boolean) {}
    fun onSetSleepTimeoutMs(ms: Long) {}
    fun onSetAwayTimeoutMs(ms: Long) {}
    fun onToggleAutoHideCursor(enabled: Boolean) {}
    fun onSetMediaSeekStepSeconds(seconds: Int) {}
    fun onToggleCursorTrail(enabled: Boolean) {}
    fun onToggleCursorTrailHighDetail(enabled: Boolean) {}
}
