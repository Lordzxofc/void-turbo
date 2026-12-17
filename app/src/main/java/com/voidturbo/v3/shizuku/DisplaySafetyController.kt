package com.voidturbo.v3.shizuku

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import com.voidturbo.v3.core.PermissionHelper
import com.voidturbo.v3.data.AppLogger
import com.voidturbo.v3.data.AppPrefs
import com.voidturbo.v3.model.RefreshMode
import org.json.JSONObject

/**
 * Gerenciador seguro de tela (somente 60 Hz ou 120 Hz nativos do painel).
 * NÃO desativa PowerKeeper/Joyose e NÃO usa wm size/density.
 * Sempre salva backup antes de alterar para garantir restauração automática.
 */
object DisplaySafetyController {

    fun hasPendingRefreshBackup(): Boolean = !AppPrefs.getDisplayBackupJson().isNullOrBlank()

    fun applyRefreshMode(mode: RefreshMode): Boolean {
        if (mode == RefreshMode.SYSTEM) {
            return restoreRefreshRate()
        }
        if (!ShizukuManager.isReady()) {
            AppLogger.warn("Shizuku offline: taxa de atualização mantida pelo sistema")
            return false
        }

        // Salva estado original apenas se ainda não houver um backup pendente.
        if (!hasPendingRefreshBackup()) {
            val backup = JSONObject().apply {
                put("peak", readKey("peak_refresh_rate"))
                put("min", readKey("min_refresh_rate"))
                put("user", readKey("user_refresh_rate"))
            }
            AppPrefs.saveDisplayBackupJson(backup.toString())
            AppLogger.info("Backup de Hz salvo antes de aplicar ${mode.label}")
        }

        val target = when (mode) {
            RefreshMode.HZ_60 -> "60.0"
            RefreshMode.HZ_120 -> "120.0"
            RefreshMode.SYSTEM -> return restoreRefreshRate()
        }

        val c1 = ShizukuManager.execCode("settings put system peak_refresh_rate $target")
        val c2 = ShizukuManager.execCode("settings put system min_refresh_rate $target")
        val c3 = ShizukuManager.execCode("settings put system user_refresh_rate $target")
        val ok = (c1 == 0 && c2 == 0) || c3 == 0
        if (ok) AppLogger.info("Taxa aplicada com segurança: ${mode.label}")
        else AppLogger.warn("Sistema recusou ajuste de Hz (${mode.label})")
        return ok
    }

    fun restoreRefreshRate(): Boolean {
        val raw = AppPrefs.getDisplayBackupJson() ?: return false
        if (!ShizukuManager.isReady()) return false
        return runCatching {
            val backup = JSONObject(raw)
            restoreKey("peak_refresh_rate", backup.optString("peak", "null"))
            restoreKey("min_refresh_rate", backup.optString("min", "null"))
            restoreKey("user_refresh_rate", backup.optString("user", "null"))
            AppPrefs.saveDisplayBackupJson(null)
            AppLogger.info("Taxa de atualização original restaurada")
            true
        }.onFailure {
            AppLogger.error("Erro ao restaurar taxa de atualização", it)
        }.getOrDefault(false)
    }

    private fun readKey(key: String): String {
        val v = ShizukuManager.exec("settings get system $key").trim()
        return if (v.isBlank() || v.equals("ERR", ignoreCase = true)) "null" else v
    }

    private fun restoreKey(key: String, original: String) {
        if (original == "null" || original.isBlank()) {
            ShizukuManager.execCode("settings delete system $key")
        } else {
            val safe = original.replace("[^0-9.]".toRegex(), "")
            if (safe.isNotEmpty()) ShizukuManager.execCode("settings put system $key $safe")
        }
    }

    fun applyBrightness(context: Context, pct: Int): Boolean {
        val clamped = pct.coerceIn(10, 100)
        val val255 = (clamped * 255 / 100).coerceIn(15, 255)
        if (PermissionHelper.canWriteSettings(context)) {
            return runCatching {
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, val255)
                true
            }.getOrDefault(false)
        }
        if (ShizukuManager.isReady()) {
            ShizukuManager.execCode("settings put system screen_brightness_mode 0")
            return ShizukuManager.execCode("settings put system screen_brightness $val255") == 0
        }
        return false
    }

    fun readBrightnessPct(context: Context): Int = runCatching {
        val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 140)
        (raw * 100 / 255).coerceIn(5, 100)
    }.getOrDefault(55)

    fun applyMediaVolume(context: Context, pct: Int) {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = (pct.coerceIn(0, 100) * max / 100).coerceIn(0, max)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
    }

    fun readMediaVolumePct(context: Context): Int = runCatching {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        (cur * 100 / max).coerceIn(0, 100)
    }.getOrDefault(50)

    fun setDnd(context: Context, enable: Boolean): Boolean {
        if (!PermissionHelper.hasDndAccess(context)) return false
        return runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (enable) {
                if (AppPrefs.getDndBackup() == null) {
                    AppPrefs.saveDndBackup(nm.currentInterruptionFilter)
                }
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            } else {
                val prev = AppPrefs.getDndBackup()
                val restoreTo = if (prev != null && prev > 0) prev else NotificationManager.INTERRUPTION_FILTER_ALL
                nm.setInterruptionFilter(restoreTo)
                AppPrefs.saveDndBackup(null)
            }
            true
        }.getOrDefault(false)
    }

    fun isDndActive(context: Context): Boolean = runCatching {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
    }.getOrDefault(false)
}
