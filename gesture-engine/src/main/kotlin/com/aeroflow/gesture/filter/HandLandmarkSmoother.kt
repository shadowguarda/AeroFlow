package com.aeroflow.gesture.filter

import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.HandLandmarkIndex
import com.aeroflow.core.model.NormalizedLandmark3D

/**
 * Per-landmark adaptive 3D One-Euro smoother maintaining 21 reusable [OneEuroFilter3D]
 * instances and a preallocated scratch buffer to avoid per-frame filter allocations.
 */
class HandLandmarkSmoother(
    minCutoff: Float = 1.3f,
    beta: Float = 0.05f,
    dCutoff: Float = 1.0f
) {
    private val filters = Array(HandLandmarkIndex.LANDMARK_COUNT) {
        OneEuroFilter3D(minCutoff = minCutoff, beta = beta, dCutoff = dCutoff)
    }
    private val scratch = FloatArray(HandLandmarkIndex.LANDMARK_COUNT * 3)

    var minCutoff: Float = minCutoff
        set(value) {
            field = value
            for (f in filters) f.minCutoff = value
        }

    var beta: Float = beta
        set(value) {
            field = value
            for (f in filters) f.beta = value
        }

    /**
     * Smooths all 21 landmarks of [frame] in-place through the 21 reusable 3D One-Euro filters.
     */
    fun smooth(frame: HandFrame): HandFrame {
        if (!frame.isValid) return frame
        val ts = frame.timestampMs
        val src = frame.landmarks
        val smoothed = ArrayList<NormalizedLandmark3D>(HandLandmarkIndex.LANDMARK_COUNT)
        for (i in 0 until HandLandmarkIndex.LANDMARK_COUNT) {
            val lm = src[i]
            val offset = i * 3
            filters[i].filterInto(lm.x, lm.y, lm.z, ts, scratch, offset)
            smoothed.add(
                NormalizedLandmark3D(
                    x = scratch[offset],
                    y = scratch[offset + 1],
                    z = scratch[offset + 2],
                    visibility = lm.visibility,
                    presence = lm.presence
                )
            )
        }
        return frame.copy(landmarks = smoothed)
    }

    fun reset() {
        for (f in filters) {
            f.reset()
        }
    }
}
