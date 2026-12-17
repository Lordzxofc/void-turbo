package com.voidturbo.v3.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import com.voidturbo.v3.data.AppLogger
import com.voidturbo.v3.data.AppPrefs

class VoidAccessibilityService : AccessibilityService() {

    private var lastGamePkg: String? = null
    private var lastIgnoredPkg: String? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg.startsWith("com.android.systemui")) return
        if (pkg == lastIgnoredPkg) return

        val settings = AppPrefs.getSettings()
        if (!settings.autoDetectGames) return

        val isLibraryGame = AppPrefs.getGame(pkg) != null
        if (isLibraryGame && lastGamePkg != pkg) {
            lastGamePkg = pkg
            lastIgnoredPkg = null
            AppLogger.info("Auto-detectado jogo: $pkg")
            val i = Intent(this, OverlayService::class.java).apply {
                action = OverlayService.ACTION_SHOW_FOR_GAME
                putExtra(OverlayService.EXTRA_PACKAGE, pkg)
            }
            startSafe(i)
        } else if (!isLibraryGame && lastGamePkg != null && !isOverlayDialog(pkg)) {
            // Ignora teclado e popups do próprio sistema/Shizuku para não derrubar a sessão cedo.
            val prev = lastGamePkg
            lastGamePkg = null
            lastIgnoredPkg = pkg
            AppLogger.info("Saiu do jogo ($prev) -> $pkg")
            val i = Intent(this, OverlayService::class.java).apply {
                action = OverlayService.ACTION_EXIT_GAME
            }
            runCatching { startService(i) }
        } else if (!isLibraryGame) {
            lastIgnoredPkg = pkg
        }
    }

    private fun isOverlayDialog(pkg: String): Boolean {
        return pkg.contains("inputmethod") || pkg.contains("honeyboard") || pkg.contains("gboard")
            || pkg.contains("shizuku") || pkg == "android"
    }

    private fun startSafe(intent: Intent) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
            else startService(intent)
        }.onFailure {
            AppLogger.error("Falha ao iniciar OverlayService via Acessibilidade", it)
        }
    }

    override fun onInterrupt() = Unit
}
