package com.aeroflow.camera

import com.aeroflow.core.model.ThermalGuardState
import org.junit.Assert.assertEquals
import org.junit.Test

class ThermalAndBatteryGuardTest {

    private val guard = ThermalAndBatteryGuard(lowBatteryThresholdPct = 15, enabled = true)

    @Test
    fun `classifies NORMAL WARM THROTTLED and LOW_BATTERY accurately`() {
        assertEquals(ThermalGuardState.NORMAL, guard.evaluate("NORMAL", batteryPercent = 80))
        assertEquals(ThermalGuardState.WARM, guard.evaluate("LIGHT", batteryPercent = 80))
        assertEquals(ThermalGuardState.WARM, guard.evaluate("MODERATE", batteryPercent = 50))
        assertEquals(ThermalGuardState.THROTTLED, guard.evaluate("SEVERE", batteryPercent = 80))
        assertEquals(ThermalGuardState.THROTTLED, guard.evaluate("CRITICAL", batteryPercent = 80))
        assertEquals(ThermalGuardState.LOW_BATTERY, guard.evaluate("NORMAL", batteryPercent = 15))
        assertEquals(ThermalGuardState.LOW_BATTERY, guard.evaluate("LIGHT", batteryPercent = 10))
    }

    @Test
    fun `SEVERE thermal takes precedence over LOW_BATTERY`() {
        assertEquals(ThermalGuardState.THROTTLED, guard.evaluate("SEVERE", batteryPercent = 5))
    }

    @Test
    fun `returns NORMAL when guard is disabled`() {
        assertEquals(
            ThermalGuardState.NORMAL,
            guard.evaluate("CRITICAL", batteryPercent = 5, isEnabled = false)
        )
    }

    @Test
    fun `secondaryCadenceDivisor maps each state to expected divisor`() {
        assertEquals(2, guard.secondaryCadenceDivisor(ThermalGuardState.NORMAL))
        assertEquals(3, guard.secondaryCadenceDivisor(ThermalGuardState.WARM))
        assertEquals(4, guard.secondaryCadenceDivisor(ThermalGuardState.THROTTLED))
        assertEquals(4, guard.secondaryCadenceDivisor(ThermalGuardState.LOW_BATTERY))
    }
}
