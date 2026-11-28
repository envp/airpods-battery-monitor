package dev.podcharge.ui

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.podcharge.R
import dev.podcharge.model.BatteryForecast
import dev.podcharge.model.BatterySnapshot
import dev.podcharge.model.ForecastTarget
import dev.podcharge.model.ReadingPrecision
import java.text.NumberFormat

@Composable
internal fun formatPercent(percent: Int): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { NumberFormat.getPercentInstance(locale) }
    return formatter.format(percent / 100.0)
}

@Composable
internal fun formatForecast(forecast: BatteryForecast): String {
    val hours = forecast.minutes / 60
    val minutes = forecast.minutes % 60
    val duration = when {
        hours == 0 -> pluralStringResource(R.plurals.ui_time_minutes, minutes, minutes)
        minutes == 0 -> pluralStringResource(R.plurals.ui_time_hours, hours, hours)
        else -> stringResource(
            R.string.ui_time_hours_minutes,
            pluralStringResource(R.plurals.ui_time_hours, hours, hours),
            pluralStringResource(R.plurals.ui_time_minutes, minutes, minutes),
        )
    }
    val label = when (forecast.target) {
        ForecastTarget.EMPTY -> R.string.ui_empty_forecast
        ForecastTarget.FULL -> R.string.ui_full_forecast
    }
    return stringResource(label, duration)
}

internal fun BatterySnapshot.uniformPrecision(): ReadingPrecision? =
    listOf(left, right, case)
        .filter { it.reportedPercent != null }
        .map { it.precision }
        .distinct()
        .singleOrNull()

@Composable
internal fun formatObservation(snapshot: BatterySnapshot): String {
    val now = System.currentTimeMillis()
    val isRecent = (now - snapshot.seenAtMillis).coerceAtLeast(0) < DateUtils.MINUTE_IN_MILLIS
    val timeLabel = if (isRecent && !snapshot.stale) {
        stringResource(R.string.ui_updated_now)
    } else {
        stringResource(
            R.string.ui_last_seen,
            DateUtils.formatDateTime(
                LocalContext.current,
                snapshot.seenAtMillis,
                DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
            ),
        )
    }
    if (snapshot.stale) return timeLabel
    val proximity = stringResource(if (snapshot.device.confirmedPaired) R.string.ui_paired else R.string.ui_nearby)
    return stringResource(R.string.ui_status_join, proximity, timeLabel)
}
