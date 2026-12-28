package br.com.redesurftank.havalshisuku.streams

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class CameraStreamPolicyTest {
    @Test fun quietStreamIsStalledButASlowOpenIsNot() {
        assertFalse(CameraStreamPolicy.stalled(1_100, anyFrame = true))
        assertTrue(CameraStreamPolicy.stalled(3_000, anyFrame = true))
        assertFalse(CameraStreamPolicy.stalled(3_000, anyFrame = false))
        assertTrue(CameraStreamPolicy.stalled(8_000, anyFrame = false))
    }

    @Test fun retriesSlowDownWhileTheCameraGivesNothing() {
        assertEquals(listOf(3_000L, 6_000L, 12_000L, 24_000L, 30_000L, 30_000L, 30_000L),
            listOf(0, 1, 2, 3, 4, 5, 50).map { CameraStreamPolicy.retryDelayMs(it) })
    }

    @Test fun unavailableAtBootIsAskedAgain() {
        // PR #178 review: the hub came up before Shizuku and the answer stuck.
        val boot = CameraStreamPolicy.refreshed(null) { false }
        assertEquals(StreamProtocol.STATE_UNAVAILABLE, boot)
        assertEquals(StreamProtocol.STATE_AVAILABLE, CameraStreamPolicy.refreshed(boot) { true })
    }

    @Test fun aRunningStreamIsNotTouched() {
        for (state in listOf(StreamProtocol.STATE_AVAILABLE, StreamProtocol.STATE_LIVE)) {
            assertEquals(state, CameraStreamPolicy.refreshed(state) { throw AssertionError("not asked") })
        }
    }

    @Test fun interruptedFramesDoNotUseUpThePool() {
        // PR #178 review: after 3 interruptions every later frame was dropped.
        val pool = FramePool(3)
        repeat(10) {
            try {
                pool.takeAndFill(8) { throw IOException("stream ended") }
            } catch (expected: IOException) {
            }
        }
        val held = List(3) { pool.takeAndFill(8) { } }
        held.forEach { assertNotNull(it) }
        assertNull(pool.takeAndFill(8) { })
        pool.give(held[0]!!)
        assertNotNull(pool.takeAndFill(8) { })
    }

    @Test fun aNewFrameSizeReplacesTheOldArrays() {
        val pool = FramePool(2)
        List(2) { pool.take(8)!! }.forEach(pool::give)
        assertEquals(listOf(16, 16), List(2) { pool.take(16)!!.size })
        assertNull(pool.take(16))
    }
}
