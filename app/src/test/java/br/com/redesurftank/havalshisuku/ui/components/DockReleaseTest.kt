package br.com.redesurftank.havalshisuku.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class DockReleaseTest {
    private fun release(dy: Float, peak: Float = dy, velocity: Float = 0f, released: Boolean = true) =
        resolveDockRelease(released, dy, peak, velocity, closeDistance = 16f, flickMinDistance = 8f, flickVelocity = 600f)

    @Test
    fun longDragOrFlickCloses() {
        assertEquals(DockReleaseAction.CLOSE, release(-16f))
        assertEquals(DockReleaseAction.CLOSE, release(-9f, velocity = -700f))
    }

    @Test
    fun shortDragOpens() {
        assertEquals(DockReleaseAction.OPEN, release(-15f))
        assertEquals(DockReleaseAction.OPEN, release(-9f, velocity = -300f))
        assertEquals(DockReleaseAction.OPEN, release(3f, peak = -10f))
    }

    @Test
    fun pulledBackOrLostFingerDoesNothing() {
        assertEquals(DockReleaseAction.NONE, release(-4f, peak = -30f))
        assertEquals(DockReleaseAction.NONE, release(-10f, released = false))
    }
}
