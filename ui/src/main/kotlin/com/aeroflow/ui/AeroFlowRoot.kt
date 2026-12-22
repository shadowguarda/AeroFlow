package com.aeroflow.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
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
        accentColor = state.settings.accentColor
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

        if (state.isLiveMonitorFullscreen) {
            LiveMonitorFullscreenScreen(
                state = state,
                actions = actions,
                modifier = modifier
            )
            return@AeroFlowTheme
        }

        if (state.showCalibrationWizard) {
            Scaffold(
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
            return@AeroFlowTheme
        }

        Scaffold(
            modifier = modifier
                .fillMaxSize()
                .statusBarsPadding(),
            containerColor = glass.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar(
                    modifier = Modifier.navigationBarsPadding(),
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    AeroFlowTab.entries.forEach { tab ->
                        val icon: ImageVector = when (tab) {
                            AeroFlowTab.HOME -> Icons.Rounded.Home
                            AeroFlowTab.GESTURES -> Icons.Rounded.Gesture
                            AeroFlowTab.STUDIO -> Icons.Rounded.AutoFixHigh
                            AeroFlowTab.PROFILES -> Icons.Rounded.Apps
                            AeroFlowTab.SETTINGS -> Icons.Rounded.Settings
                        }
                        NavigationBarItem(
                            selected = currentTab == tab,
                            onClick = { currentTab = tab },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label, maxLines = 1) }
                        )
                    }
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when (currentTab) {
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
