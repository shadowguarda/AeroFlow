package com.aeroflow.gesture.custom

import com.aeroflow.core.model.Point3D
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Sakoe-Chiba banded Dynamic Time Warping (DTW) matcher with early-abandon pruning
 * and reusable rolling row buffers to minimize GC pressure on mobile CPUs (e.g., Helio G85).
 */
class SakoeChibaDtw(
    private val bandRatio: Float = 0.25f
) {
    private var prevRow = FloatArray(0)
    private var currRow = FloatArray(0)

    /**
     * Computes normalized average per-step Euclidean DTW distance between two frame sequences.
     *
     * @param earlyAbandonThreshold Optional upper bound; if the minimum cost in any row exceeds
     *   this scaled bound, computation aborts early and returns [Float.POSITIVE_INFINITY].
     */
    fun distance(
        seqA: List<FloatArray>,
        seqB: List<FloatArray>,
        bandWidthOverride: Int? = null,
        earlyAbandonThreshold: Float = Float.POSITIVE_INFINITY
    ): Float {
        val n = seqA.size
        val m = seqB.size
        if (n == 0 || m == 0) return Float.POSITIVE_INFINITY

        val band = (bandWidthOverride ?: max(2, (max(n, m) * bandRatio).toInt()))
            .coerceAtLeast(abs(n - m))

        ensureBuffers(m + 1)
        prevRow.fill(Float.POSITIVE_INFINITY, 0, m + 1)
        prevRow[0] = 0f

        val maxSteps = max(n, m).toFloat()
        val abandonLimit = if (earlyAbandonThreshold.isFinite()) {
            earlyAbandonThreshold * maxSteps
        } else {
            Float.POSITIVE_INFINITY
        }

        for (i in 1..n) {
            currRow.fill(Float.POSITIVE_INFINITY, 0, m + 1)
            val jStart = max(1, i - band)
            val jEnd = min(m, i + band)
            val vecA = seqA[i - 1]
            var rowMin = Float.POSITIVE_INFINITY

            for (j in jStart..jEnd) {
                val cost = stepDistance(vecA, seqB[j - 1])
                val bestPrev = min(prevRow[j], min(currRow[j - 1], prevRow[j - 1]))
                val cell = cost + bestPrev
                currRow[j] = cell
                if (cell < rowMin) rowMin = cell
            }

            if (rowMin > abandonLimit) {
                return Float.POSITIVE_INFINITY
            }

            // Swap row buffers without allocation.
            val tmp = prevRow
            prevRow = currRow
            currRow = tmp
        }

        val totalCost = prevRow[m]
        return if (!totalCost.isFinite()) Float.POSITIVE_INFINITY else totalCost / maxSteps
    }

    /**
     * Converts a normalized DTW distance into a similarity confidence in [0f, 1f].
     */
    fun distanceToConfidence(distance: Float, scale: Float = 1.2f): Float {
        if (!distance.isFinite() || distance < 0f) return 0f
        return (1f / (1f + distance * scale)).coerceIn(0f, 1f)
    }

    private fun ensureBuffers(size: Int) {
        if (prevRow.size < size) {
            prevRow = FloatArray(size)
            currRow = FloatArray(size)
        }
    }

    private fun stepDistance(a: FloatArray, b: FloatArray): Float {
        val len = min(a.size, b.size)
        if (len == 0) return 0f
        var sumSq = 0.0
        for (k in 0 until len) {
            val d = (a[k] - b[k]).toDouble()
            sumSq += d * d
        }
        return sqrt(sumSq / len).toFloat()
    }

    companion object {
        fun frameSequenceToFloatArrays(sequence: List<List<Point3D>>): List<FloatArray> {
            return sequence.map { framePoints ->
                val arr = FloatArray(framePoints.size * 3)
                var idx = 0
                for (p in framePoints) {
                    arr[idx++] = p.x
                    arr[idx++] = p.y
                    arr[idx++] = p.z
                }
                arr
            }
        }
    }
}
