package com.aeroflow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aeroflow.ui.AeroFlowUiActions
import com.aeroflow.ui.AeroFlowUiState
import com.aeroflow.ui.components.GlassCard
import com.aeroflow.ui.components.LabeledSliderRow
import com.aeroflow.ui.components.LiveSkeletonCanvas
import com.aeroflow.ui.components.MetricBadge
import com.aeroflow.ui.components.SectionHeader
import com.aeroflow.ui.components.StatusPill
import com.aeroflow.ui.theme.LocalAeroGlass

@Composable
fun CalibrationWizardScreen(
    state: AeroFlowUiState,
    actions: AeroFlowUiActions,
    modifier: Modifier = Modifier
) {
    val glass = LocalAeroGlass.current
    var step by remember { mutableIntStateOf(0) }
    var headCalibRunning by remember { mutableStateOf(false) }
    var headCalibProgress by remember { mutableFloatStateOf(0f) }
    val totalSteps = 5

    LaunchedEffect(headCalibRunning) {
        if (headCalibRunning) {
            headCalibProgress = 0f
            val totalMs = 3000L
            val tickMs = 60L
            var elapsed = 0L
            while (elapsed < totalMs) {
                kotlinx.coroutines.delay(tickMs)
                elapsed += tickMs
                headCalibProgress = (elapsed.toFloat() / totalMs).coerceIn(0f, 1f)
            }
            actions.onRecenterNeutralPose()
            headCalibRunning = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Calibration Wizard",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Step ${step + 1} of $totalSteps",
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.subtleText
                )
            }
            TextButton(onClick = { actions.onCloseCalibrationWizard(completed = false) }) {
                Text("Skip")
            }
        }

        LinearProgressIndicator(
            progress = { (step + 1).toFloat() / totalSteps },
            modifier = Modifier.fillMaxWidth()
        )

        when (step) {
            0 -> {
                GlassCard {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = glass.success)
                    Spacer(Modifier.height(8.dp))
                    Text("Welcome to AeroFlow", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "AeroFlow runs 100% on-device with zero cloud APIs. Camera frames are analyzed transiently in RAM to detect hand, head, face, and pose landmarks and trigger local actions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.subtleText
                    )
                }
            }

            1 -> {
                GlassCard {
                    SectionHeader(
                        title = "Permissions",
                        subtitle = "Required for air-gesture control"
                    )
                    Spacer(Modifier.height(10.dp))
                    PermissionRow(
                        title = "Camera",
                        desc = "Detects hand landmarks locally without saving photos or video.",
                        granted = state.permissions.cameraGranted,
                        icon = Icons.Rounded.CameraAlt,
                        onClick = actions::onRequestCameraPermission
                    )
                    Spacer(Modifier.height(8.dp))
                    PermissionRow(
                        title = "Accessibility Service",
                        desc = "Plain-language disclosure: AeroFlow uses Accessibility strictly to dispatch gestures you trigger (scroll, back, home, tap, media). It never reads screen text, passwords, or personal data.",
                        granted = state.permissions.accessibilityEnabled,
                        icon = Icons.Rounded.AccessibilityNew,
                        onClick = actions::onOpenAccessibilitySettings
                    )
                    Spacer(Modifier.height(8.dp))
                    PermissionRow(
                        title = "Overlay",
                        desc = "Displays the compact floating bubble and optional Air Mouse cursor.",
                        granted = state.permissions.overlayGranted,
                        icon = Icons.Rounded.Layers,
                        onClick = actions::onRequestOverlayPermission
                    )
                    Spacer(Modifier.height(8.dp))
                    PermissionRow(
                        title = "Notifications",
                        desc = "Shows a persistent notification while the camera engine is running.",
                        granted = state.permissions.notificationsGranted,
                        icon = Icons.Rounded.Notifications,
                        onClick = actions::onRequestNotificationPermission
                    )
                }
            }

            2 -> {
                GlassCard {
                    SectionHeader(
                        title = "Lighting & Hand Check",
                        subtitle = "Hold your hand clearly in front of the camera"
                    )
                    Spacer(Modifier.height(10.dp))
                    LiveSkeletonCanvas(
                        handFrames = state.handFrames,
                        fps = state.diagnostics.cameraFps,
                        inferenceTimeMs = state.diagnostics.inferenceTimeMs,
                        gestureLabel = state.latestGesture?.identifier?.displayName,
                        confidence = state.latestGesture?.confidence ?: 0f,
                        height = 220.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    val lightingGood = state.currentLuminance >= 0.2f
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricBadge(
                            label = "LUMINANCE",
                            value = "%.0f%%".format(state.currentLuminance * 100f),
                            modifier = Modifier.weight(1f),
                            accent = if (lightingGood) glass.success else glass.warning
                        )
                        MetricBadge(
                            label = "HAND",
                            value = if (state.handFrames.any { it.isValid }) "DETECTED" else "WAITING",
                            modifier = Modifier.weight(1f),
                            accent = if (state.handFrames.any { it.isValid }) glass.success else glass.warning
                        )
                    }
                }
            }

            3 -> {
                GlassCard {
                    SectionHeader(
                        title = "Look Straight — Head Calibration",
                        subtitle = "3-second neutral posture capture for Head & Fusion modes"
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Keep your face centered with good front lighting and look straight at the screen while the bar fills.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.subtleText
                    )
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { if (state.diagnostics.headCalibrated && !headCalibRunning) 1f else headCalibProgress },
                        modifier = Modifier.fillMaxWidth(),
                        color = if (state.diagnostics.headCalibrated) glass.success else glass.ambientBlue
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        enabled = !headCalibRunning,
                        onClick = { headCalibRunning = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            when {
                                headCalibRunning -> "Hold Still… ${(headCalibProgress * 100).toInt()}%"
                                state.diagnostics.headCalibrated -> "Re-run 3s Calibration"
                                else -> "Start 3s Head Calibration"
                            }
                        )
                    }
                }
            }

            4 -> {
                GlassCard {
                    SectionHeader(
                        title = "Sensitivity & Quick Test",
                        subtitle = "Fine-tune responsiveness and finish setup"
                    )
                    Spacer(Modifier.height(10.dp))
                    LabeledSliderRow(
                        title = "Global Sensitivity",
                        valueText = "%.2fx".format(state.settings.globalSensitivity),
                        value = state.settings.globalSensitivity,
                        valueRange = 0.5f..2.0f,
                        onValueChange = { v ->
                            actions.onUpdateSettings { it.copy(globalSensitivity = v) }
                        }
                    )
                    LabeledSliderRow(
                        title = "Confidence Threshold",
                        valueText = "${(state.settings.minConfidenceThreshold * 100).toInt()}%",
                        value = state.settings.minConfidenceThreshold,
                        valueRange = 0.45f..0.95f,
                        onValueChange = { v ->
                            actions.onUpdateSettings { it.copy(minConfidenceThreshold = v) }
                        }
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = glass.success)
                        Text(
                            text = "Last detected: ${state.latestGesture?.identifier?.displayName ?: "Try waving or pinching"}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (step > 0) {
                OutlinedButton(
                    onClick = { step-- },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Back")
                }
            }
            Button(
                onClick = {
                    if (step < totalSteps - 1) step++
                    else actions.onCloseCalibrationWizard(completed = true)
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (step < totalSteps - 1) "Next" else "Finish Setup")
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    desc: String,
    granted: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val glass = LocalAeroGlass.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            StatusPill(
                label = if (granted) "Granted" else "Grant",
                active = granted,
                onClick = onClick
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(desc, style = MaterialTheme.typography.bodyMedium, color = glass.subtleText)
    }
}
