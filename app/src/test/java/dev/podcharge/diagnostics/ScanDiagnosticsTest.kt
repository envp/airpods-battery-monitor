package dev.podcharge.diagnostics

import dev.podcharge.battery.AirPodsAdvertisement
import dev.podcharge.diagnostics.ScanDiagnostics.Event
import org.junit.Assert.*
import org.junit.Test

class ScanDiagnosticsTest {
    private fun payload(model: Int = 0x1320, subtype: Int = 1) = ByteArray(27).apply {
        this[0] = 7; this[1] = 25; this[2] = subtype.toByte()
        this[3] = (model ushr 8).toByte(); this[4] = model.toByte()
        this[5] = 0x64; this[6] = 0x78; this[7] = 0x51
    }

    @Test fun distinguishesUnsupportedPacketsFromSupportedAirPods3() {
        assertEquals(Event.NO_APPLE_DATA, AirPodsAdvertisement.rejectionReason(null))
        assertEquals(Event.PAYLOAD_TOO_SHORT, AirPodsAdvertisement.rejectionReason(byteArrayOf(7)))
        assertEquals(Event.UNSUPPORTED_HEADER, AirPodsAdvertisement.rejectionReason(payload(subtype = 7)))
        assertEquals(Event.UNKNOWN_MODEL, AirPodsAdvertisement.rejectionReason(payload(model = 0x7e20)))
        assertNull(AirPodsAdvertisement.decode(payload(subtype = 7)))
        val decoded = checkNotNull(AirPodsAdvertisement.decode(payload()))
        assertEquals("AirPods 3", decoded.model.name)
        assertEquals(80, decoded.left?.percent)
        assertEquals(10, decoded.case?.percent)
    }

    @Test fun reportRetainsCountersAndProtocolMetadataWithoutRawPayload() {
        val diagnostics = ScanDiagnostics()
        val payload = payload().apply { "PRIVATE_PAYLOAD".toByteArray().copyInto(this, 11) }
        diagnostics.record(Event.RESULTS_DELIVERED)
        diagnostics.record(Event.DECODED)
        diagnostics.error(Event.SCAN_CALLBACK_ERROR, 6)
        diagnostics.packetMetadata(payload)
        val report = diagnostics.report()
        assertTrue(report.contains("RESULTS_DELIVERED: 1"))
        assertTrue(report.contains("Last Android scan error: 6"))
        assertTrue(report.contains("model=0x1320"))
        assertFalse(report.contains("PRIVATE_PAYLOAD"))
        assertTrue(report.contains("UNKNOWN_MODEL: 0"))
    }

    @Test fun protocolMetadataIsBoundedDespiteManyUnknownModels() {
        val diagnostics = ScanDiagnostics()
        repeat(100) { diagnostics.packetMetadata(payload(model = it)) }
        assertEquals(32, diagnostics.report().lineSequence().count { it.startsWith("length=") })
    }

    @Test fun shortUnknownLayoutDoesNotInventAnAccessoryModel() {
        val short = byteArrayOf(7, 17, 6, 0x64, 0x46) + ByteArray(14)
        val diagnostics = ScanDiagnostics()
        diagnostics.packetMetadata(short)
        assertTrue(diagnostics.report().contains("model=unavailable"))
        assertFalse(diagnostics.report().contains("0x6446"))
    }
}
