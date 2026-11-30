package dev.podcharge.battery

/** Read every Apple AD structure from raw bytes, preserving duplicate company-ID entries. */
internal object AppleManufacturerData {
    fun extract(scanRecord: ByteArray?): List<ByteArray> {
        if (scanRecord == null) return emptyList()
        val entries = mutableListOf<ByteArray>()
        var offset = 0
        while (offset < scanRecord.size) {
            val length = scanRecord[offset].toInt() and 0xff
            if (length == 0) break
            val end = offset + 1 + length
            if (end > scanRecord.size) break
            // Length includes AD type and the two little-endian company-ID bytes.
            if (length >= 3 && scanRecord[offset + 1] == 0xff.toByte() &&
                scanRecord[offset + 2] == 0x4c.toByte() && scanRecord[offset + 3] == 0.toByte()
            ) {
                entries += scanRecord.copyOfRange(offset + 4, end)
            }
            offset = end
        }
        return entries
    }
}
