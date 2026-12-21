package com.aeroflow.gesture.features

import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.HandLandmarkIndex
import com.aeroflow.core.model.Handedness
import com.aeroflow.core.model.Point3D
import com.aeroflow.gesture.filter.EmaFilter3D
import kotlin.math.abs

/**
 * Boolean extension states for each finger.
 */
data class FingerStates(
    val thumbExtended: Boolean,
    val indexExtended: Boolean,
    val middleExtended: Boolean,
    val ringExtended: Boolean,
    val pinkyExtended: Boolean
) {
    val extendedCount: Int
        get() = (if (thumbExtended) 1 else 0) +
            (if (indexExtended) 1 else 0) +
            (if (middleExtended) 1 else 0) +
            (if (ringExtended) 1 else 0) +
            (if (pinkyExtended) 1 else 0)

    val fourFingerCount: Int
        get() = (if (indexExtended) 1 else 0) +
            (if (middleExtended) 1 else 0) +
            (if (ringExtended) 1 else 0) +
            (if (pinkyExtended) 1 else 0)
}

/**
 * Coarse palm orientation derived from the unit palm normal.
 */
enum class PalmOrientation {
    FACING_CAMERA,
    FACING_AWAY,
    LEFT,
    RIGHT,
    UP,
    DOWN
}

/**
 * Rich, normalized per-frame hand feature bundle consumed by built-in and custom classifiers.
 */
data class HandFeatures(
    val timestampMs: Long,
    val handIndex: Int,
    val handedness: Handedness,
    val confidence: Float,
    val visibility: Float,
    val handScale: Float,
    val palmCenter: Point3D,
    val wrist: Point3D,
    val indexTip: Point3D,
    val normalized: NormalizedHand,
    val fingerStates: FingerStates,
    val pinchRatio: Float,
    val thumbMiddleRatio: Float,
    val isPinching: Boolean,
    val doublePinchTriggered: Boolean,
    val palmOrientation: PalmOrientation,
    val rawVelocity: Point3D,
    val smoothedVelocity: Point3D,
    val featureVector: GestureFeatureVector
)

/**
 * Stateful detector for double-pinch gestures (two quick pinch down transitions within a window).
 */
class DoublePinchDetector(
    private val maxIntervalMs: Long = 500L,
    private val minIntervalMs: Long = 90L
) {
    private var wasPinching = false
    private var lastPinchStartMs = -1L

    fun update(isPinching: Boolean, timestampMs: Long): Boolean {
        val risingEdge = isPinching && !wasPinching
        wasPinching = isPinching
        if (!risingEdge) return false

        val triggered = lastPinchStartMs >= 0L &&
            (timestampMs - lastPinchStartMs) in minIntervalMs..maxIntervalMs
        lastPinchStartMs = if (triggered) -1L else timestampMs
        return triggered
    }

    fun reset() {
        wasPinching = false
        lastPinchStartMs = -1L
    }
}

/**
 * Extracts normalized geometry, finger extension heuristics, pinch ratios, double-pinch events,
 * palm orientation, per-frame & smoothed velocity, and a compact [GestureFeatureVector].
 */
