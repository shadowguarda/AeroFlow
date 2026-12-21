package com.aeroflow.gesture.features

import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.HandLandmarkIndex
import com.aeroflow.core.model.Handedness
import com.aeroflow.core.model.NormalizedLandmark3D
import com.aeroflow.core.model.Point3D
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * Joint flexion angles (in radians) for a single finger.
 * Values near PI represent a straight/extended joint; smaller values represent flexion/curl.
 */
data class FingerJointAngles(
    val mcpAngleRad: Float,
    val pipAngleRad: Float,
    val dipAngleRad: Float
) {
    /** Mean straightness normalized to [0f, 1f] (1 = completely straight). */
    val straightness: Float
        get() = ((mcpAngleRad + pipAngleRad + dipAngleRad) / (3f * Math.PI.toFloat())).coerceIn(0f, 1f)
}

/**
 * Result of normalizing a 21-point hand landmark frame relative to wrist and palm scale.
 */
data class NormalizedHand(
    val points: List<Point3D>,
    val palmSize: Float,
    val palmNormal: Point3D,
    val wrist: Point3D,
    val palmCenter: Point3D,
    val fingertipDistances: FloatArray,
    val fingerAngles: List<FingerJointAngles>,
    val handedness: Handedness
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is NormalizedHand) return false
        return points == other.points &&
            palmSize == other.palmSize &&
            palmNormal == other.palmNormal &&
            wrist == other.wrist &&
            palmCenter == other.palmCenter &&
            fingertipDistances.contentEquals(other.fingertipDistances) &&
            fingerAngles == other.fingerAngles &&
            handedness == other.handedness
    }

    override fun hashCode(): Int {
        var result = points.hashCode()
        result = 31 * result + palmSize.hashCode()
        result = 31 * result + palmNormal.hashCode()
        result = 31 * result + fingertipDistances.contentHashCode()
        result = 31 * result + fingerAngles.hashCode()
        result = 31 * result + handedness.hashCode()
        return result
    }
}

/**
 * Translates hand landmarks so the wrist is at the origin, scales by palm size
 * (distance between wrist and middle MCP with safe epsilon), optionally mirrors left/right
 * hands into a canonical frame, and computes fingertip distances, joint flexion angles,
 * and palm normal.
 */
