package com.voidturbo.v3.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.View
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.ThemeManager

/**
 * Gráfico Canvas leve de FPS (linha em cor de destaque) + Temperatura (âmbar).
 */
class SessionGraphView(context: Context) : View(context) {
    private var fpsPoints: List<Int> = emptyList()
    private var tempPoints: List<Float> = emptyList()

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(45, 255, 255, 255)
        strokeWidth = 1f
    }
    private val fpsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ImageUtils.dpF(context, 2.2f)
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val tempPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = ThemeManager.WARN
        strokeWidth = ImageUtils.dpF(context, 1.6f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ThemeManager.TEXT_MUTED
        typeface = Typeface.MONOSPACE
        textSize = ImageUtils.dpF(context, 9.5f)
    }

    fun setData(fps: List<Int>, temps: List<Float>) {
        fpsPoints = fps
        tempPoints = temps
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val padL = ImageUtils.dpF(context, 30f)
        val padR = ImageUtils.dpF(context, 12f)
        val padT = ImageUtils.dpF(context, 14f)
        val padB = ImageUtils.dpF(context, 18f)
        val w = (width - padL - padR).coerceAtLeast(1f)
        val h = (height - padT - padB).coerceAtLeast(1f)

        val maxFps = ((fpsPoints.maxOrNull() ?: 60).coerceAtLeast(30) * 1.15f).coerceAtLeast(60f)
        val accent = ThemeManager.accent()
        fpsPaint.color = accent
        fillPaint.color = ThemeManager.withAlpha(accent, 36)

        // Grades horizontais
        for (i in 0..3) {
            val y = padT + h * i / 3f
            canvas.drawLine(padL, y, padL + w, y, gridPaint)
            val valLabel = (maxFps * (1f - i / 3f)).toInt()
            canvas.drawText("$valLabel", 4f, y + 4f, textPaint)
        }

        if (fpsPoints.size < 2) {
            canvas.drawText("Aguardando amostras de FPS...", padL + 12f, padT + h / 2f, textPaint)
            return
        }

        val line = Path()
        val area = Path()
        fpsPoints.forEachIndexed { idx, value ->
            val x = padL + w * idx / (fpsPoints.size - 1).coerceAtLeast(1)
            val y = padT + h * (1f - (value / maxFps).coerceIn(0f, 1f))
            if (idx == 0) {
                line.moveTo(x, y)
                area.moveTo(x, padT + h)
                area.lineTo(x, y)
            } else {
                line.lineTo(x, y)
                area.lineTo(x, y)
            }
        }
        area.lineTo(padL + w, padT + h)
        area.close()
        canvas.drawPath(area, fillPaint)
        canvas.drawPath(line, fpsPaint)

        // Curva térmica (30°C .. 50°C mapeada na altura)
        if (tempPoints.size >= 2) {
            val tp = Path()
            tempPoints.forEachIndexed { idx, t ->
                val x = padL + w * idx / (tempPoints.size - 1).coerceAtLeast(1)
                val norm = ((t - 30f) / 20f).coerceIn(0f, 1f)
                val y = padT + h * (1f - norm)
                if (idx == 0) tp.moveTo(x, y) else tp.lineTo(x, y)
            }
            canvas.drawPath(tp, tempPaint)
        }

        canvas.drawText("FPS (linha)  •  °C (âmbar)", padL, height - 3f, textPaint)
    }
}
