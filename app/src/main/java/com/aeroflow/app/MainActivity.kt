package com.aeroflow.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.GestureMapping
import com.aeroflow.core.model.GestureMode
import com.aeroflow.core.model.PerformancePreset
import com.aeroflow.ui.AeroFlowRoot
import com.aeroflow.ui.AeroFlowUiActions

/**
 * Main entry-point Activity hosting [AeroFlowRoot] wired directly to [MainViewModel],
 * real Android runtime permission launchers, and system settings intents.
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

        override fun onAppIconChanged(variant: com.aeroflow.core.model.AppIconVariant) =
            viewModel.setAppIconVariant(variant)

        override fun onHapticsToggled(enabled: Boolean) = viewModel.setHapticsEnabled(enabled)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            AeroFlowRoot(
                state = state,
                actions = uiActions
            )
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
    }
}
