package dev.podcharge.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import dev.podcharge.model.AccessoryInfo
import dev.podcharge.model.BatteryForecast
import dev.podcharge.model.BatterySnapshot
import dev.podcharge.model.ComponentBattery
import dev.podcharge.model.ForecastTarget
import dev.podcharge.model.MonitorStatus
import dev.podcharge.model.PodChargeState

@Preview(name = "Dashboard", widthDp = 393, heightDp = 852, showSystemUi = true)
@Preview(
    name = "Dashboard in dark mode",
    widthDp = 393,
    heightDp = 852,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DashboardPreview() {
    PreviewScreen(previewBatteryState(), expanded = false)
}

@Preview(name = "Expanded dashboard", widthDp = 960, heightDp = 580)
@Composable
private fun ExpandedPreview() {
    PreviewScreen(previewBatteryState(), expanded = true)
}

@Preview(name = "Nearby permission", widthDp = 360, heightDp = 780, fontScale = 1.5f)
@Composable
private fun NearbyPermissionPreview() {
    PreviewScreen(PodChargeState(MonitorStatus.NEEDS_PERMISSION), expanded = false)
}

@Composable
private fun PreviewScreen(state: PodChargeState, expanded: Boolean) {
    PodChargeTheme(dynamicColor = false) {
        PodChargeScreen(
            state = state,
            expanded = expanded,
            onRequestNearby = {},
            onOpenBluetoothSettings = {},
            onPinWidget = {},
            artwork = { part, _, modifier -> PlaceholderArtwork(part, modifier) },
        )
    }
}

private fun previewBatteryState(): PodChargeState = PodChargeState(
    status = MonitorStatus.MONITORING,
    snapshot = BatterySnapshot(
        device = AccessoryInfo(
            modelName = "AirPods Pro",
            modelReference = "A2083 / A2084",
        ),
        left = ComponentBattery(
            reportedPercent = 80,
            estimatedPercent = 85,
            charging = true,
            forecast = BatteryForecast(15, ForecastTarget.FULL),
        ),
        right = ComponentBattery(reportedPercent = 90, charging = true),
        case = ComponentBattery(reportedPercent = 20),
        seenAtMillis = System.currentTimeMillis(),
    ),
)
