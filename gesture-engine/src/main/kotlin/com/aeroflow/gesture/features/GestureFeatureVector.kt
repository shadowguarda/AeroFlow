package com.aeroflow.gesture.features

import com.aeroflow.core.model.HandLandmarkIndex
import com.aeroflow.core.model.Point3D
import kotlin.math.sqrt

/**
 * Compact FloatArray-backed feature vector for fast, low-allocation gesture matching.
 *
 * Layout (when built from a full hand frame):
 * - `[0..62]`: 21 normalized 3D hand landmarks (x, y, z interleaved)
 * - `[63..67]`: 5 fingertip-to-wrist distances (thumb..pinky, normalized by palm size)
 * - `[68..72]`: 5 finger flexion summary scores (mean cosine angle in [0, 1])
 * - `[73]`: pinch distance ratio (thumb tip to index tip / palm size)
 * - `[74..76]`: unit palm normal (nx, ny, nz)
 */
class GestureFeatureVector(val values: FloatArray) {
    val size: Int get() = values.size

    fun norm(): Float {
        var sumSq = 0.0
        for (v in values) {
            sumSq += (v * v).toDouble()
        }
        return sqrt(sumSq).toFloat()
    }

    fun dot(other: GestureFeatureVector): Float {
        val len = minOf(values.size, other.values.size)
        var sum = 0.0
        for (i in 0 until len) {
            sum += (values[i] * other.values[i]).toDouble()
        }
        return sum.toFloat()
    }

    fun cosineSimilarity(other: GestureFeatureVector): Float {
        return cosineSimilarity(values, other.values)
    }

    fun euclideanDistance(other: GestureFeatureVector): Float {
        return euclideanDistance(values, other.values)
    }

    fun copyInto(target: FloatArray) {
        val len = minOf(values.size, target.size)
        System.arraycopy(values, 0, target, 0, len)
    }

    companion object {
        const val LANDMARK_FLOATS = HandLandmarkIndex.LANDMARK_COUNT * 3 // 63
        const val FINGERTIP_DISTANCE_OFFSET = LANDMARK_FLOATS // 63..67
        const val FINGER_FLEXION_OFFSET = FINGERTIP_DISTANCE_OFFSET + 5 // 68..72
        const val PINCH_RATIO_OFFSET = FINGER_FLEXION_OFFSET + 5 // 73
        const val PALM_NORMAL_OFFSET = PINCH_RATIO_OFFSET + 1 // 74..76
        const val TOTAL_SIZE = PALM_NORMAL_OFFSET + 3 // 77

        private const val EPS = 1e-6f

        fun fromNormalizedPoints(points: List<Point3D>): GestureFeatureVector {
            val out = FloatArray(points.size * 3)
            writePointsInto(points, out)
            return GestureFeatureVector(out)
        }

        fun writePointsInto(points: List<Point3D>, out: FloatArray, offset: Int = 0) {
            var idx = offset
            for (p in points) {
                if (idx + 2 >= out.size) break
                out[idx++] = p.x
                out[idx++] = p.y
                out[idx++] = p.z
            }
        }

        fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
            val len = minOf(a.size, b.size)
            if (len == 0) return 0f
            var dot = 0.0
            var normA = 0.0
            var normB = 0.0
            for (i in 0 until len) {
                val va = a[i].toDouble()
                val vb = b[i].toDouble()
                dot += va * vb
                normA += va * va
                normB += vb * vb
            }
            val denom = sqrt(normA) * sqrt(normB)
            return if (denom < EPS) 0f else (dot / denom).toFloat().coerceIn(-1f, 1f)
        }

        fun euclideanDistance(a: FloatArray, b: FloatArray): Float {
            val len = minOf(a.size, b.size)
            var sumSq = 0.0
            for (i in 0 until len) {
                val d = (a[i] - b[i]).toDouble()
                sumSq += d * d
            }
            return sqrt(sumSq).toFloat()
        }

        fun normalizedEuclideanDistance(a: FloatArray, b: FloatArray): Float {
            val len = minOf(a.size, b.size)
            if (len == 0) return 0f
            return euclideanDistance(a, b) / sqrt(len.toFloat())
        }
    }
}
