package com.aeroflow.accessibility

import org.junit.Assert.assertTrue
import org.junit.Test

class VendorBatterySurvivalTest {

    @Test
    fun detectsKnownOemFamilies() {
        val xiaomi = VendorBatterySurvival.detect("Xiaomi")
        assertTrue(xiaomi.oemFamily.contains("Xiaomi", ignoreCase = true) || xiaomi.oemFamily.contains("HyperOS", ignoreCase = true))
        assertTrue(xiaomi.supportsAutostart)
        assertTrue(xiaomi.supportsUnrestrictedBattery)

        val realme = VendorBatterySurvival.detect("realme")
        assertTrue(realme.oemFamily.contains("ColorOS", ignoreCase = true) || realme.oemFamily.contains("Realme", ignoreCase = true))
        assertTrue(realme.supportsAutostart)

        val samsung = VendorBatterySurvival.detect("samsung")
        assertTrue(
            samsung.oemFamily.contains("One UI", ignoreCase = true) ||
                samsung.oemFamily.contains("Samsung", ignoreCase = true)
        )
        assertTrue(samsung.supportsUnrestrictedBattery)

        val google = VendorBatterySurvival.detect("Google")
        assertTrue(google.supportsUnrestrictedBattery)
    }
}
