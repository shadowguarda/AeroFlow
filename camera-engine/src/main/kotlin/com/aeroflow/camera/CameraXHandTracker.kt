package com.aeroflow.camera

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.DiagnosticMetrics
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.ModelAssetStatus
import com.aeroflow.core.model.PerformancePreset
import com.aeroflow.core.model.ThermalGuardState
import com.aeroflow.core.model.TrackingFrame
import com.aeroflow.core.model.TrackingMode
import com.aeroflow.core.ports.CameraEnginePort
import com.aeroflow.core.util.AeroResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Offline-first CameraX + multi-modal MediaPipe (`Hand` / `Head` / `Face & Eye` / `Pose` / `Fusion`)
 * implementation of [CameraEnginePort].
 *
 * Design highlights for mid-range devices (e.g. Helio G85 / 4 GB RAM):
 * - Single shared CameraX lifecycle (`ImageAnalysis` + optional `Preview`) — never double-opens camera.
 * - Dynamic [attachPreviewSurface] / [detachPreviewSurface] allows Embedded Card, Fullscreen Monitor,
 *   Floating Mini-Monitor, and Native PiP to swap/detach surfaces with zero camera stall.
 * - [TrackerRouter] lazily runs ONLY the active model(s) and closes inactive runners on mode switch.
 * - [ThermalAndBatteryGuard] + [FusionCadenceScheduler] step down secondary Head cadence under pressure.
 * - Zero background recording, zero image persistence, zero network uploads.
 */
