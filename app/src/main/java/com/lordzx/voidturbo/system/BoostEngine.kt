package com.lordzx.voidturbo.system

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.lordzx.voidturbo.data.AppLogger
import com.lordzx.voidturbo.data.AppPrefs
import com.lordzx.voidturbo.data.BoostReport
import com.lordzx.voidturbo.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

object BoostEngine {

    private val CORE_PROTECTED = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.launcher",
        "com.miui.home",
        "com.google.android.gms",
        "moe.shizuku.privileged.api"
    )

    private fun getProtectedPackages(context: Context, activeGamePkg: String?): Set<String> {
        val set = CORE_PROTECTED.toMutableSet()
        set.add(context.packageName)
        if (!activeGamePkg.isNullOrBlank()) set.add(activeGamePkg)

        // Default launcher
        runCatching {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val ri = context.packageManager.resolveActivity(home, 0)
            ri?.activityInfo?.packageName?.let { set.add(it) }
        }

        // Default keyboard
        runCatching {
            val ime = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ime?.substringBefore('/')?.let { if (it.isNotBlank()) set.add(it) }
        }
        return set
    }

    suspend fun runBoost(context: Context, activeGamePkg: String?): BoostReport = withContext(Dispatchers.IO) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val before = SystemMonitor.readSnapshot(context).ramFreeMb
        val protectedSet = getProtectedPackages(context, activeGamePkg)
        val targets = AppPrefs.getKillList().filter { it !in protectedSet }

        val useShizuku = ShizukuManager.isActive()
        var stopped = 0

        if (useShizuku) {
            for (pkg in targets) {
                val res = ShizukuManager.forceStop(pkg)
                if (res.isOk) stopped++
            }
            AppLogger.info("Boost", "Shizuku force-stop concluído: $stopped/${targets.size} apps")
        } else {
            // Modo padrão sem Root/Shizuku: limpeza básica permitida pelo Android
            for (pkg in targets) {
                runCatching {
                    am.killBackgroundProcesses(pkg)
                    stopped++
                }
            }
            AppLogger.info("Boost", "killBackgroundProcesses executado em $stopped alvos (sem Shizuku)")
        }

        System.gc()
        delay(450)
        val after = SystemMonitor.readSnapshot(context).ramFreeMb
        val freed = (after - before).coerceAtLeast(0L)

        val msg = when {
            targets.isEmpty() -> "Liberados ${freed} MB • Selecione apps em Config > Boost"
            useShizuku -> "Shizuku: $stopped apps parados • +${freed} MB livres"
            else -> "Padrão: $stopped apps limpos • +${freed} MB livres"
        }
        BoostReport(stopped, freed, useShizuku, msg)
    }
}
