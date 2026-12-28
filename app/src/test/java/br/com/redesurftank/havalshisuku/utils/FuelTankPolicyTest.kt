package br.com.redesurftank.havalshisuku.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class FuelTankPolicyTest {
    private fun liters(variant: String, manual: Double? = null) = FuelTankPolicy.resolve(variant, manual).capacityLiters

    @Test fun tankFollowsTheModelAndDefaultsTo60() {
        assertEquals(55.0, liters("CC6470AH25DPHEV"), 0.0)
        assertEquals(55.0, liters("CC6470BK23CPHEV"), 0.0)
        assertEquals(60.0, liters("CC6470AH06DHEV"), 0.0)
        assertEquals(60.0, liters(""), 0.0)
        assertEquals(60.0, liters("SOMETHINGNEW"), 0.0)
    }

    @Test fun manualValueWinsAndInvalidOnesAreIgnored() {
        assertEquals(61.0, liters("CC6470AH25DPHEV", 61.0), 0.0)
        assertEquals(55.0, liters("CC6470AH25DPHEV", 0.0), 0.0)
        assertEquals(55.0, liters("CC6470AH25DPHEV", Double.NaN), 0.0)
    }
}
