package dev.podcharge

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import android.widget.Toast
import dev.podcharge.diagnostics.DiagnosticsAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import dev.podcharge.model.MonitorStatus
import dev.podcharge.ui.PodChargeApp
import dev.podcharge.widget.PodChargeWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val runtime get() = (application as PodChargeApplication).runtime
    private val canPinWidget = MutableStateFlow(false)

    private val requestNearby = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        runtime.permissionResult(
            MonitoringRuntime.NEARBY_PERMISSIONS.any(::shouldShowRequestPermissionRationale),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state = runtime.state.collectAsStateWithLifecycle().value
            val canPin = canPinWidget.collectAsStateWithLifecycle().value
            PodChargeApp(
                state = state,
                onRequestNearby = ::handleNearbyAction,
                onOpenBluetoothSettings = { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                onPinWidget = if (canPin) ::requestPinWidget else null,
                onDiagnosticsReport = runtime::diagnosticsReport,
                onShareDiagnostics = ::shareDiagnostics,
            )
        }
    }

    override fun onStart() {
        super.onStart()
        runtime.setForeground(true)
    }

    override fun onStop() {
        runtime.setForeground(false)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        runtime.refresh()
        canPinWidget.value = AppWidgetManager.getInstance(this).isRequestPinAppWidgetSupported
    }

    private fun handleNearbyAction() {
        when {
            runtime.hasPermissions() -> runtime.refresh()
            runtime.state.value.status == MonitorStatus.PERMISSION_SETTINGS -> startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
            )
            else -> requestNearby.launch(MonitoringRuntime.NEARBY_PERMISSIONS)
        }
    }

    private fun requestPinWidget() {
        val manager = AppWidgetManager.getInstance(this)
        if (manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(ComponentName(this, PodChargeWidgetProvider::class.java), null, null)
        }
    }

    private fun shareDiagnostics(report: String) {
        lifecycleScope.launch {
            try {
                val send = withContext(Dispatchers.IO) { DiagnosticsAttachment.create(applicationContext, report) }
                startActivity(Intent.createChooser(send, getString(R.string.ui_share_diagnostics)))
            } catch (_: IOException) {
                Toast.makeText(this@MainActivity, R.string.ui_diagnostics_failed, Toast.LENGTH_LONG).show()
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this@MainActivity, R.string.ui_diagnostics_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
}
