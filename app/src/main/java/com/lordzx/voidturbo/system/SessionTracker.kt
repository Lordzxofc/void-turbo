package com.lordzx.voidturbo.system

import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import com.lordzx.voidturbo.data.AppLogger
import com.lordzx.voidturbo.data.AppPrefs
import com.lordzx.voidturbo.data.GameProfile
import com.lordzx.voidturbo.data.PendingRestore
import com.lordzx.voidturbo.data.SessionRecord
import com.lordzx.voidturbo.shizuku.ShizukuManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object SessionTracker {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile var activePackage: String? = null
    @Volatile var activeLabel: String = "Modo Jogo"
    @Volatile var startTimeMs: Long = 0L
    @Volatile var maxTempC: Float = 0f
    @Volatile var minFreeRamMb: Long = Long.MAX_VALUE
    @Volatile var boostCount: Int = 0
    @Volatile var usedShizukuInSession: Boolean = false
    private val fpsSamples = mutableListOf<Int>()

    suspend fun startSession(context: Context, profile: GameProfile) {
        activePackage = profile.packageName
        activeLabel = profile.label
        startTimeMs = System.currentTimeMillis()
        maxTempC = 0f
        minFreeRamMb = Long.MAX_VALUE
        boostCount = 0
        usedShizukuInSession = ShizukuManager.isActive()
        synchronized(fpsSamples) { fpsSamples.clear() }

        var pending = PendingRestore(packageName = profile.packageName)

        // DND
        if (profile.autoDnd && PermissionHelper.hasDnd(context)) {
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val prev = nm.currentInterruptionFilter
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                pending = pending.copy(changedDnd = true, previousDndFilter = prev)
            }.onFailure { AppLogger.error("Session", "Falha ao ativar DND", it) }
        }

        // Brightness lock
        if (profile.lockBrightness && PermissionHelper.hasWriteSettings(context)) {
            runCatching {
                val cr = context.contentResolver
                val prevMode = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
                val prevVal = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, profile.brightnessLevel.coerceIn(10, 255))
                pending = pending.copy(changedBrightness = true, previousBrightnessMode = prevMode, previousBrightnessValue = prevVal)
            }.onFailure { AppLogger.error("Session", "Falha ao travar brilho", it) }
        }

        // Shizuku extras: Game Mode + Refresh Rate
        if (ShizukuManager.isActive()) {
            if (profile.useGameModePerformance) {
                val r = ShizukuManager.setGameMode(profile.packageName, "performance")
                if (r.isOk) pending = pending.copy(changedGameMode = true)
                else AppLogger.warn("Session", "cmd game mode não aplicado: ${r.output}")
            }

            if (profile.refreshRate in listOf(60, 90, 120)) {
                val prevPeak = ShizukuManager.getSystemSetting("peak_refresh_rate")
                val prevMin = ShizukuManager.getSystemSetting("min_refresh_rate")
                val prevUser = ShizukuManager.getSystemSetting("user_refresh_rate")
                val hzStr = profile.refreshRate.toString()
                val r1 = ShizukuManager.putSystemSetting("peak_refresh_rate", hzStr)
                ShizukuManager.putSystemSetting("min_refresh_rate", hzStr)
                ShizukuManager.putSystemSetting("user_refresh_rate", hzStr)
                if (r1.isOk) {
                    pending = pending.copy(
                        changedRefreshRate = true,
                        previousPeakHz = prevPeak,
                        previousMinHz = prevMin,
                        previousUserHz = prevUser
                    )
                } else {
                    AppLogger.warn("Session", "Hz não alterado (HyperOS exige Depuração USB - Config. segurança): ${r1.output}")
                }
            }
        }

        AppPrefs.savePendingRestore(pending)
        AppLogger.info("Session", "Sessão iniciada: ${profile.label} (shizuku=$usedShizukuInSession)")
    }

    fun recordSample(tempC: Float, freeRamMb: Long, fps: Int?) {
        if (startTimeMs == 0L) return
        if (tempC > maxTempC) maxTempC = tempC
        if (freeRamMb in 1 until minFreeRamMb) minFreeRamMb = freeRamMb
        if (fps != null && fps in 1..144) {
            synchronized(fpsSamples) {
                if (fpsSamples.size < 2_000) fpsSamples.add(fps)
            }
        }
    }

    fun stopAndRestore(context: Context) {
        val pkg = activePackage
        val start = startTimeMs
        val label = activeLabel
        if (start > 0L && !pkg.isNullOrBlank()) {
            val dur = ((System.currentTimeMillis() - start) / 1000L).coerceAtLeast(1L)
            val avgFps = synchronized(fpsSamples) {
                if (fpsSamples.isEmpty()) 0 else fpsSamples.average().toInt()
            }
            AppPrefs.addSession(
                SessionRecord(
                    id = start,
                    packageName = pkg,
                    gameLabel = label,
                    startTimeMs = start,
                    durationSec = dur,
                    maxTempC = maxTempC,
                    minFreeRamMb = if (minFreeRamMb == Long.MAX_VALUE) 0L else minFreeRamMb,
                    avgFps = avgFps,
                    boostCount = boostCount,
                    usedShizuku = usedShizukuInSession
                )
            )
            AppLogger.info("Session", "Sessão salva: $label (${dur}s, max=${maxTempC}°C, avgFps=$avgFps)")
        }
        activePackage = null
        startTimeMs = 0L

        val pending = AppPrefs.getPendingRestore() ?: return
        restoreBlockingSafe(context.applicationContext, pending)
    }

    fun recoverIfNeeded(context: Context) {
        val pending = AppPrefs.getPendingRestore() ?: return
        AppLogger.warn("Session", "Restaurando configurações pendentes de sessão anterior (${pending.packageName})")
        restoreBlockingSafe(context.applicationContext, pending)
    }

    private fun restoreBlockingSafe(context: Context, pending: PendingRestore) {
        // Restore DND immediately on current thread
        if (pending.changedDnd && PermissionHelper.hasDnd(context)) {
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val target = if (pending.previousDndFilter >= 0) pending.previousDndFilter
                else NotificationManager.INTERRUPTION_FILTER_ALL
                nm.setInterruptionFilter(target)
            }
        }
        // Restore brightness immediately
        if (pending.changedBrightness && PermissionHelper.hasWriteSettings(context)) {
            runCatching {
                val cr = context.contentResolver
                if (pending.previousBrightnessMode >= 0) {
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, pending.previousBrightnessMode)
                }
                if (pending.previousBrightnessValue in 1..255) {
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, pending.previousBrightnessValue)
                }
            }
        }

        // Restore Shizuku settings asynchronously
        if (pending.changedGameMode || pending.changedRefreshRate) {
            scope.launch {
                if (ShizukuManager.isActive()) {
                    if (pending.changedGameMode && pending.packageName.isNotBlank()) {
                        ShizukuManager.setGameMode(pending.packageName, "standard")
                    }
                    if (pending.changedRefreshRate) {
                        restoreKey("peak_refresh_rate", pending.previousPeakHz)
                        restoreKey("min_refresh_rate", pending.previousMinHz)
                        restoreKey("user_refresh_rate", pending.previousUserHz)
                    }
                    AppPrefs.savePendingRestore(null)
                } else {
                    // Clear so it won't loop endlessly if Shizuku isn't running
                    AppPrefs.savePendingRestore(null)
                }
            }
        } else {
            AppPrefs.savePendingRestore(null)
        }
    }

    private suspend fun restoreKey(key: String, oldVal: String) {
        if (oldVal.isBlank()) ShizukuManager.deleteSystemSetting(key)
        else ShizukuManager.putSystemSetting(key, oldVal)
    }
}
