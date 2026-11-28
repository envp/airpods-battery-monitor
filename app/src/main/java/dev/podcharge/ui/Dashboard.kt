package dev.podcharge.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.podcharge.R
import dev.podcharge.model.AccessoryInfo
import dev.podcharge.model.BatterySnapshot
import dev.podcharge.model.ComponentBattery
import dev.podcharge.model.ForecastTarget
import dev.podcharge.model.MonitorStatus
import dev.podcharge.model.PodChargeState
import dev.podcharge.model.ReadingPrecision

@Composable
internal fun Dashboard(
    state: PodChargeState,
    expanded: Boolean,
    onRequestNearby: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onPinWidget: (() -> Unit)?,
    artwork: AccessoryArtwork,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val snapshot = state.snapshot
        if (state.status != MonitorStatus.MONITORING || snapshot == null) {
            ConnectionCard(state.status, onRequestNearby, onOpenBluetoothSettings)
        }
        if (snapshot != null) {
            if (expanded) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    AccessoryCard(snapshot, artwork, Modifier.weight(1f))
                    BatteryPanel(snapshot, onPinWidget, Modifier.weight(1.1f))
                }
            } else {
                AccessoryCard(snapshot, artwork, Modifier.fillMaxWidth())
                BatteryPanel(snapshot, onPinWidget, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun AccessoryCard(snapshot: BatterySnapshot, artwork: AccessoryArtwork, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    snapshot.device.displayName ?: snapshot.device.modelName,
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    formatObservation(snapshot),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AccessoryTile(AccessoryPart.EARBUDS, snapshot.device, artwork, Modifier.weight(1f))
                AccessoryTile(AccessoryPart.CASE, snapshot.device, artwork, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AccessoryTile(
    part: AccessoryPart,
    device: AccessoryInfo,
    artwork: AccessoryArtwork,
    modifier: Modifier,
) {
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().height(84.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
        ) {
            Box(Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                artwork(part, device, Modifier.fillMaxWidth().height(56.dp))
            }
        }
        val label = when (part) {
            AccessoryPart.EARBUDS -> R.string.ui_earbuds
            AccessoryPart.CASE -> R.string.ui_case
        }
        Text(
            stringResource(label),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun BatteryPanel(snapshot: BatterySnapshot, onPinWidget: (() -> Unit)?, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val precisionLabel = when {
            snapshot.stale -> R.string.ui_last_reported
            else -> when (snapshot.uniformPrecision()) {
                ReadingPrecision.TEN_PERCENT -> R.string.ui_reported_ten_percent
                ReadingPrecision.ONE_PERCENT -> R.string.ui_reported_one_percent
                null -> R.string.ui_reported_mixed
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(R.string.ui_battery),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stringResource(precisionLabel),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.large,
        ) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                BatteryRow(R.string.ui_left_earbud, AccessoryPart.EARBUDS, snapshot.left, snapshot.stale)
                HorizontalDivider()
                BatteryRow(R.string.ui_right_earbud, AccessoryPart.EARBUDS, snapshot.right, snapshot.stale)
                HorizontalDivider()
                BatteryRow(R.string.ui_charging_case, AccessoryPart.CASE, snapshot.case, snapshot.stale)
            }
        }
        if (onPinWidget == null) {
            Text(
                stringResource(R.string.ui_widget_picker),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            FilledTonalButton(onClick = onPinWidget, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ui_add_widget))
            }
        }
    }
}

@Composable
private fun BatteryRow(
    @StringRes nameId: Int,
    part: AccessoryPart,
    reading: ComponentBattery,
    stale: Boolean,
) {
    val label = stringResource(nameId)
    val reported = reading.reportedPercent?.takeIf { it in 0..100 }
    val charging = reported != null && reading.charging && !stale
    val formattedReport = reported?.let { formatPercent(it) }
    val estimate = reading.estimatedPercent
        ?.takeIf { reported != null && it in 0..100 && !stale && reading.precision == ReadingPrecision.TEN_PERCENT }
        ?.let { formatPercent(it) }
    val forecast = reading.forecast
        ?.takeIf {
            reported != null && !stale && it.minutes > 0 && (it.target == ForecastTarget.FULL) == charging
        }
        ?.let { formatForecast(it) }
    val stateLabel = when {
        reported == null -> stringResource(R.string.ui_unavailable)
        stale -> stringResource(R.string.ui_last_reported)
        charging -> stringResource(R.string.ui_charging)
        reported == 100 -> stringResource(R.string.ui_full)
        reported <= 20 -> stringResource(R.string.ui_low_battery)
        else -> null
    }
    val readableReport = formattedReport?.let { stringResource(R.string.ui_reported_value, it) }
    val readableEstimate = estimate?.let { stringResource(R.string.ui_estimated_value_accessible, it) }
    val summary = listOfNotNull(label, readableReport, stateLabel, readableEstimate, forecast).joinToString(". ")
    val rowModifier = Modifier.fillMaxWidth()
        .clearAndSetSemantics { contentDescription = summary }
        .padding(vertical = 11.dp)
    val detail = forecast ?: stateLabel

    if (LocalDensity.current.fontScale >= 1.6f) {
        Column(rowModifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ComponentLabel(label, detail)
            BatteryValue(formattedReport, estimate, charging, reported, stale, Modifier.fillMaxWidth())
        }
    } else {
        Row(
            rowModifier,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface,
            ) {
                PlaceholderArtwork(part, Modifier.size(34.dp).padding(7.dp))
            }
            ComponentLabel(label, detail, Modifier.weight(1f))
            BatteryValue(formattedReport, estimate, charging, reported, stale, Modifier.weight(.58f))
        }
    }
}

@Composable
private fun ComponentLabel(label: String, detail: String?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        if (detail != null) {
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BatteryValue(
    reportedLabel: String?,
    estimate: String?,
    charging: Boolean,
    reported: Int?,
    stale: Boolean,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val meterColor = when {
        stale -> colors.onSurfaceVariant
        charging -> colors.primary
        reported != null && reported <= 20 -> colors.error
        else -> colors.primary
    }
    Column(
        modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (charging) ChargingBolt(Modifier.size(13.dp))
            Text(
                reportedLabel ?: stringResource(R.string.ui_unavailable_symbol),
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
            )
        }
        if (estimate != null) {
            Text(
                stringResource(R.string.ui_estimated_value, estimate),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
        }
        if (reported != null) {
            val shape = MaterialTheme.shapes.extraSmall
            Box(Modifier.fillMaxWidth().height(3.dp).background(colors.surfaceVariant, shape)) {
                Box(Modifier.fillMaxWidth(reported / 100f).height(3.dp).background(meterColor, shape))
            }
        }
    }
}

@Composable
private fun ConnectionCard(
    status: MonitorStatus,
    onRequestNearby: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
) {
    val title = when (status) {
        MonitorStatus.NEEDS_PERMISSION -> R.string.ui_find_airpods
        MonitorStatus.PERMISSION_DENIED, MonitorStatus.PERMISSION_SETTINGS -> R.string.ui_permission_off
        MonitorStatus.BLUETOOTH_OFF -> R.string.ui_bluetooth_off
        MonitorStatus.SCAN_FAILED -> R.string.ui_scan_failed
        MonitorStatus.UNSUPPORTED -> R.string.ui_unsupported
        MonitorStatus.SEARCHING, MonitorStatus.MONITORING -> R.string.ui_searching
    }
    val explanation = when (status) {
        MonitorStatus.NEEDS_PERMISSION, MonitorStatus.PERMISSION_DENIED -> R.string.ui_permission_explanation
        MonitorStatus.PERMISSION_SETTINGS -> R.string.ui_app_settings_explanation
        MonitorStatus.BLUETOOTH_OFF -> R.string.ui_bluetooth_explanation
        MonitorStatus.SCAN_FAILED -> R.string.ui_scan_failed_explanation
        MonitorStatus.UNSUPPORTED -> R.string.ui_unsupported_explanation
        MonitorStatus.SEARCHING, MonitorStatus.MONITORING -> R.string.ui_searching_explanation
    }
    val action = when (status) {
        MonitorStatus.NEEDS_PERMISSION -> R.string.ui_allow_nearby
        MonitorStatus.PERMISSION_DENIED, MonitorStatus.SCAN_FAILED -> R.string.ui_try_again
        MonitorStatus.PERMISSION_SETTINGS -> R.string.ui_open_app_settings
        MonitorStatus.BLUETOOTH_OFF -> R.string.ui_open_bluetooth_settings
        else -> null
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BluetoothMark()
            Column(
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    stringResource(title),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    stringResource(explanation),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (action != null) {
                val onClick = if (status == MonitorStatus.BLUETOOTH_OFF) onOpenBluetoothSettings else onRequestNearby
                Button(onClick) { Text(stringResource(action)) }
            }
        }
    }
}

@Composable
private fun BluetoothMark() {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.secondaryContainer, shape = MaterialTheme.shapes.medium) {
        Canvas(Modifier.size(44.dp).padding(11.dp)) {
            val mark = Path().apply {
                moveTo(size.width * .2f, size.height * .22f)
                lineTo(size.width * .74f, size.height * .75f)
                lineTo(size.width * .47f, size.height * .97f)
                lineTo(size.width * .47f, size.height * .03f)
                lineTo(size.width * .74f, size.height * .25f)
                lineTo(size.width * .2f, size.height * .78f)
            }
            drawPath(mark, colors.onSecondaryContainer, style = Stroke(2.dp.toPx()))
        }
    }
}
