package br.com.redesurftank.havalshisuku.radar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadarDecisionDiagnosticsTest {
    @Test
    fun diagnosticsAreOptInAndUseABoundedSampleInterval() {
        assertFalse(RadarConfig().diagnosticLoggingEnabled)
        val gate = RadarDecisionDiagnostics.Gate()
        assertFalse(gate.admit(0, enabled = false))
        assertTrue(gate.admit(1, enabled = true))
        assertFalse(gate.admit(5_000, enabled = true))
        assertTrue(gate.admit(5_001, enabled = true))
        assertFalse(gate.admit(5_002, enabled = false))
        assertTrue(gate.admit(5_003, enabled = true))
    }

    @Test
    fun diagnosticDecisionsUseRelativeBearingsAndLeaveAlertsUnchanged() {
        val rejected = RadarCamera(0.001, 0.0, 60, 180f, RadarCamera.Source.ANTT)
        val accepted = rejected.copy(lat = 0.002, source = RadarCamera.Source.OSM)
        val index = RadarIndex(listOf(rejected, accepted))
        val first = RadarAlertEngine.Fix(0.0, 0.0, 0f, 15f, 1_000)
        val second = first.copy(lat = 0.0002, timeMs = 2_000)
        val config = RadarAlertEngine.Config()
        val disabled = RadarAlertEngine()
        val enabled = RadarAlertEngine()
        assertNull(disabled.onFix(first, 54.0, config, index).diagnostics)
        enabled.onFix(first, 54.0, config, index, diagnostics = true)
        val plain = disabled.onFix(second, 54.0, config, index)
        val diagnostic = enabled.onFix(second, 54.0, config, index, diagnostics = true)
        assertEquals(accepted, plain.alert?.camera)
        assertEquals(plain.alert, diagnostic.alert)
        assertEquals(plain.event, diagnostic.event)
        val frame = requireNotNull(diagnostic.diagnostics)
        val omitted = frame.candidates.first { it.camera == rejected }
        assertEquals("enforcement_direction_mismatch", omitted.reason)
        val fields = RadarDecisionDiagnostics.candidateFields(frame, omitted, 0, second, selected = false)
        assertEquals(180, fields["normal_delta"])
        assertEquals(0, fields["opposite_delta"])
        assertFalse(fields.containsKey("latitude"))
        assertFalse(fields.containsKey("bearing"))
    }

    @Test
    fun candidateDetailsKeepNearestAndSelectedWithinTheBound() {
        val collector = RadarDecisionDiagnostics.Collector(0f, "gps")
        val camera = RadarCamera(0.0, 0.0, null, null, RadarCamera.Source.OSM)
        for (i in 0..10) collector.record(camera.copy(lat = i * 0.001), null, i.toDouble(), "not_closing")
        val selected = camera.copy(lat = 0.1)
        collector.includeTarget(selected, null, 99.0)
        val frame = collector.finish()
        assertEquals(11, frame.nearby)
        assertEquals(listOf(0.0, 1.0, 99.0), frame.candidates.map { it.distance })
        assertEquals(selected, frame.candidates.last().camera)
    }
}
