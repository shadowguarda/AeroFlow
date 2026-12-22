package com.aeroflow.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aeroflow.core.model.LiveMonitorScaleMode
import com.aeroflow.core.model.TrackingMode
import com.aeroflow.ui.AeroFlowUiActions
import com.aeroflow.ui.AeroFlowUiState
import com.aeroflow.ui.components.GlassCard
import com.aeroflow.ui.components.MultiModalOverlayCanvas
import com.aeroflow.ui.components.SectionHeader
import com.aeroflow.ui.theme.LocalAeroGlass
import kotlinx.coroutines.delay

/**
 * Embedded live multi-modal monitor card shown inside HomeScreen.
 */
@Composable
fun EmbeddedLiveMonitorCard(
    state: AeroFlowUiState,
    actions: AeroFlowUiActions,
    modifier: Modifier = Modifier,
    height: Dp = 200.dp
) {
    val glass = LocalAeroGlass.current
    val overlayCfg = state.settings.liveMonitorOverlayConfig
    GlassCard(modifier = modifier) {
        SectionHeader(
            title = "Live Monitor • ${state.settings.trackingMode.displayName}",
            subtitle = state.latestGesture?.let {
                "Last: ${it.identifier.displayName} (${(it.confidence * 100).toInt()}%)"
            } ?: "Shared single-stream camera preview",
            trailing = {
                IconButton(onClick = actions::onOpenLiveMonitor) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = "Expand Live Monitor",
                        tint = glass.ambientBlue
                    )
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF04050A))
                .border(1.dp, glass.cardBorder, RoundedCornerShape(16.dp))
                .clickable(onClick = actions::onOpenLiveMonitor)
        ) {
            state.cameraPreviewSlot?.invoke()
            MultiModalOverlayCanvas(
                trackingMode = state.settings.trackingMode,
                overlayConfig = overlayCfg,
                handFrames = state.handFrames,
                headPose = state.headPoseState,
                blendshapes = state.faceBlendshapeState,
                poseFrame = state.poseFrame,
                fingertipTrail = state.fingertipTrail,
                pinchDistanceRatio = state.pinchDistanceRatio,
                hysteresisState = state.hysteresisState,
                diagnostics = state.diagnostics
            )
        }
    }
}

/**
 * Immersive YouTube-style fullscreen Live Monitor with auto-hiding HUD controls,
 * Fit/Fill toggle, Mirror toggle, overlay layer chips, tracker switcher, recenter, and PiP.
 */
