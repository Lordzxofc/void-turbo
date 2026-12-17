package com.lordzx.voidturbo.service

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import com.lordzx.voidturbo.data.AppLogger
import java.lang.ref.WeakReference

/**
 * Serviço de acessibilidade mínimo usado exclusivamente para acionar
 * GLOBAL_ACTION_TAKE_SCREENSHOT pelo botão Print da barra lateral.
 * Não lê conteúdo de tela.
 */
class VoidAccessibilityService : AccessibilityService() {

    companion object {
        private var instanceRef: WeakReference<VoidAccessibilityService>? = null

        fun isRunning(): Boolean = instanceRef?.get() != null

        fun takeScreenshotNow(): Boolean {
            val svc = instanceRef?.get() ?: return false
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching { svc.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) }
                    .onFailure { AppLogger.error("A11y", "Erro ao tirar print", it) }
                    .getOrDefault(false)
            } else false
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        AppLogger.info("A11y", "Serviço de print conectado")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intencionalmente vazio
    }

    override fun onInterrupt() {
        // Intencionalmente vazio
    }

    override fun onDestroy() {
        instanceRef?.clear()
        instanceRef = null
        super.onDestroy()
    }
}
