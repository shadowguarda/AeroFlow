package com.aeroflow.gesture.custom

import com.aeroflow.core.model.Point3D
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Sakoe-Chiba banded Dynamic Time Warping (DTW) matcher with:
 * - auto start/end stationary motion trimming
 * - optional position + velocity feature fusion
 * - actual warping path-length normalization
 * - early-abandon pruning and reusable rolling row buffers (low GC pressure on Helio G85)
 */
class SakoeChibaDtw(
    private val bandRatio: Float = 0.25f
) {
    private var prevCost = FloatArray(0)
    private var currCost = FloatArray(0)
    private var prevLen = IntArray(0)
    private var currLen = IntArray(0)

    /**
     * Computes path-length-normalized Euclidean DTW distance between two frame sequences.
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
        prevCost.fill(Float.POSITIVE_INFINITY, 0, m + 1)
        prevLen.fill(0, 0, m + 1)
        prevCost[0] = 0f
        prevLen[0] = 0

        val minPathScale = max(n, m).toFloat()
        val abandonLimit = if (earlyAbandonThreshold.isFinite()) {
            earlyAbandonThreshold * minPathScale
        } else {
            Float.POSITIVE_INFINITY
        }

        for (i in 1..n) {
            currCost.fill(Float.POSITIVE_INFINITY, 0, m + 1)
            currLen.fill(0, 0, m + 1)
            val jStart = max(1, i - band)
            val jEnd = min(m, i + band)
            val vecA = seqA[i - 1]
            var rowMin = Float.POSITIVE_INFINITY

            for (j in jStart..jEnd) {
                val cost = stepDistance(vecA, seqB[j - 1])
                val diagCost = prevCost[j - 1]
                val upCost = prevCost[j]
                val leftCost = currCost[j - 1]

                val bestCost: Float
                val bestSteps: Int
                if (diagCost <= upCost && diagCost <= leftCost) {
                    bestCost = diagCost
                    bestSteps = prevLen[j - 1]
                } else if (upCost <= leftCost) {
                    bestCost = upCost
                    bestSteps = prevLen[j]
                } else {
                    bestCost = leftCost
                    bestSteps = currLen[j - 1]
                }

                val cellCost = cost + bestCost
                currCost[j] = cellCost
                currLen[j] = bestSteps + 1
                if (cellCost < rowMin) rowMin = cellCost
            }

            if (rowMin > abandonLimit) {
                return Float.POSITIVE_INFINITY
            }

            val tmpCost = prevCost
            prevCost = currCost
            currCost = tmpCost

            val tmpLen = prevLen
            prevLen = currLen
            currLen = tmpLen
        }

        val totalCost = prevCost[m]
        val pathLength = prevLen[m]
        return if (!totalCost.isFinite() || pathLength <= 0) {
            Float.POSITIVE_INFINITY
        } else {
            totalCost / pathLength.toFloat()
        }
    }

    /**
     * Convenience helper: trims idle start/end frames, fuses position + velocity features,
     * and runs path-length-normalized Sakoe-Chiba DTW.
     */
    fun distanceFused(
        seqA: List<FloatArray>,
        seqB: List<FloatArray>,
        velocityWeight: Float = 0.6f,
        trimThreshold: Float = 0.015f,
        earlyAbandonThreshold: Float = Float.POSITIVE_INFINITY
    ): Float {
        val trimmedA = trimIdleFrames(seqA, trimThreshold)
        val trimmedB = trimIdleFrames(seqB, trimThreshold)
        val fusedA = fusePositionAndVelocity(trimmedA, velocityWeight)
        val fusedB = fusePositionAndVelocity(trimmedB, velocityWeight)
        return distance(fusedA, fusedB, earlyAbandonThreshold = earlyAbandonThreshold)
    }

    /**
     * Converts a normalized DTW distance into a similarity confidence in [0f, 1f].
     */
    fun distanceToConfidence(distance: Float, scale: Float = 1.2f): Float {
        if (!distance.isFinite() || distance < 0f) return 0f
        return (1f / (1f + distance * scale)).coerceIn(0f, 1f)
    }

    private fun ensureBuffers(size: Int) {
        if (prevCost.size < size) {
            prevCost = FloatArray(size)
            currCost = FloatArray(size)
            prevLen = IntArray(size)
            currLen = IntArray(size)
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
        /**
         * Strips stationary leading and trailing frames whose average per-element delta
         * is below [minMotionThreshold]. Always keeps at least 2 frames when input has >= 2.
         */
        fun trimIdleFrames(
            sequence: List<FloatArray>,
            minMotionThreshold: Float = 0.015f
        ): List<FloatArray> {
            if (sequence.size <= 2) return sequence
            var start = 0
            while (start < sequence.lastIndex - 1 &&
                frameDelta(sequence[start], sequence[start + 1]) < minMotionThreshold
            ) {
                start++
            }
            var end = sequence.lastIndex
            while (end > start + 1 &&
                frameDelta(sequence[end - 1], sequence[end]) < minMotionThreshold
            ) {
                end--
            }
            return sequence.subList(start, end + 1)
        }

        /**
         * Fuses each frame's position vector with its weighted frame-to-frame velocity delta.
         */
        fun fusePositionAndVelocity(
            sequence: List<FloatArray>,
            velocityWeight: Float = 0.6f
        ): List<FloatArray> {
            if (sequence.isEmpty()) return emptyList()
            val out = ArrayList<FloatArray>(sequence.size)
            for (i in sequence.indices) {
                val curr = sequence[i]
                val prev = if (i == 0) curr else sequence[i - 1]
                val dim = curr.size
                val fused = FloatArray(dim * 2)
                for (k in 0 until dim) {
                    fused[k] = curr[k]
                    val pk = if (k < prev.size) prev[k] else curr[k]
                    fused[dim + k] = (curr[k] - pk) * velocityWeight
                }
                out.add(fused)
            }
            return out
        }

        private fun frameDelta(a: FloatArray, b: FloatArray): Float {
            val len = min(a.size, b.size)
            if (len == 0) return 0f
            var sumSq = 0.0
            for (k in 0 until len) {
                val d = (a[k] - b[k]).toDouble()
                sumSq += d * d
            }
            return sqrt(sumSq / len).toFloat()
        }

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
