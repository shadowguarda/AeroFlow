package com.aeroflow.app

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.AppIconVariant
import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.GestureMapping
import com.aeroflow.core.model.GestureMode
import com.aeroflow.core.model.IntentClutchMode
import com.aeroflow.core.model.LiveMonitorScaleMode
import com.aeroflow.core.model.OverlayLayerConfig
import com.aeroflow.core.model.PerformancePreset
import com.aeroflow.core.model.TrackingMode
import com.aeroflow.ui.AeroFlowRoot
import com.aeroflow.ui.AeroFlowUiActions
import com.aeroflow.ui.HandsFreePresetType

/**
 * Main entry-point Activity hosting [AeroFlowRoot] wired directly to [MainViewModel],
 * real Android runtime permission launchers, native Picture-in-Picture (PiP), and
 * the single shared CameraX [PreviewView] slot.
 */
class MainActivity : ComponentActivity() {

    private val container: AeroFlowContainer by lazy {
        (application as AeroFlowApplication).container
    }

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory(container)
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (!granted) {
            viewModel.showBanner("Camera permission is required for on-device hand tracking.")
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshPermissions()
    }

    private val uiActions: AeroFlowUiActions = object : AeroFlowUiActions {
        override fun onToggleMaster(enabled: Boolean) = viewModel.toggleMaster(enabled)
        override fun onUpdateSettings(transform: (AppSettings) -> AppSettings) =
            viewModel.updateSettings(transform)

        override fun onSelectPreset(preset: PerformancePreset) = viewModel.selectPreset(preset)

        override fun onRequestCameraPermission() {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }

        override fun onOpenAccessibilitySettings() {
            runCatching {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }.onFailure {
                viewModel.showBanner("Unable to open Accessibility settings.")
            }
        }

        override fun onRequestOverlayPermission() {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            runCatching {
                startActivity(intent)
            }.onFailure {
                viewModel.showBanner("Unable to open Overlay permission settings.")
            }
        }

        override fun onRequestNotificationPermission() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.refreshPermissions()
            }
        }

        override fun onUpsertProfileMapping(profileId: String, mapping: GestureMapping) =
            viewModel.upsertProfileMapping(profileId, mapping)

        override fun onRemoveProfileMapping(profileId: String, mappingId: String) =
            viewModel.removeProfileMapping(profileId, mappingId)

        override fun onToggleBuiltInGesture(gesture: BuiltInGesture, enabled: Boolean) =
            viewModel.toggleBuiltInGesture(gesture, enabled)

        override fun onCreateCustomGesture(
            name: String,
            mode: GestureMode,
            description: String,
            action: ActionConfig
        ) = viewModel.createCustomGesture(name, mode, description, action)

        override fun onUpdateCustomGesture(definition: CustomGestureDefinition) =
            viewModel.updateCustomGesture(definition)

        override fun onDuplicateCustomGesture(definition: CustomGestureDefinition) =
            viewModel.duplicateCustomGesture(definition)

        override fun onDeleteCustomGesture(id: String) = viewModel.deleteCustomGesture(id)

        override fun onStartRecordingSample(
            gestureId: String,
            mode: GestureMode,
            steps: Int,
            stepTimeoutMs: Long
        ) = viewModel.startRecordingSample(gestureId, mode, steps, stepTimeoutMs)

        override fun onStopRecordingSample() = viewModel.stopRecordingSample()

        override fun onUpdateCustomGestureAction(gestureId: String, action: ActionConfig) =
            viewModel.updateCustomGestureAction(gestureId, action)

        override fun onCreateProfile(name: String, packages: List<String>) =
            viewModel.createProfile(name, packages)

        override fun onUpdateProfile(profile: AppProfile) = viewModel.updateProfile(profile)

        override fun onDuplicateProfile(profile: AppProfile) = viewModel.duplicateProfile(profile)

        override fun onDeleteProfile(profileId: String) = viewModel.deleteProfile(profileId)

        override fun onSelectActiveProfile(profileId: String) =
            viewModel.selectActiveProfile(profileId)

        override fun onResetStarterProfiles() = viewModel.resetStarterProfiles()

        override fun onExportBackupJson(): String = viewModel.exportBackupJson()

        override fun onImportBackupJson(json: String) = viewModel.importBackupJson(json)

        override fun onDeleteAllCustomGestureData() = viewModel.deleteAllCustomGestureData()

        override fun onClearHistory() = viewModel.clearHistory()

        override fun onOpenCalibrationWizard() = viewModel.openCalibrationWizard()

        override fun onCloseCalibrationWizard(completed: Boolean) =
            viewModel.closeCalibrationWizard(completed)

        override fun onDismissBanner() = viewModel.dismissBanner()

        // Phase 2
        override fun onAppIconChanged(variant: AppIconVariant) =
            viewModel.setAppIconVariant(variant)

        override fun onHapticsToggled(enabled: Boolean) = viewModel.setHapticsEnabled(enabled)

        // Phase 3
        override fun onTrackingModeChanged(mode: TrackingMode) = viewModel.setTrackingMode(mode)
        override fun onRecenterNeutralPose() = viewModel.recenterNeutralPose()
        override fun onOpenLiveMonitor() = viewModel.setLiveMonitorFullscreen(true)
        override fun onCloseLiveMonitor() = viewModel.setLiveMonitorFullscreen(false)
        override fun onEnterPip() = enterPipMode()
        override fun onToggleCameraFacing() = viewModel.toggleCameraFacing()
        override fun onOverlayLayerConfigChanged(config: OverlayLayerConfig) =
            viewModel.updateOverlayLayerConfig(config)

        override fun onApplyHandsFreePreset(preset: HandsFreePresetType) =
            viewModel.applyHandsFreePreset(preset)

        override fun onFloatingMonitorToggled(enabled: Boolean) =
            viewModel.setFloatingMonitorEnabled(enabled)

        override fun onFloatingMonitorOpacityChanged(opacity: Float) =
            viewModel.setFloatingMonitorOpacity(opacity)

        override fun onFloatingMonitorSizeChanged(sizeIndex: Int) =
            viewModel.setFloatingMonitorSize(sizeIndex)

        override fun onPipAutoEnterToggled(enabled: Boolean) =
            viewModel.setPipAutoEnterEnabled(enabled)

        override fun onFaceBlendshapesToggled(enabled: Boolean) =
            viewModel.setFaceBlendshapesEnabled(enabled)

        override fun onIntentClutchChanged(mode: IntentClutchMode) =
            viewModel.setIntentClutchMode(mode)

        override fun onThermalGuardToggled(enabled: Boolean) =
            viewModel.setThermalGuardEnabled(enabled)

        override fun onLowBatteryThresholdChanged(pct: Int) =
            viewModel.setLowBatteryThresholdPct(pct)

        override fun onBlinkRefractoryChanged(ms: Long) = viewModel.setBlinkMinRefractoryMs(ms)

        // Phase 4
        override fun onMediaPlayPause() = viewModel.mediaPlayPause()
        override fun onMediaSeekBySeconds(seconds: Int) = viewModel.mediaSeekBySeconds(seconds)
        override fun onResumeFromSleepGuard() = viewModel.resumeFromSleepGuard()
        override fun onTuneThresholdFromReplay() = viewModel.tuneThresholdFromReplay()
        override fun onRefreshReplaySnapshot() = viewModel.refreshReplaySnapshot()
        override fun onClearReplayBuffer() = viewModel.clearReplayBuffer()
        override fun onOpenUnrestrictedBattery() = viewModel.openUnrestrictedBattery()
        override fun onOpenAutostartSettings() = viewModel.openAutostartSettings()
        override fun onOpenNotificationListenerSettings() = viewModel.openNotificationListenerSettings()
        override fun onOpenRingLauncher() = viewModel.openRingLauncher()
        override fun onToggleQuickTools() = viewModel.toggleQuickTools()
        override fun onSelectCursorSkin(skin: com.aeroflow.core.model.CursorSkin) = viewModel.selectCursorSkin(skin)
        override fun onToggleOptionalBlur(enabled: Boolean) = viewModel.setOptionalBlurEnabled(enabled)
        override fun onToggleSleepGuard(enabled: Boolean) = viewModel.setSleepGuardEnabled(enabled)
        override fun onSetSleepTimeoutMs(ms: Long) = viewModel.setSleepTimeoutMs(ms)
        override fun onSetAwayTimeoutMs(ms: Long) = viewModel.setAwayTimeoutMs(ms)
        override fun onToggleAutoHideCursor(enabled: Boolean) = viewModel.setAutoHideCursorEnabled(enabled)
        override fun onSetMediaSeekStepSeconds(seconds: Int) = viewModel.setMediaSeekStepSeconds(seconds)
        override fun onToggleCursorTrail(enabled: Boolean) = viewModel.setCursorTrailEnabled(enabled)
        override fun onToggleCursorTrailHighDetail(enabled: Boolean) = viewModel.setCursorTrailHighDetail(enabled)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntentExtras(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val scaleMode = state.settings.liveMonitorOverlayConfig.scaleMode

            val previewSlot = remember(scaleMode) {
                @androidx.compose.runtime.Composable {
                    val context = LocalContext.current
                    val previewView = remember(context) {
                        PreviewView(context).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        }
                    }
                    previewView.scaleType = when (scaleMode) {
                        LiveMonitorScaleMode.FIT -> PreviewView.ScaleType.FIT_CENTER
                        LiveMonitorScaleMode.FILL -> PreviewView.ScaleType.FILL_CENTER
                    }

                    DisposableEffect(previewView) {
                        container.attachPreviewSurface(previewView.surfaceProvider)
                        onDispose {
                            container.detachPreviewSurface()
                        }
                    }

                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            AeroFlowRoot(
                state = state.copy(cameraPreviewSlot = previewSlot),
                actions = uiActions
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentExtras(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = viewModel.uiState.value
        if (state.isLiveMonitorFullscreen &&
            state.settings.pipAutoEnterEnabled &&
            container.cameraTracker.isRunning.value
        ) {
            enterPipMode()
        }
    }

    private fun handleIntentExtras(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_LIVE_MONITOR, false) == true) {
            viewModel.setLiveMonitorFullscreen(true)
        }
    }

    private fun enterPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(9, 16))
                .build()
            runCatching {
                enterPictureInPictureMode(params)
            }.onFailure {
                viewModel.showBanner("Picture-in-Picture is unavailable on this device.")
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_LIVE_MONITOR = "com.aeroflow.app.extra.OPEN_LIVE_MONITOR"
    }
}