@Composable
fun LiveMonitorFullscreenScreen(
    state: AeroFlowUiState,
    actions: AeroFlowUiActions,
    modifier: Modifier = Modifier
) {
    val glass = LocalAeroGlass.current
    val overlayCfg = state.settings.liveMonitorOverlayConfig
    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(controlsVisible, interactionTick) {
        if (controlsVisible) {
            delay(3000L)
            controlsVisible = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                controlsVisible = !controlsVisible
                interactionTick++
            }
    ) {
        // Shared CameraX preview slot
        state.cameraPreviewSlot?.invoke()

        // Multi-modal live overlay canvas
        MultiModalOverlayCanvas(
            trackingMode = state.settings.trackingMode,
            overlayConfig = overlayCfg,
            handFrames = state.handFrames,
            headPose = state.headPoseState,
            blendshapes = state.faceBlendshapeState,
            poseFrame = state.poseFrame,
            fingertipTrail = state.fingertipTrail,
            pinchDistanceRatio = state.pinchDistanceRatio,
            hysteresisState = state.hysteresisState,
            diagnostics = state.diagnostics,
            modifier = Modifier.fillMaxSize()
        )

        // Auto-hiding HUD controls
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x44000000))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(14.dp)
            ) {
                // Top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Live Monitor",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = "${state.settings.trackingMode.displayName} • ${if (overlayCfg.scaleMode == LiveMonitorScaleMode.FIT) "Fit" else "Fill"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        HudIconButton(
                            icon = Icons.Rounded.FitScreen,
                            contentDescription = "Toggle Fit/Fill",
                            onClick = {
                                interactionTick++
                                val next = if (overlayCfg.scaleMode == LiveMonitorScaleMode.FIT) {
                                    LiveMonitorScaleMode.FILL
                                } else {
                                    LiveMonitorScaleMode.FIT
                                }
                                actions.onOverlayLayerConfigChanged(overlayCfg.copy(scaleMode = next))
                            }
                        )
                        HudIconButton(
                            icon = Icons.Rounded.Flip,
                            contentDescription = "Mirror preview",
                            onClick = {
                                interactionTick++
                                actions.onOverlayLayerConfigChanged(overlayCfg.copy(mirrorPreview = !overlayCfg.mirrorPreview))
                            }
                        )
                        HudIconButton(
                            icon = Icons.Rounded.PictureInPictureAlt,
                            contentDescription = "Enter Picture-in-Picture",
                            onClick = actions::onEnterPip
                        )
                        HudIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = "Close Fullscreen",
                            onClick = actions::onCloseLiveMonitor
                        )
                    }
                }

                // Bottom controls: Overlay Layer Chips + Quick Controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val rawOnly = !overlayCfg.showSkeletonOrMesh && !overlayCfg.showHeadGizmo && !overlayCfg.showPinchAndTrails && !overlayCfg.showFpsHud
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = rawOnly,
                            onClick = {
                                interactionTick++
                                actions.onOverlayLayerConfigChanged(
                                    overlayCfg.copy(
                                        showSkeletonOrMesh = false,
                                        showHeadGizmo = false,
                                        showPinchAndTrails = false,
                                        showFpsHud = false
                                    )
                                )
                            },
                            label = { Text("Raw Only") }
                        )
                        FilterChip(
                            selected = overlayCfg.showSkeletonOrMesh,
                            onClick = {
                                interactionTick++
                                actions.onOverlayLayerConfigChanged(
                                    overlayCfg.copy(showSkeletonOrMesh = !overlayCfg.showSkeletonOrMesh)
                                )
                            },
                            label = { Text("Skeleton & Mesh") }
                        )
                        FilterChip(
                            selected = overlayCfg.showHeadGizmo,
                            onClick = {
                                interactionTick++
                                actions.onOverlayLayerConfigChanged(
                                    overlayCfg.copy(showHeadGizmo = !overlayCfg.showHeadGizmo)
                                )
                            },
                            label = { Text("Head Gizmo") }
                        )
                        FilterChip(
                            selected = overlayCfg.showPinchAndTrails,
                            onClick = {
                                interactionTick++
                                actions.onOverlayLayerConfigChanged(
                                    overlayCfg.copy(showPinchAndTrails = !overlayCfg.showPinchAndTrails)
                                )
                            },
                            label = { Text("Pinch & Trails") }
                        )
                        FilterChip(
                            selected = overlayCfg.showFpsHud,
                            onClick = {
                                interactionTick++
                                actions.onOverlayLayerConfigChanged(
                                    overlayCfg.copy(showFpsHud = !overlayCfg.showFpsHud)
                                )
                            },
                            label = { Text("FPS HUD") }
                        )
                    }

                    // Tracker Mode Pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TrackingMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.settings.trackingMode == mode,
                                onClick = {
                                    interactionTick++
                                    actions.onTrackingModeChanged(mode)
                                },
                                label = { Text("${mode.shortCode} • ${mode.displayName.substringBefore(" ")}") }
                            )
                        }
                    }

                    // Quick Action Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xCC0B0B12))
                            .border(1.dp, glass.cardHighlightTop, RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HudIconButton(
                            icon = if (state.settings.masterEnabled) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause Engine",
                            onClick = {
                                interactionTick++
                                actions.onToggleMaster(!state.settings.masterEnabled)
                            }
                        )
                        HudIconButton(
                            icon = Icons.Rounded.Cameraswitch,
                            contentDescription = "Flip Camera",
                            onClick = {
                                interactionTick++
                                actions.onToggleCameraFacing()
                            }
                        )
                        HudIconButton(
                            icon = Icons.Rounded.CenterFocusStrong,
                            contentDescription = "Recenter Neutral Pose",
                            onClick = {
                                interactionTick++
                                actions.onRecenterNeutralPose()
                            }
                        )
                        HudIconButton(
                            icon = Icons.Rounded.PictureInPictureAlt,
                            contentDescription = "Picture-in-Picture",
                            onClick = actions::onEnterPip
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HudIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color(0x66000000))
            .border(1.dp, Color(0x33FFFFFF), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
    }
}
