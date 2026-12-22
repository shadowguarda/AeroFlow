package com.aeroflow.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeroflow.ui.screens.CalibrationWizardScreen
import com.aeroflow.ui.screens.CustomStudioScreen
import com.aeroflow.ui.screens.GesturesScreen
import com.aeroflow.ui.screens.HomeScreen
import com.aeroflow.ui.screens.LiveMonitorFullscreenScreen
import com.aeroflow.ui.screens.ProfilesScreen
import com.aeroflow.ui.screens.SettingsScreen
import com.aeroflow.ui.theme.AeroFlowTheme
import com.aeroflow.ui.theme.LocalAeroGlass

@Composable
fun AeroFlowRoot(
    state: AeroFlowUiState,
    actions: AeroFlowUiActions,
    modifier: Modifier = Modifier
) {
    AeroFlowTheme(
        themeMode = state.settings.themeMode,
        accentColor = state.settings.accentColor,
        optionalBlurEnabled = state.settings.optionalBlurEnabled
    ) {
        val glass = LocalAeroGlass.current
        var currentTab by remember { mutableStateOf(AeroFlowTab.HOME) }
        var exportJsonText by remember { mutableStateOf<String?>(null) }
        var showImportDialog by remember { mutableStateOf(false) }
        val snackbarHostState = remember { SnackbarHostState() }
        val clipboard = LocalClipboardManager.current

        LaunchedEffect(state.statusBannerMessage) {
            val msg = state.statusBannerMessage ?: return@LaunchedEffect
            snackbarHostState.showSnackbar(msg)
            actions.onDismissBanner()
        }

        // Smooth top-level mode switching: Fullscreen Live Monitor / Calibration Wizard / Main Tabs
        val topLevelMode = when {
            state.isLiveMonitorFullscreen -> 1
            state.showCalibrationWizard -> 2
            else -> 0
        }

        AnimatedContent(
            targetState = topLevelMode,
            transitionSpec = {
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.96f, animationSpec = tween(260, easing = FastOutSlowInEasing)))
                    .togetherWith(
                        fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                            scaleOut(targetScale = 0.97f, animationSpec = tween(180, easing = FastOutSlowInEasing))
                    )
            },
            label = "top_level_mode"
        ) { mode ->
            when (mode) {
                1 -> LiveMonitorFullscreenScreen(
                    state = state,
                    actions = actions,
                    modifier = modifier
                )

                2 -> Scaffold(
                    modifier = modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    containerColor = glass.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { padding ->
                    CalibrationWizardScreen(
                        state = state,
                        actions = actions,
                        modifier = Modifier.padding(padding)
                    )
                }

                else -> Scaffold(
                    modifier = modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                    containerColor = glass.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        FloatingGlassNavBar(
                            currentTab = currentTab,
                            onSelectTab = { currentTab = it }
                        )
                    }
                ) { padding ->
                    // Buttery-smooth directional shared-axis transition between tabs
                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = {
                            val movingRight = targetState.ordinal > initialState.ordinal
                            val enterOffset: (Int) -> Int = { full ->
                                if (movingRight) full / 6 else -full / 6
                            }
                            val exitOffset: (Int) -> Int = { full ->
                                if (movingRight) -full / 8 else full / 8
                            }
                            (slideInHorizontally(
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                                initialOffsetX = enterOffset
                            ) + fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                scaleIn(
                                    initialScale = 0.975f,
                                    animationSpec = tween(260, easing = FastOutSlowInEasing)
                                ))
                                .togetherWith(
                                    slideOutHorizontally(
                                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                                        targetOffsetX = exitOffset
                                    ) + fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                                        scaleOut(
                                            targetScale = 0.985f,
                                            animationSpec = tween(180, easing = FastOutSlowInEasing)
                                        )
                                )
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding),
                        label = "tab_transition"
                    ) { tab ->
                        when (tab) {
                            AeroFlowTab.HOME -> HomeScreen(
                                state = state,
                                actions = actions,
                                onNavigateToProfiles = { currentTab = AeroFlowTab.PROFILES }
                            )
                            AeroFlowTab.GESTURES -> GesturesScreen(
                                state = state,
                                actions = actions
                            )
                            AeroFlowTab.STUDIO -> CustomStudioScreen(
                                state = state,
                                actions = actions,
                                onRequestExport = { exportJsonText = actions.onExportBackupJson() },
                                onRequestImport = { showImportDialog = true }
                            )
                            AeroFlowTab.PROFILES -> ProfilesScreen(
                                state = state,
                                actions = actions,
                                onRequestExport = { exportJsonText = actions.onExportBackupJson() },
                                onRequestImport = { showImportDialog = true }
                            )
                            AeroFlowTab.SETTINGS -> SettingsScreen(
                                state = state,
                                actions = actions,
                                onRequestExport = { exportJsonText = actions.onExportBackupJson() },
                                onRequestImport = { showImportDialog = true }
                            )
                        }
                    }
                }
            }
        }

        exportJsonText?.let { json ->
            AlertDialog(
                onDismissRequest = { exportJsonText = null },
                title = { Text("Export Backup JSON") },
                text = {
                    OutlinedTextField(
                        value = json,
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 320.dp)
                    )
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(json))
                            exportJsonText = null
                        }
                    ) { Text("Copy") }
                },
                confirmButton = {
                    TextButton(onClick = { exportJsonText = null }) { Text("Close") }
                }
            )
        }

        if (showImportDialog) {
            var inputJson by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showImportDialog = false },
                title = { Text("Import Backup JSON") },
                text = {
                    OutlinedTextField(
                        value = inputJson,
                        onValueChange = { inputJson = it },
                        placeholder = { Text("Paste AeroFlow backup JSON…") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 320.dp)
                    )
                },
                dismissButton = {
                    TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
                },
                confirmButton = {
                    TextButton(
                        enabled = inputJson.isNotBlank(),
                        onClick = {
                            actions.onImportBackupJson(inputJson)
                            showImportDialog = false
                        }
                    ) { Text("Import") }
                }
            )
        }
    }
}

