package dev.podcharge.battery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirPodsAdvertisementTest {
    @Test
    fun decodesValuesAndChargingBitsIndependently() {
        val result = checkNotNull(AirPodsAdvertisement.decode(proximity(0x64, 0x78, 0x51)))
        assertEquals("AirPods Pro", result.model.name)
        assertTrue(result.model.verifiedFloorQuantization)
        assertEquals(AdvertisedBattery(80, true), result.left)
        assertEquals(AdvertisedBattery(70, false), result.right)
        assertEquals(AdvertisedBattery(10, true), result.case)
    }

    @Test
    fun swapsBothEarbudFieldsForFlippedAdvertisement() {
        val result = checkNotNull(AirPodsAdvertisement.decode(proximity(0x44, 0x78, 0x51)))
        assertEquals(AdvertisedBattery(70, false), result.left)
        assertEquals(AdvertisedBattery(80, true), result.right)
        assertEquals(AdvertisedBattery(10, true), result.case)
    }

    @Test
    fun exposesAnAbsentBudAndCaseAsUnknown() {
        val result = checkNotNull(AirPodsAdvertisement.decode(proximity(0x20, 0xf8, 0x51)))
        assertEquals(80, result.left?.percent)
        assertNull(result.right)
        assertNull(result.case)
    }

    @Test
    fun unknownModelAndOtherMessageTypesAreIgnored() {
        val bytes = proximity(0x64, 0x78, 0x51)
        assertNull(AirPodsAdvertisement.decode(bytes.copyOf(26)))
        assertNull(AirPodsAdvertisement.decode(bytes.copyOf().apply { this[2] = 2 }))
        assertNull(AirPodsAdvertisement.decode(bytes.copyOf().apply { this[3] = 0x7e }))
        val recognized = checkNotNull(AirPodsAdvertisement.decode(bytes.apply { this[3] = 0x19 }))
        assertEquals("AirPods 4", recognized.model.name)
        assertFalse(recognized.model.verifiedFloorQuantization)
    }

    private fun proximity(status: Int, levels: Int, caseAndFlags: Int) = ByteArray(27).apply {
        val fields = intArrayOf(0x07, 0x19, 0x01, 0x0e, 0x20, status, levels, caseAndFlags)
        fields.forEachIndexed { index, value -> this[index] = value.toByte() }
    }

    @Test
    fun findsBatteryMessageAfterOtherContinuityMessages() {
        val prefix = byteArrayOf(0x10, 2, 0x0b, 0x1c)
        val battery = proximity(0x64, 0x78, 0x51).apply { this[3] = 0x13 }
        val decoded = checkNotNull(AirPodsAdvertisement.decode(prefix + battery))
        assertEquals("AirPods 3", decoded.model.name)
        assertEquals(AdvertisedBattery(80, true), decoded.left)
    }

    @Test
    fun skipsShortProximityFrameBeforeValidBatteryMessage() {
        val short = byteArrayOf(7, 17, 6) + ByteArray(16)
        val battery = proximity(0x64, 0x78, 0x51)
        assertNull(AirPodsAdvertisement.decode(short))
        assertNull(AirPodsAdvertisement.inspect(short).frame)
        assertEquals("AirPods Pro", checkNotNull(AirPodsAdvertisement.decode(short + battery)).model.name)
    }

    @Test
    fun rejectsMalformedContinuityLengthsWithoutReadingBatteryOffsets() {
        val battery = proximity(0x64, 0x78, 0x51)
        assertNull(AirPodsAdvertisement.decode(byteArrayOf(0x10, 0x7f) + battery))
        assertNull(AirPodsAdvertisement.decode(byteArrayOf(0x10, 0)))
        assertNull(AirPodsAdvertisement.decode(byteArrayOf(0x10, 0) + battery.copyOf(26)))
        assertEquals("AirPods Pro", checkNotNull(AirPodsAdvertisement.decode(byteArrayOf(0x10, 0) + battery)).model.name)
    }
}
