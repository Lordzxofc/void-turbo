package com.voidturbo.v3.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.model.CrosshairConfig
import com.voidturbo.v3.model.CrosshairStyle

class CrosshairView(context: Context) : View(context) {
    private var config = CrosshairConfig()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
    }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        style = Paint.Style.STROKE
        color = Color.argb(140, 0, 0, 0)
    }

    fun update(cfg: CrosshairConfig) {
        config = cfg.copy()
        visibility = if (cfg.enabled) VISIBLE else GONE
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!config.enabled) return

        val cx = width / 2f + ImageUtils.dpF(context, config.offsetX.toFloat())
        val cy = height / 2f + ImageUtils.dpF(context, config.offsetY.toFloat())
        val size = ImageUtils.dpF(context, config.sizeDp.toFloat())
        val thick = ImageUtils.dpF(context, config.thicknessDp.toFloat())
        val gap = ImageUtils.dpF(context, config.gapDp.toFloat())
        val alpha = (config.opacityPct * 255 / 100).coerceIn(40, 255)

        paint.color = Color.argb(alpha, Color.red(config.color), Color.green(config.color), Color.blue(config.color))
        paint.strokeWidth = thick
        outlinePaint.strokeWidth = thick + 2f
        outlinePaint.alpha = (alpha * 0.5f).toInt()

        when (config.style) {
            CrosshairStyle.DOT -> {
                paint.style = Paint.Style.FILL
                outlinePaint.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, thick * 1.6f + 1.5f, outlinePaint)
                canvas.drawCircle(cx, cy, thick * 1.5f, paint)
            }
            CrosshairStyle.CROSS -> {
                drawCross(canvas, cx, cy, size, gap, outlinePaint)
                drawCross(canvas, cx, cy, size, gap, paint)
            }
            CrosshairStyle.CIRCLE -> {
                paint.style = Paint.Style.STROKE
                outlinePaint.style = Paint.Style.STROKE
                canvas.drawCircle(cx, cy, size * 0.65f, outlinePaint)
                canvas.drawCircle(cx, cy, size * 0.65f, paint)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, thick * 0.9f, paint)
            }
            CrosshairStyle.TACTICAL -> {
                paint.style = Paint.Style.STROKE
                outlinePaint.style = Paint.Style.STROKE
                drawCross(canvas, cx, cy, size, gap, outlinePaint)
                drawCross(canvas, cx, cy, size, gap, paint)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, (thick * 0.85f).coerceAtLeast(2f), paint)
            }
            CrosshairStyle.X_MARK -> {
                val d = size * 0.65f
                val g = gap * 0.7f
                drawX(canvas, cx, cy, d, g, outlinePaint)
                drawX(canvas, cx, cy, d, g, paint)
            }
        }
    }

    private fun drawCross(c: Canvas, cx: Float, cy: Float, size: Float, gap: Float, p: Paint) {
        c.drawLine(cx - size, cy, cx - gap, cy, p)
        c.drawLine(cx + gap, cy, cx + size, cy, p)
        c.drawLine(cx, cy - size, cx, cy - gap, p)
        c.drawLine(cx, cy + gap, cx, cy + size, p)
    }

    private fun drawX(c: Canvas, cx: Float, cy: Float, d: Float, g: Float, p: Paint) {
        c.drawLine(cx - d, cy - d, cx - g, cy - g, p)
        c.drawLine(cx + g, cy - g, cx + d, cy - d, p)
        c.drawLine(cx - d, cy + d, cx - g, cy + g, p)
        c.drawLine(cx + g, cy + g, cx + d, cy + d, p)
    }
}
