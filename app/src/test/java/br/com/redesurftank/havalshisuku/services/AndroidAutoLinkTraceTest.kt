package br.com.redesurftank.havalshisuku.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidAutoLinkTraceTest {
    @Test
    fun namesFollowTheVendorEnumOrdinals() {
        assertEquals("INIT", AndroidAutoLinkTrace.statusName(0))
        assertEquals("SHOW_VIDEO", AndroidAutoLinkTrace.statusName(7))
        assertEquals("CONNECT_ERROR", AndroidAutoLinkTrace.statusName(10))
        assertEquals("UNKNOWN_11", AndroidAutoLinkTrace.statusName(11))
        assertEquals("NO_ERROR", AndroidAutoLinkTrace.errorName(0))
        assertEquals("VIDEO_DATA_TIMEOUT", AndroidAutoLinkTrace.errorName(2))
        assertEquals("NOT_SUPPORTED", AndroidAutoLinkTrace.errorName(10))
        assertEquals("UNKNOWN_-1", AndroidAutoLinkTrace.errorName(-1))
    }

    @Test
    fun aRepeatedValueIsNotAChange() {
        val event = "test_${System.nanoTime()}"
        assertTrue(AndroidAutoLinkTrace.isChange(event, "1"))
        assertFalse(AndroidAutoLinkTrace.isChange(event, "1"))
        assertTrue(AndroidAutoLinkTrace.isChange(event, "0"))
        assertTrue(AndroidAutoLinkTrace.isChange(event, "1"))
    }
}
