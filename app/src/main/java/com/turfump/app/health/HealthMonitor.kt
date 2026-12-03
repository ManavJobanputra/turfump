package com.turfump.app.health

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.turfump.core.net.Health
import java.util.concurrent.atomic.AtomicLong

/** Battery, heat, dropped frames and sync quality, reported to the hub every few seconds. */
class HealthMonitor(private val context: Context, private val deviceId: String) {
    private val frames = AtomicLong()
    private val dropped = AtomicLong()

    fun frameProcessed() = frames.incrementAndGet()
    fun frameDropped() = dropped.incrementAndGet()

    fun snapshot(syncUncertaintyNanos: Long?): Health {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val tempTenths = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val total = frames.get() + dropped.get()
        return Health(
            deviceId = deviceId,
            batteryPct = if (level < 0) -1 else level * 100 / scale,
            temperatureC = tempTenths / 10.0,
            droppedFramesPct = if (total == 0L) 0.0 else dropped.get() * 100.0 / total,
            syncUncertaintyUs = (syncUncertaintyNanos ?: -1_000) / 1_000,
        )
    }

    /** True when Android says the phone is throttling; the hub then moves its role. */
    fun isThrottling(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val pm = context.getSystemService(PowerManager::class.java)
        return pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
    }

    companion object {
        /** Hub-side rule: hand the role to a spare phone before this one dies. */
        fun needsReplacement(h: Health): Boolean =
            (h.batteryPct in 0..8) || h.temperatureC >= 46.0 || h.droppedFramesPct > 25.0
    }
}
