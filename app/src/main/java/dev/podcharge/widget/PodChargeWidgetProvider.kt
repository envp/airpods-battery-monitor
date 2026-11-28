package dev.podcharge.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import dev.podcharge.MainActivity
import dev.podcharge.PodChargeApplication
import dev.podcharge.R
import dev.podcharge.model.BatterySnapshot
import dev.podcharge.model.ComponentBattery
import dev.podcharge.model.ReadingPrecision
import java.text.NumberFormat

class PodChargeWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val runtime = (context.applicationContext as PodChargeApplication).runtime
        runtime.refresh()
        manager.updateAppWidget(appWidgetIds, createViews(context, runtime.snapshot.value))
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        manager.updateAppWidget(appWidgetId, createViews(context, currentSnapshot(context)))
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        val manager = AppWidgetManager.getInstance(context)
        for (id in newWidgetIds) {
            manager.updateAppWidgetOptions(id, Bundle().apply {
                putBoolean(AppWidgetManager.OPTION_APPWIDGET_RESTORE_COMPLETED, true)
            })
        }
        // AppWidgetProvider follows this callback with onUpdate for the restored IDs.
    }

    private fun currentSnapshot(context: Context): BatterySnapshot? =
        (context.applicationContext as PodChargeApplication).runtime.snapshot.value

    companion object {
        /** Publish the runtime's current snapshot from either foreground or background delivery. */
        fun publish(context: Context, snapshot: BatterySnapshot?) {
            val manager = AppWidgetManager.getInstance(context)
            val provider = ComponentName(context, PodChargeWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(provider)
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, createViews(context, snapshot))
        }
    }
}

private data class WidgetComponent(
    val label: Int,
    val labelView: Int,
    val valueView: Int,
    val progressView: Int,
    val boltView: Int,
    val reading: (BatterySnapshot) -> ComponentBattery,
)

private val components = listOf(
    WidgetComponent(
        R.string.pod_widget_left, R.id.pod_widget_left_label, R.id.pod_widget_left_value,
        R.id.pod_widget_left_progress, R.id.pod_widget_left_bolt, BatterySnapshot::left,
    ),
    WidgetComponent(
        R.string.pod_widget_right, R.id.pod_widget_right_label, R.id.pod_widget_right_value,
        R.id.pod_widget_right_progress, R.id.pod_widget_right_bolt, BatterySnapshot::right,
    ),
    WidgetComponent(
        R.string.pod_widget_case, R.id.pod_widget_case_label, R.id.pod_widget_case_value,
        R.id.pod_widget_case_progress, R.id.pod_widget_case_bolt, BatterySnapshot::case,
    ),
)

private data class DisplayReading(
    val component: WidgetComponent,
    val percent: Int?,
    val precision: ReadingPrecision?,
    val charging: Boolean,
    val value: String,
    val spoken: String,
)

private fun createViews(context: Context, snapshot: BatterySnapshot?): RemoteViews {
    val title = snapshot?.device?.let { device ->
        device.displayName?.takeIf { it.isNotBlank() } ?: device.modelName
    } ?: context.getString(R.string.pod_widget_title)
    val numberFormat = NumberFormat.getPercentInstance(context.resources.configuration.locales[0])
    val readings = components.map { component ->
        val reading = snapshot?.let(component.reading)
        val percent = reading?.reportedPercent?.takeIf { it in 0..100 }
        val precision = if (percent != null) reading?.precision else null
        val charging = percent != null && snapshot?.stale == false && reading?.charging == true
        val value = percent?.let { numberFormat.format(it / 100.0) }
            ?: context.getString(R.string.pod_widget_unavailable)
        val label = context.getString(component.label)
        val spoken = if (precision != null) {
            context.getString(R.string.pod_widget_accessible_value, label, value,
                context.getString(precisionLabel(precision)))
        } else {
            context.getString(R.string.pod_widget_accessible_unavailable, label)
        }
        DisplayReading(component, percent, precision, charging, value, if (charging) {
            context.getString(R.string.pod_widget_accessible_charging, spoken)
        } else {
            spoken
        })
    }
    val status = if (snapshot == null) {
        context.getString(R.string.pod_widget_open_for_setup)
    } else {
        val dateFlags = if (DateUtils.isToday(snapshot.seenAtMillis)) 0 else
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
        val date = DateUtils.formatDateTime(context, snapshot.seenAtMillis, DateUtils.FORMAT_SHOW_TIME or dateFlags)
        val seen = context.getString(
            if (snapshot.stale) R.string.pod_widget_stale else R.string.pod_widget_seen,
            date,
        )
        val precisions = readings.mapNotNull { it.precision }.distinct()
        val precision = when (precisions.size) {
            0 -> null
            1 -> context.getString(precisionLabel(precisions.single()))
            else -> context.getString(R.string.pod_widget_precision_mixed)
        }
        if (precision == null) seen else context.getString(R.string.pod_widget_seen_with_precision, seen, precision)
    }
    val description = context.getString(
        R.string.pod_widget_accessible_summary, title,
        readings[0].spoken, readings[1].spoken, readings[2].spoken, status,
    )
    val openDashboard = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )
    return RemoteViews(
        mapOf(
            SizeF(180f, 120f) to render(context, title, status, readings, description, openDashboard, wide = false),
            SizeF(254f, 134f) to render(context, title, status, readings, description, openDashboard, wide = true),
        ),
    )
}

private fun precisionLabel(precision: ReadingPrecision): Int = when (precision) {
    ReadingPrecision.ONE_PERCENT -> R.string.pod_widget_precision_one
    ReadingPrecision.TEN_PERCENT -> R.string.pod_widget_precision_ten
}

private fun render(
    context: Context,
    title: String,
    status: String,
    readings: List<DisplayReading>,
    description: String,
    openDashboard: PendingIntent,
    wide: Boolean,
): RemoteViews = RemoteViews(context.packageName, R.layout.pod_charge_widget).apply {
    setTextViewText(R.id.pod_widget_device, title)
    setTextViewText(R.id.pod_widget_status, status)
    setTextViewTextSize(R.id.pod_widget_device, TypedValue.COMPLEX_UNIT_SP, if (wide) 18f else 16f)
    setTextViewTextSize(R.id.pod_widget_status, TypedValue.COMPLEX_UNIT_SP, if (wide) 12f else 11f)
    for (reading in readings) {
        val component = reading.component
        setTextViewText(component.valueView, reading.value)
        setProgressBar(component.progressView, 100, reading.percent ?: 0, false)
        setViewVisibility(component.boltView, if (reading.charging) View.VISIBLE else View.GONE)
        setTextViewTextSize(component.labelView, TypedValue.COMPLEX_UNIT_SP, if (wide) 13f else 12f)
        setTextViewTextSize(component.valueView, TypedValue.COMPLEX_UNIT_SP, if (wide) 24f else 20f)
    }
    setContentDescription(android.R.id.background, description)
    setOnClickPendingIntent(android.R.id.background, openDashboard)
}