class HandLandmarkNormalizer(
    private val mirrorLeftToRight: Boolean = true
) {
    fun normalize(frame: HandFrame): NormalizedHand {
        require(frame.isValid) { "HandFrame must contain exactly ${HandLandmarkIndex.LANDMARK_COUNT} landmarks" }
        return normalize(frame.landmarks, frame.handedness)
    }

    fun normalize(
        landmarks: List<NormalizedLandmark3D>,
        handedness: Handedness = Handedness.UNKNOWN
    ): NormalizedHand {
        val count = HandLandmarkIndex.LANDMARK_COUNT
        require(landmarks.size == count) { "Expected $count landmarks, got ${landmarks.size}" }

        val wristLm = landmarks[HandLandmarkIndex.WRIST]
        val middleMcpLm = landmarks[HandLandmarkIndex.MIDDLE_MCP]
        val palmSize = wristLm.distanceTo3D(middleMcpLm).coerceAtLeast(MIN_PALM_SIZE)
        val invPalm = 1f / palmSize
        val xSign = if (mirrorLeftToRight && handedness == Handedness.LEFT) -1f else 1f

        val normalized = ArrayList<Point3D>(count)
        for (i in 0 until count) {
            val lm = landmarks[i]
            normalized.add(
                Point3D(
                    x = (lm.x - wristLm.x) * invPalm * xSign,
                    y = (lm.y - wristLm.y) * invPalm,
                    z = (lm.z - wristLm.z) * invPalm
                )
            )
        }

        val palmNormal = computePalmNormal(
            wrist = normalized[HandLandmarkIndex.WRIST],
            indexMcp = normalized[HandLandmarkIndex.INDEX_MCP],
            pinkyMcp = normalized[HandLandmarkIndex.PINKY_MCP]
        )

        val palmCenter = Point3D(
            x = (wristLm.x + landmarks[HandLandmarkIndex.INDEX_MCP].x + middleMcpLm.x + landmarks[HandLandmarkIndex.PINKY_MCP].x) * 0.25f,
            y = (wristLm.y + landmarks[HandLandmarkIndex.INDEX_MCP].y + middleMcpLm.y + landmarks[HandLandmarkIndex.PINKY_MCP].y) * 0.25f,
            z = (wristLm.z + landmarks[HandLandmarkIndex.INDEX_MCP].z + middleMcpLm.z + landmarks[HandLandmarkIndex.PINKY_MCP].z) * 0.25f
        )

        val fingertipDistances = FloatArray(5) { fingerIdx ->
            normalized[FINGERTIP_INDICES[fingerIdx]].distanceTo(ORIGIN)
        }

        val fingerAngles = listOf(
            // Thumb: CMC-MCP-IP, MCP-IP-TIP (reuse CMC-MCP-IP for mcp slot)
            FingerJointAngles(
                mcpAngleRad = jointAngle(normalized[0], normalized[1], normalized[2]),
                pipAngleRad = jointAngle(normalized[1], normalized[2], normalized[3]),
                dipAngleRad = jointAngle(normalized[2], normalized[3], normalized[4])
            ),
            // Index
            FingerJointAngles(
                mcpAngleRad = jointAngle(normalized[0], normalized[5], normalized[6]),
                pipAngleRad = jointAngle(normalized[5], normalized[6], normalized[7]),
                dipAngleRad = jointAngle(normalized[6], normalized[7], normalized[8])
            ),
            // Middle
            FingerJointAngles(
                mcpAngleRad = jointAngle(normalized[0], normalized[9], normalized[10]),
                pipAngleRad = jointAngle(normalized[9], normalized[10], normalized[11]),
                dipAngleRad = jointAngle(normalized[10], normalized[11], normalized[12])
            ),
            // Ring
            FingerJointAngles(
                mcpAngleRad = jointAngle(normalized[0], normalized[13], normalized[14]),
                pipAngleRad = jointAngle(normalized[13], normalized[14], normalized[15]),
                dipAngleRad = jointAngle(normalized[14], normalized[15], normalized[16])
            ),
            // Pinky
            FingerJointAngles(
                mcpAngleRad = jointAngle(normalized[0], normalized[17], normalized[18]),
                pipAngleRad = jointAngle(normalized[17], normalized[18], normalized[19]),
                dipAngleRad = jointAngle(normalized[18], normalized[19], normalized[20])
            )
        )

        return NormalizedHand(
            points = normalized,
            palmSize = palmSize,
            palmNormal = palmNormal,
            wrist = Point3D(wristLm.x, wristLm.y, wristLm.z),
            palmCenter = palmCenter,
            fingertipDistances = fingertipDistances,
            fingerAngles = fingerAngles,
            handedness = handedness
        )
    }

    /**
     * Zero-allocation normalization into a preallocated interleaved FloatArray of length >= 63.
     */
    fun normalizeInto(
        landmarks: List<NormalizedLandmark3D>,
        handedness: Handedness,
        outBuffer: FloatArray
    ): Float {
        require(landmarks.size == HandLandmarkIndex.LANDMARK_COUNT)
        require(outBuffer.size >= HandLandmarkIndex.LANDMARK_COUNT * 3)

        val wristLm = landmarks[HandLandmarkIndex.WRIST]
        val middleMcpLm = landmarks[HandLandmarkIndex.MIDDLE_MCP]
        val palmSize = wristLm.distanceTo3D(middleMcpLm).coerceAtLeast(MIN_PALM_SIZE)
        val invPalm = 1f / palmSize
        val xSign = if (mirrorLeftToRight && handedness == Handedness.LEFT) -1f else 1f

        var outIdx = 0
        for (i in 0 until HandLandmarkIndex.LANDMARK_COUNT) {
            val lm = landmarks[i]
            outBuffer[outIdx++] = (lm.x - wristLm.x) * invPalm * xSign
            outBuffer[outIdx++] = (lm.y - wristLm.y) * invPalm
            outBuffer[outIdx++] = (lm.z - wristLm.z) * invPalm
        }
        return palmSize
    }

    companion object {
        const val MIN_PALM_SIZE = 1e-5f
        private val ORIGIN = Point3D(0f, 0f, 0f)
        val FINGERTIP_INDICES = intArrayOf(
            HandLandmarkIndex.THUMB_TIP,
            HandLandmarkIndex.INDEX_TIP,
            HandLandmarkIndex.MIDDLE_TIP,
            HandLandmarkIndex.RING_TIP,
            HandLandmarkIndex.PINKY_TIP
        )

        /**
         * Computes unit palm normal via cross product of (wrist → index MCP) × (wrist → pinky MCP).
         */
        fun computePalmNormal(wrist: Point3D, indexMcp: Point3D, pinkyMcp: Point3D): Point3D {
            val ux = indexMcp.x - wrist.x
            val uy = indexMcp.y - wrist.y
            val uz = indexMcp.z - wrist.z

            val vx = pinkyMcp.x - wrist.x
            val vy = pinkyMcp.y - wrist.y
            val vz = pinkyMcp.z - wrist.z

            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            return if (len < MIN_PALM_SIZE) {
                Point3D(0f, 0f, 0f)
            } else {
                Point3D(nx / len, ny / len, nz / len)
            }
        }

        /**
         * Computes interior angle ABC in radians using cosine law.
         */
        fun jointAngle(a: Point3D, b: Point3D, c: Point3D): Float {
            val bax = a.x - b.x
            val bay = a.y - b.y
            val baz = a.z - b.z
            val bcx = c.x - b.x
            val bcy = c.y - b.y
            val bcz = c.z - b.z

            val magBA = sqrt(bax * bax + bay * bay + baz * baz)
            val magBC = sqrt(bcx * bcx + bcy * bcy + bcz * bcz)
            if (magBA < MIN_PALM_SIZE || magBC < MIN_PALM_SIZE) return Math.PI.toFloat()

            val cosAngle = ((bax * bcx + bay * bcy + baz * bcz) / (magBA * magBC)).coerceIn(-1f, 1f)
            return acos(cosAngle)
        }
    }
}
