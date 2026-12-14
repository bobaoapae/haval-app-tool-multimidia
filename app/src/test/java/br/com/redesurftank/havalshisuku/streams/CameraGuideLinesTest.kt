package br.com.redesurftank.havalshisuku.streams

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraGuideLinesTest {
    private fun wanted(
        inUse: Boolean = true, avm: Boolean = false, enabled: Boolean = true,
        reverse: Boolean = false, surround: Boolean = false,
    ) = CameraGuideLines.wanted(inUse, avm, enabled, reverse, surround)

    @Test fun hiddenOnlyWhileStreamingWithTheCarScreenClosed() {
        assertEquals(CameraGuideLines.HIDE, wanted())
        assertEquals(CameraGuideLines.SHOW, wanted(avm = true))
        assertEquals(CameraGuideLines.SHOW, wanted(inUse = false))
        assertEquals(CameraGuideLines.SHOW, wanted(enabled = false))
    }

    @Test fun shownInReverseAndWithThe360View() {
        assertEquals(CameraGuideLines.SHOW, wanted(reverse = true))
        assertEquals(CameraGuideLines.SHOW, wanted(surround = true))
    }

    @Test fun readbackValuesMeasuredOnTheCar() {
        assertEquals(3, CameraGuideLines.expectedStatus(CameraGuideLines.HIDE))
        assertEquals(0, CameraGuideLines.expectedStatus(CameraGuideLines.SHOW))
    }
}
