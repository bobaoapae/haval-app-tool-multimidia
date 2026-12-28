package br.com.redesurftank.havalshisuku.streams

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraVisionMathTest {
    private fun frame(value: (Int, Int) -> Int): ByteArray {
        val w = CameraToneCurves.SAMPLE_W
        val h = CameraToneCurves.SAMPLE_H
        return ByteArray(w * h) { i -> value(i % w, i / w).coerceIn(0, 255).toByte() }
    }

    private fun curve(c: FloatArray, tile: Int, x: Float): Float {
        val b = (x * CameraToneCurves.BINS).toInt().coerceIn(0, CameraToneCurves.BINS - 1)
        return c[tile * CameraToneCurves.BINS + b]
    }

    @Test fun daylightFrameKeepsIdentity() {
        val c = CameraToneCurves.build(frame { x, y -> (x * 7 + y * 13) % 256 })
        for (t in 0 until CameraToneCurves.TILES_X * CameraToneCurves.TILES_Y) for (b in 0 until CameraToneCurves.BINS) {
            val x = (b + 0.5f) / CameraToneCurves.BINS
            assertEquals(x, c[t * CameraToneCurves.BINS + b], 0.01f)
        }
    }

    @Test fun darkFrameIsLiftedButCappedAndMonotonic() {
        val c = CameraToneCurves.build(frame { x, y -> 8 + (x + y) % 20 })
        for (t in 0 until CameraToneCurves.TILES_X * CameraToneCurves.TILES_Y) {
            var prev = 0f
            for (b in 0 until CameraToneCurves.BINS) {
                val x = (b + 0.5f) / CameraToneCurves.BINS
                val y = c[t * CameraToneCurves.BINS + b]
                assertTrue(y >= prev)
                assertTrue(y <= x * CameraToneCurves.MAX_GAIN + 1e-4f)
                prev = y
            }
        }
        assertTrue(curve(c, 0, 0.06f) > 0.12f)
        // Black point: the darkest bin stays black, no grey haze.
        assertEquals(0f, c[0], 0f)
    }

    @Test fun nightHighlightsAreSqueezed() {
        // Dark street with a bright lamp: the top of the curve stays below 1 (bloom held back).
        val c = CameraToneCurves.build(frame { x, y -> if (x in 70..90 && y < 16) 250 else 10 })
        assertTrue(curve(c, 4, 0.99f) < 0.97f)
        assertTrue(CameraToneCurves.softKnee(0.5f, 1f) == 0.5f)
        assertTrue(CameraToneCurves.softKnee(1f, 1f) < 0.95f)
    }

    @Test fun veilIsMildByDayAndRisesInALampGlow() {
        // Dark street (min channel 6) with a lamp glow (min channel 150) in the top middle.
        val dark = frame { x, y -> if (x in 60..100 && y < 24) 150 else 6 }
        val day = CameraVeil.build(dark, 0f)
        assertTrue(day.max() > 0.05f && day.max() <= CameraVeil.DAY_MAX_VEIL)
        val v = CameraVeil.build(dark, 1f)
        val glow = v[10 * CameraVeil.W + 80]
        val street = v[50 * CameraVeil.W + 10]
        assertTrue(glow > 0.3f)
        assertTrue(street < 0.03f)
        assertTrue(v.max() <= CameraVeil.MAX_VEIL)
        // Taking it out: the glow's luma drops a lot, the street's only a little.
        val luma = frame { x, y -> if (x in 60..100 && y < 24) 170 else 20 }
        val c = CameraVeil.clear(luma, v)
        assertTrue((c[10 * CameraVeil.W + 80].toInt() and 0xff) < 120)
        assertEquals(20f, (c[50 * CameraVeil.W + 10].toInt() and 0xff).toFloat(), 6f)
    }

    @Test fun dayGammaKeepsTheMeanBrightnessByDayOnly() {
        val luma = frame { x, _ -> 90 + x / 2 }
        val c = CameraVeil.clear(luma, CameraVeil.build(luma, 0f))
        val g = CameraVeil.dayGamma(luma, c, 0f)
        assertTrue(g in 0.7f..0.99f)
        val mean = luma.map { it.toInt() and 0xff }.average() / 255
        val back = c.map { Math.pow((it.toInt() and 0xff) / 255.0, g.toDouble()) }.average()
        assertEquals(mean, back, 0.03)
        assertEquals(1f, CameraVeil.dayGamma(luma, c, 1f), 1e-5f)
    }

    @Test fun nightAmountAndSciShaderShape() {
        assertEquals(0f, CameraVeil.night(0.40f), 0f)
        assertEquals(1f, CameraVeil.night(0.22f), 0f)
        assertEquals(0.5f, CameraVeil.night(0.28f), 1e-4f)
        assertEquals(81, CameraSci.W1.size)
        assertEquals(81, CameraSci.W2.size)
        assertEquals(81, CameraSci.W3.size)
        val p2 = CameraSci.pass2Glsl()
        assertEquals(25, Regex("texture2D\\(uF1").findAll(p2).count())
        assertEquals(9, Regex("deb\\(").findAll(CameraSci.pass1Glsl()).count())
    }

    @Test fun smoothingMovesPartWay() {
        val state = FloatArray(3)
        CameraToneCurves.smooth(state, floatArrayOf(1f, 1f, 1f), 0.3f, first = true)
        assertEquals(1f, state[0], 0f)
        CameraToneCurves.smooth(state, floatArrayOf(0f, 0f, 0f), 0.3f, first = false)
        assertEquals(0.7f, state[1], 1e-5f)
    }

    /** One anchor per row of [dets]: (cls, score, cx, cy, w, h). Channel-first, 84 channels. */
    private fun output(n: Int, vararg dets: FloatArray): FloatArray {
        val out = FloatArray(84 * n)
        for ((i, d) in dets.withIndex()) {
            out[i] = d[2]; out[n + i] = d[3]; out[2 * n + i] = d[4]; out[3 * n + i] = d[5]
            out[(4 + d[0].toInt()) * n + i] = d[1]
        }
        return out
    }

    @Test fun decodeKeepsWantedClassesAboveThresholdsWithNms() {
        val out = output(6,
            floatArrayOf(0f, 0.35f, 100f, 160f, 40f, 80f),   // person 0.35: kept (>= 0.30)
            floatArrayOf(2f, 0.25f, 200f, 160f, 60f, 40f),   // car 0.25: dropped (< 0.30)
            floatArrayOf(2f, 0.90f, 250f, 150f, 60f, 40f),   // car 0.90: kept
            floatArrayOf(2f, 0.80f, 252f, 151f, 60f, 40f),   // same car, lower: NMS
            floatArrayOf(39f, 0.95f, 50f, 50f, 20f, 20f),    // bottle: not a shown class
            floatArrayOf(16f, 0.50f, 30f, 200f, 30f, 20f))   // dog: kept
        val dets = CameraDetections.decode(out, 84, 6, 0)
        assertEquals(listOf(2, 16, 0), dets.map { it.cls })
        assertEquals(220f, dets[0].x1, 1e-3f)
    }

    @Test fun decodeScalesNormalisedBoxes() {
        val out = output(1, floatArrayOf(0f, 0.9f, 0.5f, 0.5f, 0.1f, 0.2f))
        val d = CameraDetections.decode(out, 84, 1, 0).single()
        assertEquals(144f, d.x1, 1e-3f)
        assertEquals(128f, d.y1, 1e-3f)
    }

    @Test fun trackerNeedsTwoOfThreeAndHolds() {
        val t = CameraDetections.Tracker()
        val d = CameraDetections.Det(0, 0.5f, 10f, 10f, 50f, 90f)
        assertTrue(t.update(listOf(d), 0).isEmpty())          // seen once: not yet
        assertEquals(1, t.update(listOf(d), 100).size)        // twice: shown
        val held = t.update(emptyList(), 200)                 // missed: held, fading
        assertEquals(1, held.size)
        assertTrue(held[0].second < 1f)
        assertTrue(t.update(emptyList(), 600).isEmpty())      // gone after the hold
        // A one-run flicker never shows.
        assertTrue(t.update(listOf(CameraDetections.Det(2, 0.9f, 200f, 100f, 260f, 140f)), 700).isEmpty())
        assertTrue(t.update(emptyList(), 800).isEmpty())
    }

    @Test fun ellipseMaskWithoutProtos() {
        val t = CameraDetections.Tracker()
        val d = CameraDetections.Det(0, 0.9f, 80f, 80f, 160f, 240f)
        t.update(listOf(d), 0)
        val shown = t.update(listOf(d), 100)
        val mask = CameraDetections.paintMask(shown, null, 0, 0)
        val k = CameraDetections.INPUT / CameraDetections.MASK
        fun at(x: Int, y: Int) = ((y / k) * CameraDetections.MASK + x / k) * 4
        val centre = at(120, 160)
        assertTrue((mask[centre + 3].toInt() and 0xff) > 200)
        assertEquals(255, mask[centre].toInt() and 0xff) // person: red tint, full fade
        assertEquals(0, mask[at(10, 10) + 3].toInt())
        // Out of the box (+pad): nothing.
        assertEquals(0, mask[at(120, 250) + 3].toInt())
    }

    /** Seg masks: the edge (a = 0.5) sits where the logit crosses 0, between proto cells too. */
    @Test fun segMaskEdgeFollowsTheLogitSmoothly() {
        val protoW = 80
        // One proto channel: logit = cell - 40, so the edge is at input x = (40 + 0.5) * 4 = 162.
        val protos = FloatArray(protoW * protoW) { (it % protoW) - 40f }
        val d = CameraDetections.Det(2, 0.9f, 100f, 100f, 260f, 200f, floatArrayOf(1f))
        val t = CameraDetections.Tracker()
        t.update(listOf(d), 0)
        val shown = t.update(listOf(d), 100)
        val mask = CameraDetections.paintMask(shown, protos, protoW, 1)
        val k = CameraDetections.INPUT / CameraDetections.MASK
        val row = (150 / k) * CameraDetections.MASK
        fun a(x: Int) = mask[(row + x / k) * 4 + 3].toInt() and 0xff
        assertEquals(0, a(140))
        assertEquals(255, a(190))
        // Rises steadily across the edge, through ~0.5 at x = 160..164.
        val ramp = (150..180 step k).map { a(it) }
        assertTrue(ramp.zipWithNext().all { (p, q) -> q >= p })
        assertTrue(a(162) in 80..180)
        // Blending with the last mask keeps MASK_KEEP of it.
        val blended = CameraDetections.paintMask(shown, protos, protoW, 1, prev = ByteArray(mask.size))
        val kept = blended[(row + 190 / k) * 4 + 3].toInt() and 0xff
        assertTrue(kotlin.math.abs(kept - (255 * (1 - CameraDetections.MASK_KEEP)).toInt()) <= 1)
    }
}
