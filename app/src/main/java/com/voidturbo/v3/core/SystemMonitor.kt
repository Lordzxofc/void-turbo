package com.voidturbo.v3.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.view.WindowManager
import com.voidturbo.v3.model.SystemSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object SystemMonitor {
    private val clockFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    fun snapshot(context: Context): SystemSnapshot {
        val batIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100f / scale).roundToInt() else 0
        val tempRaw = batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempRaw / 10f
        val status = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val totalMb = (mi.totalMem / (1024L * 1024L)).toInt()
        val availMb = (mi.availMem / (1024L * 1024L)).toInt()
        val usedPct = if (totalMb > 0) (((totalMb - availMb) * 100f) / totalMb).roundToInt().coerceIn(0, 100) else 0

        val hz = readCurrentRefreshRate(context)
        return SystemSnapshot(
            batteryPct = batteryPct,
            tempC = tempC,
            charging = charging,
            ramUsedPct = usedPct,
            ramAvailMb = availMb,
            ramTotalMb = totalMb,
            currentHz = hz,
            clockText = clockFmt.format(Date())
        )
    }

    @Suppress("DEPRECATION")
    fun readCurrentRefreshRate(context: Context): Int = runCatching {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val rate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.defaultDisplay.refreshRate
        } else {
            wm.defaultDisplay.refreshRate
        }
        rate.roundToInt().coerceIn(30, 165)
    }.getOrDefault(60)
}
