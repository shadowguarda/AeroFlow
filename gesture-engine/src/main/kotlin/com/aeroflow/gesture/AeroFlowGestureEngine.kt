package com.aeroflow.gesture

import com.aeroflow.core.model.AirMouseState
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.FaceBlendshapeState
import com.aeroflow.core.model.GestureEvent
import com.aeroflow.core.model.GestureIdentifier
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.HeadPoseState
import com.aeroflow.core.model.HysteresisState
import com.aeroflow.core.model.LandmarkReplayFrame
import com.aeroflow.core.model.Point3D
import com.aeroflow.core.model.PoseFrame
import com.aeroflow.core.model.SleepGuardState
import com.aeroflow.core.model.TrackingFrame
import com.aeroflow.core.model.TrackingMode
import com.aeroflow.core.ports.GestureEnginePort
import com.aeroflow.gesture.builtin.CooldownTracker
import com.aeroflow.gesture.builtin.DynamicMotionClassifier
import com.aeroflow.gesture.builtin.FaceExpressionClassifier
import com.aeroflow.gesture.builtin.GestureCandidate
import com.aeroflow.gesture.builtin.HeadPoseGestureClassifier
import com.aeroflow.gesture.builtin.HysteresisGate
import com.aeroflow.gesture.builtin.MotionEnergyGate
import com.aeroflow.gesture.builtin.PoseGestureClassifier
import com.aeroflow.gesture.builtin.StabilityTracker
import com.aeroflow.gesture.builtin.StaticPoseClassifier
import com.aeroflow.gesture.custom.CustomGestureMatcher
import com.aeroflow.gesture.features.HandFeatureExtractor
import com.aeroflow.gesture.features.HandFeatures
import com.aeroflow.gesture.filter.HandLandmarkSmoother
import com.aeroflow.gesture.filter.OneEuroFilter3D
import com.aeroflow.gesture.pipeline.ContextAwareCooldownPolicy
import com.aeroflow.gesture.pipeline.IntentClutchGate
import com.aeroflow.gesture.pipeline.LandmarkReplayBuffer
import com.aeroflow.gesture.pipeline.SignalQualityMeter
import com.aeroflow.gesture.pipeline.SleepAwayGuard
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Offline, zero-mock AeroFlow gesture recognition engine implementing [GestureEnginePort].
 *
 * Phase 2 upgrades:
 * - Adaptive per-landmark 3D One-Euro smoothing (21 reusable filters per hand slot)
 * - Enter/exit hysteresis state machine (`IDLE -> ARMED -> TRIGGERED -> COOLDOWN -> IDLE`)
 * - Motion-energy gate rejecting micro-jitter before dynamic swipes/flicks arm
 * - Variance-weighted custom static matcher + trimmed velocity-fused path-normalized DTW
 * - Live diagnostic StateFlows: `hysteresisState`, `fingertipTrail`, `pinchDistanceRatio`,
 *   `activeSequenceStep`, `activeSequenceTotal`
 */
