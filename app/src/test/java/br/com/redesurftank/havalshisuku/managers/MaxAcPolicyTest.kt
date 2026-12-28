package br.com.redesurftank.havalshisuku.managers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MaxAcPolicyTest {
    private val fan = "car.hvac.fan_speed"
    private val driver = "car.hvac.driver_temperature"
    private val passenger = "car.hvac.pass_temperature"
    private val power = "car.hvac.power_mode"
    private val ac = "car.hvac.ac_enable"
    private val auto = "car.hvac.auto_enable"
    private val sync = "car.hvac.sync_enable"
    private val curve = "car.hvac.setting.comfort_curve"

    private fun previous(autoOn: String = "0", syncOn: String = "1") = mapOf<String, String?>(
        power to "1", ac to "1", fan to "1", driver to "24.5", passenger to "24.5",
        auto to autoOn, sync to syncOn, curve to "1"
    )

    @Test fun `fan and temperature writes are the person taking over`() {
        assertTrue(MaxAcPolicy.isUserWrite(fan, "7", "6")) // 2026-12-13 13:06:41 on the car
        assertTrue(MaxAcPolicy.isUserWrite(driver, "16.0", "16.5"))
        assertTrue(MaxAcPolicy.isUserWrite(passenger, "16.0", "20.0"))
        assertFalse(MaxAcPolicy.isUserWrite(fan, "7", "7"))
        assertFalse(MaxAcPolicy.isUserWrite(driver, "16", "16.0"))
    }

    @Test fun `turning off or going auto counts, power on and recirculation do not`() {
        assertTrue(MaxAcPolicy.isUserWrite(power, "1", "0"))
        assertTrue(MaxAcPolicy.isUserWrite(ac, "1", "0"))
        assertTrue(MaxAcPolicy.isUserWrite(auto, "0", "1"))
        assertFalse(MaxAcPolicy.isUserWrite(power, "1", "1"))
        assertFalse(MaxAcPolicy.isUserWrite("car.hvac.cycle_mode", "0", "1"))
    }

    @Test fun `car side change is ignored during the echo and when it matches`() {
        assertFalse(MaxAcPolicy.isCarSideChange(fan, "7", "1", 500))
        assertTrue(MaxAcPolicy.isCarSideChange(fan, "7", "5", 10_000))
        assertFalse(MaxAcPolicy.isCarSideChange(fan, "7", "7", 10_000))
        assertFalse(MaxAcPolicy.isCarSideChange(driver, "16.0", "16", 10_000))
        assertTrue(MaxAcPolicy.isCarSideChange(driver, "16.0", "16.5", 10_000))
    }

    @Test fun `shutdown and invalid values from the car are not a person`() {
        assertFalse(MaxAcPolicy.isCarSideChange(fan, "7", "0", 10_000))
        assertFalse(MaxAcPolicy.isCarSideChange(driver, "16.0", "87.5", 10_000))
        assertFalse(MaxAcPolicy.isCarSideChange(driver, "16.0", "", 10_000))
        assertFalse(MaxAcPolicy.isCarSideChange(power, "1", "0", 10_000))
    }

    @Test fun `a choice made before the startup check holds it back, not the next start`() {
        assertTrue(MaxAcPolicy.yieldsToUser(MaxAcPolicy.STARTUP_TRIGGER, true))
        assertFalse(MaxAcPolicy.yieldsToUser(MaxAcPolicy.STARTUP_TRIGGER, false))
        assertFalse(MaxAcPolicy.yieldsToUser("driving_ready_event", true))
    }

    @Test fun `one valid setting replacing another on the car is a choice`() {
        assertTrue(MaxAcPolicy.isCarSideChoice(fan, "3", "5", "0"))
        assertTrue(MaxAcPolicy.isCarSideChoice(driver, "22.0", "20.0", "1"))
        assertTrue(MaxAcPolicy.isCarSideChoice(passenger, "22.0", "22.5", null))
    }

    @Test fun `values arriving at boot and the fan under auto are not a choice`() {
        assertFalse(MaxAcPolicy.isCarSideChoice(fan, null, "3", "0"))
        assertFalse(MaxAcPolicy.isCarSideChoice(fan, "0", "3", "0"))
        assertFalse(MaxAcPolicy.isCarSideChoice(fan, "3", "0", "0"))
        assertFalse(MaxAcPolicy.isCarSideChoice(fan, "3", "6", "1"))
        assertFalse(MaxAcPolicy.isCarSideChoice(driver, "87.5", "22.0", "0"))
        assertFalse(MaxAcPolicy.isCarSideChoice(driver, "22", "22.0", "0"))
        assertFalse(MaxAcPolicy.isCarSideChoice(power, "1", "0", "0"))
    }

    @Test fun `changing the fan keeps the fan and restores the temperatures`() {
        val plan = MaxAcPolicy.restoreAfterUserChange(previous(autoOn = "1"), fan, "5")
        assertFalse(fan in plan)
        assertFalse(auto in plan)
        assertFalse(power in plan)
        assertEquals("24.5", plan[driver])
        assertEquals("24.5", plan[passenger])
        assertEquals("1", plan[curve])
    }

    @Test fun `changing a temperature keeps it and restores the fan`() {
        val synced = MaxAcPolicy.restoreAfterUserChange(previous(), driver, "20.0")
        assertFalse(driver in synced)
        assertEquals("20.0", synced[passenger])
        assertEquals("1", synced[fan])
        assertEquals(sync, synced.keys.first())
        val split = MaxAcPolicy.restoreAfterUserChange(previous(syncOn = "0"), driver, "20.0")
        assertEquals("24.5", split[passenger])
    }

    @Test fun `auto on before gives the fan back to the car`() {
        val plan = MaxAcPolicy.restoreAfterUserChange(previous(autoOn = "1"), driver, "20.0")
        assertEquals("1", plan[auto])
        assertFalse(fan in plan)
    }

    @Test fun `turning off stays off and is written last`() {
        val plan = MaxAcPolicy.restoreAfterUserChange(previous(), power, "0")
        assertEquals("0", plan[power])
        assertEquals(power, plan.keys.last())
    }

    @Test fun `snapshot from another trip is not used`() {
        assertTrue(MaxAcPolicy.isSnapshotStillValid("7", "16.0"))
        assertFalse(MaxAcPolicy.isSnapshotStillValid("1", "24.5")) // 2026-12-13: it restored 23.5
        assertFalse(MaxAcPolicy.isSnapshotStillValid(null, null))
    }

    @Test fun `setpoints are half degrees`() {
        assertEquals("18.0", MaxAcPolicy.toHalfDegree(17.9f))
        assertEquals("19.5", MaxAcPolicy.toHalfDegree(19.6f))
    }
}
