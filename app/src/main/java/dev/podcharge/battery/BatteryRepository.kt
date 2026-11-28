package dev.podcharge.battery

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import dev.podcharge.BluetoothEvents
import dev.podcharge.model.AccessoryInfo
import dev.podcharge.model.BatterySnapshot
import dev.podcharge.model.ComponentBattery
import dev.podcharge.model.ReadingPrecision
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** App-scoped owner of the filtered BLE scan and its last accepted battery reading. */
class BatteryRepository(context: Context) {
    private val application = context.applicationContext
    private val store = BatterySnapshotStore(application)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var saved = store.read()?.withCurrentFreshness()
    private val snapshots = MutableStateFlow(saved?.snapshot)
    val snapshot: StateFlow<BatterySnapshot?> = snapshots.asStateFlow()

    private var expiry: Job? = null
    private var lastAcceptedElapsed = 0L
    private var stoppedAtElapsed = 0L
    private var lastAdvertisement: AirPodsAdvertisement? = null
    private var estimates = Projections()

    init {
        saved?.snapshot?.takeUnless { it.stale }?.let { reading ->
            scheduleExpiry(reading, System.currentTimeMillis() - reading.seenAtMillis)
        }
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun startMonitoring(): Boolean {
        expireIfNeeded(SystemClock.elapsedRealtime(), System.currentTimeMillis())
        if (!hasPermissions()) return false
        return try {
            val adapter = adapter() ?: return false
            if (!adapter.isEnabled) return false
            val scanner = adapter.bluetoothLeScanner ?: return false
            val callback = pendingResult(PendingIntent.FLAG_MUTABLE) ?: return false
            val filter = ScanFilter.Builder()
                .setManufacturerData(AirPodsAdvertisement.APPLE_MANUFACTURER_ID, AirPodsAdvertisement.FILTER_PREFIX)
                .build()
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
                .build()
            val result = scanner.startScan(listOf(filter), settings, callback)
            result == 0 || result == ScanCallback.SCAN_FAILED_ALREADY_STARTED
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun stopMonitoring() {
        stoppedAtElapsed = SystemClock.elapsedRealtime()
        try {
            val callback = pendingResult(PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_NO_CREATE)
            if (callback != null) {
                try {
                    if (hasPermissions()) adapter()?.bluetoothLeScanner?.stopScan(callback)
                } finally {
                    callback.cancel()
                }
            }
        } catch (_: SecurityException) {
            // Permission or Bluetooth state can change before the scanner is reached.
        } catch (_: IllegalStateException) {
            // An unavailable adapter has already stopped scanning.
        }
        makeStale()
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    fun acceptScan(intent: Intent) {
        if (intent.action != SCAN_ACTION || !hasPermissions()) return
        val error = intent.getIntExtra(BluetoothLeScanner.EXTRA_ERROR_CODE, 0)
        if (error != 0) {
            if (error != ScanCallback.SCAN_FAILED_ALREADY_STARTED) {
                Log.w(TAG, "BLE scan ended with error code $error")
                stopMonitoring()
            }
            return
        }
        val elapsedNow = SystemClock.elapsedRealtime()
        val wallNow = System.currentTimeMillis()
        expireIfNeeded(elapsedNow, wallNow)
        try {
            if (adapter()?.isEnabled != true) return
            for (result in intent.scanResults().sortedBy { it.timestampNanos }) {
                val elapsed = result.timestampNanos / 1_000_000
                val age = elapsedNow - elapsed
                if (elapsed <= maxOf(lastAcceptedElapsed, stoppedAtElapsed) || age !in 0 until FRESH_FOR_MILLIS) continue
                val record = result.scanRecord ?: continue
                val advertisement = AirPodsAdvertisement.decode(
                    record.getManufacturerSpecificData(AirPodsAdvertisement.APPLE_MANUFACTURER_ID),
                ) ?: continue
                val device = result.device
                val paired = device.bondState == BluetoothDevice.BOND_BONDED
                val info = AccessoryInfo(
                    modelName = advertisement.model.name,
                    displayName = if (paired) device.alias ?: device.name else null,
                    modelReference = advertisement.model.reference,
                    confirmedPaired = paired,
                    modelCode = advertisement.modelCode,
                )
                accept(device.address, info, advertisement, elapsed, wallNow - age, age)
            }
        } catch (_: SecurityException) {
            // The user can revoke Nearby devices permissions between delivery and parsing.
        }
    }

    private fun accept(
        address: String,
        info: AccessoryInfo,
        advertisement: AirPodsAdvertisement,
        elapsed: Long,
        wall: Long,
        age: Long,
    ) {
        val previous = saved
        val sameSource = previous != null && previous.address == address && previous.modelCode == advertisement.modelCode
        if (previous != null && !sameSource && !previous.snapshot.stale) {
            // Keep a fresh detected set instead of switching between nearby random addresses.
            // A verified Android bond may take priority over an unmatched advertisement.
            if (!info.confirmedPaired || previous.snapshot.device.confirmedPaired) return
        }
        if (sameSource && previous?.snapshot?.stale == false &&
            previous.snapshot.device == info && lastAdvertisement == advertisement &&
            elapsed - lastAcceptedElapsed < HEARTBEAT_MILLIS
        ) return

        if (!sameSource || previous?.snapshot?.stale == true) estimates = Projections()
        val floor = advertisement.model.verifiedFloorQuantization
        val reading = BatterySnapshot(
            device = info,
            left = estimates.left.read(advertisement.left, floor, elapsed),
            right = estimates.right.read(advertisement.right, floor, elapsed),
            case = estimates.case.read(advertisement.case, floor, elapsed),
            seenAtMillis = wall,
        )
        lastAdvertisement = advertisement
        lastAcceptedElapsed = elapsed
        val stored = StoredSnapshot(address, advertisement.modelCode, reading)
        publish(stored)
        scheduleExpiry(reading, age)
    }

    private fun BatteryKalmanFilter.read(
        value: AdvertisedBattery?,
        verifiedFloor: Boolean,
        elapsed: Long,
    ): ComponentBattery {
        if (value == null) return ComponentBattery()
        val projection = if (verifiedFloor) observe(value.percent, ReadingPrecision.TEN_PERCENT, value.charging, elapsed)
            else BatteryProjection()
        return ComponentBattery(
            reportedPercent = value.percent,
            estimatedPercent = projection.percent,
            charging = value.charging,
            forecast = projection.forecast,
        )
    }

    private fun scheduleExpiry(reading: BatterySnapshot, age: Long) {
        expiry?.cancel()
        expiry = scope.launch {
            delay((FRESH_FOR_MILLIS - age).coerceAtLeast(0L))
            synchronized(this@BatteryRepository) {
                if (snapshots.value === reading) makeStale()
            }
        }
    }

    private fun makeStale() {
        expiry?.cancel()
        expiry = null
        val current = saved ?: return
        if (!current.snapshot.stale) publish(current.copy(snapshot = current.snapshot.staleCopy()))
    }

    private fun expireIfNeeded(elapsedNow: Long, wallNow: Long) {
        val current = saved?.snapshot ?: return
        if (current.stale) return
        val age = if (lastAcceptedElapsed > 0) elapsedNow - lastAcceptedElapsed else wallNow - current.seenAtMillis
        if (age !in 0 until FRESH_FOR_MILLIS) makeStale()
    }

    private fun StoredSnapshot.withCurrentFreshness(): StoredSnapshot {
        val age = System.currentTimeMillis() - snapshot.seenAtMillis
        return if (!snapshot.stale && age !in 0 until FRESH_FOR_MILLIS) copy(snapshot = snapshot.staleCopy())
            else this
    }

    private fun BatterySnapshot.staleCopy() = copy(
        left = left.withoutLiveStatus(),
        right = right.withoutLiveStatus(),
        case = case.withoutLiveStatus(),
        stale = true,
    )

    private fun ComponentBattery.withoutLiveStatus() = copy(charging = false, estimatedPercent = null, forecast = null)

    private fun publish(value: StoredSnapshot) {
        saved = value
        store.write(value)
        snapshots.value = value.snapshot
    }

    private fun hasPermissions(): Boolean = NEARBY_PERMISSIONS.all {
        application.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    private fun adapter(): BluetoothAdapter? = application.getSystemService(BluetoothManager::class.java)?.adapter

    private fun pendingResult(flags: Int): PendingIntent? = PendingIntent.getBroadcast(
        application,
        SCAN_REQUEST_CODE,
        Intent(application, BluetoothEvents::class.java).setAction(SCAN_ACTION),
        flags,
    )

    @Suppress("DEPRECATION")
    private fun Intent.scanResults(): List<ScanResult> = if (Build.VERSION.SDK_INT >= 33) {
        getParcelableArrayListExtra(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT, ScanResult::class.java).orEmpty()
    } else {
        getParcelableArrayListExtra<ScanResult>(BluetoothLeScanner.EXTRA_LIST_SCAN_RESULT).orEmpty()
    }

    private class Projections {
        val left = BatteryKalmanFilter(FRESH_FOR_MILLIS)
        val right = BatteryKalmanFilter(FRESH_FOR_MILLIS)
        val case = BatteryKalmanFilter(FRESH_FOR_MILLIS)
    }

    companion object {
        const val SCAN_ACTION = "dev.podcharge.action.AIRPODS_SCAN_RESULT"
        const val FRESH_FOR_MILLIS = 3 * 60_000L
        private const val HEARTBEAT_MILLIS = 15_000L
        private const val SCAN_REQUEST_CODE = 1
        private const val TAG = "PodChargeBluetooth"
        private val NEARBY_PERMISSIONS = listOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
        )
    }
}
