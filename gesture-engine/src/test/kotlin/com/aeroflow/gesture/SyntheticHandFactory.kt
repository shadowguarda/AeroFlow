package com.aeroflow.gesture

import com.aeroflow.core.model.HandFrame
import com.aeroflow.core.model.Handedness
import com.aeroflow.core.model.NormalizedLandmark3D

/**
 * Generates deterministic, anatomically plausible synthetic 21-point hand landmark geometries
 * for unit testing normalization, feature extraction, and gesture classification.
 */
object SyntheticHandFactory {

    fun buildHand(
        thumbExtended: Boolean = true,
        indexExtended: Boolean = true,
        middleExtended: Boolean = true,
        ringExtended: Boolean = true,
        pinkyExtended: Boolean = true,
        thumbDirY: Float = -1f, // -1 up, +1 down
        pinchThumbIndex: Boolean = false,
        offsetX: Float = 0.5f,
        offsetY: Float = 0.7f,
        offsetZ: Float = 0f,
        scale: Float = 0.12f,
        handedness: Handedness = Handedness.RIGHT,
        timestampMs: Long = 1_000L,
        handIndex: Int = 0
    ): HandFrame {
        val pts = Array(21) { NormalizedLandmark3D(0f, 0f, 0f) }

        // Wrist at local origin (0, 0, 0)
        pts[0] = lm(0f, 0f, 0f)

        // Palm MCPs (middle MCP is at (0, -1, 0) so palm size == 1 * scale)
        pts[5] = lm(-0.35f, -0.95f, 0f)  // INDEX_MCP
        pts[9] = lm(0.00f, -1.00f, 0f)   // MIDDLE_MCP
        pts[13] = lm(0.32f, -0.92f, 0f)  // RING_MCP
        pts[17] = lm(0.60f, -0.78f, 0f)  // PINKY_MCP

        // Thumb
        if (pinchThumbIndex) {
            pts[1] = lm(-0.28f, -0.22f, 0f)
            pts[2] = lm(-0.42f, -0.55f, 0f)
            pts[3] = lm(-0.38f, -0.95f, 0f)
            pts[4] = lm(-0.30f, -1.25f, 0f)
        } else if (thumbExtended && thumbDirY > 0f) {
            // Thumb pointing downward
            pts[1] = lm(-0.25f, 0.05f, 0f)
            pts[2] = lm(-0.35f, 0.30f, 0f)
            pts[3] = lm(-0.38f, 0.65f, 0f)
            pts[4] = lm(-0.40f, 1.00f, 0f)
        } else if (thumbExtended) {
            // Thumb extended outward & upward
            pts[1] = lm(-0.30f, -0.20f, 0f)
            pts[2] = lm(-0.55f, -0.45f, 0f)
            pts[3] = lm(-0.78f, -0.78f, 0f)
            pts[4] = lm(-0.98f, -1.12f, 0f)
        } else {
            // Thumb tucked across palm
            pts[1] = lm(-0.20f, -0.20f, 0f)
            pts[2] = lm(-0.18f, -0.45f, 0f)
            pts[3] = lm(0.05f, -0.52f, -0.05f)
            pts[4] = lm(0.22f, -0.50f, -0.08f)
        }

        // Index finger
        if (pinchThumbIndex) {
            pts[6] = lm(-0.36f, -1.25f, 0f)
            pts[7] = lm(-0.34f, -1.32f, 0f)
            pts[8] = lm(-0.31f, -1.28f, 0f)
        } else {
            fillFinger(pts, 5, -0.35f, indexExtended, spreadX = -0.08f, length = 1.05f)
        }

        // Middle, Ring, Pinky
        fillFinger(pts, 9, 0.00f, middleExtended, spreadX = 0.00f, length = 1.15f)
        fillFinger(pts, 13, 0.32f, ringExtended, spreadX = 0.06f, length = 1.02f)
        fillFinger(pts, 17, 0.60f, pinkyExtended, spreadX = 0.14f, length = 0.85f)

        // Apply translation and scale
        val transformed = pts.map { p ->
            NormalizedLandmark3D(
                x = offsetX + p.x * scale,
                y = offsetY + p.y * scale,
                z = offsetZ + p.z * scale,
                visibility = 0.95f,
                presence = 0.98f
            )
        }

        return HandFrame(
            landmarks = transformed,
            handedness = handedness,
            handednessScore = 0.96f,
            timestampMs = timestampMs,
            handIndex = handIndex
        )
    }

    private fun fillFinger(
        pts: Array<NormalizedLandmark3D>,
        mcpIdx: Int,
        baseX: Float,
        extended: Boolean,
        spreadX: Float,
        length: Float
    ) {
        val mcpY = pts[mcpIdx].y
        if (extended) {
            pts[mcpIdx + 1] = lm(baseX + spreadX * 0.35f, mcpY - length * 0.38f, 0f)
            pts[mcpIdx + 2] = lm(baseX + spreadX * 0.70f, mcpY - length * 0.72f, 0f)
            pts[mcpIdx + 3] = lm(baseX + spreadX * 1.00f, mcpY - length * 1.00f, 0f)
        } else {
            // Curled tightly back toward the palm
            pts[mcpIdx + 1] = lm(baseX, mcpY - 0.15f, -0.10f)
            pts[mcpIdx + 2] = lm(baseX, mcpY + 0.12f, -0.18f)
            pts[mcpIdx + 3] = lm(baseX, mcpY + 0.25f, -0.10f)
        }
    }

    private fun lm(x: Float, y: Float, z: Float) = NormalizedLandmark3D(x, y, z, 0.95f, 0.98f)
}
