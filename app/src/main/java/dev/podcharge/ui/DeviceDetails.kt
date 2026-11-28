package dev.podcharge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.podcharge.R
import dev.podcharge.model.BatterySnapshot
import dev.podcharge.model.ReadingPrecision

@Composable
internal fun DeviceDetails(
    snapshot: BatterySnapshot,
    onOpenBluetoothSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val device = snapshot.device
    val unavailable = stringResource(R.string.ui_unavailable)
    val precision = when (snapshot.uniformPrecision()) {
        ReadingPrecision.TEN_PERCENT -> stringResource(R.string.ui_precision_ten_percent)
        ReadingPrecision.ONE_PERCENT -> stringResource(R.string.ui_precision_one_percent)
        null -> if (listOf(snapshot.left, snapshot.right, snapshot.case).any { it.reportedPercent != null }) {
            stringResource(R.string.ui_precision_mixed)
        } else {
            unavailable
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                device.displayName ?: device.modelName,
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(formatObservation(snapshot), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.large,
        ) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                val details = listOf(
                    R.string.ui_manufacturer to device.manufacturer,
                    R.string.ui_model_family to device.modelName,
                    R.string.ui_accessory_name to (device.displayName ?: unavailable),
                    R.string.ui_model_reference to (device.modelReference ?: unavailable),
                    R.string.ui_firmware to (device.firmware ?: unavailable),
                    R.string.ui_battery_source to stringResource(R.string.ui_bluetooth_le),
                    R.string.ui_reading_precision to precision,
                )
                details.forEachIndexed { index, (label, value) ->
                    if (index != 0) HorizontalDivider()
                    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        Text(
                            stringResource(label),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(value, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        if (device.modelReference != null) {
            Text(
                stringResource(R.string.ui_model_reference_note),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        FilledTonalButton(onClick = onOpenBluetoothSettings) {
            Text(stringResource(R.string.ui_open_bluetooth_settings))
        }
    }
}

@Composable
internal fun BackButton(onClick: () -> Unit) {
    val label = stringResource(R.string.ui_back_to_battery)
    val color = MaterialTheme.colorScheme.onSurface
    val direction = LocalLayoutDirection.current
    IconButton(onClick, modifier = Modifier.semantics { contentDescription = label }) {
        Canvas(Modifier.size(24.dp)) {
            val start = if (direction == LayoutDirection.Ltr) size.width * .22f else size.width * .78f
            val end = if (direction == LayoutDirection.Ltr) size.width * .78f else size.width * .22f
            val mid = center
            drawLine(color, Offset(start, mid.y), Offset(end, mid.y), 2.dp.toPx(), StrokeCap.Round)
            drawLine(color, Offset(start, mid.y), Offset(mid.x, size.height * .25f), 2.dp.toPx(), StrokeCap.Round)
            drawLine(color, Offset(start, mid.y), Offset(mid.x, size.height * .75f), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}
