package dev.podcharge

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import dev.podcharge.battery.BatteryRepository
import dev.podcharge.model.BatterySnapshot
import dev.podcharge.model.MonitorStatus
import dev.podcharge.model.PodChargeState
import dev.podcharge.widget.PodChargeWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Owns the process-wide scan subscription and presents the same freshness rules to both surfaces. */
class MonitoringRuntime internal constructor(private val context: Context) {
    private val sessionStarted = android.os.SystemClock.elapsedRealtime()
    private val repository = BatteryRepository(context)
    private val preferences = context.getSharedPreferences("pod_charge_setup", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var scanFailed = false
    private var foreground = false

    private val mutableSnapshot = MutableStateFlow<BatterySnapshot?>(null)
    val snapshot = mutableSnapshot.asStateFlow()
    private val mutableState = MutableStateFlow(PodChargeState())
    val state = mutableState.asStateFlow()

    init {
        ContextCompat.registerReceiver(
            context,
            BluetoothAdapterEvents(),
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            Manifest.permission.BLUETOOTH_CONNECT,
            null,
            ContextCompat.RECEIVER_EXPORTED,
        )
        updateSurfaces()
        scope.launch {
            repository.snapshot.collect { updateSurfaces() }
        }
        scope.launch {
            repository.scanErrors.collect { failed -> scanFailed = failed; updateSurfaces() }
        }
    }

    fun setForeground(visible: Boolean) {
        foreground = visible
        refresh()
    }

    fun refresh() {
        val status = environment()
        scanFailed = if (status == MonitorStatus.SEARCHING) {
            !repository.startMonitoring(foreground)
        } else {
            repository.stopMonitoring()
            false
        }
        updateSurfaces()
    }

    fun permissionResult(shouldExplain: Boolean) {
        val denial = when {
            hasPermissions() -> 0
            shouldExplain -> 1
            else -> 2
        }
        preferences.edit { putInt(DENIAL, denial) }
        refresh()
    }

    fun receiveScan(intent: Intent) {
        if (environment() != MonitorStatus.SEARCHING) return
        val error = intent.getIntExtra(BluetoothLeScanner.EXTRA_ERROR_CODE, 0)
        scanFailed = error != 0 && error != ScanCallback.SCAN_FAILED_ALREADY_STARTED
        repository.acceptScan(intent)
        updateSurfaces()
    }

    private fun updateSurfaces() {
        val environment = environment()
        val latest = repository.snapshot.value
        val visible = if (environment == MonitorStatus.SEARCHING && !scanFailed) {
            latest
        } else {
            latest?.copy(stale = true)
        }
        val status = when {
            environment != MonitorStatus.SEARCHING -> environment
            scanFailed -> MonitorStatus.SCAN_FAILED
            visible == null -> MonitorStatus.SEARCHING
            else -> MonitorStatus.MONITORING
        }
        mutableState.value = PodChargeState(status, visible)
        if (visible != mutableSnapshot.value) {
            mutableSnapshot.value = visible
            PodChargeWidgetProvider.publish(context, visible)
        }
    }

    @SuppressLint("MissingPermission")
    private fun environment(): MonitorStatus {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) || adapter == null) {
            return MonitorStatus.UNSUPPORTED
        }
        if (!hasPermissions()) {
            return when (preferences.getInt(DENIAL, 0)) {
                2 -> MonitorStatus.PERMISSION_SETTINGS
                1 -> MonitorStatus.PERMISSION_DENIED
                else -> MonitorStatus.NEEDS_PERMISSION
            }
        }
        return try {
            if (adapter.isEnabled) MonitorStatus.SEARCHING else MonitorStatus.BLUETOOTH_OFF
        } catch (_: SecurityException) {
            MonitorStatus.NEEDS_PERMISSION
        }
    }

    fun hasPermissions(): Boolean = NEARBY_PERMISSIONS.all {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    fun diagnosticsReport(): String {
        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val location = context.getSystemService(android.location.LocationManager::class.java)
        val power = context.getSystemService(android.os.PowerManager::class.java)
        val latest = snapshot.value
        fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        return org.json.JSONObject().apply {
            put("schemaVersion", 2)
            put("generatedAt", java.time.Instant.now().toString())
            put("app", org.json.JSONObject().apply {
                put("packageName", context.packageName)
                put("versionName", packageInfo.versionName ?: org.json.JSONObject.NULL)
                put("versionCode", packageInfo.longVersionCode)
            })
            put("phone", org.json.JSONObject().apply {
                put("manufacturer", android.os.Build.MANUFACTURER)
                put("model", android.os.Build.MODEL)
                put("androidVersion", android.os.Build.VERSION.RELEASE)
                put("apiLevel", android.os.Build.VERSION.SDK_INT)
                put("securityPatch", android.os.Build.VERSION.SECURITY_PATCH)
            })
            put("session", org.json.JSONObject().apply {
                put("scope", "current_process")
                put("ageSeconds", (android.os.SystemClock.elapsedRealtime() - sessionStarted) / 1000)
                put("monitorStatus", state.value.status.name)
            })
            put("permissions", org.json.JSONObject().apply {
                put("bluetoothScanGranted", granted(Manifest.permission.BLUETOOTH_SCAN))
                put("bluetoothConnectGranted", granted(Manifest.permission.BLUETOOTH_CONNECT))
            })
            put("environment", org.json.JSONObject().apply {
                put("locationServicesEnabled", location?.isLocationEnabled ?: org.json.JSONObject.NULL)
                put("batterySaverEnabled", power?.isPowerSaveMode ?: org.json.JSONObject.NULL)
                put("batteryOptimizationExempt", power?.isIgnoringBatteryOptimizations(context.packageName) ?: org.json.JSONObject.NULL)
            })
            put("scan", repository.diagnostics.toJson().apply {
                put("configuration", repository.scanConfiguration())
                put("scope", "apple_advertisements_delivered_by_android")
            })
            put("lastSnapshot", latest?.let { org.json.JSONObject().apply {
                put("modelCode", it.device.modelCode ?: org.json.JSONObject.NULL)
                put("stale", it.stale)
                put("ageSeconds", ((System.currentTimeMillis() - it.seenAtMillis) / 1000).coerceAtLeast(0))
            } } ?: org.json.JSONObject.NULL)
            put("privacy", org.json.JSONObject().apply {
                put("bluetoothAddressesIncluded", false)
                put("accessoryNamesIncluded", false)
                put("serialNumbersIncluded", false)
                put("rawPacketsIncluded", false)
                put("systemLogsIncluded", false)
            })
        }.toString(2)
    }

    companion object {
        private const val DENIAL = "permission_denial"
        internal val NEARBY_PERMISSIONS = arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
        )
    }
}
