package com.voidturbo.v3.shizuku

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import com.voidturbo.v3.core.SystemMonitor
import com.voidturbo.v3.data.AppLogger
import com.voidturbo.v3.data.AppPrefs
import com.voidturbo.v3.model.KillMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BoostResult(val killedCount: Int, val freedMb: Int, val usedShizuku: Boolean)

object BoostEngine {

    fun boost(context: Context, targetGamePkg: String?, mode: KillMode): BoostResult {
        if (mode == KillMode.NONE) return BoostResult(0, 0, false)
        val beforeAvail = SystemMonitor.snapshot(context).ramAvailMb
        val protectedSet = AppPrefs.getProtectedApps().toMutableSet()
        targetGamePkg?.let { protectedSet.add(it) }
        val gameLibrary = AppPrefs.getGames().map { it.packageName }.toSet()

        var killed = 0
        val useShizuku = ShizukuManager.isReady()

        if (useShizuku) {
            ShizukuManager.execCode("pm trim-caches 1024M")
        }

        if (mode == KillMode.SELECTIVE) {
            val pm = context.packageManager
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val userApps = runCatching {
                pm.getInstalledApplications(0)
                    .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
                    .map { it.packageName }
            }.getOrDefault(emptyList())

            val candidates = userApps.filter { pkg ->
                pkg !in protectedSet && pkg !in gameLibrary && pkg != context.packageName
            }

            if (useShizuku) {
                // Encerra apenas apps de usuário não protegidos em execução (respeitando WhatsApp/Spotify/Shizuku).
                val runningOut = ShizukuManager.exec("dumpsys activity processes | grep 'Proc #' | head -n 80")
                val runningSet = candidates.filter { runningOut.contains(it) }
                for (pkg in runningSet.take(24)) {
                    val code = ShizukuManager.execCode("am force-stop $pkg")
                    if (code == 0) killed++
                }
            } else {
                for (pkg in candidates) {
                    runCatching { am.killBackgroundProcesses(pkg) }
                }
            }
        }

        Thread.sleep(280)
        val afterAvail = SystemMonitor.snapshot(context).ramAvailMb
        val freed = (afterAvail - beforeAvail).coerceAtLeast(0)
        AppLogger.info("Boost (${mode.label}): $killed encerrados, +${freed}MB livres (shizuku=$useShizuku)")
        return BoostResult(killed, freed, useShizuku)
    }

    fun readCompileStatus(packageName: String): String {
        if (!ShizukuManager.isReady()) return "Shizuku offline"
        val safePkg = packageName.replace("[^A-Za-z0-9._]".toRegex(), "")
        val out = ShizukuManager.exec("dumpsys package $safePkg | grep -m 3 'status='")
        val regex = Regex("status=([a-zA-Z0-9-]+)")
        val status = regex.find(out)?.groupValues?.get(1) ?: return "Desconhecido"
        return when (status) {
            "speed" -> "Compilado (speed)"
            "speed-profile" -> "Parcial (profile)"
            "verify" -> "Verificado (básico)"
            "quicken" -> "Rápido (quicken)"
            else -> status
        }
    }

    fun compileSpeed(packageName: String): Pair<Boolean, String> {
        if (!ShizukuManager.isReady()) return Pair(false, "Shizuku offline")
        val safePkg = packageName.replace("[^A-Za-z0-9._]".toRegex(), "")
        val out = ShizukuManager.exec("cmd package compile -m speed -f $safePkg")
        val ok = out.contains("Success", ignoreCase = true)
        AppLogger.info("Compile speed [$safePkg]: ${if (ok) "Success" else out.take(80)}")
        return Pair(ok, if (ok) "Compilado (speed)" else out.ifBlank { "Falha ao compilar" })
    }

    fun takeScreenshot(): Pair<Boolean, String> {
        if (!ShizukuManager.isReady()) return Pair(false, "Ative o Shizuku para prints rápidos")
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val path = "/sdcard/Pictures/VOIDTurbo/void_$stamp.png"
        val code = ShizukuManager.execCode("mkdir -p /sdcard/Pictures/VOIDTurbo && screencap -p '$path'")
        if (code == 0) {
            ShizukuManager.execCode("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$path >/dev/null 2>&1")
            AppLogger.info("Screenshot salvo: $path")
            return Pair(true, "Print salvo em Pictures/VOIDTurbo")
        }
        return Pair(false, "Falha ao capturar tela")
    }
}
