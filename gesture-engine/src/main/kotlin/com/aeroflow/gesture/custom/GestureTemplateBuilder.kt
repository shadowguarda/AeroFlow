package com.aeroflow.gesture.custom

import com.aeroflow.core.model.GestureMode
import com.aeroflow.core.model.GestureSample
import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.Point3D
import com.aeroflow.gesture.features.HandLandmarkNormalizer
import java.util.UUID

/**
 * Builds normalized [GestureSample] templates and averaged centroids from recorded [HandFrame] bursts.
 */
class GestureTemplateBuilder(
    private val normalizer: HandLandmarkNormalizer = HandLandmarkNormalizer(mirrorLeftToRight = true)
) {
    /**
     * Builds a [GestureMode.STATIC_POSE] sample by averaging normalized landmarks across a burst.
     */
    fun buildStaticSample(
        frames: List<HandFrame>,
        sampleId: String = UUID.randomUUID().toString()
    ): GestureSample {
        val valid = frames.filter { it.isValid }
        require(valid.isNotEmpty()) { "Cannot build static sample from empty/invalid frame list" }

        val normalizedList = valid.map { normalizer.normalize(it).points }
        val centroid = computePointCentroid(normalizedList)
        val duration = (valid.last().timestampMs - valid.first().timestampMs).coerceAtLeast(0L)

        return GestureSample(
            id = sampleId,
            mode = GestureMode.STATIC_POSE,
            normalizedFeatures = centroid,
            motionSequence = emptyList(),
            durationMs = duration,
            recordedAtMs = valid.last().timestampMs
        )
    }

    /**
     * Builds a [GestureMode.DYNAMIC_MOTION] sample containing a normalized landmark sequence
     * resampled to at most [maxSequenceLength] frames for bounded DTW cost.
     */
    fun buildDynamicSample(
        frames: List<HandFrame>,
        sampleId: String = UUID.randomUUID().toString(),
        maxSequenceLength: Int = 24
    ): GestureSample {
        val valid = frames.filter { it.isValid }
        require(valid.size >= 2) { "Dynamic gesture sample requires at least 2 valid frames" }

        val normalizedSeq = valid.map { normalizer.normalize(it).points }
        val resampled = resampleSequence(normalizedSeq, maxSequenceLength)
        val duration = (valid.last().timestampMs - valid.first().timestampMs).coerceAtLeast(0L)

        return GestureSample(
            id = sampleId,
            mode = GestureMode.DYNAMIC_MOTION,
            normalizedFeatures = resampled.last(),
            motionSequence = resampled,
            durationMs = duration,
            recordedAtMs = valid.last().timestampMs
        )
    }

    /**
     * Builds a [GestureMode.MULTI_STEP_SEQUENCE] sample from 2–4 recorded step bursts.
     */
    fun buildMultiStepSample(
        stepBursts: List<List<HandFrame>>,
        sampleId: String = UUID.randomUUID().toString()
    ): GestureSample {
        require(stepBursts.size in 2..4) { "Multi-step sequence requires 2..4 step bursts" }
        val stepCentroids = stepBursts.map { burst ->
            val valid = burst.filter { it.isValid }
            require(valid.isNotEmpty()) { "Each step burst must contain at least one valid frame" }
            computePointCentroid(valid.map { normalizer.normalize(it).points })
        }
        val firstTs = stepBursts.first().firstOrNull()?.timestampMs ?: 0L
        val lastTs = stepBursts.last().lastOrNull()?.timestampMs ?: firstTs

        return GestureSample(
            id = sampleId,
            mode = GestureMode.MULTI_STEP_SEQUENCE,
            normalizedFeatures = stepCentroids.last(),
            motionSequence = stepCentroids,
            durationMs = (lastTs - firstTs).coerceAtLeast(0L),
            recordedAtMs = lastTs
        )
    }

    /**
     * Computes element-wise centroid of a list of normalized landmark lists.
     */
    fun computePointCentroid(samples: List<List<Point3D>>): List<Point3D> {
        require(samples.isNotEmpty()) { "Sample list cannot be empty" }
        val count = samples.first().size
        val sumX = FloatArray(count)
        val sumY = FloatArray(count)
        val sumZ = FloatArray(count)
        var used = 0

        for (s in samples) {
            if (s.size != count) continue
            for (i in 0 until count) {
                sumX[i] += s[i].x
                sumY[i] += s[i].y
                sumZ[i] += s[i].z
            }
            used++
        }
        require(used > 0) { "No samples matched landmark count $count" }
        val inv = 1f / used
        return List(count) { i ->
            Point3D(sumX[i] * inv, sumY[i] * inv, sumZ[i] * inv)
        }
    }

    private fun resampleSequence(
        sequence: List<List<Point3D>>,
        maxLength: Int
    ): List<List<Point3D>> {
        if (sequence.size <= maxLength || maxLength < 2) return sequence
        val out = ArrayList<List<Point3D>>(maxLength)
        val step = (sequence.size - 1).toFloat() / (maxLength - 1)
        for (i in 0 until maxLength) {
            val idx = (i * step).toInt().coerceIn(0, sequence.lastIndex)
            out.add(sequence[idx])
        }
        return out
    }
}
