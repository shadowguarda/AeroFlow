package com.aeroflow.gesture

import com.aeroflow.core.model.Point3D
import com.aeroflow.gesture.filter.EmaFilter
import com.aeroflow.gesture.filter.EmaFilter3D
import com.aeroflow.gesture.filter.OneEuroFilter
import com.aeroflow.gesture.filter.OneEuroFilter3D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class FiltersTest {

    @Test
    fun oneEuroFilterReducesStaticJitter() {
        val filter = OneEuroFilter(minCutoff = 1.0f, beta = 0.01f, dCutoff = 1.0f)
        val noisy = List(40) { i -> 0.5f + if (i % 2 == 0) 0.04f else -0.04f }
        val filtered = noisy.mapIndexed { i, v -> filter.filter(v, i * 33L) }

        val rawStd = stdDev(noisy)
        val filtStd = stdDev(filtered.drop(10))
        assertTrue("Expected filtered std ($filtStd) < raw std ($rawStd)", filtStd < rawStd * 0.5f)
    }

    @Test
    fun oneEuroFilterTracksStepChange() {
        val filter = OneEuroFilter(minCutoff = 1.5f, beta = 0.05f, dCutoff = 1.0f)
        var t = 0L
        repeat(10) {
            filter.filter(0f, t)
            t += 33L
        }
        var last = 0f
        repeat(20) {
            last = filter.filter(1f, t)
            t += 33L
        }
        assertTrue("Expected filter to converge near 1.0, got $last", last > 0.92f)
    }

    @Test
    fun oneEuroFilter3DAndReset() {
        val filter3d = OneEuroFilter3D(minCutoff = 1.2f, beta = 0.04f)
        val first = filter3d.filter(Point3D(0.2f, 0.3f, 0.4f), 0L)
        assertEquals(0.2f, first.x, 1e-4f)
        assertEquals(0.3f, first.y, 1e-4f)
        assertEquals(0.4f, first.z, 1e-4f)

        val out = FloatArray(3)
        filter3d.filterInto(0.2f, 0.3f, 0.4f, 33L, out)
        assertEquals(0.2f, out[0], 1e-4f)

        filter3d.reset()
        val afterReset = filter3d.filter(Point3D(0.9f, 0.8f, 0.7f), 100L)
        assertEquals(0.9f, afterReset.x, 1e-4f)
    }

    @Test
    fun emaFilterConvergesAndSmooths() {
        val ema = EmaFilter(alpha = 0.25f)
        assertEquals(0f, ema.filter(0f), 1e-5f)
        var last = 0f
        repeat(30) {
            last = ema.filter(10f)
        }
        assertTrue("Expected EMA convergence near 10, got $last", abs(last - 10f) < 0.05f)

        val ema3d = EmaFilter3D(alpha = 0.5f)
        val p0 = ema3d.filter(Point3D(0f, 0f, 0f))
        val p1 = ema3d.filter(Point3D(2f, 4f, 6f))
        assertEquals(0f, p0.x, 1e-5f)
        assertEquals(1f, p1.x, 1e-5f)
        assertEquals(2f, p1.y, 1e-5f)
        assertEquals(3f, p1.z, 1e-5f)
    }

    private fun stdDev(values: List<Float>): Float {
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return sqrt(variance).toFloat()
    }
}
