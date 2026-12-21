package com.aeroflow.app

import android.content.Context
import android.content.Intent
import androidx.lifecycle.LifecycleOwner
import com.aeroflow.accessibility.AeroFlowActionDispatcher
import com.aeroflow.accessibility.ServiceBridge
import com.aeroflow.camera.CameraXHandTracker
import com.aeroflow.data.backup.AeroFlowBackupManager
import com.aeroflow.data.db.AeroFlowDatabase
import com.aeroflow.data.db.GestureHistoryRepository
import com.aeroflow.data.db.RoomCustomGestureRepository
import com.aeroflow.data.db.RoomProfileRepository
import com.aeroflow.data.prefs.DataStoreSettingsRepository
import com.aeroflow.gesture.AeroFlowGestureEngine
import com.aeroflow.gesture.custom.GestureTemplateBuilder
import com.aeroflow.overlay.FloatingControlPanelView
import com.aeroflow.overlay.OverlayWindowManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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

    // Service paused state mirrored for overlay/UI
    private val _isServicePaused = MutableStateFlow(false)
    val isServicePaused: StateFlow<Boolean> = _isServicePaused.asStateFlow()

    fun setServicePaused(paused: Boolean) {
        _isServicePaused.value = paused
    }

    // Gesture engine & template builder (:gesture-engine)
    val gestureEngine: AeroFlowGestureEngine = AeroFlowGestureEngine()
    val templateBuilder: GestureTemplateBuilder = GestureTemplateBuilder()

    // Cached settings for CameraX thread reads
    @Volatile
    private var cachedSettings = com.aeroflow.core.model.AppSettings()

    // Camera engine (:camera-engine)
    val cameraTracker: CameraXHandTracker = CameraXHandTracker(
        context = appContext,
        lifecycleOwnerProvider = { activeLifecycleOwner },
        settingsProvider = { cachedSettings }
    )

    // Foreground package state from AccessibilityService (:accessibility)
    val foregroundPackage: StateFlow<String?> = ServiceBridge.foregroundPackage

    // Overlay window manager (:overlay)
    val overlayManager: OverlayWindowManager = OverlayWindowManager(
        context = appContext,
        panelCallbacks = object : FloatingControlPanelView.PanelCallbacks {
            override fun onToggleStartStop() {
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
                val intent = Intent(appContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                appContext.startActivity(intent)
            }
        }
    )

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
        }
    )

    init {
        // Keep cached settings + gesture engine + overlay accent synced with persisted DataStore
        appScope.launch {
            settingsRepository.observeSettings().collect { settings ->
                cachedSettings = settings
                gestureEngine.updateSettings(settings)
                actionDispatcher.updateSmartScrollConfig(settings.smartScrollConfig)
                overlayManager.setAccentColor(settings.accentColor.hex.toInt())
                overlayManager.setHapticsEnabled(settings.hapticsEnabled)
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