class HandFeatureExtractor(
    private val normalizer: HandLandmarkNormalizer = HandLandmarkNormalizer(mirrorLeftToRight = true),
    private val pinchEnterRatio: Float = 0.38f,
    private val pinchExitRatio: Float = 0.48f,
    velocitySmoothingAlpha: Float = 0.35f
) {
    private val velocityFilters = HashMap<Int, EmaFilter3D>()
    private val prevPalmCenters = HashMap<Int, Point3D>()
    private val prevTimestamps = HashMap<Int, Long>()
    private val pinchStates = HashMap<Int, Boolean>()
    private val doublePinchDetectors = HashMap<Int, DoublePinchDetector>()

    fun extract(frame: HandFrame): HandFeatures {
        val normalized = normalizer.normalize(frame)
        val pts = normalized.points
        val handIdx = frame.handIndex

        // Velocity computation in image-normalized units per second.
        val prevCenter = prevPalmCenters[handIdx]
        val prevTs = prevTimestamps[handIdx]
        val rawVelocity = if (prevCenter != null && prevTs != null && frame.timestampMs > prevTs) {
            val dtSec = (frame.timestampMs - prevTs) / 1000f
            Point3D(
                x = (normalized.palmCenter.x - prevCenter.x) / dtSec,
                y = (normalized.palmCenter.y - prevCenter.y) / dtSec,
                z = (normalized.palmCenter.z - prevCenter.z) / dtSec
            )
        } else {
            Point3D(0f, 0f, 0f)
        }
        prevPalmCenters[handIdx] = normalized.palmCenter
        prevTimestamps[handIdx] = frame.timestampMs

        val velFilter = velocityFilters.getOrPut(handIdx) { EmaFilter3D(alpha = 0.35f) }
        val smoothedVelocity = velFilter.filter(rawVelocity)

        // Finger extension heuristics combining joint angle + tip-vs-PIP distance to wrist.
        val fingerStates = FingerStates(
            thumbExtended = isThumbExtended(pts, normalized.fingerAngles[0]),
            indexExtended = isFingerExtended(pts, 5, 6, 8, normalized.fingerAngles[1]),
            middleExtended = isFingerExtended(pts, 9, 10, 12, normalized.fingerAngles[2]),
            ringExtended = isFingerExtended(pts, 13, 14, 16, normalized.fingerAngles[3]),
            pinkyExtended = isFingerExtended(pts, 17, 18, 20, normalized.fingerAngles[4])
        )

        // Pinch ratio in normalized palm-size units.
        val pinchRatio = pts[HandLandmarkIndex.THUMB_TIP].distanceTo(pts[HandLandmarkIndex.INDEX_TIP])
        val thumbMiddleRatio = pts[HandLandmarkIndex.THUMB_TIP].distanceTo(pts[HandLandmarkIndex.MIDDLE_TIP])
        val prevPinching = pinchStates[handIdx] ?: false
        val isPinching = if (prevPinching) {
            pinchRatio < pinchExitRatio
        } else {
            pinchRatio < pinchEnterRatio
        }
        pinchStates[handIdx] = isPinching

        val doublePinchDetector = doublePinchDetectors.getOrPut(handIdx) { DoublePinchDetector() }
        val doublePinchTriggered = doublePinchDetector.update(isPinching, frame.timestampMs)

        // Palm orientation from normal vector.
        val orientation = classifyPalmOrientation(normalized.palmNormal)

        // Average landmark visibility.
        var visSum = 0f
        for (lm in frame.landmarks) {
            visSum += lm.visibility
        }
        val avgVisibility = (visSum / frame.landmarks.size.coerceAtLeast(1)).coerceIn(0f, 1f)

        // Pack compact 77-float feature vector.
        val vec = FloatArray(GestureFeatureVector.TOTAL_SIZE)
        GestureFeatureVector.writePointsInto(pts, vec, 0)
        for (i in 0 until 5) {
            vec[GestureFeatureVector.FINGERTIP_DISTANCE_OFFSET + i] = normalized.fingertipDistances[i]
            vec[GestureFeatureVector.FINGER_FLEXION_OFFSET + i] = normalized.fingerAngles[i].straightness
        }
        vec[GestureFeatureVector.PINCH_RATIO_OFFSET] = pinchRatio
        vec[GestureFeatureVector.PALM_NORMAL_OFFSET] = normalized.palmNormal.x
        vec[GestureFeatureVector.PALM_NORMAL_OFFSET + 1] = normalized.palmNormal.y
        vec[GestureFeatureVector.PALM_NORMAL_OFFSET + 2] = normalized.palmNormal.z

        val indexLm = frame.landmarks[HandLandmarkIndex.INDEX_TIP]
        return HandFeatures(
            timestampMs = frame.timestampMs,
            handIndex = handIdx,
            handedness = frame.handedness,
            confidence = frame.handednessScore.coerceIn(0f, 1f),
            visibility = avgVisibility,
            handScale = normalized.palmSize,
            palmCenter = normalized.palmCenter,
            wrist = normalized.wrist,
            indexTip = Point3D(indexLm.x, indexLm.y, indexLm.z),
            normalized = normalized,
            fingerStates = fingerStates,
            pinchRatio = pinchRatio,
            thumbMiddleRatio = thumbMiddleRatio,
            isPinching = isPinching,
            doublePinchTriggered = doublePinchTriggered,
            palmOrientation = orientation,
            rawVelocity = rawVelocity,
            smoothedVelocity = smoothedVelocity,
            featureVector = GestureFeatureVector(vec)
        )
    }

    fun reset() {
        velocityFilters.clear()
        prevPalmCenters.clear()
        prevTimestamps.clear()
        pinchStates.clear()
        doublePinchDetectors.clear()
    }

    private fun isThumbExtended(pts: List<Point3D>, angles: FingerJointAngles): Boolean {
        val tipToPinkyMcp = pts[HandLandmarkIndex.THUMB_TIP].distanceTo(pts[HandLandmarkIndex.PINKY_MCP])
        val ipToPinkyMcp = pts[HandLandmarkIndex.THUMB_IP].distanceTo(pts[HandLandmarkIndex.PINKY_MCP])
        val tipToIndexMcp = pts[HandLandmarkIndex.THUMB_TIP].distanceTo(pts[HandLandmarkIndex.INDEX_MCP])
        val straightEnough = angles.pipAngleRad > 2.25f && angles.dipAngleRad > 2.25f
        val farFromPalm = tipToPinkyMcp > ipToPinkyMcp * 1.06f && tipToIndexMcp > 0.42f
        return straightEnough && farFromPalm
    }

    private fun isFingerExtended(
        pts: List<Point3D>,
        mcpIdx: Int,
        pipIdx: Int,
        tipIdx: Int,
        angles: FingerJointAngles
    ): Boolean {
        val wrist = pts[HandLandmarkIndex.WRIST]
        val tipDist = pts[tipIdx].distanceTo(wrist)
        val pipDist = pts[pipIdx].distanceTo(wrist)
        val mcpDist = pts[mcpIdx].distanceTo(wrist)
        val distanceExtended = tipDist > pipDist * 1.12f && tipDist > mcpDist * 1.25f
        val angleExtended = angles.pipAngleRad > 2.20f && angles.dipAngleRad > 2.05f
        return distanceExtended && angleExtended
    }

    private fun classifyPalmOrientation(n: Point3D): PalmOrientation {
        val ax = abs(n.x)
        val ay = abs(n.y)
        val az = abs(n.z)
        return when {
            az >= ax && az >= ay -> if (n.z <= 0f) PalmOrientation.FACING_CAMERA else PalmOrientation.FACING_AWAY
            ax >= ay -> if (n.x < 0f) PalmOrientation.LEFT else PalmOrientation.RIGHT
            else -> if (n.y < 0f) PalmOrientation.UP else PalmOrientation.DOWN
        }
    }
}
