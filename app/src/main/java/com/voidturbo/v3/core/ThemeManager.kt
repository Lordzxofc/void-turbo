package com.voidturbo.v3.core

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import com.voidturbo.v3.data.AppPrefs

object ThemeManager {
    const val BG = 0xFF000000.toInt()
    const val SURFACE = 0xFF0B0D12.toInt()
    const val CARD = 0xFF11141C.toInt()
    const val CARD_ELEVATED = 0xFF171B26.toInt()
    const val BORDER = 0xFF232938.toInt()
    const val TEXT_PRIMARY = 0xFFE8ECF4.toInt()
    const val TEXT_SECONDARY = 0xFF8E96A8.toInt()
    const val TEXT_MUTED = 0xFF565E70.toInt()
    const val OK = 0xFF22C55E.toInt()
    const val WARN = 0xFFF59E0B.toInt()
    const val DANGER = 0xFFEF4444.toInt()

    fun accent(): Int = AppPrefs.getSettings().accentTheme.colorHex

    fun accentWithAlpha(alpha: Int): Int {
        val c = accent()
        return Color.argb(alpha.coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))
    }

    fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    fun roundRect(fill: Int, radiusPx: Float, strokeColor: Int = 0, strokePx: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = radiusPx
            if (strokePx > 0 && strokeColor != 0) setStroke(strokePx, strokeColor)
        }
}
