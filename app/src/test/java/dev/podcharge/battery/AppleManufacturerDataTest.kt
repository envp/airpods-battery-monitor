package dev.podcharge.battery

import org.junit.Assert.*
import org.junit.Test

class AppleManufacturerDataTest {
    private val battery = ByteArray(27).apply {
        val header = byteArrayOf(7, 25, 1, 0x13, 0x20, 0x64, 0x78, 0x51)
        header.copyInto(this)
    }
    private val findMy = byteArrayOf(0x12, 25) + ByteArray(25)

    private fun manufacturer(payload: ByteArray, company: Int = 76): ByteArray =
        byteArrayOf((payload.size + 3).toByte(), 0xff.toByte(), company.toByte(), (company ushr 8).toByte()) + payload

    @Test fun retainsBatteryEntryBeforeLaterFindMyEntry() {
        // Synthetic scan record: two 31-byte AD structures. The Android 13 company-ID
        // SparseArray retains only the last entry. This models that documented behavior.
        val raw = manufacturer(battery) + manufacturer(findMy)
        assertEquals(62, raw.size)
        val all = AppleManufacturerData.extract(raw)
        assertEquals(2, all.size)
        assertNull(AirPodsAdvertisement.decode(all.last()))
        val decoded = all.mapNotNull(AirPodsAdvertisement::decode).single()
        assertEquals("AirPods 3", decoded.model.name)
        assertEquals(80, decoded.left?.percent)
        assertEquals(10, decoded.case?.percent)
    }

    @Test fun preservesBothEntriesInEitherOrder() {
        val all = AppleManufacturerData.extract(manufacturer(findMy) + manufacturer(battery))
        assertArrayEquals(findMy, all[0])
        assertArrayEquals(battery, all[1])
        assertEquals(1, all.mapNotNull(AirPodsAdvertisement::decode).size)
    }

    @Test fun ignoresOtherCompaniesAndNonManufacturerStructures() {
        val unrelated = byteArrayOf(2, 1, 6) + manufacturer(battery, 0x1234)
        val all = AppleManufacturerData.extract(unrelated + manufacturer(battery))
        assertEquals(1, all.size)
        assertArrayEquals(battery, all.single())
    }

    @Test fun truncationCannotCreateAFalseEntryOrDiscardAnEarlierCompleteEntry() {
        val complete = manufacturer(battery)
        assertTrue(AppleManufacturerData.extract(complete.copyOf(complete.size - 1)).isEmpty())
        assertEquals(1, AppleManufacturerData.extract(complete + byteArrayOf(30, -1, 0x4c)).size)
        assertTrue(AppleManufacturerData.extract(byteArrayOf(1, -1)).isEmpty())
        assertTrue(AppleManufacturerData.extract(null).isEmpty())
    }

    @Test fun zeroTerminatorStopsParsing() {
        assertTrue(AppleManufacturerData.extract(byteArrayOf(0) + manufacturer(battery)).isEmpty())
    }
}
