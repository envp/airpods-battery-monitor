package dev.podcharge.diagnostics

import dev.podcharge.battery.AirPodsAdvertisement
import org.json.JSONArray
import org.json.JSONObject

/** Process-session diagnostics. Accepts only fixed event names and numeric protocol metadata. */
class ScanDiagnostics {
    enum class Event {
        SCAN_REQUESTED, SCAN_STARTED, SCAN_ALREADY_ACTIVE, SCAN_STOPPED,
        PERMISSION_MISSING, ADAPTER_UNAVAILABLE, BLUETOOTH_OFF, SCANNER_UNAVAILABLE,
        SECURITY_ERROR, STATE_ERROR, SCAN_START_ERROR, SCAN_CALLBACK_ERROR,
        RESULTS_DELIVERED, STALE_OR_DUPLICATE, NO_SCAN_RECORD, NO_APPLE_DATA,
        PAYLOAD_TOO_SHORT, UNSUPPORTED_HEADER, UNKNOWN_MODEL, DECODED,
        OTHER_ACCESSORY, UNCHANGED_READING, SNAPSHOT_UPDATED,
    }

    private data class ProtocolMetadata(
        val manufacturerDataLength: Int,
        val firstMessageType: Int?,
        val firstDeclaredPayloadLength: Int?,
        val batteryStatusPrefix: Int?,
        val modelCode: Int?,
    )

    private val counts = linkedMapOf<Event, Long>()
    private val metadata = linkedMapOf<ProtocolMetadata, Long>()
    private var lastScanError: Int? = null
    private var unlistedPacketCount = 0L

    @Synchronized
    fun record(event: Event) { counts[event] = (counts[event] ?: 0) + 1 }

    @Synchronized
    fun error(event: Event, code: Int) {
        record(event)
        lastScanError = code
    }

    @Synchronized
    fun packetMetadata(payload: ByteArray) {
        // Read model/status fields only from a validated plaintext battery layout.
        val frame = AirPodsAdvertisement.inspect(payload).frame
        fun ByteArray.unsignedAtOrNull(index: Int) = getOrNull(index)?.toInt()?.and(0xff)
        val key = ProtocolMetadata(
            manufacturerDataLength = payload.size,
            firstMessageType = payload.unsignedAtOrNull(0),
            firstDeclaredPayloadLength = payload.unsignedAtOrNull(1),
            batteryStatusPrefix = frame?.unsignedAtOrNull(2),
            modelCode = frame?.let { ((it[3].toInt() and 0xff) shl 8) or (it[4].toInt() and 0xff) },
        )
        if (metadata.containsKey(key) || metadata.size < 32) metadata[key] = (metadata[key] ?: 0) + 1
        else unlistedPacketCount++
    }

    @Synchronized
    fun toJson(): JSONObject = JSONObject().apply {
        put("events", JSONObject().apply { Event.entries.forEach { put(it.name, counts[it] ?: 0L) } })
        put("lastErrorCode", lastScanError ?: JSONObject.NULL)
        put("observationLimit", 32)
        put("unlistedPacketCount", unlistedPacketCount)
        put("packetObservations", JSONArray().apply {
            metadata.forEach { (key, count) -> put(JSONObject().apply {
                put("manufacturerDataLength", key.manufacturerDataLength)
                put("firstMessageType", key.firstMessageType ?: JSONObject.NULL)
                put("firstDeclaredPayloadLength", key.firstDeclaredPayloadLength ?: JSONObject.NULL)
                put("batteryStatusPrefix", key.batteryStatusPrefix ?: JSONObject.NULL)
                put("modelCode", key.modelCode ?: JSONObject.NULL)
                put("count", count)
            }) }
        })
    }
}
