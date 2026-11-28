package dev.podcharge.model

data class PodChargeState(
    val status: MonitorStatus = MonitorStatus.NEEDS_PERMISSION,
    val snapshot: BatterySnapshot? = null,
)

enum class MonitorStatus {
    NEEDS_PERMISSION,
    PERMISSION_DENIED,
    PERMISSION_SETTINGS,
    BLUETOOTH_OFF,
    SEARCHING,
    SCAN_FAILED,
    MONITORING,
    UNSUPPORTED,
}

data class BatterySnapshot(
    val device: AccessoryInfo,
    val left: ComponentBattery = ComponentBattery(),
    val right: ComponentBattery = ComponentBattery(),
    val case: ComponentBattery = ComponentBattery(),
    val seenAtMillis: Long,
    val stale: Boolean = false,
)

data class AccessoryInfo(
    val modelName: String,
    val displayName: String? = null,
    val manufacturer: String = "Apple",
    val modelReference: String? = null,
    val firmware: String? = null,
    val confirmedPaired: Boolean = false,
    val modelCode: Int? = null,
)

data class ComponentBattery(
    val reportedPercent: Int? = null,
    val estimatedPercent: Int? = null,
    val charging: Boolean = false,
    val precision: ReadingPrecision = ReadingPrecision.TEN_PERCENT,
    val forecast: BatteryForecast? = null,
)

enum class ReadingPrecision { TEN_PERCENT, ONE_PERCENT }

data class BatteryForecast(val minutes: Int, val target: ForecastTarget)

enum class ForecastTarget { EMPTY, FULL }
