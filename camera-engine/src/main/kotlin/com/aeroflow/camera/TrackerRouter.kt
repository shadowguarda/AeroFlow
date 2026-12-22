package com.aeroflow.camera

import android.content.Context
import android.graphics.Bitmap
import com.aeroflow.core.model.FaceBlendshapeState
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.HeadPoseState
import com.aeroflow.core.model.PerformancePreset
import com.aeroflow.core.model.PoseFrame
import com.aeroflow.core.model.ThermalGuardState
import com.aeroflow.core.model.TrackingFrame
import com.aeroflow.core.model.TrackingMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lazily routes frames to ONLY the active on-device MediaPipe model(s) for the selected
 * [TrackingMode], closing inactive runners immediately on mode switch to protect RAM
 * on mid-range devices (e.g. Helio G85 / 4 GB RAM).
 */
class TrackerRouter(
    private val context: Context,
    private val preferGpuDelegate: Boolean = false,
    private val onHandResult: (HandDetectionBundle) -> Unit,
    private val onTrackingFrame: (TrackingFrame) -> Unit,
    private val onError: (String, Throwable?) -> Unit
) {
    private val lock = Any()
    private val thermalGuard = ThermalAndBatteryGuard()
    private val scheduler = FusionCadenceScheduler(thermalGuard)

    private val handInFlight = AtomicBoolean(false)
    private val faceInFlight = AtomicBoolean(false)
    private val poseInFlight = AtomicBoolean(false)

    private var handRunner: HandLandmarkerRunner? = null
    private var faceRunner: FaceLandmarkerRunner? = null
    private var poseRunner: PoseLandmarkerRunner? = null

    @Volatile
    private var activeMode: TrackingMode = TrackingMode.HAND

    @Volatile
    private var faceBlendshapesEnabled: Boolean = false

    @Volatile
    private var activeSecondaryDivisor: Int = 1

    @Volatile
    private var lastHandFrame: HandFrame? = null

    @Volatile
    private var lastHeadPose: HeadPoseState? = null

    @Volatile
    private var lastBlendshapes: FaceBlendshapeState? = null

    @Volatile
    private var lastPoseFrame: PoseFrame? = null

    @Volatile
    private var lastLuminance: Float = 0f

    private val _trackingFrames = MutableStateFlow<TrackingFrame?>(null)
    val trackingFrames: StateFlow<TrackingFrame?> = _trackingFrames.asStateFlow()

    val currentMode: TrackingMode
        get() = activeMode

    val currentSecondaryDivisor: Int
        get() = activeSecondaryDivisor

    val isGpuDelegateActive: Boolean
        get() = (handRunner?.isGpuDelegateActive == true) ||
            (faceRunner?.isGpuDelegateActive == true) ||
            (poseRunner?.isGpuDelegateActive == true)

    val isAnyRunnerReady: Boolean
        get() = (handRunner?.isReady == true) ||
            (faceRunner?.isReady == true) ||
            (poseRunner?.isReady == true)

    /**
     * Initializes or reconfigures ONLY the runner(s) needed for [mode], closing inactive ones.
     */
    fun configure(
        mode: TrackingMode,
        handConfig: HandLandmarkerConfig,
        mirrored: Boolean,
        blendshapesEnabled: Boolean
    ) {
        synchronized(lock) {
            activeMode = mode
            faceBlendshapesEnabled = blendshapesEnabled
            scheduler.reset()
            handInFlight.set(false)
            faceInFlight.set(false)
            poseInFlight.set(false)

            val needsHand = mode == TrackingMode.HAND || mode == TrackingMode.FUSION
            val needsFace = mode == TrackingMode.HEAD ||
                mode == TrackingMode.FACE_EXPRESSION ||
                mode == TrackingMode.FUSION
            val needsPose = mode == TrackingMode.POSE
            val computeBlendshapes = blendshapesEnabled || mode == TrackingMode.FACE_EXPRESSION

            if (needsHand) {
                val existing = handRunner
                if (existing == null) {
                    handRunner = HandLandmarkerRunner(
                        context = context,
                        onResult = { bundle -> handleHandBundle(bundle) },
                        onError = onError
                    ).also { it.initialize(handConfig, mirrored) }
                } else {
                    existing.reconfigure(handConfig, mirrored)
                }
            } else {
                handRunner?.close()
                handRunner = null
                lastHandFrame = null
            }

            if (needsFace) {
                val existing = faceRunner
                if (existing == null) {
                    faceRunner = FaceLandmarkerRunner(
                        context = context,
                        onResult = { bundle -> handleFaceBundle(bundle) },
                        onError = onError
                    ).also {
                        it.initialize(
                            outputBlendshapes = computeBlendshapes,
                            preferGpuDelegate = preferGpuDelegate
                        )
                    }
                } else {
                    existing.reconfigure(
                        outputBlendshapes = computeBlendshapes,
                        preferGpuDelegate = preferGpuDelegate
                    )
                }
            } else {
                faceRunner?.close()
                faceRunner = null
                lastHeadPose = null
                lastBlendshapes = null
            }

            if (needsPose) {
                val existing = poseRunner
                if (existing == null) {
                    poseRunner = PoseLandmarkerRunner(
                        context = context,
                        onResult = { bundle -> handlePoseBundle(bundle) },
                        onError = onError
                    ).also { it.initialize(preferGpuDelegate = preferGpuDelegate) }
                }
            } else {
                poseRunner?.close()
                poseRunner = null
                lastPoseFrame = null
            }

            activeSecondaryDivisor = if (mode == TrackingMode.FUSION) {
                thermalGuard.secondaryCadenceDivisor(ThermalGuardState.NORMAL)
            } else {
                1
            }
        }
    }

    /**
     * Dispatches a single frame bitmap to the active runner(s) respecting [FusionCadenceScheduler].
     * Returns `true` if at least one tracker accepted the frame.
     */
    fun dispatchFrame(
        bitmap: Bitmap,
        timestampMs: Long,
        luminance: Float,
        mirrored: Boolean,
        thermalState: ThermalGuardState
    ): Boolean {
        lastLuminance = luminance
        val decision = scheduler.nextDecision(activeMode, thermalState)
        activeSecondaryDivisor = decision.secondaryDivisor

        var submittedAny = false

        if (decision.runHand) {
            val runner = synchronized(lock) { handRunner }
            if (runner != null && runner.isReady && handInFlight.compareAndSet(false, true)) {
                val ok = runner.detectAsync(bitmap, timestampMs, luminance, mirrored)
                if (ok) {
                    submittedAny = true
                } else {
                    handInFlight.set(false)
                }
            }
        }

        if (decision.runFace) {
            val runner = synchronized(lock) { faceRunner }
            if (runner != null && runner.isReady && faceInFlight.compareAndSet(false, true)) {
                val ok = runner.detectAsync(bitmap, timestampMs)
                if (ok) {
                    submittedAny = true
                } else {
                    faceInFlight.set(false)
                }
            }
        }

        if (decision.runPose) {
            val runner = synchronized(lock) { poseRunner }
            if (runner != null && runner.isReady && poseInFlight.compareAndSet(false, true)) {
                val ok = runner.detectAsync(bitmap, timestampMs)
                if (ok) {
                    submittedAny = true
                } else {
                    poseInFlight.set(false)
                }
            }
        }

        return submittedAny
    }

    fun evaluateThermalState(
        thermalStatus: String,
        batteryPercent: Int,
        enabled: Boolean,
        lowBatteryThresholdPct: Int
    ): ThermalGuardState = thermalGuard.evaluate(
        thermalStatus = thermalStatus,
        batteryPercent = batteryPercent,
        isEnabled = enabled,
        thresholdPct = lowBatteryThresholdPct
    )

    fun clearInFlight() {
        handInFlight.set(false)
        faceInFlight.set(false)
        poseInFlight.set(false)
    }

    fun closeAll() {
        synchronized(lock) {
            handRunner?.close()
            handRunner = null
            faceRunner?.close()
            faceRunner = null
            poseRunner?.close()
            poseRunner = null
            lastHandFrame = null
            lastHeadPose = null
            lastBlendshapes = null
            lastPoseFrame = null
            clearInFlight()
            _trackingFrames.value = null
        }
    }

    private fun handleHandBundle(bundle: HandDetectionBundle) {
        handInFlight.set(false)
        lastHandFrame = bundle.frames.firstOrNull()
        onHandResult(bundle)

        val frame = TrackingFrame(
            mode = activeMode,
            handFrame = lastHandFrame,
            headPose = if (activeMode == TrackingMode.FUSION) lastHeadPose else null,
            blendshapes = if (activeMode == TrackingMode.FUSION && faceBlendshapesEnabled) lastBlendshapes else null,
            poseFrame = null,
            timestampMs = bundle.timestampMs
        )
        _trackingFrames.value = frame
        onTrackingFrame(frame)
    }

    private fun handleFaceBundle(bundle: FaceDetectionBundle) {
        faceInFlight.set(false)
        lastHeadPose = bundle.headPose
        lastBlendshapes = bundle.blendshapes

        val frame = TrackingFrame(
            mode = activeMode,
            handFrame = if (activeMode == TrackingMode.FUSION) lastHandFrame else null,
            headPose = bundle.headPose,
            blendshapes = bundle.blendshapes,
            poseFrame = null,
            timestampMs = bundle.timestampMs
        )
        _trackingFrames.value = frame
        onTrackingFrame(frame)

        // In standalone HEAD/FACE_EXPRESSION mode, emit a metrics update via onHandResult hook with empty hands.
        if (activeMode != TrackingMode.FUSION) {
            onHandResult(
                HandDetectionBundle(
                    frames = emptyList(),
                    inferenceTimeMs = bundle.inferenceTimeMs,
                    timestampMs = bundle.timestampMs,
                    frameWidth = bundle.frameWidth,
                    frameHeight = bundle.frameHeight,
                    averageLuminance = lastLuminance
                )
            )
        }
    }

    private fun handlePoseBundle(bundle: PoseDetectionBundle) {
        poseInFlight.set(false)
        lastPoseFrame = bundle.poseFrame

        val frame = TrackingFrame(
            mode = activeMode,
            handFrame = null,
            headPose = null,
            blendshapes = null,
            poseFrame = bundle.poseFrame,
            timestampMs = bundle.timestampMs
        )
        _trackingFrames.value = frame
        onTrackingFrame(frame)

        onHandResult(
            HandDetectionBundle(
                frames = emptyList(),
                inferenceTimeMs = bundle.inferenceTimeMs,
                timestampMs = bundle.timestampMs,
                frameWidth = bundle.frameWidth,
                frameHeight = bundle.frameHeight,
                averageLuminance = lastLuminance
            )
        )
    }
}
