package com.aeroflow.gesture.custom

import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.GestureMode
import com.aeroflow.core.model.Point3D
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Match output from a custom gesture matcher.
 */
data class CustomMatchResult(
    val definition: CustomGestureDefinition,
    val confidence: Float,
    val margin: Float,
    val mode: GestureMode,
    val activeSequenceStep: Int = 0,
    val activeSequenceTotal: Int = 0
)

/**
 * Precomputed centroid and inverse-variance per-feature weights for a static gesture template.
 */
data class WeightedStaticTemplate(
    val centroid: FloatArray,
    val weights: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is WeightedStaticTemplate) return false
        return centroid.contentEquals(other.centroid) && weights.contentEquals(other.weights)
    }

    override fun hashCode(): Int {
        return 31 * centroid.contentHashCode() + weights.contentHashCode()
    }
}

/**
 * Multi-sample static pose template matcher using variance-weighted cosine similarity
 * and weighted Euclidean distance against stored sample centroids, with confidence margin
 * rejection against the second-closest registered gesture.
 *
 * Honest template matching — not a neural network.
 */
class StaticPoseMatcher(
    private val cosineWeight: Float = 0.65f,
    private val euclideanWeight: Float = 0.35f,
    private val minMargin: Float = 0.05f,
    private val euclideanScale: Float = 1.6f
) {
    /**
     * Scores a normalized landmark feature vector against all enabled [GestureMode.STATIC_POSE]
     * definitions and returns the best match only if it clears its threshold and [minMargin].
     */
    fun match(
        query: FloatArray,
        definitions: List<CustomGestureDefinition>,
        thresholdScale: Float = 1.0f
    ): CustomMatchResult? {
        var bestDef: CustomGestureDefinition? = null
        var bestScore = -1f
        var secondBestScore = -1f

        for (def in definitions) {
            if (!def.enabled || def.mode != GestureMode.STATIC_POSE || def.samples.isEmpty()) continue
            val template = computeWeightedTemplate(def) ?: continue
            val score = scorePairWeighted(query, template.centroid, template.weights)
            if (score > bestScore) {
                secondBestScore = bestScore
                bestScore = score
                bestDef = def
            } else if (score > secondBestScore) {
                secondBestScore = score
            }
        }

        val winner = bestDef ?: return null
        val required = (winner.threshold * thresholdScale).coerceIn(0.35f, 0.98f)
        val margin = if (secondBestScore >= 0f) bestScore - secondBestScore else bestScore
        if (bestScore < required) return null
        if (secondBestScore >= 0f && margin < minMargin) return null

        return CustomMatchResult(
            definition = winner,
            confidence = bestScore.coerceIn(0f, 1f),
            margin = margin.coerceIn(0f, 1f),
            mode = GestureMode.STATIC_POSE
        )
    }

    /**
     * Computes the element-wise centroid FloatArray from all static samples of a gesture definition.
     */
    fun computeCentroid(definition: CustomGestureDefinition): FloatArray? {
        return computeWeightedTemplate(definition)?.centroid
    }

    /**
     * Computes centroid and normalized inverse-variance weights across all samples of [definition].
     * Consistent (low-variance) features receive higher weight; noisy features are down-weighted.
     */
    fun computeWeightedTemplate(definition: CustomGestureDefinition): WeightedStaticTemplate? {
        val validSamples = definition.samples.filter { it.normalizedFeatures.isNotEmpty() }
        if (validSamples.isEmpty()) return null
        val pointCount = validSamples.first().normalizedFeatures.size
        val dim = pointCount * 3
        val centroid = FloatArray(dim)
        var used = 0

        for (sample in validSamples) {
            if (sample.normalizedFeatures.size != pointCount) continue
            var idx = 0
            for (p in sample.normalizedFeatures) {
                centroid[idx++] += p.x
                centroid[idx++] += p.y
                centroid[idx++] += p.z
            }
            used++
        }
        if (used == 0) return null
        val inv = 1f / used
        for (i in 0 until dim) {
            centroid[i] *= inv
        }

        val weights = FloatArray(dim) { 1f }
        if (used >= 2) {
            val variance = FloatArray(dim)
            for (sample in validSamples) {
                if (sample.normalizedFeatures.size != pointCount) continue
                var idx = 0
                for (p in sample.normalizedFeatures) {
                    val dx = p.x - centroid[idx]
                    variance[idx] += dx * dx
                    idx++
                    val dy = p.y - centroid[idx]
                    variance[idx] += dy * dy
                    idx++
                    val dz = p.z - centroid[idx]
                    variance[idx] += dz * dz
                    idx++
                }
            }
            var weightSum = 0.0
            for (i in 0 until dim) {
                val v = variance[i] * inv
                val rawWeight = (1f / (v + VARIANCE_EPSILON)).coerceIn(MIN_FEATURE_WEIGHT, MAX_FEATURE_WEIGHT)
                weights[i] = rawWeight
                weightSum += rawWeight
            }
            val meanWeight = (weightSum / dim).toFloat().coerceAtLeast(1e-5f)
            val normScale = 1f / meanWeight
            for (i in 0 until dim) {
                weights[i] *= normScale
            }
        }

        return WeightedStaticTemplate(centroid = centroid, weights = weights)
    }

    fun scorePair(query: FloatArray, centroid: FloatArray): Float {
        return scorePairWeighted(query, centroid, weights = null)
    }

    fun scorePairWeighted(query: FloatArray, centroid: FloatArray, weights: FloatArray?): Float {
        val len = minOf(query.size, centroid.size, weights?.size ?: Int.MAX_VALUE)
        if (len == 0) return 0f

        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        var diffSqSum = 0.0
        var weightSum = 0.0

        for (i in 0 until len) {
            val w = (weights?.get(i) ?: 1f).toDouble()
            val qa = query[i].toDouble()
            val cb = centroid[i].toDouble()
            val d = qa - cb
            dot += w * qa * cb
            normA += w * qa * qa
            normB += w * cb * cb
            diffSqSum += w * d * d
            weightSum += w
        }

        val denom = sqrt(normA) * sqrt(normB)
        val cosine = if (denom < 1e-6) 0f else (dot / denom).toFloat().coerceIn(-1f, 1f)
        val cosineScore = ((cosine + 1f) * 0.5f).coerceIn(0f, 1f)
        val wDist = if (weightSum < 1e-6) 0f else sqrt(diffSqSum / weightSum).toFloat()
        val euclideanScore = exp((-wDist * euclideanScale).toDouble()).toFloat().coerceIn(0f, 1f)
        return (cosineWeight * cosineScore + euclideanWeight * euclideanScore).coerceIn(0f, 1f)
    }

    companion object {
        private const val VARIANCE_EPSILON = 0.015f
        private const val MIN_FEATURE_WEIGHT = 0.25f
        private const val MAX_FEATURE_WEIGHT = 6.0f

        fun pointsToFloatArray(points: List<Point3D>): FloatArray {
            val out = FloatArray(points.size * 3)
            var idx = 0
            for (p in points) {
                out[idx++] = p.x
                out[idx++] = p.y
                out[idx++] = p.z
            }
            return out
        }
    }
}
