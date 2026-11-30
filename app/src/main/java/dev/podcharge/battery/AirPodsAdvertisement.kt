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
            val inspection = inspect(bytes)
            if (inspection.rejection != null) return null
            val message = inspection.frame ?: return null

            val modelCode = (message.unsignedAt(3) shl 8) or message.unsignedAt(4)
            val model = models.getValue(modelCode)
            val status = message.unsignedAt(5)
            val levels = message.unsignedAt(6)
            val caseAndFlags = message.unsignedAt(7)
            val first = reading(levels and 0x0f, caseAndFlags and 0x10 != 0)
            val second = reading(levels ushr 4, caseAndFlags and 0x20 != 0)
            val flipped = status and 0x20 == 0
            val case = if (status and 0x54 != 0) reading(caseAndFlags and 0x0f, caseAndFlags and 0x40 != 0)
                else null
            return AirPodsAdvertisement(modelCode, model, if (flipped) second else first,
                if (flipped) first else second, case)
        }

        fun rejectionReason(bytes: ByteArray?): Event? = inspect(bytes).rejection

        internal data class Inspection(val frame: ByteArray? = null, val rejection: Event? = null)

        // TLV traversal adapted from Juan Martos Cuevas's MIT-licensed PodDeck parser.
        // See res/raw/poddeck_license.txt. Keep our validated plaintext-prefix requirement.
        internal fun inspect(bytes: ByteArray?): Inspection {
            if (bytes == null) return Inspection(rejection = Event.NO_APPLE_DATA)
            var offset = 0
            var fallback = Inspection(rejection = Event.UNSUPPORTED_HEADER)
            while (offset + 2 <= bytes.size) {
                val type = bytes.unsignedAt(offset)
                val length = bytes.unsignedAt(offset + 1)
                val end = offset + 2 + length
                if (end > bytes.size) return Inspection(rejection = Event.PAYLOAD_TOO_SHORT)
                if (type == 7 && length == PAYLOAD_SIZE - 2 && bytes.unsignedAt(offset + 2) == 1) {
                    val frame = bytes.copyOfRange(offset, end)
                    val model = (frame.unsignedAt(3) shl 8) or frame.unsignedAt(4)
                    if (models.containsKey(model)) return Inspection(frame)
                    fallback = Inspection(frame, Event.UNKNOWN_MODEL)
                }
                offset = end
            }
            if (offset != bytes.size || bytes.isEmpty()) return Inspection(rejection = Event.PAYLOAD_TOO_SHORT)
            return fallback
        }

        private fun reading(nibble: Int, charging: Boolean): AdvertisedBattery? =
            if (nibble <= 10) AdvertisedBattery(nibble * 10, charging) else null

        private fun ByteArray.unsignedAt(index: Int): Int = this[index].toInt() and 0xff
    }
}