class AeroFlowGestureEngine(
    private val featureExtractor: HandFeatureExtractor = HandFeatureExtractor(),
    private val staticPoseClassifier: StaticPoseClassifier = StaticPoseClassifier(),
    private val dynamicMotionClassifier: DynamicMotionClassifier = DynamicMotionClassifier(),
    private val customGestureMatcher: CustomGestureMatcher = CustomGestureMatcher(),
    private val stabilityTracker: StabilityTracker = StabilityTracker(requiredFrames = 3),
    private val cooldownTracker: CooldownTracker = CooldownTracker(defaultCooldownMs = 450L),
    private val hysteresisGate: HysteresisGate = HysteresisGate(),
    private val motionEnergyGate: MotionEnergyGate = MotionEnergyGate(),
    private val headPoseClassifier: HeadPoseGestureClassifier = HeadPoseGestureClassifier(),
    private val faceExpressionClassifier: FaceExpressionClassifier = FaceExpressionClassifier(),
    private val poseGestureClassifier: PoseGestureClassifier = PoseGestureClassifier(),
    private val intentClutchGate: IntentClutchGate = IntentClutchGate(),
    private val cooldownPolicy: ContextAwareCooldownPolicy = ContextAwareCooldownPolicy(),
    private val signalQualityMeter: SignalQualityMeter = SignalQualityMeter(),
    private val maxHistoryEntries: Int = 25,
    private val maxTrailPoints: Int = 16,
    private val sleepAwayGuard: SleepAwayGuard = SleepAwayGuard(),
    private val replayBuffer: LandmarkReplayBuffer = LandmarkReplayBuffer()
) : GestureEnginePort {

    private val _gestureEvents = MutableSharedFlow<GestureEvent>(
        replay = 0,
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    override val gestureEvents: Flow<GestureEvent> = _gestureEvents.asSharedFlow()

    private val _airMouseState = MutableStateFlow(AirMouseState())
    override val airMouseState: StateFlow<AirMouseState> = _airMouseState.asStateFlow()

    private val _activeHandFeatures = MutableStateFlow<List<HandFeatures>>(emptyList())
    val activeHandFeatures: StateFlow<List<HandFeatures>> = _activeHandFeatures.asStateFlow()

    private val _stabilityMeter = MutableStateFlow(0f)
    val stabilityMeter: StateFlow<Float> = _stabilityMeter.asStateFlow()

    private val _recentHistory = MutableStateFlow<List<GestureEvent>>(emptyList())
    val recentHistory: StateFlow<List<GestureEvent>> = _recentHistory.asStateFlow()

    private val _hysteresisState = MutableStateFlow(HysteresisState.IDLE)
    val hysteresisState: StateFlow<HysteresisState> = _hysteresisState.asStateFlow()

    private val _fingertipTrail = MutableStateFlow<List<Point3D>>(emptyList())
    val fingertipTrail: StateFlow<List<Point3D>> = _fingertipTrail.asStateFlow()

    private val _pinchDistanceRatio = MutableStateFlow(1f)
    val pinchDistanceRatio: StateFlow<Float> = _pinchDistanceRatio.asStateFlow()

    private val _activeSequenceStep = MutableStateFlow(0)
    val activeSequenceStep: StateFlow<Int> = _activeSequenceStep.asStateFlow()

    private val _activeSequenceTotal = MutableStateFlow(0)
    val activeSequenceTotal: StateFlow<Int> = _activeSequenceTotal.asStateFlow()

    private val _headPoseState = MutableStateFlow<HeadPoseState?>(null)
    val headPoseState: StateFlow<HeadPoseState?> = _headPoseState.asStateFlow()

    private val _faceBlendshapeState = MutableStateFlow<FaceBlendshapeState?>(null)
    val faceBlendshapeState: StateFlow<FaceBlendshapeState?> = _faceBlendshapeState.asStateFlow()

    private val _poseFrame = MutableStateFlow<PoseFrame?>(null)
    val poseFrame: StateFlow<PoseFrame?> = _poseFrame.asStateFlow()

    private val _signalQualityScore = MutableStateFlow(0f)
    val signalQualityScore: StateFlow<Float> = _signalQualityScore.asStateFlow()

    private val _signalQualityHint = MutableStateFlow("Waiting for tracking signal")
    val signalQualityHint: StateFlow<String> = _signalQualityHint.asStateFlow()

    private val _clutchEngaged = MutableStateFlow(true)
    val clutchEngaged: StateFlow<Boolean> = _clutchEngaged.asStateFlow()

    private val _headCalibrated = MutableStateFlow(false)
    val headCalibrated: StateFlow<Boolean> = _headCalibrated.asStateFlow()

    private val _sleepGuardState = MutableStateFlow(SleepGuardState.AWAKE)
    val sleepGuardState: StateFlow<SleepGuardState> = _sleepGuardState.asStateFlow()

    private val _lastMisfireReason = MutableStateFlow<String?>(null)
    val lastMisfireReason: StateFlow<String?> = _lastMisfireReason.asStateFlow()

    // Preallocated per-hand 21-landmark adaptive 3D One-Euro smoothers (up to 2 hands).
    private val landmarkSmoothers = arrayOf(
        HandLandmarkSmoother(minCutoff = 1.3f, beta = 0.05f, dCutoff = 1.0f),
        HandLandmarkSmoother(minCutoff = 1.3f, beta = 0.05f, dCutoff = 1.0f)
    )
    private val cursorFilter = OneEuroFilter3D(minCutoff = 1.4f, beta = 0.06f, dCutoff = 1.0f)
    private val historyBuffer = ArrayDeque<GestureEvent>(maxHistoryEntries + 1)
    private val trailBuffer = ArrayDeque<Point3D>(maxTrailPoints + 1)

    @Volatile
    private var settings: AppSettings = AppSettings()

    private var dwellAnchor: Point3D? = null
    private var dwellStartMs: Long = -1L
    private var pinchDragStartMs: Long = -1L

    /**
     * One-tap resume from [SleepGuardState.AUTO_PAUSED] back to [SleepGuardState.AWAKE].
     */
    fun resumeFromSleepGuard(nowMs: Long = System.currentTimeMillis()) {
        _sleepGuardState.value = sleepAwayGuard.resume(nowMs)
    }

    /**
     * Returns a RAM-only snapshot of normalized landmark frames from the last 3 seconds.
     */
    fun getReplaySnapshot(nowMs: Long = System.currentTimeMillis()): List<LandmarkReplayFrame> {
        return replayBuffer.snapshot(nowMs)
    }

    /**
     * Clears the RAM-only landmark replay buffer and last misfire reason.
     */
    fun clearReplayBuffer() {
        replayBuffer.clear()
        _lastMisfireReason.value = null
    }

    /**
     * Recalibrates the neutral head pose baseline to the user's current head orientation.
     */
    fun recenterHead() {
        headPoseClassifier.recenter()
        _headCalibrated.value = headPoseClassifier.isCalibrated
    }

    /**
     * Multi-modal entry point processing a unified [TrackingFrame] across
     * `HAND`, `HEAD`, `FACE_EXPRESSION`, `POSE`, and `FUSION` modes.
     */
    fun processTrackingFrame(frame: TrackingFrame) {
        val currentSettings = settings
        intentClutchGate.mode = currentSettings.intentClutchMode
        faceExpressionClassifier.blinkMinRefractoryMs = currentSettings.blinkMinRefractoryMs
        cooldownPolicy.baseCooldownMs = currentSettings.globalCooldownMs
        sleepAwayGuard.enabled = currentSettings.sleepGuardEnabled
        sleepAwayGuard.eyesClosedTimeoutMs = currentSettings.sleepEyesClosedTimeoutMs
        sleepAwayGuard.awayTimeoutMs = currentSettings.awayTimeoutMs

        val userPresent = frame.handFrame != null ||
            frame.headPose != null ||
            frame.blendshapes != null ||
            frame.poseFrame != null
        val guardState = sleepAwayGuard.update(
            blendshapes = frame.blendshapes,
            facePresent = userPresent,
            timestampMs = frame.timestampMs
        )
        _sleepGuardState.value = guardState
        if (guardState == SleepGuardState.AUTO_PAUSED) {
            val reason = sleepAwayGuard.pauseReason ?: "Auto-paused"
            replayBuffer.record(
                LandmarkReplayFrame(
                    timestampMs = frame.timestampMs,
                    landmarks = frame.handFrame?.landmarks ?: emptyList(),
                    confidence = _signalQualityScore.value,
                    stateLabel = guardState.name,
                    misfireReason = reason
                )
            )
            _lastMisfireReason.value = replayBuffer.latestMisfire()?.misfireReason
            return
        }

        when (frame.mode) {
            TrackingMode.HAND -> {
                val report = signalQualityMeter.evaluateHand(frame.handFrame)
                _signalQualityScore.value = report.score
                _signalQualityHint.value = report.hint
                val hand = frame.handFrame
                if (hand != null) {
                    processHandFrames(listOf(hand))
                } else {
                    processHandFrames(emptyList())
                }
            }

            TrackingMode.HEAD -> {
                val head = frame.headPose
                val report = signalQualityMeter.evaluateHead(head)
                _signalQualityScore.value = report.score
                _signalQualityHint.value = report.hint
                if (head != null) {
                    processHeadPose(head, frame.blendshapes, currentSettings)
                } else {
                    _headPoseState.value = null
                }
            }

            TrackingMode.FACE_EXPRESSION -> {
                val head = frame.headPose
                val bs = frame.blendshapes
                _faceBlendshapeState.value = bs
                if (head != null) {
                    val upd = headPoseClassifier.update(head)
                    _headPoseState.value = upd.calibratedPose
                    _headCalibrated.value = headPoseClassifier.isCalibrated
                }
                val report = signalQualityMeter.evaluateHead(head)
                _signalQualityScore.value = if (bs != null) maxOf(report.score, 0.75f) else report.score
                _signalQualityHint.value = if (bs != null) "Face blendshapes active" else "Waiting for face"
                val clutch = intentClutchGate.evaluate(headPose = _headPoseState.value, blendshapes = bs)
                _clutchEngaged.value = clutch
                if (bs != null && clutch) {
                    processBlendshapes(bs, currentSettings)
                }
            }

            TrackingMode.POSE -> {
                val pose = frame.poseFrame
                _poseFrame.value = pose
                val report = signalQualityMeter.evaluatePose(pose)
                _signalQualityScore.value = report.score
                _signalQualityHint.value = report.hint
                if (pose != null) {
                    processPoseFrame(pose, currentSettings)
                }
            }

            TrackingMode.FUSION -> {
                // Primary: Hand
                val handReport = signalQualityMeter.evaluateHand(frame.handFrame)
                _signalQualityScore.value = handReport.score
                _signalQualityHint.value = handReport.hint
                frame.handFrame?.let { hand ->
                    processHandFrames(listOf(hand))
                }
                // Secondary: Head (+ optional blendshapes)
                frame.headPose?.let { head ->
                    processHeadPose(head, frame.blendshapes, currentSettings)
                }
                frame.blendshapes?.let { bs ->
                    _faceBlendshapeState.value = bs
                    if (currentSettings.faceBlendshapesEnabled && _clutchEngaged.value) {
                        processBlendshapes(bs, currentSettings)
                    }
                }
            }
        }

        val confidence = _signalQualityScore.value
        val misfireReason = when {
            !_clutchEngaged.value -> "Clutch disengaged"
            userPresent && confidence in 0.001f..currentSettings.minConfidenceThreshold && _activeHandFeatures.value.isNotEmpty() ->
                "Low signal quality (${(confidence * 100).toInt()}%)"
            else -> null
        }
        val stateLabel = if (guardState != SleepGuardState.AWAKE) {
            guardState.name
        } else {
            _hysteresisState.value.name
        }
        replayBuffer.record(
            LandmarkReplayFrame(
                timestampMs = frame.timestampMs,
                landmarks = frame.handFrame?.landmarks ?: emptyList(),
                confidence = confidence,
                stateLabel = stateLabel,
                misfireReason = misfireReason
            )
        )
        _lastMisfireReason.value = replayBuffer.latestMisfire()?.misfireReason
    }

    private fun processHeadPose(
        headPose: HeadPoseState,
        blendshapes: FaceBlendshapeState?,
        currentSettings: AppSettings
    ) {
        val update = headPoseClassifier.update(headPose)
        _headPoseState.value = update.calibratedPose
        _headCalibrated.value = headPoseClassifier.isCalibrated

        val clutch = intentClutchGate.evaluate(
            headPose = update.calibratedPose,
            blendshapes = blendshapes
        )
        _clutchEngaged.value = clutch

        if (currentSettings.airMouseEnabled && (update.airMouseDeltaX != 0f || update.airMouseDeltaY != 0f)) {
            val prev = _airMouseState.value
            val nx = (prev.cursorX + update.airMouseDeltaX).coerceIn(0f, 1f)
            val ny = (prev.cursorY + update.airMouseDeltaY).coerceIn(0f, 1f)
            _airMouseState.value = prev.copy(
                active = true,
                cursorX = nx,
                cursorY = ny,
                lastUpdatedMs = headPose.timestampMs
            )
        }

        if (!clutch) return
        val candidate = update.candidate ?: return
        if (candidate.confidence < currentSettings.minConfidenceThreshold) return

        val key = "builtin:${candidate.gesture.name}"
        val cooldown = cooldownPolicy.cooldownFor(candidate.gesture, currentSettings.globalCooldownMs)
        if (cooldownTracker.tryTrigger(key, headPose.timestampMs, cooldown)) {
            _hysteresisState.value = HysteresisState.TRIGGERED
            emitEvent(
                GestureEvent(
                    identifier = GestureIdentifier.BuiltIn(candidate.gesture),
                    confidence = candidate.confidence,
                    stability = 1f,
                    handedness = com.aeroflow.core.model.Handedness.UNKNOWN,
                    timestampMs = headPose.timestampMs,
                    metadata = candidate.metadata,
                    hysteresisState = HysteresisState.TRIGGERED,
                    pinchDistanceRatio = _pinchDistanceRatio.value
                )
            )
        }
    }

    private fun processBlendshapes(
        blendshapes: FaceBlendshapeState,
        currentSettings: AppSettings
    ) {
        val candidate = faceExpressionClassifier.classify(
            state = blendshapes,
            includeExperimental = currentSettings.enableExperimentalGestures
        ) ?: return
        if (candidate.gesture.experimental && !currentSettings.enableExperimentalGestures) return
        if (candidate.confidence < currentSettings.minConfidenceThreshold) return

        val key = "builtin:${candidate.gesture.name}"
        val cooldown = cooldownPolicy.cooldownFor(candidate.gesture, currentSettings.globalCooldownMs)
        if (cooldownTracker.tryTrigger(key, blendshapes.timestampMs, cooldown)) {
            _hysteresisState.value = HysteresisState.TRIGGERED
            emitEvent(
                GestureEvent(
                    identifier = GestureIdentifier.BuiltIn(candidate.gesture),
                    confidence = candidate.confidence,
                    stability = 1f,
                    handedness = com.aeroflow.core.model.Handedness.UNKNOWN,
                    timestampMs = blendshapes.timestampMs,
                    metadata = candidate.metadata,
                    hysteresisState = HysteresisState.TRIGGERED,
                    pinchDistanceRatio = _pinchDistanceRatio.value
                )
            )
        }
    }

    private fun processPoseFrame(
        poseFrame: PoseFrame,
        currentSettings: AppSettings
    ) {
        val candidate = poseGestureClassifier.classify(poseFrame) ?: return
        if (candidate.confidence < currentSettings.minConfidenceThreshold) return

        val key = "builtin:${candidate.gesture.name}"
        val cooldown = cooldownPolicy.cooldownFor(candidate.gesture, currentSettings.globalCooldownMs)
        if (cooldownTracker.tryTrigger(key, poseFrame.timestampMs, cooldown)) {
            _hysteresisState.value = HysteresisState.TRIGGERED
            emitEvent(
                GestureEvent(
                    identifier = GestureIdentifier.BuiltIn(candidate.gesture),
                    confidence = candidate.confidence,
                    stability = 1f,
                    handedness = com.aeroflow.core.model.Handedness.UNKNOWN,
                    timestampMs = poseFrame.timestampMs,
                    metadata = candidate.metadata,
                    hysteresisState = HysteresisState.TRIGGERED,
                    pinchDistanceRatio = _pinchDistanceRatio.value
                )
            )
        }
    }

    override fun processHandFrames(frames: List<HandFrame>) {
        val validFrames = frames.filter { it.isValid }
        if (validFrames.isEmpty()) {
            _activeHandFeatures.value = emptyList()
            _stabilityMeter.value = 0f
            _pinchDistanceRatio.value = 1f
            _hysteresisState.value = hysteresisGate.update(null, 0f, false, System.currentTimeMillis()).state
            stabilityTracker.update(null, System.currentTimeMillis())
            motionEnergyGate.reset()
            trailBuffer.clear()
            _fingertipTrail.value = emptyList()
            updateAirMouse(null)
            return
        }

        val currentSettings = settings
        val extracted = ArrayList<HandFeatures>(validFrames.size)
        for (idx in validFrames.indices) {
            val rawFrame = validFrames[idx]
            val slot = rawFrame.handIndex.coerceIn(0, landmarkSmoothers.lastIndex)
            val smoothedFrame = landmarkSmoothers[slot].smooth(rawFrame)
            extracted.add(featureExtractor.extract(smoothedFrame))
        }
        _activeHandFeatures.value = extracted

        val primary = extracted[0]
        val secondary = if (extracted.size > 1) extracted[1] else null
        val now = primary.timestampMs

        _pinchDistanceRatio.value = primary.pinchRatio
        appendTrailPoint(primary.indexTip)

        // Update air mouse state if enabled.
        if (currentSettings.airMouseEnabled) {
            updateAirMouse(primary)
        } else {
            updateAirMouse(null)
        }

        val minConf = currentSettings.minConfidenceThreshold
        val includeExp = currentSettings.enableExperimentalGestures
        hysteresisGate.enterThreshold = minConf
        hysteresisGate.exitThreshold = (minConf - 0.20f).coerceIn(0.25f, minConf - 0.05f)
        hysteresisGate.cooldownMs = currentSettings.globalCooldownMs

        // 1. Custom gestures first (user-trained templates take priority over built-ins).
        val customMatch = customGestureMatcher.match(primary, currentSettings.globalSensitivity)
        _activeSequenceStep.value = customGestureMatcher.activeSequenceStep
        _activeSequenceTotal.value = customGestureMatcher.activeSequenceTotal
        if (customMatch != null && customMatch.confidence >= minConf) {
            _hysteresisState.value = HysteresisState.TRIGGERED
            val event = GestureEvent(
                identifier = GestureIdentifier.Custom(customMatch.definition.id, customMatch.definition.name),
                confidence = customMatch.confidence,
                stability = 1f,
                handedness = primary.handedness,
                timestampMs = now,
                metadata = mapOf(
                    "mode" to customMatch.mode.name,
                    "margin" to "%.3f".format(customMatch.margin)
                ),
                hysteresisState = HysteresisState.TRIGGERED,
                pinchDistanceRatio = primary.pinchRatio,
                activeSequenceStep = customMatch.activeSequenceStep,
                activeSequenceTotal = customMatch.activeSequenceTotal
            )
            emitEvent(event)
            _stabilityMeter.value = 1f
            return
        }

        // 2. Dynamic motions gated by MotionEnergyGate against micro-jitter.
        val hasMotionEnergy = motionEnergyGate.update(primary.palmCenter)
        val dynamicCandidates = dynamicMotionClassifier.classify(
            features = primary,
            secondaryHand = secondary,
            includeExperimental = includeExp
        )
        for (candidate in dynamicCandidates) {
            if (!includeExp && candidate.gesture.experimental) continue
            if (candidate.confidence < minConf) continue
            // Allow HOLD_STILL and pinch lifecycle events without high motion energy.
            val requiresEnergy = candidate.gesture.name.startsWith("SWIPE_") ||
                candidate.gesture.name.startsWith("AIR_FLICK_") ||
                candidate.gesture.name == "WAVE"
            if (requiresEnergy && !hasMotionEnergy) continue

            val key = "builtin:${candidate.gesture.name}"
            if (cooldownTracker.tryTrigger(key, now, currentSettings.globalCooldownMs)) {
                _hysteresisState.value = HysteresisState.TRIGGERED
                val event = GestureEvent(
                    identifier = GestureIdentifier.BuiltIn(candidate.gesture),
                    confidence = candidate.confidence,
                    stability = 1f,
                    handedness = primary.handedness,
                    timestampMs = now,
                    metadata = candidate.metadata,
                    hysteresisState = HysteresisState.TRIGGERED,
                    pinchDistanceRatio = primary.pinchRatio,
                    activeSequenceStep = _activeSequenceStep.value,
                    activeSequenceTotal = _activeSequenceTotal.value
                )
                emitEvent(event)
                _stabilityMeter.value = 1f
                return
            }
        }

        // 3. Static pose classification with multi-frame stability + enter/exit hysteresis gating.
        val poseCandidate: GestureCandidate? = staticPoseClassifier.classify(primary)
        if (poseCandidate != null && (includeExp || !poseCandidate.gesture.experimental)) {
            val key = "builtin:${poseCandidate.gesture.name}"
            val stabilityState = if (poseCandidate.confidence >= minConf) {
                stabilityTracker.update(key, now)
            } else {
                stabilityTracker.update(null, now)
            }
            _stabilityMeter.value = stabilityState.stability

            val hyst = hysteresisGate.update(
                candidateKey = key,
                confidence = poseCandidate.confidence,
                isStable = stabilityState.isStable,
                timestampMs = now
            )
            _hysteresisState.value = hyst.state

            if (hyst.shouldTrigger &&
                cooldownTracker.tryTrigger(key, now, currentSettings.globalCooldownMs)
            ) {
                val event = GestureEvent(
                    identifier = GestureIdentifier.BuiltIn(poseCandidate.gesture),
                    confidence = poseCandidate.confidence,
                    stability = stabilityState.stability,
                    handedness = primary.handedness,
                    timestampMs = now,
                    metadata = poseCandidate.metadata,
                    hysteresisState = hyst.state,
                    pinchDistanceRatio = primary.pinchRatio,
                    activeSequenceStep = _activeSequenceStep.value,
                    activeSequenceTotal = _activeSequenceTotal.value
                )
                emitEvent(event)
            }
        } else {
            val stabilityState = stabilityTracker.update(null, now)
            _stabilityMeter.value = stabilityState.stability
            _hysteresisState.value = hysteresisGate.update(null, 0f, false, now).state
        }
    }

    override fun updateSettings(settings: AppSettings) {
        this.settings = settings
        cooldownTracker.defaultCooldownMs = settings.globalCooldownMs
        hysteresisGate.enterThreshold = settings.minConfidenceThreshold
        hysteresisGate.exitThreshold = (settings.minConfidenceThreshold - 0.20f)
            .coerceIn(0.25f, settings.minConfidenceThreshold - 0.05f)
        hysteresisGate.cooldownMs = settings.globalCooldownMs
        dynamicMotionClassifier.holdStillDurationMs = 650L
        sleepAwayGuard.enabled = settings.sleepGuardEnabled
        sleepAwayGuard.eyesClosedTimeoutMs = settings.sleepEyesClosedTimeoutMs
        sleepAwayGuard.awayTimeoutMs = settings.awayTimeoutMs
    }

    override fun updateCustomGestures(definitions: List<CustomGestureDefinition>) {
        customGestureMatcher.updateDefinitions(definitions)
    }

    override fun reset() {
        featureExtractor.reset()
        dynamicMotionClassifier.reset()
        customGestureMatcher.reset()
        stabilityTracker.reset()
        cooldownTracker.reset()
        hysteresisGate.reset()
        motionEnergyGate.reset()
        headPoseClassifier.reset()
        faceExpressionClassifier.reset()
        poseGestureClassifier.reset()
        intentClutchGate.reset()
        signalQualityMeter.reset()
        sleepAwayGuard.reset()
        replayBuffer.clear()
        for (s in landmarkSmoothers) s.reset()
        cursorFilter.reset()
        dwellAnchor = null
        dwellStartMs = -1L
        pinchDragStartMs = -1L
        _activeHandFeatures.value = emptyList()
        _stabilityMeter.value = 0f
        _hysteresisState.value = HysteresisState.IDLE
        _pinchDistanceRatio.value = 1f
        _activeSequenceStep.value = 0
        _activeSequenceTotal.value = 0
        _headPoseState.value = null
        _faceBlendshapeState.value = null
        _poseFrame.value = null
        _signalQualityScore.value = 0f
        _signalQualityHint.value = "Waiting for tracking signal"
        _clutchEngaged.value = (intentClutchGate.mode == com.aeroflow.core.model.IntentClutchMode.OFF)
        _headCalibrated.value = false
        _sleepGuardState.value = SleepGuardState.AWAKE
        _lastMisfireReason.value = null
        trailBuffer.clear()
        _fingertipTrail.value = emptyList()
        _airMouseState.value = AirMouseState()
        historyBuffer.clear()
        _recentHistory.value = emptyList()
    }

    private fun appendTrailPoint(point: Point3D) {
        trailBuffer.addLast(point)
        while (trailBuffer.size > maxTrailPoints) {
            trailBuffer.removeFirst()
        }
        _fingertipTrail.value = trailBuffer.toList()
    }

    private fun emitEvent(event: GestureEvent) {
        _gestureEvents.tryEmit(event)
        historyBuffer.addLast(event)
        while (historyBuffer.size > maxHistoryEntries) {
            historyBuffer.removeFirst()
        }
        _recentHistory.value = historyBuffer.toList()
    }

    private fun updateAirMouse(features: HandFeatures?) {
        if (features == null) {
            if (_airMouseState.value.active) {
                _airMouseState.value = AirMouseState(active = false)
            }
            dwellAnchor = null
            dwellStartMs = -1L
            pinchDragStartMs = -1L
            return
        }

        val now = features.timestampMs
        val smoothed = cursorFilter.filter(features.indexTip, now)
        val cx = smoothed.x.coerceIn(0f, 1f)
        val cy = smoothed.y.coerceIn(0f, 1f)
        val currentPt = Point3D(cx, cy, 0f)

        val anchor = dwellAnchor
        if (anchor == null || currentPt.distanceTo(anchor) > 0.03f) {
            dwellAnchor = currentPt
            dwellStartMs = now
        }
        val dwellTargetMs = settings.airMouseDwellClickMs.coerceAtLeast(200L)
        val dwellProgress = if (dwellStartMs >= 0L) {
            ((now - dwellStartMs).toFloat() / dwellTargetMs).coerceIn(0f, 1f)
        } else {
            0f
        }

        val isDragging = if (features.isPinching) {
            if (pinchDragStartMs < 0L) pinchDragStartMs = now
            (now - pinchDragStartMs) >= 250L
        } else {
            pinchDragStartMs = -1L
            false
        }

        _airMouseState.value = AirMouseState(
            active = true,
            cursorX = cx,
            cursorY = cy,
            isPinching = features.isPinching,
            isDragging = isDragging,
            dwellProgress = dwellProgress,
            lastUpdatedMs = now
        )
    }
}
