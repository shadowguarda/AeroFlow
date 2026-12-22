package com.aeroflow.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RingLauncherGeometryTest {

    @Test
    fun eightSliceSweepIs45Degrees() {
        assertEquals(45f, RingLauncherGeometry.sweepDegrees(8), 0.001f)
    }

    @Test
    fun clampAnchorKeepsRingInsideViewport() {
        val clamped = RingLauncherGeometry.clampAnchor(
            rawX = 10f,
            rawY = 10f,
            screenWidth = 1080f,
            screenHeight = 2400f,
            outerRadius = 120f
        )
        assertTrue("Expected clamped anchorX >= 120, got ${clamped.x}", clamped.x >= 120f)
        assertTrue("Expected clamped anchorY >= 120, got ${clamped.y}", clamped.y >= 120f)
    }

    @Test
    fun sectorIndexAtReturnsValidSliceOrNullInsideCenter() {
        val center = RingLauncherGeometry.sectorIndexAt(
            pointerX = 500f,
            pointerY = 500f,
            centerX = 500f,
            centerY = 500f,
            innerRadius = 40f,
            outerRadius = 160f,
            slotCount = 8
        )
        assertNull(center)

        val outer = RingLauncherGeometry.sectorIndexAt(
            pointerX = 600f,
            pointerY = 500f,
            centerX = 500f,
            centerY = 500f,
            innerRadius = 40f,
            outerRadius = 160f,
            slotCount = 8
        )
        assertNotNull(outer)
        assertTrue("Expected sector index in 0..7, got $outer", outer!! in 0..7)
    }

    @Test
    fun autoSelectTrackerTriggersAfterSlopDistance() {
        val tracker = RingAutoSelectTracker(originX = 100f, originY = 100f, slopPx = 24f)
        assertFalse(tracker.update(105f, 105f))
        assertTrue(tracker.update(140f, 100f))
    }
}
