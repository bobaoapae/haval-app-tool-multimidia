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

    @Test fun aFailedWriteIsRetriedSoonAFewTimesThenSlowly() {
        assertEquals(0L, CameraGuideLines.retryDelayMs(ok = true, failuresInARow = 0))
        assertEquals(1_000L, CameraGuideLines.retryDelayMs(ok = false, failuresInARow = 1))
        assertEquals(1_000L, CameraGuideLines.retryDelayMs(ok = false, failuresInARow = 3))
        assertEquals(30_000L, CameraGuideLines.retryDelayMs(ok = false, failuresInARow = 4))
    }

    @Test fun readbackValuesMeasuredOnTheCar() {
        assertEquals(3, CameraGuideLines.expectedStatus(CameraGuideLines.HIDE))
        assertEquals(0, CameraGuideLines.expectedStatus(CameraGuideLines.SHOW))
    }
}
