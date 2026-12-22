package com.aeroflow.app

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.aeroflow.accessibility.ActionMappingResolver
import com.aeroflow.accessibility.ServiceBridge
import com.aeroflow.core.model.ActionType
import com.aeroflow.core.model.AppProfile
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.DiagnosticMetrics
import com.aeroflow.core.model.GestureIdentifier
import com.aeroflow.core.model.TrackingMode
import com.aeroflow.overlay.AeroFlowTileBridge
import com.aeroflow.overlay.AirMouseAction
import com.aeroflow.overlay.AirMousePointerSession
import com.aeroflow.overlay.GestureServiceNotification
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground camera service (`foregroundServiceType="camera"`) that drives the live
 * offline multi-modal pipeline:
 *
 * `CameraXHandTracker.trackingFrames` → `AeroFlowGestureEngine.processTrackingFrame`
 * → `ActionMappingResolver` (using active foreground `AppProfile`)
 * → `AeroFlowActionDispatcher.dispatch` + `GestureHistoryRepository.record`.
 *
 * Immediately releases CameraX, detaches overlays, and closes MediaPipe runners on destroy.
 */
class GestureControlService : LifecycleService() {

    private lateinit var container: AeroFlowContainer
    private var pipelineJobs: MutableList<Job> = mutableListOf()

    private val pointerSession by lazy {
        AirMousePointerSession(container.overlayManager.airMouseController)
    }
    private val pointerActions = Channel<AirMouseAction>(Channel.UNLIMITED)

    @Volatile
    private var currentSettings: AppSettings = AppSettings()

    @Volatile
    private var currentProfiles: List<AppProfile> = emptyList()

    @Volatile
    private var isPaused: Boolean = false

    @Volatile
    private var lastEffectiveMode: TrackingMode = TrackingMode.HAND

    private var floatingPreviewView: PreviewView? = null
    private val lastTriggeredMsByKey = mutableMapOf<String, Long>()

    private val notificationActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                GestureServiceNotification.ACTION_STOP -> {
                    lifecycleScope.launch {
                        container.settingsRepository.updateSettings { it.copy(masterEnabled = false) }
                    }
                    stopSelf()
                }
                GestureServiceNotification.ACTION_PAUSE_RESUME -> {
                    togglePauseInternal()
                }
                AeroFlowTileBridge.ACTION_TOGGLE_FROM_TILE -> {
                    togglePauseInternal()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        container = (application as AeroFlowApplication).container
        container.setActiveLifecycleOwner(this)

        val filter = IntentFilter().apply {
            addAction(GestureServiceNotification.ACTION_STOP)
            addAction(GestureServiceNotification.ACTION_PAUSE_RESUME)
            addAction(AeroFlowTileBridge.ACTION_TOGGLE_FROM_TILE)
        }
        ContextCompat.registerReceiver(
            this,
            notificationActionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        startForegroundWithNotification()
        startPipeline()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                togglePauseInternal()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent): IBinder? {
        return super.onBind(intent)
    }

    override fun onDestroy() {
        pipelineJobs.forEach { it.cancel() }
        pipelineJobs.clear()

        // The consumer job is gone, so lift any held drag directly.
        if (pointerSession.cancel() != null) {
            container.appScope.launch(Dispatchers.Main) {
                ServiceBridge.getService()?.releaseHold()
            }
        }

        try {
            unregisterReceiver(notificationActionReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver was already unregistered
        }

        detachFloatingMonitorPreview()
        container.actionDispatcher.stopContinuousScroll()
        container.overlayManager.hideFloatingMonitor()
        container.overlayManager.hide()
        container.setServicePaused(false)
        container.setActiveLifecycleOwner(null)

        AeroFlowTileBridge.updateState(
            running = false,
            paused = false,
            modeLabel = lastEffectiveMode.displayName
        )

        container.appScope.launch {
            container.cameraTracker.stop()
            container.gestureEngine.reset()
        }

        super.onDestroy()
    }

    private fun startForegroundWithNotification() {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = GestureServiceNotification.build(
            context = this,
            isPaused = isPaused,
            activeProfileName = resolveActiveProfileName(),
            contentIntent = contentIntent
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                GestureServiceNotification.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            )
        } else {
            startForeground(GestureServiceNotification.NOTIFICATION_ID, notification)
        }
    }

    private fun refreshNotification() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = GestureServiceNotification.build(
            context = this,
            isPaused = isPaused,
            activeProfileName = resolveActiveProfileName(),
            contentIntent = contentIntent
        )
        manager.notify(GestureServiceNotification.NOTIFICATION_ID, notification)
    }

