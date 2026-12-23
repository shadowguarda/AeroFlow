package com.aeroflow.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import com.aeroflow.core.model.AnimationIntensity
import com.aeroflow.ui.screens.CalibrationWizardScreen
import com.aeroflow.ui.screens.CustomStudioScreen
import com.aeroflow.ui.screens.GesturesScreen
import com.aeroflow.ui.screens.HomeScreen
import com.aeroflow.ui.screens.LiveMonitorFullscreenScreen
import com.aeroflow.ui.screens.ProfilesScreen
import com.aeroflow.ui.screens.SettingsScreen
import com.aeroflow.ui.theme.AeroFlowTheme
import com.aeroflow.ui.theme.AeroThemeTokens
import com.aeroflow.ui.theme.LocalAeroThemeTokens
import com.aeroflow.ui.theme.NavChromeStyle
import com.aeroflow.ui.theme.aeroThemeBackdrop
import com.aeroflow.ui.theme.liquidGlassSurface

@Composable
fun AeroFlowRoot(
    state: AeroFlowUiState,
    actions: AeroFlowUiActions,
    modifier: Modifier = Modifier
) {
    AeroFlowTheme(
        themeMode = state.settings.themeMode,
        accentColor = state.settings.accentColor,
        optionalBlurEnabled = state.settings.optionalBlurEnabled,
        uiThemeId = state.settings.uiThemeId,
        cyberVariant = state.settings.cyberTelemetryVariant,
        animationIntensity = state.settings.animationIntensity,
        glassQuality = state.settings.glassQuality,
        accentOverrideEnabled = state.settings.themeAccentOverrideEnabled
    ) {
        val tokens = LocalAeroThemeTokens.current
        val motionScale = tokens.animationIntensity.scaleFactor
        val isReducedMotion = tokens.animationIntensity == AnimationIntensity.REDUCED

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

        val topLevelMode = when {
            state.isLiveMonitorFullscreen -> 1
            state.showCalibrationWizard -> 2
            else -> 0
        }

        AnimatedContent(
            targetState = topLevelMode,
            transitionSpec = {
                if (isReducedMotion) {
                    fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                } else {
                    val dur = (240 * motionScale).toInt().coerceAtLeast(120)
                    (fadeIn(tween(dur, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.96f, animationSpec = tween(dur, easing = FastOutSlowInEasing)))
                        .togetherWith(
                            fadeOut(tween((dur * 0.75f).toInt(), easing = FastOutSlowInEasing)) +
                                scaleOut(targetScale = 0.97f, animationSpec = tween((dur * 0.75f).toInt()))
                        )
                }
            },
            label = "topLevelModeTransition"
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
                        .aeroThemeBackdrop(tokens)
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { padding ->
                    CalibrationWizardScreen(
                        state = state,
                        actions = actions,
                        modifier = Modifier.padding(padding)
                    )
                }

                else -> {
                    val tabContent: @Composable (Modifier) -> Unit = { contentMod ->
                        // Directional shared-axis transition rendering strictly from lambda targetState
                        AnimatedContent(
                            targetState = currentTab,
                            transitionSpec = {
                                if (isReducedMotion) {
                                    fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                                } else {
                                    val movingRight = targetState.ordinal > initialState.ordinal
                                    val dur = (200 * motionScale).toInt().coerceAtLeast(100)
                                    (slideInHorizontally(
                                        animationSpec = tween(dur, easing = FastOutSlowInEasing),
                                        initialOffsetX = { full -> if (movingRight) full / 10 else -full / 10 }
                                    ) + fadeIn(tween(dur, easing = FastOutSlowInEasing)))
                                        .togetherWith(
                                            slideOutHorizontally(
                                                animationSpec = tween((dur * 0.75f).toInt(), easing = FastOutSlowInEasing),
                                                targetOffsetX = { full -> if (movingRight) -full / 14 else full / 14 }
                                            ) + fadeOut(tween((dur * 0.55f).toInt()))
                                        )
                                }
                            },
                            modifier = contentMod,
                            label = "activeTabTransition"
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

                    if (tokens.navChromeStyle == NavChromeStyle.LEFT_RAIL) {
                        // Obsidian Rail: pure black left icon rail + rounded atmospheric viewport
                        Row(
                            modifier = modifier
                                .fillMaxSize()
                                .background(Color.Black)
                                .statusBarsPadding()
                                .navigationBarsPadding()
                        ) {
                            ObsidianLeftRail(
                                currentTab = currentTab,
                                tokens = tokens,
                                onSelectTab = { currentTab = it }
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(end = 6.dp, top = 6.dp, bottom = 6.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .aeroThemeBackdrop(tokens)
                            ) {
                                tabContent(Modifier.fillMaxSize())
                                SnackbarHost(
                                    hostState = snackbarHostState,
                                    modifier = Modifier.align(Alignment.BottomCenter)
                                )
                            }
                        }
                    } else {
                        Scaffold(
                            modifier = modifier
                                .fillMaxSize()
                                .aeroThemeBackdrop(tokens)
                                .statusBarsPadding(),
                            containerColor = Color.Transparent,
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            bottomBar = {
                                ThemeBottomNavBar(
                                    currentTab = currentTab,
                                    tokens = tokens,
                                    onSelectTab = { currentTab = it },
                                    onCenterAction = { actions.onToggleQuickTools() }
                                )
                            }
                        ) { padding ->
                            tabContent(
                                Modifier
                                    .fillMaxSize()
                                    .padding(padding)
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

private fun iconForTab(tab: AeroFlowTab): ImageVector = when (tab) {
    AeroFlowTab.HOME -> Icons.Rounded.Home
    AeroFlowTab.GESTURES -> Icons.Rounded.Gesture
    AeroFlowTab.STUDIO -> Icons.Rounded.AutoFixHigh
    AeroFlowTab.PROFILES -> Icons.Rounded.Apps
    AeroFlowTab.SETTINGS -> Icons.Rounded.Settings
}

/**
 * Slim pure-black vertical icon rail for Obsidian Rail with white active pill
 * and iridescent orb anchored at the bottom.
 */
@Composable
private fun ObsidianLeftRail(
    currentTab: AeroFlowTab,
    tokens: AeroThemeTokens,
    onSelectTab: (AeroFlowTab) -> Unit
) {
    val reduced = tokens.animationIntensity == AnimationIntensity.REDUCED
    Column(
        modifier = Modifier
            .width(56.dp)
            .fillMaxHeight()
            .background(Color.Black)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AeroFlowTab.entries.forEach { tab ->
                val selected = currentTab == tab
                val transition = updateTransition(targetState = selected, label = "railTab_${tab.name}")
                val scale by transition.animateFloat(
                    transitionSpec = {
                        if (reduced) spring(stiffness = 10_000f) else spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    },
                    label = "railScale_${tab.name}"
                ) { if (it) 1.08f else 0.94f }
                val bgColor by transition.animateColor(
                    transitionSpec = { tween(if (reduced) 0 else 180) },
                    label = "railBg_${tab.name}"
                ) { if (it) Color.White else Color.Transparent }
                val fgColor by transition.animateColor(
                    transitionSpec = { tween(if (reduced) 0 else 180) },
                    label = "railFg_${tab.name}"
                ) { if (it) Color.Black else Color(0xFFB5C7CC) }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(CircleShape)
                        .background(bgColor)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelectTab(tab) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = iconForTab(tab),
                        contentDescription = tab.label,
                        tint = fgColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Subtle iridescent orb at bottom of rail
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(
                    Brush.sweepGradient(
                        listOf(
                            Color(0xFFEC4899),
                            Color(0xFF8B5CF6),
                            Color(0xFF38BDF8),
                            Color(0xFF10B981),
                            Color(0xFFEC4899)
                        )
                    )
                )
        )
    }
}

/**
 * Theme-aware bottom navigation chrome supporting:
 * - FLOATING_PILL (Botanical Glass, Tactile Clay, Solar Minimal, AMOLED Glass)
 * - CENTER_ACTION_PILL (Frosted Bento — highlighted circular `+` action button)
 * - HUD_HAIRLINE (Cyber Telemetry — sharp monospace hairline bar)
 * - PAPER_BAR (Bauhaus Paper — warm ink-outlined flat bar)
 */
@Composable
private fun ThemeBottomNavBar(
    currentTab: AeroFlowTab,
    tokens: AeroThemeTokens,
    onSelectTab: (AeroFlowTab) -> Unit,
    onCenterAction: () -> Unit
) {
    val isFloating = tokens.navChromeStyle == NavChromeStyle.FLOATING_PILL ||
        tokens.navChromeStyle == NavChromeStyle.CENTER_ACTION_PILL
    val shape = RoundedCornerShape(if (isFloating) tokens.pillCornerDp else 0.dp)
    val outerPaddingMod = if (isFloating) {
        Modifier
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    } else {
        Modifier.navigationBarsPadding()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(outerPaddingMod),
        contentAlignment = Alignment.Center
    ) {
        val barSurfaceMod = if (isFloating) {
            Modifier.liquidGlassSurface(
                tokens = tokens,
                shape = shape,
                isFunctionalLayer = true
            )
        } else {
            Modifier
                .clip(shape)
                .background(tokens.navBarBg)
                .border(
                    width = tokens.strokeWidthDp,
                    color = tokens.navBarBorder,
                    shape = shape
                )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(barSurfaceMod)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (tokens.navChromeStyle == NavChromeStyle.CENTER_ACTION_PILL) {
                val tabs = AeroFlowTab.entries
                tabs.take(2).forEach { tab ->
                    NavBarTabItem(tab, currentTab == tab, tokens, onSelectTab, Modifier.weight(1f))
                }
                // Highlighted center action button (Frosted Bento)
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(tokens.primaryAccent)
                        .clickable(onClick = onCenterAction),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Quick Tools",
                        tint = tokens.onAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                tabs.drop(2).forEach { tab ->
                    NavBarTabItem(tab, currentTab == tab, tokens, onSelectTab, Modifier.weight(1f))
                }
            } else {
                AeroFlowTab.entries.forEach { tab ->
                    NavBarTabItem(tab, currentTab == tab, tokens, onSelectTab, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun NavBarTabItem(
    tab: AeroFlowTab,
    selected: Boolean,
    tokens: AeroThemeTokens,
    onSelectTab: (AeroFlowTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val reduced = tokens.animationIntensity == AnimationIntensity.REDUCED
    val transition = updateTransition(targetState = selected, label = "bottomTab_${tab.name}")
    val scale by transition.animateFloat(
        transitionSpec = {
            if (reduced) spring(stiffness = 10_000f) else spring(
                dampingRatio = tokens.springDamping,
                stiffness = tokens.springStiffness
            )
        },
        label = "tabScale_${tab.name}"
    ) { if (it) 1.06f else 0.94f }
    val pillColor by transition.animateColor(
        transitionSpec = { tween(if (reduced) 0 else 200, easing = FastOutSlowInEasing) },
        label = "tabPillColor_${tab.name}"
    ) { if (it) tokens.pillActiveBg else Color.Transparent }
    val fgColor by transition.animateColor(
        transitionSpec = { tween(if (reduced) 0 else 180) },
        label = "tabFgColor_${tab.name}"
    ) { if (it) tokens.pillActiveFg else tokens.subtleText }

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(tokens.pillCornerDp))
            .background(pillColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onSelectTab(tab) }
            )
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = iconForTab(tab),
            contentDescription = tab.label,
            tint = fgColor,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = if (tokens.monoMicroLabels) tab.label.uppercase() else tab.label,
            color = fgColor,
            fontSize = 10.sp,
            fontFamily = tokens.fontFamily,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
