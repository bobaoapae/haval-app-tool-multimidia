package br.com.redesurftank.havalshisuku.navigation

import br.com.redesurftank.havalshisuku.navigation.CarPlayMapDemandPolicy.Action
import br.com.redesurftank.havalshisuku.navigation.CarPlayMapDemandPolicy.Inputs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The CarPlay map follows Android Auto's map rules, with CarPlay's inputs. */
class CarPlayMapDemandPolicyTest {
    private val all = Inputs(settingOn = true, requested = true, sessionActive = true, navigating = true, mayShowMap = true)

    @Test fun `wanted only when every gate is open`() {
        assertTrue(CarPlayMapDemandPolicy.wanted(all))
        for (closed in listOf(all.copy(settingOn = false), all.copy(requested = false), all.copy(sessionActive = false),
                all.copy(navigating = false), all.copy(mayShowMap = false))) {
            assertFalse("$closed", CarPlayMapDemandPolicy.wanted(closed))
        }
    }

    @Test fun `shows when wanted and keeps it while still wanted`() {
        assertEquals(Action.SHOW, CarPlayMapDemandPolicy.decide(all, shown = false))
        assertEquals(Action.KEEP, CarPlayMapDemandPolicy.decide(all, shown = true))
    }

    @Test fun `a navigation gap alone hides after the debounce, like Android Auto`() {
        assertEquals(Action.HIDE_AFTER_DEBOUNCE, CarPlayMapDemandPolicy.decide(all.copy(navigating = false), shown = true))
    }

    @Test fun `losing the owner, the setting, the request or the link hides at once`() {
        for (closed in listOf(all.copy(mayShowMap = false), all.copy(settingOn = false), all.copy(requested = false),
                all.copy(sessionActive = false), all.copy(sessionActive = false, navigating = false))) {
            assertEquals("$closed", Action.HIDE_NOW, CarPlayMapDemandPolicy.decide(closed, shown = true))
        }
    }

    @Test fun `nothing to do while hidden and not wanted`() {
        assertEquals(Action.KEEP, CarPlayMapDemandPolicy.decide(all.copy(navigating = false), shown = false))
    }

    @Test fun `the main screen off closes the map at once, screen on brings it back`() {
        assertFalse(CarPlayMapDemandPolicy.wanted(all.copy(mainScreenOff = true)))
        assertEquals(Action.HIDE_NOW, CarPlayMapDemandPolicy.decide(all.copy(mainScreenOff = true), shown = true))
        assertEquals(Action.SHOW, CarPlayMapDemandPolicy.decide(all, shown = false))
    }

    @Test fun `an app that navigates without guidance gets the map, under the same gates`() {
        val waze = all.copy(navigating = false, phoneNavigating = true)
        assertEquals(Action.SHOW, CarPlayMapDemandPolicy.decide(waze, shown = false))
        assertEquals(Action.KEEP, CarPlayMapDemandPolicy.decide(waze, shown = true))
        for (closed in listOf(waze.copy(settingOn = false), waze.copy(requested = false), waze.copy(sessionActive = false),
                waze.copy(mayShowMap = false), waze.copy(secondaryAppActive = true), waze.copy(mainScreenOff = true))) {
            assertEquals("$closed", Action.KEEP, CarPlayMapDemandPolicy.decide(closed, shown = false))
            assertEquals("$closed", Action.HIDE_NOW, CarPlayMapDemandPolicy.decide(closed, shown = true))
        }
    }

    @Test fun `the map stays until neither guidance nor the phone navigates`() {
        val both = all.copy(phoneNavigating = true)
        assertEquals(Action.KEEP, CarPlayMapDemandPolicy.decide(both.copy(navigating = false), shown = true))
        assertEquals(Action.KEEP, CarPlayMapDemandPolicy.decide(both.copy(phoneNavigating = false), shown = true))
        assertEquals(Action.HIDE_AFTER_DEBOUNCE,
            CarPlayMapDemandPolicy.decide(both.copy(navigating = false, phoneNavigating = false), shown = true))
    }
}
