package com.aeroflow.gesture.custom

import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.GestureMode
import com.aeroflow.gesture.builtin.CooldownTracker
import com.aeroflow.gesture.features.GestureFeatureVector
import com.aeroflow.gesture.features.HandFeatures

/**
 * Unified custom gesture matcher combining:
 * 1. Variance-weighted [StaticPoseMatcher] for `STATIC_POSE`
 * 2. Auto-trimmed, velocity-fused, path-length-normalized [SakoeChibaDtw] for `DYNAMIC_MOTION`
 * 3. [MultiStepSequenceFsm] for `MULTI_STEP_SEQUENCE` with live step progress tracking
 *
 * Includes per-gesture sensitivity/threshold scaling and cooldown enforcement.
 */
class CustomGestureMatcher(
    private val staticMatcher: StaticPoseMatcher = StaticPoseMatcher(),
    private val dtw: SakoeChibaDtw = SakoeChibaDtw(),
    private val cooldownTracker: CooldownTracker = CooldownTracker(defaultCooldownMs = 550L),
    private val maxTrajectoryFrames: Int = 24,
    private val sequenceTimeoutMs: Long = 1_500L
) {
    private var definitions: List<CustomGestureDefinition> = emptyList()
    private val sequenceFsms = HashMap<String, MultiStepSequenceFsm>()
    private val dynamicCache = HashMap<String, List<List<FloatArray>>>()
    private val trajectoryBuffer = ArrayDeque<FloatArray>(maxTrajectoryFrames + 1)
    private val perGestureCooldowns = HashMap<String, Long>()
    private val perGestureSensitivity = HashMap<String, Float>()

    var activeSequenceStep: Int = 0
        private set
    var activeSequenceTotal: Int = 0
        private set

    fun updateDefinitions(newDefinitions: List<CustomGestureDefinition>) {
        definitions = newDefinitions.filter { it.enabled }
        sequenceFsms.clear()
        dynamicCache.clear()
        activeSequenceStep = 0
        activeSequenceTotal = 0

        for (def in definitions) {
            when (def.mode) {
                GestureMode.DYNAMIC_MOTION -> {
                    val seqs = def.samples
                        .filter { it.motionSequence.size >= 2 }
                        .map { sample ->
                            val raw = SakoeChibaDtw.frameSequenceToFloatArrays(sample.motionSequence)
                            SakoeChibaDtw.fusePositionAndVelocity(
                                SakoeChibaDtw.trimIdleFrames(raw)
                            )
                        }
                    if (seqs.isNotEmpty()) {
                        dynamicCache[def.id] = seqs
                    }
                }
                GestureMode.MULTI_STEP_SEQUENCE -> {
                    MultiStepSequenceFsm.fromDefinition(def, sequenceTimeoutMs)?.let {
                        sequenceFsms[def.id] = it
                    }
                }
                GestureMode.STATIC_POSE -> Unit
            }
        }
    }

    fun setGestureCooldownMs(gestureId: String, cooldownMs: Long) {
        perGestureCooldowns[gestureId] = cooldownMs.coerceAtLeast(0L)
    }

    fun setGestureSensitivity(gestureId: String, sensitivity: Float) {
        perGestureSensitivity[gestureId] = sensitivity.coerceIn(0.5f, 1.5f)
    }

    fun match(features: HandFeatures, globalSensitivity: Float = 1.0f): CustomMatchResult? {
        if (definitions.isEmpty()) {
            activeSequenceStep = 0
            activeSequenceTotal = 0
            return null
        }

        val landmarkVec = GestureFeatureVector.fromNormalizedPoints(features.normalized.points).values
        trajectoryBuffer.addLast(landmarkVec)
        while (trajectoryBuffer.size > maxTrajectoryFrames) {
            trajectoryBuffer.removeFirst()
        }

        val now = features.timestampMs
        val thresholdScale = (1f / globalSensitivity.coerceIn(0.5f, 1.5f)).coerceIn(0.65f, 1.35f)

        // 1. Multi-step sequence FSMs take highest priority when completing.
        var bestProgressStep = 0
        var bestProgressTotal = 0
        for (def in definitions) {
            if (def.mode != GestureMode.MULTI_STEP_SEQUENCE) continue
            val fsm = sequenceFsms[def.id] ?: continue
            val step = fsm.update(landmarkVec, now)
            if (step.completed && cooldownTracker.tryTrigger(def.id, now, perGestureCooldowns[def.id])) {
                activeSequenceStep = step.totalSteps
                activeSequenceTotal = step.totalSteps
                return CustomMatchResult(
                    definition = def,
                    confidence = step.confidence,
                    margin = step.confidence,
                    mode = GestureMode.MULTI_STEP_SEQUENCE,
                    activeSequenceStep = step.totalSteps,
                    activeSequenceTotal = step.totalSteps
                )
            }
            if (step.currentStepIndex > bestProgressStep) {
                bestProgressStep = step.currentStepIndex
                bestProgressTotal = step.totalSteps
            }
        }
        activeSequenceStep = bestProgressStep
        activeSequenceTotal = bestProgressTotal

        // 2. Dynamic motion DTW matching.
        val dynamicMatch = matchDynamic(now, thresholdScale)
        if (dynamicMatch != null &&
            cooldownTracker.tryTrigger(dynamicMatch.definition.id, now, perGestureCooldowns[dynamicMatch.definition.id])
        ) {
            return dynamicMatch
        }

        // 3. Static pose centroid template matching.
        val staticMatch = staticMatcher.match(landmarkVec, definitions, thresholdScale)
        if (staticMatch != null &&
            cooldownTracker.tryTrigger(staticMatch.definition.id, now, perGestureCooldowns[staticMatch.definition.id])
        ) {
            return staticMatch
        }

        return null
    }

    fun reset() {
        trajectoryBuffer.clear()
        sequenceFsms.values.forEach { it.reset() }
        cooldownTracker.reset()
        activeSequenceStep = 0
        activeSequenceTotal = 0
    }

    private fun matchDynamic(nowMs: Long, thresholdScale: Float): CustomMatchResult? {
        if (trajectoryBuffer.size < 4 || dynamicCache.isEmpty()) return null
        val trimmed = SakoeChibaDtw.trimIdleFrames(trajectoryBuffer.toList())
        val querySeq = SakoeChibaDtw.fusePositionAndVelocity(trimmed)

        var bestDef: CustomGestureDefinition? = null
        var bestConf = -1f
        var secondConf = -1f

        for (def in definitions) {
            if (def.mode != GestureMode.DYNAMIC_MOTION) continue
            val templates = dynamicCache[def.id] ?: continue
            if (!cooldownTracker.canTrigger(def.id, nowMs, perGestureCooldowns[def.id])) continue

            var minDist = Float.POSITIVE_INFINITY
            for (tpl in templates) {
                val dist = dtw.distance(querySeq, tpl, earlyAbandonThreshold = minDist)
                if (dist < minDist) {
                    minDist = dist
                }
            }
            val conf = dtw.distanceToConfidence(minDist)
            if (conf > bestConf) {
                secondConf = bestConf
                bestConf = conf
                bestDef = def
            } else if (conf > secondConf) {
                secondConf = conf
            }
        }

        val winner = bestDef ?: return null
        val sens = perGestureSensitivity[winner.id] ?: 1.0f
        val required = ((winner.threshold * thresholdScale) / sens).coerceIn(0.35f, 0.96f)
        if (bestConf < required) return null

        val margin = if (secondConf >= 0f) bestConf - secondConf else bestConf
        return CustomMatchResult(
            definition = winner,
            confidence = bestConf,
            margin = margin.coerceIn(0f, 1f),
            mode = GestureMode.DYNAMIC_MOTION
        )
    }
}
