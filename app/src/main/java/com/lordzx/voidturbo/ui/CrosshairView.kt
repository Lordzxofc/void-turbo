package com.lordzx.voidturbo.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import com.lordzx.voidturbo.data.AppPrefs
import com.lordzx.voidturbo.data.ThemeManager

class CrosshairView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
    }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(140, 0, 0, 0)
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cfg = AppPrefs.getTheme()
        val baseColor = ThemeManager.parseColorSafe(cfg.crosshairColorHex, Color.WHITE)
        val color = ThemeManager.withAlpha(baseColor, cfg.crosshairOpacity)
        val sizePx = ThemeManager.dp(context, cfg.crosshairSizeDp.toFloat()).toFloat()
        val cx = width / 2f
        val cy = height / 2f
        val stroke = ThemeManager.dp(context, 1.8f).toFloat().coerceAtLeast(2f)
        val gap = sizePx * 0.22f
        val arm = sizePx * 0.5f

        paint.color = color
        paint.strokeWidth = stroke
        outlinePaint.strokeWidth = stroke + 2f

        when (cfg.crosshairStyle) {
            "DOT" -> {
                paint.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, (sizePx * 0.14f).coerceAtLeast(3f) + 1.5f, outlinePaint)
                canvas.drawCircle(cx, cy, (sizePx * 0.14f).coerceAtLeast(3f), paint)
            }
            "CIRCLE" -> {
                paint.style = Paint.Style.STROKE
                canvas.drawCircle(cx, cy, arm, outlinePaint)
                canvas.drawCircle(cx, cy, arm, paint)
            }
            "PLUS" -> {
                paint.style = Paint.Style.STROKE
                drawCross(canvas, cx, cy, gap, arm, outlinePaint)
                drawCross(canvas, cx, cy, gap, arm, paint)
            }
            else -> { // HYBRID
                paint.style = Paint.Style.STROKE
                drawCross(canvas, cx, cy, gap, arm, outlinePaint)
                drawCross(canvas, cx, cy, gap, arm, paint)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, (stroke * 0.9f).coerceAtLeast(2.5f), paint)
            }
        }
    }

    private fun drawCross(c: Canvas, cx: Float, cy: Float, gap: Float, arm: Float, p: Paint) {
        c.drawLine(cx - arm, cy, cx - gap, cy, p)
        c.drawLine(cx + gap, cy, cx + arm, cy, p)
        c.drawLine(cx, cy - arm, cx, cy - gap, p)
        c.drawLine(cx, cy + gap, cx, cy + arm, p)
    }
}