    private fun togglePauseInternal() {
        isPaused = !isPaused
        container.setServicePaused(isPaused)
        container.cameraTracker.setPaused(isPaused)
        if (isPaused) {
            container.actionDispatcher.onHandLost()
            releasePointer()
        }
        refreshNotification()
        updateOverlayState()
    }

    private fun releasePointer() {
        pointerSession.cancel()?.let { pointerActions.trySend(it) }
    }

    private fun startPipeline() {
        // 1. Observe settings, profiles & foreground package
        pipelineJobs += lifecycleScope.launch {
            currentSettings = container.settingsRepository.getSettings()
            currentProfiles = container.profileRepository.getAllProfiles()
            lastEffectiveMode = resolveEffectiveTrackingMode()

            container.cameraTracker.setTrackingMode(
                mode = lastEffectiveMode,
                blendshapesEnabled = currentSettings.faceBlendshapesEnabled ||
                    lastEffectiveMode == TrackingMode.FACE_EXPRESSION
            )
            container.cameraTracker.setThermalGuardConfig(
                enabled = currentSettings.thermalGuardEnabled,
                lowBatteryThresholdPct = currentSettings.lowBatteryThresholdPct
            )

            val startResult = container.cameraTracker.start(
                preset = currentSettings.performancePreset,
                useFrontCamera = currentSettings.useFrontCamera,
                mirrorCamera = currentSettings.mirrorCamera
            )
            startResult.onError { msg, _ ->
                container.emitStatusMessage("Camera start failed: $msg")
                stopSelf()
            }

            syncOverlays()
            AeroFlowTileBridge.updateState(
                running = true,
                paused = isPaused,
                modeLabel = lastEffectiveMode.displayName
            )

            launch {
                container.settingsRepository.observeSettings().collect { updated ->
                    val presetChanged = updated.performancePreset != currentSettings.performancePreset
                    val cameraChanged = updated.useFrontCamera != currentSettings.useFrontCamera ||
                        updated.mirrorCamera != currentSettings.mirrorCamera
                    currentSettings = updated

                    applyEffectiveTrackingMode()
                    syncOverlays()

                    if (presetChanged) {
                        container.cameraTracker.updatePreset(updated.performancePreset)
                    } else if (cameraChanged) {
                        container.cameraTracker.switchCamera(
                            useFrontCamera = updated.useFrontCamera,
                            mirrorCamera = updated.mirrorCamera
                        )
                    }
                }
            }

            launch {
                container.profileRepository.observeProfiles().collect { profiles ->
                    currentProfiles = profiles
                    applyEffectiveTrackingMode()
                    refreshNotification()
                }
            }

            launch {
                ServiceBridge.foregroundPackage.collect {
                    applyEffectiveTrackingMode()
                    refreshNotification()
                }
            }
        }

        // 2. Feed unified multi-modal frames into Movement Catcher engine
        pipelineJobs += lifecycleScope.launch {
            container.cameraTracker.trackingFrames.collect { frame ->
                if (isPaused || frame == null) return@collect
                if (frame.mode == TrackingMode.HAND && frame.handFrame == null) {
                    container.actionDispatcher.onHandLost()
                }
                container.gestureEngine.processTrackingFrame(frame)
                if (currentSettings.overlayConfig.showSkeleton && frame.handFrame != null) {
                    container.overlayManager.updateHandSkeleton(listOf(frame.handFrame!!))
                }
            }
        }

        // 3. Dispatch recognized gestures via active profile + record history + haptics
        pipelineJobs += lifecycleScope.launch {
            container.gestureEngine.gestureEvents.collect { event ->
                if (isPaused) return@collect

                val pkg = ServiceBridge.foregroundPackage.value
                val action = ActionMappingResolver.resolveAction(
                    event = event,
                    foregroundPackage = pkg,
                    profiles = currentProfiles,
                    settings = currentSettings,
                    lastTriggeredMsByKey = lastTriggeredMsByKey
                ) ?: return@collect

                // With Air Mouse on, the pointer itself turns pinches into clicks and drags.
                val identifier = event.identifier
                if (currentSettings.airMouseEnabled &&
                    identifier is GestureIdentifier.BuiltIn &&
                    AirMousePointerSession.ownsGesture(identifier.gesture.name, action.actionType)
                ) {
                    return@collect
                }

                lastTriggeredMsByKey[event.identifier.storageKey] = event.timestampMs

                container.overlayManager.showGestureFeedback(
                    label = "${event.identifier.displayName} → ${action.actionType.displayName}",
                    confidence = event.confidence
                )

                if (action.actionType != ActionType.NONE) {
                    val dispatchResult = container.actionDispatcher.dispatch(action)
                    dispatchResult.onSuccess {
                        if (currentSettings.hapticsEnabled) {
                            if (action.actionType == ActionType.PINCH_CLICK) {
                                container.overlayManager.hapticFeedbackHelper.tickPinchClick()
                            } else {
                                container.overlayManager.hapticFeedbackHelper.tickGestureTrigger()
                            }
                        }
                    }.onError { msg, _ ->
                        container.emitStatusMessage(msg)
                    }
                }

                container.historyRepository.record(
                    gestureName = event.identifier.displayName,
                    gestureKey = event.identifier.storageKey,
                    confidence = event.confidence,
                    actionName = action.actionType.displayName,
                    appPackage = pkg.orEmpty(),
                    timestampMs = System.currentTimeMillis()
                )
            }
        }

        // 4. Drive the pointer: relative movement, pinch click and drag
        pipelineJobs += lifecycleScope.launch {
            container.gestureEngine.airMouseState.collect { airMouse ->
                if (!currentSettings.airMouseEnabled || isPaused) {
                    releasePointer()
                    return@collect
                }
                val frame = pointerSession.onState(airMouse)
                container.overlayManager.updateCursor(frame.state)
                frame.actions.forEach { pointerActions.trySend(it) }
            }
        }

        // Gestures are injected one at a time without stalling pointer movement.
        pipelineJobs += lifecycleScope.launch {
            for (received in pointerActions) {
                var action = received
                // Skip stale drag positions that queued up during the previous stroke.
                while (action is AirMouseAction.DragMove) {
                    action = pointerActions.tryReceive().getOrNull() ?: break
                }
                performPointerAction(action)
            }
        }

        // 5. Mirror metrics to overlay
        pipelineJobs += lifecycleScope.launch {
            combine(
                container.cameraTracker.metrics,
                ServiceBridge.foregroundPackage
            ) { metrics, pkg ->
                metrics.copy(
                    activeProfileName = resolveActiveProfileName(pkg),
                    activePackage = pkg.orEmpty()
                )
            }.collect { enriched: DiagnosticMetrics ->
                container.overlayManager.updateMetrics(enriched)
            }
        }
    }

