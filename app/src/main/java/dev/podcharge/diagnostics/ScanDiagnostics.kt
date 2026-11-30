package dev.podcharge.diagnostics

import dev.podcharge.battery.AirPodsAdvertisement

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

    private val counts = linkedMapOf<Event, Long>()
    private val metadata = linkedMapOf<String, Long>()
    private var lastScanError: Int? = null

    @Synchronized
    fun record(event: Event) { counts[event] = (counts[event] ?: 0) + 1 }

    @Synchronized
    fun error(event: Event, code: Int) {
        record(event)
        lastScanError = code
    }

    @Synchronized
    fun packetMetadata(payload: ByteArray) {
        // Never retain an address, friendly name, or encrypted payload.
        val frame = AirPodsAdvertisement.inspect(payload).frame
        val subtype = frame?.getOrNull(2)?.toInt()?.and(0xff)
        val model = frame?.let { ((it[3].toInt() and 0xff) shl 8) or (it[4].toInt() and 0xff) }
        val key = "length=${payload.size}, subtype=${subtype ?: "unavailable"}, model=${model?.let { "0x%04x".format(it) } ?: "unavailable"}"
        if (metadata.containsKey(key) || metadata.size < 32) metadata[key] = (metadata[key] ?: 0) + 1
    }

    @Synchronized
    fun report(): String = buildString {
        appendLine("Scan events (current app process only):")
        Event.entries.forEach { appendLine("${it.name}: ${counts[it] ?: 0}") }
        appendLine("Last Android scan error: ${lastScanError ?: "none"}")
        appendLine("Observed protocol metadata (up to 32 combinations):")
        metadata.forEach { (key, count) -> appendLine("$key: $count packets") }
        appendLine("Counts cover Apple advertisements delivered by Android under the current scan configuration.")
        appendLine("Zero packets cannot distinguish no radio broadcasts from system filtering.")
    }
}
