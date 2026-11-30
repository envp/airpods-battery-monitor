package dev.podcharge.battery

import dev.podcharge.diagnostics.ScanDiagnostics.Event

internal data class AdvertisedBattery(val percent: Int, val charging: Boolean)

internal data class AirPodsModel(
    val name: String,
    val reference: String,
    val verifiedFloorQuantization: Boolean = false,
)

internal data class AirPodsAdvertisement(
    val modelCode: Int,
    val model: AirPodsModel,
    val left: AdvertisedBattery?,
    val right: AdvertisedBattery?,
    val case: AdvertisedBattery?,
) {
    companion object {
        const val APPLE_MANUFACTURER_ID = 0x004c
        val FILTER_PREFIX: ByteArray get() = byteArrayOf(0x07)
        private const val PAYLOAD_SIZE = 27

        // Proximity pairing codes are documented by the Continuity research community.
        // The A-numbers refer to the earbud family, not a serial number or a case part number.
        private val models = mapOf(
            0x0220 to AirPodsModel("AirPods", "A1523 / A1722"),
            0x0f20 to AirPodsModel("AirPods 2", "A2031 / A2032"),
            0x1320 to AirPodsModel("AirPods 3", "A2564 / A2565"),
            0x1920 to AirPodsModel("AirPods 4", "A3050 / A3053 / A3054"),
            0x1b20 to AirPodsModel("AirPods 4 (ANC)", "A3055 / A3056 / A3057"),
            0x0e20 to AirPodsModel("AirPods Pro", "A2083 / A2084", verifiedFloorQuantization = true),
            0x1420 to AirPodsModel("AirPods Pro 2", "A2698 / A2699 / A2931"),
            0x2420 to AirPodsModel("AirPods Pro 2 (USB-C)", "A3047 / A3048 / A3049"),
            0x2720 to AirPodsModel("AirPods Pro 3", "A3063 / A3064 / A3065"),
        )

        fun decode(bytes: ByteArray?): AirPodsAdvertisement? {
            if (rejectionReason(bytes) != null || bytes == null) return null

            val modelCode = (bytes.unsignedAt(3) shl 8) or bytes.unsignedAt(4)
            val model = models.getValue(modelCode)
            val status = bytes.unsignedAt(5)
            val levels = bytes.unsignedAt(6)
            val caseAndFlags = bytes.unsignedAt(7)
            val first = reading(levels and 0x0f, caseAndFlags and 0x10 != 0)
            val second = reading(levels ushr 4, caseAndFlags and 0x20 != 0)
            val flipped = status and 0x20 == 0
            val case = if (status and 0x54 != 0) reading(caseAndFlags and 0x0f, caseAndFlags and 0x40 != 0)
                else null
            return AirPodsAdvertisement(modelCode, model, if (flipped) second else first,
                if (flipped) first else second, case)
        }

        fun rejectionReason(bytes: ByteArray?): Event? {
            if (bytes == null) return Event.NO_APPLE_DATA
            if (bytes.size < PAYLOAD_SIZE) return Event.PAYLOAD_TOO_SHORT
            if (bytes[0] != 0x07.toByte() || bytes[1] != 0x19.toByte() || bytes[2] != 0x01.toByte()) {
                return Event.UNSUPPORTED_HEADER
            }

            val modelCode = (bytes.unsignedAt(3) shl 8) or bytes.unsignedAt(4)
            // Other Apple audio devices use this prefix but need different component layouts.
            return if (models.containsKey(modelCode)) null else Event.UNKNOWN_MODEL
        }

        private fun reading(nibble: Int, charging: Boolean): AdvertisedBattery? =
            if (nibble <= 10) AdvertisedBattery(nibble * 10, charging) else null

        private fun ByteArray.unsignedAt(index: Int): Int = this[index].toInt() and 0xff
    }
}
