package com.aeroflow.gesture.custom

import com.aeroflow.core.model.CustomGestureDefinition
import com.aeroflow.core.model.GestureMode
import com.aeroflow.core.model.Point3D
import com.aeroflow.gesture.features.GestureFeatureVector
import kotlin.math.exp

/**
 * Match output from a custom gesture matcher.
 */
data class CustomMatchResult(
    val definition: CustomGestureDefinition,
    val confidence: Float,
    val margin: Float,
    val mode: GestureMode
)

/**
 * Multi-sample static pose template matcher using weighted cosine similarity
 * and Euclidean distance against stored sample centroids.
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
            val centroid = computeCentroid(def) ?: continue
            val score = scorePair(query, centroid)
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
        val validSamples = definition.samples.filter { it.normalizedFeatures.isNotEmpty() }
        if (validSamples.isEmpty()) return null
        val pointCount = validSamples.first().normalizedFeatures.size
        val dim = pointCount * 3
        val sum = FloatArray(dim)
        var used = 0

        for (sample in validSamples) {
            if (sample.normalizedFeatures.size != pointCount) continue
            var idx = 0
            for (p in sample.normalizedFeatures) {
                sum[idx++] += p.x
                sum[idx++] += p.y
                sum[idx++] += p.z
            }
            used++
        }
        if (used == 0) return null
        val inv = 1f / used
        for (i in sum.indices) {
            sum[i] *= inv
        }
        return sum
    }

    fun scorePair(query: FloatArray, centroid: FloatArray): Float {
        val cosine = GestureFeatureVector.cosineSimilarity(query, centroid)
        val cosineScore = ((cosine + 1f) * 0.5f).coerceIn(0f, 1f)
        val dist = GestureFeatureVector.normalizedEuclideanDistance(query, centroid)
        val euclideanScore = exp((-dist * euclideanScale).toDouble()).toFloat().coerceIn(0f, 1f)
        return (cosineWeight * cosineScore + euclideanWeight * euclideanScore).coerceIn(0f, 1f)
    }

    companion object {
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
