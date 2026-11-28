package dev.podcharge

import android.app.Application

class PodChargeApplication : Application() {
    val runtime: MonitoringRuntime by lazy { MonitoringRuntime(this) }
}
