package com.aeroflow.app

import android.content.Context
import android.content.Intent
import androidx.camera.core.Preview
import androidx.lifecycle.LifecycleOwner
import com.aeroflow.accessibility.AeroFlowActionDispatcher
import com.aeroflow.accessibility.MediaSessionController
import com.aeroflow.accessibility.ServiceBridge
import com.aeroflow.accessibility.VendorBatterySurvival
import com.aeroflow.camera.CameraXHandTracker
import com.aeroflow.core.model.ActionConfig
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.TrackingMode
import com.aeroflow.core.model.VendorBatteryInfo
import com.aeroflow.data.backup.AeroFlowBackupManager
import com.aeroflow.data.db.AeroFlowDatabase
import com.aeroflow.data.db.GestureHistoryRepository
import com.aeroflow.data.db.RoomCustomGestureRepository
import com.aeroflow.data.db.RoomProfileRepository
import com.aeroflow.data.prefs.DataStoreSettingsRepository
import com.aeroflow.gesture.AeroFlowGestureEngine
import com.aeroflow.gesture.custom.GestureTemplateBuilder
import com.aeroflow.overlay.AeroFlowTileBridge
import com.aeroflow.overlay.FloatingControlPanelView
import com.aeroflow.overlay.OverlayWindowManager
import com.aeroflow.overlay.QuickToolsCallbacks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Manual dependency-injection container wiring all AeroFlow modules without Dagger/Hilt overhead.
 */
class AeroFlowContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Database & repositories (:data)
    val database: AeroFlowDatabase = AeroFlowDatabase.getInstance(appContext)
    val customGestureRepository: RoomCustomGestureRepository =
        RoomCustomGestureRepository(database.customGestureDao())
    val profileRepository: RoomProfileRepository =
        RoomProfileRepository(database.appProfileDao())
    val historyRepository: GestureHistoryRepository =
        GestureHistoryRepository(database.gestureHistoryDao())
    val settingsRepository: DataStoreSettingsRepository =
        DataStoreSettingsRepository(appContext)
    val backupManager: AeroFlowBackupManager = AeroFlowBackupManager

    // Latest active LifecycleOwner (GestureControlService when running, else MainActivity)
    @Volatile
    private var activeLifecycleOwner: LifecycleOwner? = null

    fun setActiveLifecycleOwner(owner: LifecycleOwner?) {
        activeLifecycleOwner = owner
    }

    // Transient UI status messages (Snackbar)
    private val _statusMessages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val statusMessages: SharedFlow<String> = _statusMessages.asSharedFlow()

    fun emitStatusMessage(message: String) {
        _statusMessages.tryEmit(message)
    }

    // Service paused state mirrored for overlay/UI/tile
    private val _isServicePaused = MutableStateFlow(false)
    val isServicePaused: StateFlow<Boolean> = _isServicePaused.asStateFlow()

    fun setServicePaused(paused: Boolean) {
        _isServicePaused.value = paused
        AeroFlowTileBridge.updateState(
            running = cachedSettings.masterEnabled,
            paused = paused,
            modeLabel = cachedSettings.trackingMode.displayName
        )
    }

    // Gesture engine & template builder (:gesture-engine)
    val gestureEngine: AeroFlowGestureEngine = AeroFlowGestureEngine()
    val templateBuilder: GestureTemplateBuilder = GestureTemplateBuilder()

    // Cached settings for CameraX thread reads
    @Volatile
    private var cachedSettings = AppSettings()

    // Camera engine (:camera-engine)
    val cameraTracker: CameraXHandTracker = CameraXHandTracker(
        context = appContext,
        lifecycleOwnerProvider = { activeLifecycleOwner },
        settingsProvider = { cachedSettings }
    )

    fun attachPreviewSurface(surfaceProvider: Preview.SurfaceProvider) {
        cameraTracker.attachPreviewSurface(surfaceProvider)
    }

    fun detachPreviewSurface() {
        cameraTracker.detachPreviewSurface()
    }

    // Foreground package state from AccessibilityService (:accessibility)
    val foregroundPackage: StateFlow<String?> = ServiceBridge.foregroundPackage

    // Overlay window manager (:overlay)
    val overlayManager: OverlayWindowManager = OverlayWindowManager(
        context = appContext,
        panelCallbacks = object : FloatingControlPanelView.PanelCallbacks {
            override fun onToggleStartStop() {
                toggleMasterFromExternal()
            }

            override fun onTogglePauseResume() {
                GestureControlService.togglePause(appContext)
            }

            override fun onToggleSmartScroll() {
                appScope.launch {
                    settingsRepository.updateSettings { s ->
                        s.copy(
                            smartScrollConfig = s.smartScrollConfig.copy(
                                enabled = !s.smartScrollConfig.enabled
                            )
                        )
                    }
                }
            }

            override fun onToggleAirMouse() {
                appScope.launch {
                    settingsRepository.updateSettings { s ->
                        s.copy(airMouseEnabled = !s.airMouseEnabled)
                    }
                }
            }

            override fun onOpenQuickSettings() {
                openMainActivity(openLiveMonitor = false)
            }

            override fun onCycleTrackingMode() {
                appScope.launch {
                    val modes = TrackingMode.entries
                    val current = settingsRepository.getSettings().trackingMode
                    val next = modes[(modes.indexOf(current) + 1) % modes.size]
                    settingsRepository.updateSettings { it.copy(trackingMode = next) }
                    emitStatusMessage("Tracking mode: ${next.displayName}")
                }
            }

            override fun onRecenterNeutralPose() {
                gestureEngine.recenterHead()
                emitStatusMessage("Neutral head pose recentered.")
            }

            override fun onOpenLiveMonitor() {
                openMainActivity(openLiveMonitor = true)
            }
        }
    )

    // Phase 4: Media session controller & OEM battery survival info (:accessibility)
    val mediaSessionController: MediaSessionController = MediaSessionController(appContext)
    val vendorBatteryInfo: VendorBatteryInfo = VendorBatterySurvival.detect()

    // Action dispatcher (:accessibility) wired into OverlayWindowManager's Air Mouse cursor
    val actionDispatcher: AeroFlowActionDispatcher = AeroFlowActionDispatcher(
        context = appContext,
        onAirMouseMove = { x, y ->
            overlayManager.moveCursorFromRawNormalized(x, y)
        },
        cursorPositionProvider = {
            overlayManager.getCursorNormalizedPosition()
        },
        onStatusMessage = { msg ->
            emitStatusMessage(msg)
        },
        mediaSessionController = mediaSessionController,
        mediaSeekStepSecondsProvider = { cachedSettings.mediaSeekStepSeconds },
        onOpenRingLauncher = {
            if (overlayManager.isRingLauncherShowing.value) {
                overlayManager.hideRingLauncher()
            } else {
                overlayManager.showRingLauncher(slices = cachedSettings.ringLauncherSlices)
            }
        },
        onOpenQuickTools = {
            overlayManager.toggleQuickTools()
        },
        onToggleAirMouse = {
            appScope.launch {
                settingsRepository.updateSettings { s -> s.copy(airMouseEnabled = !s.airMouseEnabled) }
            }
        },
        onSleepGuardResume = {
            gestureEngine.resumeFromSleepGuard()
            setServicePaused(false)
            emitStatusMessage("Resumed from Sleep Guard")
        }
    )

    private fun toggleMasterFromExternal() {
        appScope.launch {
            val current = settingsRepository.getSettings()
            val nextEnabled = !current.masterEnabled
            settingsRepository.updateSettings { it.copy(masterEnabled = nextEnabled) }
            if (nextEnabled) {
                GestureControlService.start(appContext)
            } else {
                GestureControlService.stop(appContext)
            }
        }
    }

    private fun openMainActivity(openLiveMonitor: Boolean) {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (openLiveMonitor) {
                putExtra(MainActivity.EXTRA_OPEN_LIVE_MONITOR, true)
            }
        }
        appContext.startActivity(intent)
    }

    init {
        overlayManager.setFloatingMonitorCallbacks(
            onExpandFullscreen = { openMainActivity(openLiveMonitor = true) },
            onClose = {
                appScope.launch {
                    settingsRepository.updateSettings { it.copy(floatingMonitorEnabled = false) }
                }
            },
            onSizeChanged = { sizeIndex ->
                appScope.launch {
                    settingsRepository.updateSettings { it.copy(floatingMonitorSizeIndex = sizeIndex) }
                }
            }
        )

        overlayManager.setQuickToolsCallbacks(
            object : QuickToolsCallbacks {
                override fun onMediaPlayPause() {
                    mediaSessionController.playPause()
                }
                override fun onMediaSeekBackward(seconds: Int) {
                    mediaSessionController.seekBySeconds(-seconds)
                }
                override fun onMediaSeekForward(seconds: Int) {
                    mediaSessionController.seekBySeconds(seconds)
                }
                override fun onQuickScreenshot() {
                    appScope.launch {
                        actionDispatcher.dispatch(ActionConfig(actionType = ActionType.SCREENSHOT))
                    }
                }
                override fun onSelectTrackingMode(mode: TrackingMode) {
                    appScope.launch {
                        settingsRepository.updateSettings { it.copy(trackingMode = mode) }
                    }
                }
                override fun onToggleAirMouse() {
                    appScope.launch {
                        settingsRepository.updateSettings { it.copy(airMouseEnabled = !it.airMouseEnabled) }
                    }
                }
            }
        )

        AeroFlowTileBridge.toggleCallback = {
            toggleMasterFromExternal()
        }

        // Mirror active MediaSession metadata to QuickTools overlay
        appScope.launch {
            mediaSessionController.nowPlaying.collect { media ->
                overlayManager.updateQuickToolsNowPlaying(media)
            }
        }

        // Keep cached settings + engines + overlay + Quick Settings Tile synced with DataStore
        appScope.launch {
            settingsRepository.observeSettings().collect { settings ->
                cachedSettings = settings
                gestureEngine.updateSettings(settings)
                actionDispatcher.updateSmartScrollConfig(settings.smartScrollConfig)
                overlayManager.setAccentColor(settings.accentColor.hex.toInt())
                overlayManager.setHapticsEnabled(settings.hapticsEnabled)
                overlayManager.applyCursorCustomization(
                    skin = settings.cursorSkin,
                    sizeDp = settings.cursorSizeDp,
                    colorArgb = settings.cursorColorHex.toInt(),
                    opacity = settings.cursorOpacity,
                    glowEnabled = settings.cursorGlowEnabled,
                    clickAnimationEnabled = settings.cursorClickAnimationEnabled,
                    trailEnabled = settings.cursorTrailEnabled,
                    customShape = settings.customCursorShape,
                    speed = settings.cursorSpeed,
                    sensitivity = settings.cursorSensitivity
                )
                overlayManager.setAutoHideTimeoutMs(settings.autoHideCursorTimeoutMs)
                overlayManager.setRingSlices(settings.ringLauncherSlices)
                overlayManager.updateQuickToolsTrackingMode(settings.trackingMode)
                overlayManager.updateQuickToolsAirMouse(settings.airMouseEnabled)
                overlayManager.updateQuickToolsSeekStep(settings.mediaSeekStepSeconds)
                overlayManager.updateTrackerModeShortCode(settings.trackingMode.shortCode)
                overlayManager.setFloatingMonitorOpacity(settings.floatingMonitorOpacity)
                overlayManager.setFloatingMonitorSize(settings.floatingMonitorSizeIndex)

                cameraTracker.setTrackingMode(
                    mode = settings.trackingMode,
                    blendshapesEnabled = settings.faceBlendshapesEnabled ||
                        settings.trackingMode == TrackingMode.FACE_EXPRESSION
                )
                cameraTracker.setThermalGuardConfig(
                    enabled = settings.thermalGuardEnabled,
                    lowBatteryThresholdPct = settings.lowBatteryThresholdPct
                )

                AeroFlowTileBridge.updateState(
                    running = settings.masterEnabled,
                    paused = _isServicePaused.value,
                    modeLabel = settings.trackingMode.displayName
                )
            }
        }
        // Keep custom gestures synced into the offline gesture engine
        appScope.launch {
            customGestureRepository.observeCustomGestures().collect { defs ->
                gestureEngine.updateCustomGestures(defs)
            }
        }
        // Ensure starter profiles are seeded on first launch
        appScope.launch {
            profileRepository.getAllProfiles().firstOrNull()
        }
    }
}
