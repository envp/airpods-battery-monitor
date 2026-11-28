package dev.podcharge

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.podcharge.battery.BatteryRepository

class BluetoothEvents : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val runtime = (context.applicationContext as PodChargeApplication).runtime
        when (intent.action) {
            BatteryRepository.SCAN_ACTION -> runtime.receiveScan(intent)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> runtime.refresh()
        }
    }
}

class BluetoothAdapterEvents : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
            val adapterState = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            if (adapterState == BluetoothAdapter.STATE_ON || adapterState == BluetoothAdapter.STATE_OFF) {
                (context.applicationContext as PodChargeApplication).runtime.refresh()
            }
        }
    }
}
