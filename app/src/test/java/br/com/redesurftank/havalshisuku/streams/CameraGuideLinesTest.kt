package br.com.redesurftank.havalshisuku.streams

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraGuideLinesTest {
    @Test fun hiddenOnlyWhileStreamingWithTheCarScreenClosed() {
        assertEquals(CameraGuideLines.HIDE, CameraGuideLines.wanted(cameraInUse = true, avmOpen = false, enabled = true))
        assertEquals(CameraGuideLines.SHOW, CameraGuideLines.wanted(cameraInUse = true, avmOpen = true, enabled = true))
        assertEquals(CameraGuideLines.SHOW, CameraGuideLines.wanted(cameraInUse = false, avmOpen = false, enabled = true))
        assertEquals(CameraGuideLines.SHOW, CameraGuideLines.wanted(cameraInUse = true, avmOpen = false, enabled = false))
    }

    @Test fun readbackValuesMeasuredOnTheCar() {
        assertEquals(3, CameraGuideLines.expectedStatus(CameraGuideLines.HIDE))
        assertEquals(0, CameraGuideLines.expectedStatus(CameraGuideLines.SHOW))
    }
}
