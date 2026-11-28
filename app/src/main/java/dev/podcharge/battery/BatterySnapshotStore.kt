package dev.podcharge.battery

import android.content.Context
import androidx.core.content.edit
import dev.podcharge.model.AccessoryInfo
import dev.podcharge.model.BatteryForecast
import dev.podcharge.model.BatterySnapshot
import dev.podcharge.model.ComponentBattery
import dev.podcharge.model.ForecastTarget
import dev.podcharge.model.ReadingPrecision
import org.json.JSONException
import org.json.JSONObject

internal data class StoredSnapshot(
    val address: String,
    val modelCode: Int,
    val snapshot: BatterySnapshot,
)

internal class BatterySnapshotStore(context: Context) {
    private val preferences = context.getSharedPreferences("battery_monitor", Context.MODE_PRIVATE)

    fun read(): StoredSnapshot? {
        val encoded = preferences.getString("latest", null) ?: return null
        return try {
            val root = JSONObject(encoded)
            val device = root.getJSONObject("device")
            StoredSnapshot(
                address = root.getString("address"),
                modelCode = root.getInt("modelCode"),
                snapshot = BatterySnapshot(
                    device = AccessoryInfo(
                        modelName = device.getString("modelName"),
                        displayName = device.stringOrNull("displayName"),
                        manufacturer = device.optString("manufacturer", "Apple"),
                        modelReference = device.stringOrNull("modelReference"),
                        firmware = device.stringOrNull("firmware"),
                        confirmedPaired = device.optBoolean("confirmedPaired"),
                        modelCode = root.getInt("modelCode"),
                    ),
                    left = root.getJSONObject("left").battery(),
                    right = root.getJSONObject("right").battery(),
                    case = root.getJSONObject("case").battery(),
                    seenAtMillis = root.getLong("seenAtMillis"),
                    stale = root.optBoolean("stale"),
                ),
            )
        } catch (_: JSONException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun write(value: StoredSnapshot) {
        val snapshot = value.snapshot
        val device = snapshot.device
        val root = JSONObject()
            .put("address", value.address)
            .put("modelCode", value.modelCode)
            .put("seenAtMillis", snapshot.seenAtMillis)
            .put("stale", snapshot.stale)
            .put(
                "device",
                JSONObject()
                    .put("modelName", device.modelName)
                    .put("displayName", device.displayName)
                    .put("manufacturer", device.manufacturer)
                    .put("modelReference", device.modelReference)
                    .put("firmware", device.firmware)
                    .put("confirmedPaired", device.confirmedPaired),
            )
            .put("left", snapshot.left.json())
            .put("right", snapshot.right.json())
            .put("case", snapshot.case.json())
        preferences.edit { putString("latest", root.toString()) }
    }

    private fun ComponentBattery.json(): JSONObject = JSONObject()
        .put("reportedPercent", reportedPercent)
        .put("estimatedPercent", estimatedPercent)
        .put("charging", charging)
        .put("precision", precision.name)
        .put("forecastMinutes", forecast?.minutes)
        .put("forecastTarget", forecast?.target?.name)

    private fun JSONObject.battery() = ComponentBattery(
        reportedPercent = percentOrNull("reportedPercent"),
        estimatedPercent = percentOrNull("estimatedPercent"),
        charging = optBoolean("charging"),
        precision = ReadingPrecision.valueOf(getString("precision")),
        forecast = stringOrNull("forecastTarget")?.let { target ->
            optInt("forecastMinutes").takeIf { it > 0 }?.let { minutes ->
                BatteryForecast(minutes, ForecastTarget.valueOf(target))
            }
        },
    )

    private fun JSONObject.percentOrNull(key: String): Int? = optInt(key, -1).takeIf { it in 0..100 }

    private fun JSONObject.stringOrNull(key: String): String? = if (isNull(key)) null else getString(key)
}