class CameraXHandTracker(
    private val context: Context,
    private val lifecycleOwnerProvider: () -> LifecycleOwner?,
    private val settingsProvider: (() -> AppSettings?)? = null,
    private val displayRotationProvider: () -> Int = { Surface.ROTATION_0 },
    private val preferGpuDelegate: Boolean = false
) : CameraEnginePort {

    private val _handFrames = MutableSharedFlow<List<HandFrame>>(
        replay = 0,
        extraBufferCapacity = 2,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val handFrames: Flow<List<HandFrame>> = _handFrames.asSharedFlow()

    private val _trackingFrames = MutableStateFlow<TrackingFrame?>(null)
    val trackingFrames: StateFlow<TrackingFrame?> = _trackingFrames.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    override val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _metrics = MutableStateFlow(DiagnosticMetrics())
    override val metrics: StateFlow<DiagnosticMetrics> = _metrics.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _luminance = MutableStateFlow(0f)
    val luminance: StateFlow<Float> = _luminance.asStateFlow()

    private val _lightingStatus = MutableStateFlow(LightingStatus.GOOD)
    val lightingStatus: StateFlow<LightingStatus> = _lightingStatus.asStateFlow()

    private val _lowLightDetected = MutableStateFlow(false)
    val lowLightDetected: StateFlow<Boolean> = _lowLightDetected.asStateFlow()

    private val _exposureCompensationActive = MutableStateFlow(false)
    val exposureCompensationActive: StateFlow<Boolean> = _exposureCompensationActive.asStateFlow()

    private val _gpuDelegateActive = MutableStateFlow(false)
    val gpuDelegateActive: StateFlow<Boolean> = _gpuDelegateActive.asStateFlow()

    private val _isHandVisible = MutableStateFlow(false)
    val isHandVisible: StateFlow<Boolean> = _isHandVisible.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _modelAssetStatus = MutableStateFlow(ModelAssetChecker.check(context))
    val modelAssetStatus: StateFlow<ModelAssetStatus> = _modelAssetStatus.asStateFlow()

    private val throttler = FrameThrottler(PerformancePreset.BALANCED)
    private val metricsTracker = CameraMetricsTracker()
    private val frameConverter = BitmapFrameConverter()
    private val exposurePolicy = ExposureCompensationPolicy()

    private val trackerRouter = TrackerRouter(
        context = context.applicationContext,
        preferGpuDelegate = preferGpuDelegate,
        onHandResult = { bundle -> handleDetectionResult(bundle) },
        onTrackingFrame = { frame -> _trackingFrames.value = frame },
        onError = { message, _ -> _lastError.value = message }
    )

    private var cameraProvider: ProcessCameraProvider? = null

    @Volatile
    private var activeCamera: Camera? = null
    private var analysisUseCase: ImageAnalysis? = null
    private var previewUseCase: Preview? = null

    @Volatile
    private var previewSurfaceProvider: Preview.SurfaceProvider? = null
    private var analysisExecutor: ExecutorService? = null

    @Volatile
    private var activePreset: PerformancePreset = PerformancePreset.BALANCED

    @Volatile
    private var activeTrackingMode: TrackingMode = TrackingMode.HAND

    @Volatile
    private var faceBlendshapesEnabled: Boolean = false

    @Volatile
    private var thermalGuardEnabled: Boolean = true

    @Volatile
    private var lowBatteryThresholdPct: Int = ThermalAndBatteryGuard.DEFAULT_LOW_BATTERY_THRESHOLD_PCT

    @Volatile
    private var useFrontCamera: Boolean = true

    @Volatile
    private var mirrorCamera: Boolean = true

    @Volatile
    private var sessionStartMs: Long = 0L

    override suspend fun start(
        preset: PerformancePreset,
        useFrontCamera: Boolean,
        mirrorCamera: Boolean
    ): AeroResult<Unit> = withContext(Dispatchers.Main.immediate) {
        try {
            val lifecycleOwner = lifecycleOwnerProvider()
                ?: return@withContext AeroResult.Error("No active LifecycleOwner available to bind camera")

            stopInternal()

            val settings = settingsProvider?.invoke()
            activePreset = preset
            this@CameraXHandTracker.useFrontCamera = useFrontCamera
            this@CameraXHandTracker.mirrorCamera = mirrorCamera
            if (settings != null) {
                activeTrackingMode = settings.trackingMode
                faceBlendshapesEnabled = settings.faceBlendshapesEnabled
                thermalGuardEnabled = settings.thermalGuardEnabled
                lowBatteryThresholdPct = settings.lowBatteryThresholdPct
            }

            _modelAssetStatus.value = ModelAssetChecker.check(context)
            _isPaused.value = false
            _lastError.value = null
            _lowLightDetected.value = false
            _exposureCompensationActive.value = false
            sessionStartMs = SystemClock.uptimeMillis()

            throttler.updatePreset(preset)
            throttler.reset()
            metricsTracker.reset()
            exposurePolicy.reset()

            val executor = Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "AeroFlow-CameraAnalysis").apply {
                    isDaemon = true
                    priority = Thread.NORM_PRIORITY
                }
            }
            analysisExecutor = executor

            val handConfig = HandLandmarkerConfig.fromPreset(
                preset = preset,
                settings = settings,
                preferGpuDelegate = preferGpuDelegate
            )
            trackerRouter.configure(
                mode = activeTrackingMode,
                handConfig = handConfig,
                mirrored = shouldMirrorFrames(),
                blendshapesEnabled = faceBlendshapesEnabled
            )
            _gpuDelegateActive.value = trackerRouter.isGpuDelegateActive

            val provider = obtainCameraProvider()
            cameraProvider = provider

            bindUseCases(provider, lifecycleOwner, executor)

            _isRunning.value = true
            AeroResult.Success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start CameraXHandTracker", t)
            _lastError.value = t.message ?: t.javaClass.simpleName
            stopInternal()
            AeroResult.Error("Failed to start camera engine: ${t.message ?: t.javaClass.simpleName}", t)
        }
    }

    override suspend fun stop() = withContext(Dispatchers.Main.immediate) {
        stopInternal()
    }

    override suspend fun updatePreset(preset: PerformancePreset): AeroResult<Unit> =
        withContext(Dispatchers.Main.immediate) {
            if (!_isRunning.value) {
                activePreset = preset
                throttler.updatePreset(preset)
                return@withContext AeroResult.Success(Unit)
            }
            start(
                preset = preset,
                useFrontCamera = useFrontCamera,
                mirrorCamera = mirrorCamera
            )
        }

    /**
     * Switches the active [TrackingMode] lazily: closes unused MediaPipe model(s) immediately
     * without tearing down the shared CameraX capture stream.
     */
    fun setTrackingMode(
        mode: TrackingMode,
        blendshapesEnabled: Boolean = faceBlendshapesEnabled
    ) {
        activeTrackingMode = mode
        faceBlendshapesEnabled = blendshapesEnabled
        if (!_isRunning.value) return

        val handConfig = HandLandmarkerConfig.fromPreset(
            preset = activePreset,
            settings = settingsProvider?.invoke(),
            preferGpuDelegate = preferGpuDelegate
        )
        try {
            trackerRouter.configure(
                mode = mode,
                handConfig = handConfig,
                mirrored = shouldMirrorFrames(),
                blendshapesEnabled = blendshapesEnabled
            )
            _gpuDelegateActive.value = trackerRouter.isGpuDelegateActive
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to switch tracking mode to $mode", t)
            _lastError.value = "Mode switch failed: ${t.message ?: t.javaClass.simpleName}"
        }
    }

    /**
     * Updates runtime thermal & battery guard configuration without restarting the camera.
     */
    fun setThermalGuardConfig(
        enabled: Boolean,
        lowBatteryThresholdPct: Int = ThermalAndBatteryGuard.DEFAULT_LOW_BATTERY_THRESHOLD_PCT
    ) {
        thermalGuardEnabled = enabled
        this.lowBatteryThresholdPct = lowBatteryThresholdPct.coerceIn(1, 50)
    }

    /**
     * Switches between front (default) and back cameras immediately.
     */
    suspend fun switchCamera(
        useFrontCamera: Boolean,
        mirrorCamera: Boolean = useFrontCamera
    ): AeroResult<Unit> = withContext(Dispatchers.Main.immediate) {
        if (!_isRunning.value) {
            this@CameraXHandTracker.useFrontCamera = useFrontCamera
            this@CameraXHandTracker.mirrorCamera = mirrorCamera
            return@withContext AeroResult.Success(Unit)
        }
        start(
            preset = activePreset,
            useFrontCamera = useFrontCamera,
            mirrorCamera = mirrorCamera
        )
    }

    override fun setPaused(paused: Boolean) {
        _isPaused.value = paused
        if (paused) {
            trackerRouter.clearInFlight()
            _isHandVisible.value = false
            metricsTracker.recordHandsDetected(0)
            val nowMs = SystemClock.uptimeMillis()
            val thermalStr = readThermalStatus()
            val batteryPct = readBatteryPercent()
            val guardState = trackerRouter.evaluateThermalState(
                thermalStatus = thermalStr,
                batteryPercent = batteryPct,
                enabled = thermalGuardEnabled,
                lowBatteryThresholdPct = lowBatteryThresholdPct
            )
            _metrics.value = metricsTracker.snapshot(
                nowMs = nowMs,
                thermalStatus = thermalStr,
                gpuDelegateActive = _gpuDelegateActive.value,
                lowLightDetected = _lowLightDetected.value,
                exposureCompensationActive = _exposureCompensationActive.value,
                activeTrackingMode = activeTrackingMode,
                secondaryCadenceDivisor = trackerRouter.currentSecondaryDivisor,
                thermalState = guardState,
                batteryPercent = batteryPct,
                sessionUptimeMs = computeUptimeMs(nowMs)
            )
        }
    }

    /**
     * Dynamically attaches or swaps a CameraX [Preview.SurfaceProvider] on the single shared
     * camera lifecycle (used by Embedded Card, Fullscreen Monitor, Floating Mini-Monitor, and PiP).
     */
    fun attachPreviewSurface(surfaceProvider: Preview.SurfaceProvider) {
        previewSurfaceProvider = surfaceProvider
        val existingPreview = previewUseCase
        if (existingPreview != null) {
            // Fast path: swap surface directly with zero camera rebind stall.
            ContextCompat.getMainExecutor(context).execute {
                existingPreview.surfaceProvider = surfaceProvider
            }
            return
        }

        val provider = cameraProvider ?: return
        val lifecycleOwner = lifecycleOwnerProvider() ?: return
        val executor = analysisExecutor ?: return
        if (!_isRunning.value) return

        ContextCompat.getMainExecutor(context).execute {
            try {
                bindUseCases(provider, lifecycleOwner, executor)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to attach preview surface", t)
                _lastError.value = "Preview binding failed: ${t.message}"
            }
        }
    }

    /**
     * Detaches the active preview surface without stopping [ImageAnalysis] or closing the camera.
     */
    fun detachPreviewSurface() {
        previewSurfaceProvider = null
        val existingPreview = previewUseCase ?: return
        ContextCompat.getMainExecutor(context).execute {
            try {
                existingPreview.surfaceProvider = null
            } catch (t: Throwable) {
                Log.w(TAG, "Error detaching preview surface", t)
            }
        }
    }

    /** Backwards-compatible alias for [attachPreviewSurface]. */
    fun bindPreviewSurface(surfaceProvider: Preview.SurfaceProvider) =
        attachPreviewSurface(surfaceProvider)

    /** Backwards-compatible alias for [detachPreviewSurface]. */
    fun unbindPreviewSurface() = detachPreviewSurface()

    private fun bindUseCases(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        executor: ExecutorService
    ) {
        provider.unbindAll()

        val selector = if (useFrontCamera) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }

        val targetResolution = Size(activePreset.targetWidth, activePreset.targetHeight)
        val resolutionSelector = ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(
                    targetResolution,
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                )
            )
            .build()

        val rotation = displayRotationProvider()

        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(resolutionSelector)
            .setTargetRotation(rotation)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()

        analysis.setAnalyzer(executor) { imageProxy ->
            analyzeFrame(imageProxy)
        }
        analysisUseCase = analysis

        val surfaceProvider = previewSurfaceProvider
        val preview = Preview.Builder()
            .setTargetRotation(rotation)
            .build()
            .also { it.surfaceProvider = surfaceProvider }
        previewUseCase = preview

        val boundCamera = if (surfaceProvider != null) {
            provider.bindToLifecycle(lifecycleOwner, selector, analysis, preview)
        } else {
            provider.bindToLifecycle(lifecycleOwner, selector, analysis)
        }
        activeCamera = boundCamera
        exposurePolicy.reset()
        _exposureCompensationActive.value = false
    }

    private fun analyzeFrame(imageProxy: ImageProxy) {
        try {
            if (!_isRunning.value || _isPaused.value) {
                return
            }

            val timestampMs = SystemClock.uptimeMillis()

            // Enforce per-preset frame throttle before doing pixel copy/rotation.
            if (!throttler.shouldProcess(timestampMs)) {
                metricsTracker.setDroppedFrames(throttler.totalDroppedFrames)
                return
            }

            if (!trackerRouter.isAnyRunnerReady) {
                return
            }

            val mirrored = shouldMirrorFrames()
            val converted = frameConverter.convert(imageProxy, mirrorHorizontally = mirrored)

            updateLightingAndExposure(converted.luminance)

            val thermalState = trackerRouter.evaluateThermalState(
                thermalStatus = readThermalStatus(),
                batteryPercent = readBatteryPercent(),
                enabled = thermalGuardEnabled,
                lowBatteryThresholdPct = lowBatteryThresholdPct
            )

            val submitted = trackerRouter.dispatchFrame(
                bitmap = converted.bitmap,
                timestampMs = timestampMs,
                luminance = converted.luminance,
                mirrored = mirrored,
                thermalState = thermalState
            )
            if (!submitted) {
                throttler.recordDroppedFrame()
                metricsTracker.setDroppedFrames(throttler.totalDroppedFrames)
            }
        } catch (t: Throwable) {
            trackerRouter.clearInFlight()
            Log.e(TAG, "Frame analysis error", t)
            _lastError.value = t.message ?: t.javaClass.simpleName
        } finally {
            imageProxy.close()
        }
    }

    private fun handleDetectionResult(bundle: HandDetectionBundle) {
        val gpuActive = trackerRouter.isGpuDelegateActive
        _gpuDelegateActive.value = gpuActive

        metricsTracker.recordFrameProcessed(
            timestampMs = bundle.timestampMs,
            width = bundle.frameWidth,
            height = bundle.frameHeight,
            luminance = bundle.averageLuminance
        )
        metricsTracker.recordInferenceLatency(bundle.inferenceTimeMs)
        metricsTracker.recordHandsDetected(bundle.frames.size)
        metricsTracker.setDroppedFrames(throttler.totalDroppedFrames)

        val status = LightingEstimator.classify(bundle.averageLuminance)
        val isLowLight = status == LightingStatus.TOO_DARK || status == LightingStatus.LOW
        val thermalStr = readThermalStatus()
        val batteryPct = readBatteryPercent()
        val guardState = trackerRouter.evaluateThermalState(
            thermalStatus = thermalStr,
            batteryPercent = batteryPct,
            enabled = thermalGuardEnabled,
            lowBatteryThresholdPct = lowBatteryThresholdPct
        )

        _isHandVisible.value = bundle.frames.isNotEmpty()
        _luminance.value = bundle.averageLuminance
        _lightingStatus.value = status
        _lowLightDetected.value = isLowLight
        _metrics.value = metricsTracker.snapshot(
            nowMs = bundle.timestampMs,
            thermalStatus = thermalStr,
            gpuDelegateActive = gpuActive,
            lowLightDetected = isLowLight,
            exposureCompensationActive = _exposureCompensationActive.value,
            activeTrackingMode = activeTrackingMode,
            secondaryCadenceDivisor = trackerRouter.currentSecondaryDivisor,
            thermalState = guardState,
            batteryPercent = batteryPct,
            sessionUptimeMs = computeUptimeMs(bundle.timestampMs)
        )

        if (bundle.frames.isNotEmpty() || activeTrackingMode == TrackingMode.HAND || activeTrackingMode == TrackingMode.FUSION) {
            _handFrames.tryEmit(bundle.frames)
        }
    }

    private fun updateLightingAndExposure(luminance: Float) {
        val status = LightingEstimator.classify(luminance)
        val isLowLight = status == LightingStatus.TOO_DARK || status == LightingStatus.LOW
        _luminance.value = luminance
        _lightingStatus.value = status
        _lowLightDetected.value = isLowLight

        val camera = activeCamera ?: return
        val exposureState = try {
            camera.cameraInfo.exposureState
        } catch (_: Throwable) {
            return
        }
        val range = exposureState.exposureCompensationRange
        val newIndex = exposurePolicy.update(
            luminance = luminance,
            supported = exposureState.isExposureCompensationSupported,
            minIndex = range.lower,
            maxIndex = range.upper
        )
        if (newIndex != null) {
            try {
                camera.cameraControl.setExposureCompensationIndex(newIndex)
                _exposureCompensationActive.value = newIndex != 0
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to update exposure compensation index to $newIndex", t)
            }
        }
    }

    private fun stopInternal() {
        _isRunning.value = false
        _isPaused.value = false
        _isHandVisible.value = false
        _gpuDelegateActive.value = false
        _lowLightDetected.value = false
        _exposureCompensationActive.value = false
        _trackingFrames.value = null
        sessionStartMs = 0L
        exposurePolicy.reset()

        try {
            activeCamera?.cameraControl?.setExposureCompensationIndex(0)
        } catch (_: Throwable) {
            // Best-effort reset on teardown.
        }
        activeCamera = null

        try {
            analysisUseCase?.clearAnalyzer()
        } catch (t: Throwable) {
            Log.w(TAG, "Error clearing analyzer", t)
        }
        analysisUseCase = null
        previewUseCase?.surfaceProvider = null
        previewUseCase = null

        try {
            cameraProvider?.unbindAll()
        } catch (t: Throwable) {
            Log.w(TAG, "Error unbinding camera use cases", t)
        }
        cameraProvider = null

        trackerRouter.closeAll()
        frameConverter.release()

        analysisExecutor?.shutdownNow()
        analysisExecutor = null

        _metrics.value = DiagnosticMetrics(
            timestampMs = SystemClock.uptimeMillis(),
            activeTrackingMode = activeTrackingMode
        )
    }

    private fun shouldMirrorFrames(): Boolean = useFrontCamera && mirrorCamera

    private fun computeUptimeMs(nowMs: Long): Long {
        val start = sessionStartMs
        return if (start <= 0L) 0L else (nowMs - start).coerceAtLeast(0L)
    }

    private suspend fun obtainCameraProvider(): ProcessCameraProvider {
        val existing = cameraProvider
        if (existing != null) return existing

        val deferred = CompletableDeferred<ProcessCameraProvider>()
        val future = ProcessCameraProvider.getInstance(context.applicationContext)
        future.addListener(
            {
                try {
                    deferred.complete(future.get())
                } catch (t: Throwable) {
                    deferred.completeExceptionally(t)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
        return deferred.await()
    }

    private fun readThermalStatus(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "NORMAL"
        return try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            when (powerManager?.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "NORMAL"
                PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
                PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
                PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
                PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
                PowerManager.THERMAL_STATUS_EMERGENCY -> "EMERGENCY"
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "SHUTDOWN"
                else -> "NORMAL"
            }
        } catch (_: Throwable) {
            "NORMAL"
        }
    }

    private fun readBatteryPercent(): Int {
        return try {
            val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val pct = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
            if (pct in 0..100) pct else 100
        } catch (_: Throwable) {
            100
        }
    }

    companion object {
        private const val TAG = "CameraXHandTracker"
    }
}