    private suspend fun performPointerAction(action: AirMouseAction) {
        when (action) {
            is AirMouseAction.Click -> click(action.normalizedX, action.normalizedY)
            // The first click was already sent; a second tap completes the double click.
            is AirMouseAction.DoubleClick -> click(action.normalizedX, action.normalizedY)
            is AirMouseAction.DragStart -> holdStroke(action.normalizedX, action.normalizedY) { s, x, y ->
                s.startHold(x, y).onError { msg, _ -> container.emitStatusMessage(msg) }
            }
            is AirMouseAction.DragMove -> holdStroke(action.normalizedX, action.normalizedY) { s, x, y ->
                s.continueDrag(x, y)
            }
            is AirMouseAction.DragEnd -> holdStroke(action.normalizedX, action.normalizedY) { s, x, y ->
                s.releaseHold(x, y)
            }
            else -> Unit
        }
    }

    private suspend fun holdStroke(
        nx: Float,
        ny: Float,
        block: suspend (com.aeroflow.accessibility.AeroFlowAccessibilityService, Float, Float) -> Unit
    ) {
        val service = ServiceBridge.getService() ?: return
        val (x, y) = service.normalizedToPx(nx, ny)
        block(service, x, y)
    }

    private suspend fun click(nx: Float, ny: Float) {
        container.actionDispatcher.performPinchClick(nx, ny)
            .onSuccess {
                if (currentSettings.hapticsEnabled) {
                    container.overlayManager.hapticFeedbackHelper.tickPinchClick()
                }
            }
            .onError { msg, _ -> container.emitStatusMessage(msg) }
    }

