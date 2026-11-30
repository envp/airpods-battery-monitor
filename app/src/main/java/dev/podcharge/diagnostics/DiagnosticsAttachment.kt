package dev.podcharge.diagnostics

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

object DiagnosticsAttachment {
    fun create(context: Context, report: String): Intent {
        val directory = File(context.cacheDir, "diagnostics").apply { mkdirs() }
        // Give each draft its own file; remove old drafts only after a day.
        directory.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }
            ?.forEach { it.delete() }
        val file = File(directory, "pod-charge-diagnostics-${UUID.randomUUID()}.json")
        file.writeText(report, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.diagnostics", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "Pod Charge detection diagnostics")
            putExtra(Intent.EXTRA_TEXT, "Please describe the issue and your AirPods generation. Diagnostics are attached.")
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("Pod Charge diagnostics", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
