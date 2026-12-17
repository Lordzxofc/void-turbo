package com.lordzx.voidturbo.data

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue

object ThemeManager {
    val PRESET_COLORS = listOf(
        "#FFFFFF", // Branco puro (padrão)
        "#38BDF8", // Azul gelo
        "#22D3EE", // Ciano
        "#4ADE80", // Verde menta
        "#F87171", // Vermelho
        "#FACC15", // Âmbar
        "#A78BFA", // Roxo suave
        "#F472B6"  // Rosa neon
    )

    fun parseColorSafe(hex: String, fallback: Int = Color.WHITE): Int {
        return runCatching { Color.parseColor(hex.trim()) }.getOrDefault(fallback)
    }

    fun bgColor(cfg: ThemeConfig = AppPrefs.getTheme()): Int {
        return if (cfg.isGraphite) Color.parseColor("#111216") else Color.parseColor("#000000")
    }

    fun accentColor(cfg: ThemeConfig = AppPrefs.getTheme()): Int {
        return parseColorSafe(cfg.accentHex, Color.WHITE)
    }

    fun contrastOn(color: Int): Int {
        val r = Color.red(color) / 255.0
        val g = Color.green(color) / 255.0
        val b = Color.blue(color) / 255.0
        val lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
        return if (lum > 0.56) Color.BLACK else Color.WHITE
    }

    fun withAlpha(color: Int, alphaPct: Int): Int {
        val a = (alphaPct.coerceIn(0, 100) * 255 / 100)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    fun dp(context: Context, value: Float): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        ).toInt()
    }

    fun roundedDrawable(
        fillColor: Int,
        radiusDp: Float,
        context: Context,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthDp: Float = 0f
    ): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            cornerRadius = dp(context, radiusDp).toFloat()
            if (strokeWidthDp > 0f && strokeColor != Color.TRANSPARENT) {
                setStroke(dp(context, strokeWidthDp).coerceAtLeast(1), strokeColor)
            }
        }
    }
}
