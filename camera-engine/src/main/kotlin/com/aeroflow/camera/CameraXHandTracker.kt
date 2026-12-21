package com.aeroflow.camera

import android.content.Context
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
import com.aeroflow.core.model.PerformancePreset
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
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Offline-first CameraX + MediaPipe [HandLandmarkerRunner] implementation of [CameraEnginePort].
 *
 * Design highlights for mid-range devices (e.g. Helio G85 / 4 GB RAM):
 * - Single-thread analysis executor with [ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST] drops stale frames cleanly.
 * - `OUTPUT_IMAGE_FORMAT_RGBA_8888` with reused `Bitmap`, `ByteBuffer`, and `Matrix` buffers in [BitmapFrameConverter].
 * - Strict frame throttling aligned with [PerformancePreset] (`BATTERY_SAVER`, `BALANCED`, `PERFORMANCE`).
 * - Optional [Preview.SurfaceProvider] binding so preview renders only on Live Test / Calibration screens.
 * - Zero background recording, zero image persistence, zero network uploads.
 * - Immediate camera, MediaPipe, and executor teardown when stopped.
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

    private val throttler = FrameThrottler(PerformancePreset.BALANCED)
    private val metricsTracker = CameraMetricsTracker()
    private val frameConverter = BitmapFrameConverter()
    private val exposurePolicy = ExposureCompensationPolicy()
    private val inferenceInFlight = AtomicBoolean(false)

    private var cameraProvider: ProcessCameraProvider? = null
    @Volatile
    private var activeCamera: Camera? = null
    private var analysisUseCase: ImageAnalysis? = null
    private var previewUseCase: Preview? = null
    private var previewSurfaceProvider: Preview.SurfaceProvider? = null
    private var analysisExecutor: ExecutorService? = null
    private var landmarkerRunner: HandLandmarkerRunner? = null

    @Volatile
    private var activePreset: PerformancePreset = PerformancePreset.BALANCED

    @Volatile
    private var useFrontCamera: Boolean = true

    @Volatile
    private var mirrorCamera: Boolean = true

    override suspend fun start(
        preset: PerformancePreset,
        useFrontCamera: Boolean,
        mirrorCamera: Boolean
    ): AeroResult<Unit> = withContext(Dispatchers.Main.immediate) {
        try {
            val lifecycleOwner = lifecycleOwnerProvider()
                ?: return@withContext AeroResult.Error("No active LifecycleOwner available to bind camera")

            stopInternal()

            activePreset = preset
            this@CameraXHandTracker.useFrontCamera = useFrontCamera
            this@CameraXHandTracker.mirrorCamera = mirrorCamera
            _isPaused.value = false
            _lastError.value = null

            throttler.updatePreset(preset)
            throttler.reset()
            metricsTracker.reset()
            exposurePolicy.reset()
            _lowLightDetected.value = false
            _exposureCompensationActive.value = false
            inferenceInFlight.set(false)

            val executor = Executors.newSingleThreadExecutor { runnable ->
                Thread(runnable, "AeroFlow-CameraAnalysis").apply {
                    isDaemon = true
                    priority = Thread.NORM_PRIORITY
                }
            }
            analysisExecutor = executor

            val runner = HandLandmarkerRunner(
                context = context.applicationContext,
                onResult = { bundle -> handleDetectionResult(bundle) },
                onError = { message, _ -> _lastError.value = message }
            )
            val config = HandLandmarkerConfig.fromPreset(
                preset = preset,
                settings = settingsProvider?.invoke(),
                preferGpuDelegate = preferGpuDelegate
            )
            runner.initialize(
                config = config,
                mirrored = shouldMirrorFrames()
            )
            landmarkerRunner = runner
            _gpuDelegateActive.value = runner.isGpuDelegateActive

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
            inferenceInFlight.set(false)
            _isHandVisible.value = false
            metricsTracker.recordHandsDetected(0)
            _metrics.value = metricsTracker.snapshot(
                nowMs = SystemClock.uptimeMillis(),
                thermalStatus = readThermalStatus(),
                gpuDelegateActive = _gpuDelegateActive.value,
                lowLightDetected = _lowLightDetected.value,
                exposureCompensationActive = _exposureCompensationActive.value
            )
        }
    }

    /**
     * Binds an optional CameraX [Preview.SurfaceProvider] (e.g., from a `PreviewView`)
     * while the Live Test or Calibration screen is visible.
     */
    fun bindPreviewSurface(surfaceProvider: Preview.SurfaceProvider) {
        previewSurfaceProvider = surfaceProvider
        val provider = cameraProvider ?: return
        val lifecycleOwner = lifecycleOwnerProvider() ?: return
        val executor = analysisExecutor ?: return
        if (!_isRunning.value) return

        ContextCompat.getMainExecutor(context).execute {
            try {
                bindUseCases(provider, lifecycleOwner, executor)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to bind preview surface", t)
                _lastError.value = "Preview binding failed: ${t.message}"
            }
        }
    }

    /**
     * Unbinds the optional preview surface so zero preview overhead runs in the background.
     */
    fun unbindPreviewSurface() {
        previewSurfaceProvider = null
        val existingPreview = previewUseCase ?: return
        existingPreview.surfaceProvider = null
        previewUseCase = null

        val provider = cameraProvider ?: return
        val lifecycleOwner = lifecycleOwnerProvider() ?: return
        val executor = analysisExecutor ?: return
        if (!_isRunning.value) return

        ContextCompat.getMainExecutor(context).execute {
            try {
                provider.unbind(existingPreview)
                // Rebind analysis only if camera isn't already bound with it
                if (analysisUseCase == null) {
                    bindUseCases(provider, lifecycleOwner, executor)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Error unbinding preview surface", t)
            }
        }
    }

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
        val boundCamera = if (surfaceProvider != null) {
            val preview = Preview.Builder()
                .setTargetRotation(rotation)
                .build()
                .also { it.surfaceProvider = surfaceProvider }
            previewUseCase = preview
            provider.bindToLifecycle(lifecycleOwner, selector, analysis, preview)
        } else {
            previewUseCase = null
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

            // Skip if previous LIVE_STREAM inference has not delivered its callback yet.
            if (!inferenceInFlight.compareAndSet(false, true)) {
                throttler.recordDroppedFrame()
                metricsTracker.setDroppedFrames(throttler.totalDroppedFrames)
                return
            }

            val runner = landmarkerRunner
            if (runner == null || !runner.isReady) {
                inferenceInFlight.set(false)
                return
            }

            val mirrored = shouldMirrorFrames()
            val converted = frameConverter.convert(imageProxy, mirrorHorizontally = mirrored)

            updateLightingAndExposure(converted.luminance)

            val submitted = runner.detectAsync(
                bitmap = converted.bitmap,
                frameTimestampMs = timestampMs,
                luminance = converted.luminance,
                mirrored = mirrored
            )
            if (!submitted) {
                inferenceInFlight.set(false)
                throttler.recordDroppedFrame()
                metricsTracker.setDroppedFrames(throttler.totalDroppedFrames)
            }
        } catch (t: Throwable) {
            inferenceInFlight.set(false)
            Log.e(TAG, "Frame analysis error", t)
            _lastError.value = t.message ?: t.javaClass.simpleName
        } finally {
            imageProxy.close()
        }
    }

    private fun handleDetectionResult(bundle: HandDetectionBundle) {
        inferenceInFlight.set(false)

        val gpuActive = landmarkerRunner?.isGpuDelegateActive ?: false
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

        _isHandVisible.value = bundle.frames.isNotEmpty()
        _luminance.value = bundle.averageLuminance
        _lightingStatus.value = status
        _lowLightDetected.value = isLowLight
        _metrics.value = metricsTracker.snapshot(
            nowMs = bundle.timestampMs,
            thermalStatus = readThermalStatus(),
            gpuDelegateActive = gpuActive,
            lowLightDetected = isLowLight,
            exposureCompensationActive = _exposureCompensationActive.value
        )

        _handFrames.tryEmit(bundle.frames)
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
        inferenceInFlight.set(false)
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

        landmarkerRunner?.close()
        landmarkerRunner = null

        frameConverter.release()

        analysisExecutor?.shutdownNow()
        analysisExecutor = null

        _metrics.value = DiagnosticMetrics(timestampMs = SystemClock.uptimeMillis())
    }

    private fun shouldMirrorFrames(): Boolean = useFrontCamera && mirrorCamera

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

    companion object {
        private const val TAG = "CameraXHandTracker"
    }
}
