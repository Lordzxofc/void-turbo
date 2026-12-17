package com.lordzx.voidturbo.system

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.lordzx.voidturbo.data.TelemetrySnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

object SystemMonitor {
    @Volatile
    private var cachedPingMs = -1
    @Volatile
    private var lastPingAt = 0L

    fun readSnapshot(context: Context): TelemetrySnapshot {
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempRaw = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val tempC = tempRaw / 10f

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val totalMb = (mi.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val freeMb = (mi.availMem / (1024L * 1024L)).coerceAtLeast(0L)
        val usedPct = (((totalMb - freeMb) * 100L) / totalMb).toInt().coerceIn(0, 100)

        return TelemetrySnapshot(
            batteryPct = batteryPct,
            isCharging = isCharging,
            tempC = tempC,
            ramUsedPct = usedPct,
            ramFreeMb = freeMb,
            ramTotalMb = totalMb,
            pingMs = cachedPingMs
        )
    }

    suspend fun refreshPingIfNeeded(force: Boolean = false): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - lastPingAt < 4_500L && cachedPingMs >= 0) {
            return@withContext cachedPingMs
        }
        lastPingAt = now
        val ms = runCatching {
            val start = System.nanoTime()
            Socket().use { socket ->
                socket.connect(InetSocketAddress("8.8.8.8", 53), 850)
            }
            ((System.nanoTime() - start) / 1_000_000L).toInt().coerceIn(1, 999)
        }.getOrDefault(-1)
        cachedPingMs = ms
        ms
    }
}
