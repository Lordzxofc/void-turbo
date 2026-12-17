package com.voidturbo.v3

import android.app.Application
import com.voidturbo.v3.core.SoundManager
import com.voidturbo.v3.data.AppLogger
import com.voidturbo.v3.data.AppPrefs
import com.voidturbo.v3.shizuku.ShizukuManager

class VoidApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        AppLogger.init(this)
        AppPrefs.init(this)
        SoundManager.init(this)
        ShizukuManager.init(this)

        // Captura falhas não tratadas para diagnóstico direto dentro do app.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            AppLogger.crash("CRASH em ${thread.name}", throwable)
            previous?.uncaughtException(thread, throwable)
        }
        AppLogger.info("VOID Turbo V3.0.0 iniciado")
    }

    override fun onTerminate() {
        SoundManager.release()
        super.onTerminate()
    }
}
