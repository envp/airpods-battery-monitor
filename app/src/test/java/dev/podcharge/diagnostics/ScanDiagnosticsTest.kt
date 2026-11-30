package dev.podcharge.diagnostics

import dev.podcharge.battery.AirPodsAdvertisement
import dev.podcharge.diagnostics.ScanDiagnostics.Event
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject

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
        // Round-trip the exported representation through an independent JSON parse.
        val encoded = diagnostics.toJson().toString(2)
        val report = JSONObject(encoded)
        assertEquals(1L, report.getJSONObject("events").getLong("RESULTS_DELIVERED"))
        assertEquals(0L, report.getJSONObject("events").getLong("UNKNOWN_MODEL"))
        assertEquals(6, report.getInt("lastErrorCode"))
        val observation = report.getJSONArray("packetObservations").getJSONObject(0)
        assertEquals(0x1320, observation.getInt("modelCode"))
        assertEquals(27, observation.getInt("manufacturerDataLength"))
        assertEquals(1L, observation.getLong("count"))
        assertFalse(encoded.contains("PRIVATE_PAYLOAD"))
    }

    @Test fun protocolMetadataIsBoundedDespiteManyUnknownModels() {
        val diagnostics = ScanDiagnostics()
        repeat(100) { diagnostics.packetMetadata(payload(model = it)) }
        assertEquals(32, diagnostics.toJson().getJSONArray("packetObservations").length())
        assertEquals(68, diagnostics.toJson().getLong("unlistedPacketCount"))
    }

    @Test fun emptyReportHasNumericZeroCountsAndEmptyObservations() {
        val json = JSONObject(ScanDiagnostics().toJson().toString())
        assertEquals(0, json.getJSONArray("packetObservations").length())
        assertTrue(json.isNull("lastErrorCode"))
        Event.entries.forEach { assertEquals(0L, json.getJSONObject("events").getLong(it.name)) }
    }

    @Test fun shortUnknownLayoutDoesNotInventAnAccessoryModel() {
        val short = byteArrayOf(7, 17, 6, 0x64, 0x46) + ByteArray(14)
        val diagnostics = ScanDiagnostics()
        diagnostics.packetMetadata(short)
        val report = JSONObject(diagnostics.toJson().toString())
        val observation = report.getJSONArray("packetObservations").getJSONObject(0)
        assertTrue(observation.isNull("modelCode"))
        assertTrue(observation.isNull("batteryStatusPrefix"))
        assertEquals(7, observation.getInt("firstMessageType"))
        assertEquals(17, observation.getInt("firstDeclaredPayloadLength"))
        assertTrue(report.isNull("lastErrorCode"))
    }
}