    private fun resolveEffectiveTrackingMode(): TrackingMode {
        val activeProfile = resolveActiveProfile()
        return activeProfile?.preferredTrackingMode ?: currentSettings.trackingMode
    }

    private fun applyEffectiveTrackingMode() {
        val mode = resolveEffectiveTrackingMode()
        if (mode != lastEffectiveMode) {
            lastEffectiveMode = mode
            container.cameraTracker.setTrackingMode(
                mode = mode,
                blendshapesEnabled = currentSettings.faceBlendshapesEnabled ||
                    mode == TrackingMode.FACE_EXPRESSION
            )
            container.overlayManager.updateTrackerModeShortCode(mode.shortCode)
            AeroFlowTileBridge.updateState(
                running = true,
                paused = isPaused,
                modeLabel = mode.displayName
            )
        }
    }

    private fun syncOverlays() {
        container.overlayManager.setCursorConfig(currentSettings.cursorConfig)
        if (!currentSettings.airMouseEnabled) releasePointer()

        if (!container.overlayManager.canDrawOverlays()) {
            container.overlayManager.hide()
            detachFloatingMonitorPreview()
            container.overlayManager.hideFloatingMonitor()
            return
        }

        if (currentSettings.overlayConfig.enabled) {
            container.overlayManager.show(currentSettings.overlayConfig)
            container.overlayManager.updateConfig(currentSettings.overlayConfig)
        } else {
            container.overlayManager.hide()
        }

        if (currentSettings.floatingMonitorEnabled) {
            container.overlayManager.showFloatingMonitor(
                opacity = currentSettings.floatingMonitorOpacity,
                sizeIndex = currentSettings.floatingMonitorSizeIndex
            )
            attachFloatingMonitorPreview()
        } else {
            detachFloatingMonitorPreview()
            container.overlayManager.hideFloatingMonitor()
        }

        updateOverlayState()
    }

    private fun attachFloatingMonitorPreview() {
        if (floatingPreviewView != null) return
        ContextCompat.getMainExecutor(this).execute {
            if (!currentSettings.floatingMonitorEnabled || floatingPreviewView != null) return@execute
            val pv = PreviewView(this).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            floatingPreviewView = pv
            container.overlayManager.attachFloatingMonitorPreview(pv)
            container.attachPreviewSurface(pv.surfaceProvider)
        }
    }

    private fun detachFloatingMonitorPreview() {
        val pv = floatingPreviewView ?: return
        floatingPreviewView = null
        container.detachPreviewSurface()
        pv.post {
            (pv.parent as? android.view.ViewGroup)?.removeView(pv)
        }
    }

    private fun updateOverlayState() {
        container.overlayManager.updateServiceState(
            running = true,
            paused = isPaused,
            cameraActive = !isPaused && container.cameraTracker.isRunning.value,
            smartScrollEnabled = currentSettings.smartScrollConfig.enabled,
            airMouseEnabled = currentSettings.airMouseEnabled
        )
    }

    private fun resolveActiveProfile(pkg: String? = ServiceBridge.foregroundPackage.value): AppProfile? {
        return ActionMappingResolver.selectActiveProfile(
            foregroundPackage = pkg,
            profiles = currentProfiles,
            autoSwitchEnabled = currentSettings.autoSwitchProfiles,
            manualActiveProfileId = currentSettings.activeProfileId
        )
    }

    private fun resolveActiveProfileName(pkg: String? = ServiceBridge.foregroundPackage.value): String {
        return resolveActiveProfile(pkg)?.name ?: "Default"
    }

    companion object {
        const val ACTION_STOP_SERVICE = "com.aeroflow.app.action.STOP_SERVICE"
        const val ACTION_TOGGLE_PAUSE = "com.aeroflow.app.action.TOGGLE_PAUSE"

        fun start(context: Context) {
            val intent = Intent(context, GestureControlService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, GestureControlService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            context.stopService(intent)
        }

        fun togglePause(context: Context) {
            val intent = Intent(context, GestureControlService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            }
            context.startService(intent)
        }
    }
}
