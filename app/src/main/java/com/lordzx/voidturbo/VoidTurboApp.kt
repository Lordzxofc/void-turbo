package com.lordzx.voidturbo

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.lordzx.voidturbo.data.AppLogger
import com.lordzx.voidturbo.data.AppPrefs
import com.lordzx.voidturbo.shizuku.ShizukuManager
import com.lordzx.voidturbo.system.SessionTracker

class VoidTurboApp : Application() {

    companion object {
        const val CHANNEL_ID = "void_turbo_overlay_v2"
        lateinit var instance: VoidTurboApp
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        AppLogger.init(this)
        AppPrefs.init(this)
        createNotificationChannel()
        installCrashLogger()

        // Initialize Shizuku listeners early so Hub knows real status immediately
        ShizukuManager.init(this)

        // Crash recovery: if phone died or service was killed mid-game, restore system settings
        SessionTracker.recoverIfNeeded(this)
        AppLogger.info("App", "VOID Turbo v2.0.0 iniciado")
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            manager?.createNotificationChannel(channel)
        }
    }

    private fun installCrashLogger() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                AppLogger.error("CRASH", "Thread=${thread.name}", throwable)
            } catch (_: Throwable) {
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }
}
