package com.voidturbo.v3.service

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.ThemeManager
import com.voidturbo.v3.model.AppSettings
import com.voidturbo.v3.model.HudStyle
import com.voidturbo.v3.model.SystemSnapshot

class HudViewController(context: Context) {
    val root: LinearLayout = LinearLayout(context)
    private val labelText: TextView = TextView(context)
    private val bg: GradientDrawable
    private var shiftStep = 0
    private var lastShiftMs = 0L
    private var thermalAnimator: ValueAnimator? = null
    private var isThermalHot = false

    init {
        val padH = ImageUtils.dp(context, 10)
        val padV = ImageUtils.dp(context, 5)
        bg = ThemeManager.roundRect(
            fill = ThemeManager.withAlpha(0xFF07090D.toInt(), 175),
            radiusPx = ImageUtils.dpF(context, 14f),
            strokeColor = ThemeManager.withAlpha(0xFFFFFFFF.toInt(), 36),
            strokePx = ImageUtils.dp(context, 1)
        )
        root.orientation = LinearLayout.HORIZONTAL
        root.gravity = Gravity.CENTER_VERTICAL
        root.setPadding(padH, padV, padH, padV)
        root.background = bg

        labelText.typeface = Typeface.MONOSPACE
        labelText.setTextColor(0xFFDCE0E6.toInt()) // Levemente suavizado para proteger AMOLED
        labelText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        labelText.letterSpacing = 0.02f
        labelText.text = "VOID • -- FPS"
        root.addView(labelText)
    }

    fun update(
        settings: AppSettings,
        styleOverride: HudStyle?,
        snap: SystemSnapshot,
        fps: Int,
        frameMs: Float
    ) {
        val effectiveStyle = styleOverride ?: settings.hudStyle
        if (effectiveStyle == HudStyle.HIDDEN) {
            root.visibility = View.GONE
            return
        }
        root.visibility = View.VISIBLE

        val alpha = (settings.hudOpacityPct * 255 / 100).coerceIn(60, 240)
        bg.setColor(ThemeManager.withAlpha(0xFF07090D.toInt(), alpha))
        val scale = (settings.hudScalePct / 100f).coerceIn(0.75f, 1.35f)
        root.scaleX = scale
        root.scaleY = scale

        val hot = snap.tempC >= settings.thermalAlertC
        updateThermalPulse(hot, settings.reduceAnimations)

        val parts = mutableListOf<String>()
        if (effectiveStyle == HudStyle.COMPACT) {
            parts.add(if (fps > 0) "$fps FPS" else "-- FPS")
            parts.add("${"%.1f".format(snap.tempC)}°C")
        } else {
            if (settings.hudShowFps) parts.add(if (fps > 0) "$fps FPS" else "-- FPS")
            if (settings.hudShowFrameMs && frameMs > 0f) parts.add("${frameMs.toInt()}ms")
            if (settings.hudShowTemp) parts.add("${"%.1f".format(snap.tempC)}°C")
            if (settings.hudShowRam) parts.add("RAM ${snap.ramUsedPct}%")
            if (settings.hudShowHz) parts.add("${snap.currentHz}Hz")
            if (settings.hudShowBattery) parts.add("BAT ${snap.batteryPct}%")
            if (settings.hudShowClock) parts.add(snap.clockText)
        }
        if (parts.isEmpty()) parts.add(if (fps > 0) "$fps FPS" else "VOID")
        labelText.text = parts.joinToString("  |  ")
        labelText.setTextColor(if (hot) 0xFFFFB020.toInt() else 0xFFDCE0E6.toInt())

        // Anti-burn-in: desloca 1–2 px discretamente a cada 3 minutos.
        if (settings.hudPixelShift) {
            val now = System.currentTimeMillis()
            if (now - lastShiftMs > 180_000L) {
                lastShiftMs = now
                shiftStep = (shiftStep + 1) % 4
                val dx = when (shiftStep) { 1 -> 2f; 2 -> 2f; 3 -> 0f; else -> -2f }
                val dy = when (shiftStep) { 1 -> 1f; 2 -> -1f; 3 -> 2f; else -> 0f }
                root.animate().translationX(dx).translationY(dy).setDuration(300L).start()
            }
        }
    }

    private fun updateThermalPulse(hot: Boolean, reduceAnim: Boolean) {
        if (hot == isThermalHot) return
        isThermalHot = hot
        thermalAnimator?.cancel()
        if (!hot || reduceAnim) {
            bg.setStroke(
                ImageUtils.dp(root.context, 1),
                if (hot) ThemeManager.withAlpha(ThemeManager.WARN, 180)
                else ThemeManager.withAlpha(0xFFFFFFFF.toInt(), 36)
            )
            return
        }
        thermalAnimator = ValueAnimator.ofInt(70, 220).apply {
            duration = 750L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { va ->
                val a = va.animatedValue as Int
                bg.setStroke(ImageUtils.dp(root.context, 1), ThemeManager.withAlpha(ThemeManager.WARN, a))
            }
            start()
        }
    }

    fun release() {
        thermalAnimator?.cancel()
        thermalAnimator = null
    }
}
