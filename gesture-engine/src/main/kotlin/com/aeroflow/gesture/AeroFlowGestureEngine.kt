package com.aeroflow.gesture

import com.aeroflow.core.model.AirMouseState
import com.aeroflow.core.model.AppSettings
import com.aeroflow.core.model.BuiltInGesture
import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.GestureEvent
import com.aeroflow.core.model.GestureIdentifier
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.Point3D
import com.aeroflow.core.ports.GestureEnginePort
import com.aeroflow.gesture.builtin.CooldownTracker
import com.aeroflow.gesture.builtin.DynamicMotionClassifier
import com.aeroflow.gesture.builtin.GestureCandidate
import com.aeroflow.gesture.builtin.StabilityTracker
import com.aeroflow.gesture.builtin.StaticPoseClassifier
import com.aeroflow.gesture.custom.CustomGestureMatcher
import com.aeroflow.gesture.features.HandFeatureExtractor
import com.aeroflow.gesture.features.HandFeatures
import com.aeroflow.gesture.filter.OneEuroFilter3D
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
 * Combines One-Euro cursor smoothing, normalized hand feature extraction, deterministic
 * built-in pose & dynamic motion classifiers, custom few-shot template/DTW/FSM matching,
 * temporal stability confirmation, and per-gesture cooldown debouncing.
 */
class AeroFlowGestureEngine(
    private val featureExtractor: HandFeatureExtractor = HandFeatureExtractor(),
    private val staticPoseClassifier: StaticPoseClassifier = StaticPoseClassifier(),
    private val dynamicMotionClassifier: DynamicMotionClassifier = DynamicMotionClassifier(),
    private val customGestureMatcher: CustomGestureMatcher = CustomGestureMatcher(),
    private val stabilityTracker: StabilityTracker = StabilityTracker(requiredFrames = 3),
    private val cooldownTracker: CooldownTracker = CooldownTracker(defaultCooldownMs = 450L),
    private val maxHistoryEntries: Int = 25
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

    private val cursorFilter = OneEuroFilter3D(minCutoff = 1.4f, beta = 0.06f, dCutoff = 1.0f)
    private val historyBuffer = ArrayDeque<GestureEvent>(maxHistoryEntries + 1)

    @Volatile
    private var settings: AppSettings = AppSettings()

    private var dwellAnchor: Point3D? = null
    private var dwellStartMs: Long = -1L
    private var pinchDragStartMs: Long = -1L

    override fun processHandFrames(frames: List<HandFrame>) {
        val validFrames = frames.filter { it.isValid }
        if (validFrames.isEmpty()) {
            _activeHandFeatures.value = emptyList()
            _stabilityMeter.value = 0f
            stabilityTracker.update(null, System.currentTimeMillis())
            updateAirMouse(null)
            return
        }

        val currentSettings = settings
        val extracted = ArrayList<HandFeatures>(validFrames.size)
        for (frame in validFrames) {
            extracted.add(featureExtractor.extract(frame))
        }
        _activeHandFeatures.value = extracted

        val primary = extracted[0]
        val secondary = if (extracted.size > 1) extracted[1] else null
        val now = primary.timestampMs

        // Update air mouse state if enabled.
        if (currentSettings.airMouseEnabled) {
            updateAirMouse(primary)
        } else {
            updateAirMouse(null)
        }

        val minConf = currentSettings.minConfidenceThreshold
        val includeExp = currentSettings.enableExperimentalGestures

        // 1. Custom gestures first (user-trained templates take priority over built-ins).
        val customMatch = customGestureMatcher.match(primary, currentSettings.globalSensitivity)
        if (customMatch != null && customMatch.confidence >= minConf) {
            val event = GestureEvent(
                identifier = GestureIdentifier.Custom(customMatch.definition.id, customMatch.definition.name),
                confidence = customMatch.confidence,
                stability = 1f,
                handedness = primary.handedness,
                timestampMs = now,
                metadata = mapOf(
                    "mode" to customMatch.mode.name,
                    "margin" to "%.3f".format(customMatch.margin)
                )
            )
            emitEvent(event)
            _stabilityMeter.value = 1f
            return
        }

        // 2. Dynamic motions (single-hand & two-hand).
        val dynamicCandidates = dynamicMotionClassifier.classify(
            features = primary,
            secondaryHand = secondary,
            includeExperimental = includeExp
        )
        for (candidate in dynamicCandidates) {
            if (!includeExp && candidate.gesture.experimental) continue
            if (candidate.confidence < minConf) continue
            val key = "builtin:${candidate.gesture.name}"
            if (cooldownTracker.tryTrigger(key, now, currentSettings.globalCooldownMs)) {
                val event = GestureEvent(
                    identifier = GestureIdentifier.BuiltIn(candidate.gesture),
                    confidence = candidate.confidence,
                    stability = 1f,
                    handedness = primary.handedness,
                    timestampMs = now,
                    metadata = candidate.metadata
                )
                emitEvent(event)
                _stabilityMeter.value = 1f
                return
            }
        }

        // 3. Static pose classification with multi-frame stability gating.
        val poseCandidate: GestureCandidate? = staticPoseClassifier.classify(primary)
        if (poseCandidate != null &&
            poseCandidate.confidence >= minConf &&
            (includeExp || !poseCandidate.gesture.experimental)
        ) {
            val key = "builtin:${poseCandidate.gesture.name}"
            val stabilityState = stabilityTracker.update(key, now)
            _stabilityMeter.value = stabilityState.stability

            if (stabilityState.isStable &&
                cooldownTracker.tryTrigger(key, now, currentSettings.globalCooldownMs)
            ) {
                val event = GestureEvent(
                    identifier = GestureIdentifier.BuiltIn(poseCandidate.gesture),
                    confidence = poseCandidate.confidence,
                    stability = stabilityState.stability,
                    handedness = primary.handedness,
                    timestampMs = now,
                    metadata = poseCandidate.metadata
                )
                emitEvent(event)
            }
        } else {
            val stabilityState = stabilityTracker.update(null, now)
            _stabilityMeter.value = stabilityState.stability
        }
    }

    override fun updateSettings(settings: AppSettings) {
        this.settings = settings
        cooldownTracker.defaultCooldownMs = settings.globalCooldownMs
        dynamicMotionClassifier.holdStillDurationMs = 650L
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
        cursorFilter.reset()
        dwellAnchor = null
        dwellStartMs = -1L
        pinchDragStartMs = -1L
        _activeHandFeatures.value = emptyList()
        _stabilityMeter.value = 0f
        _airMouseState.value = AirMouseState()
        historyBuffer.clear()
        _recentHistory.value = emptyList()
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
