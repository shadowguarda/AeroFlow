package com.aeroflow.gesture.custom

import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.GestureMode
import com.aeroflow.gesture.features.GestureFeatureVector

/**
 * State returned when stepping a [MultiStepSequenceFsm] instance.
 */
data class SequenceStepResult(
    val completed: Boolean,
    val currentStepIndex: Int,
    val totalSteps: Int,
    val confidence: Float,
    val timedOut: Boolean = false,
    val resetOutOfOrder: Boolean = false
)

/**
 * Ordered finite state machine verifying 2–4 sequential hand poses within a configurable timeout.
 */
class MultiStepSequenceFsm(
    val definitionId: String,
    private val stepTemplates: List<FloatArray>,
    val stepMatchThreshold: Float = 0.78f,
    val stepTimeoutMs: Long = 1_500L,
    private val staticMatcher: StaticPoseMatcher = StaticPoseMatcher()
) {
    init {
        require(stepTemplates.size in 2..4) {
            "MultiStepSequenceFsm supports 2..4 steps, got ${stepTemplates.size}"
        }
    }

    var currentStepIndex: Int = 0
        private set
    private var lastStepTimeMs: Long = -1L
    private var cumulativeScore: Float = 0f

    fun update(featureVector: FloatArray, timestampMs: Long): SequenceStepResult {
        var timedOut = false
        var resetOutOfOrder = false

        // Timeout check when in progress.
        if (currentStepIndex > 0 && lastStepTimeMs >= 0L && (timestampMs - lastStepTimeMs) > stepTimeoutMs) {
            reset()
            return SequenceStepResult(
                completed = false,
                currentStepIndex = 0,
                totalSteps = stepTemplates.size,
                confidence = 0f,
                timedOut = true
            )
        }

        val targetScore = staticMatcher.scorePair(featureVector, stepTemplates[currentStepIndex])
        if (targetScore >= stepMatchThreshold) {
            cumulativeScore += targetScore
            lastStepTimeMs = timestampMs
            currentStepIndex++

            if (currentStepIndex >= stepTemplates.size) {
                val avgConf = (cumulativeScore / stepTemplates.size).coerceIn(0f, 1f)
                reset()
                return SequenceStepResult(
                    completed = true,
                    currentStepIndex = stepTemplates.size,
                    totalSteps = stepTemplates.size,
                    confidence = avgConf,
                    timedOut = timedOut
                )
            }

            return SequenceStepResult(
                completed = false,
                currentStepIndex = currentStepIndex,
                totalSteps = stepTemplates.size,
                confidence = targetScore,
                timedOut = timedOut
            )
        }

        // If the user is holding the previous step, keep progress without resetting.
        if (currentStepIndex > 0) {
            val prevScore = staticMatcher.scorePair(featureVector, stepTemplates[currentStepIndex - 1])
            if (prevScore >= stepMatchThreshold) {
                return SequenceStepResult(
                    completed = false,
                    currentStepIndex = currentStepIndex,
                    totalSteps = stepTemplates.size,
                    confidence = prevScore,
                    timedOut = timedOut
                )
            }

            // If a later (out-of-order) step is matched strongly, reset progress.
            for (futureIdx in (currentStepIndex + 1) until stepTemplates.size) {
                if (staticMatcher.scorePair(featureVector, stepTemplates[futureIdx]) >= stepMatchThreshold) {
                    reset()
                    resetOutOfOrder = true
                    break
                }
            }
        }

        return SequenceStepResult(
            completed = false,
            currentStepIndex = currentStepIndex,
            totalSteps = stepTemplates.size,
            confidence = targetScore,
            timedOut = timedOut,
            resetOutOfOrder = resetOutOfOrder
        )
    }

    fun reset() {
        currentStepIndex = 0
        lastStepTimeMs = -1L
        cumulativeScore = 0f
    }

    companion object {
        fun fromDefinition(
            definition: CustomGestureDefinition,
            stepTimeoutMs: Long = 1_500L
        ): MultiStepSequenceFsm? {
            if (definition.mode != GestureMode.MULTI_STEP_SEQUENCE || definition.samples.isEmpty()) {
                return null
            }
            val sample = definition.samples.first()
            val steps = when {
                sample.motionSequence.size in 2..4 ->
                    sample.motionSequence.map { StaticPoseMatcher.pointsToFloatArray(it) }
                definition.samples.size in 2..4 ->
                    definition.samples.map { StaticPoseMatcher.pointsToFloatArray(it.normalizedFeatures) }
                else -> return null
            }
            if (steps.any { it.isEmpty() }) return null
            return MultiStepSequenceFsm(
                definitionId = definition.id,
                stepTemplates = steps,
                stepMatchThreshold = definition.threshold.coerceIn(0.45f, 0.96f),
                stepTimeoutMs = stepTimeoutMs
            )
        }
    }
}