/**
 * Floating AMOLED Liquid Glass pill navigation bar with edge-to-edge safe insets,
 * animated pill highlight, and spring-bounce icon scale.
 */
@Composable
private fun FloatingGlassNavBar(
    currentTab: AeroFlowTab,
    onSelectTab: (AeroFlowTab) -> Unit
) {
    val glass = LocalAeroGlass.current
    val pillShape = RoundedCornerShape(28.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(pillShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            glass.floatingBarBackground,
                            glass.cardBottom.copy(alpha = 0.96f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(glass.cardHighlightTop, glass.cardBorder)
                    ),
                    shape = pillShape
                )
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AeroFlowTab.entries.forEach { tab ->
                val selected = currentTab == tab
                val icon: ImageVector = when (tab) {
                    AeroFlowTab.HOME -> Icons.Rounded.Home
                    AeroFlowTab.GESTURES -> Icons.Rounded.Gesture
                    AeroFlowTab.STUDIO -> Icons.Rounded.AutoFixHigh
                    AeroFlowTab.PROFILES -> Icons.Rounded.Apps
                    AeroFlowTab.SETTINGS -> Icons.Rounded.Settings
                }
                val itemScale by animateFloatAsState(
                    targetValue = if (selected) 1.08f else 0.94f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "nav_scale_${tab.name}"
                )
                val pillColor by animateColorAsState(
                    targetValue = if (selected) {
                        glass.ambientBlue.copy(alpha = 0.22f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                    label = "nav_pill_${tab.name}"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        glass.subtleText
                    },
                    animationSpec = tween(180),
                    label = "nav_fg_${tab.name}"
                )
                val interactionSource = remember { MutableInteractionSource() }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(pillColor)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelectTab(tab) }
                        )
                        .padding(vertical = 8.dp)
                        .graphicsLayer {
                            scaleX = itemScale
                            scaleY = itemScale
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tab.label,
                        tint = if (selected) glass.ambientBlue else contentColor,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = tab.label,
                        color = contentColor,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
