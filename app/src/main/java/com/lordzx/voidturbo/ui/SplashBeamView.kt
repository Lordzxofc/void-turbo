package com.lordzx.voidturbo.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import com.lordzx.voidturbo.data.ThemeManager

/**
 * Desenha o fundo AMOLED com brilho radial sutil e feixe horizontal animado na abertura.
 */
class SplashBeamView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var progress = 0f
    private var accent = ThemeManager.accentColor()
    private val radialPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var animator: ValueAnimator? = null

    fun startBeam(durationMs: Long = 1600L) {
        accent = ThemeManager.accentColor()
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w / 2f
        val cy = h / 2f

        // Halo radial suave no centro
        val haloRadius = (w * 0.42f) * (0.4f + 0.6f * progress)
        val r = Color.red(accent)
        val g = Color.green(accent)
        val b = Color.blue(accent)
        val haloAlpha = (42 * kotlin.math.sin(progress * Math.PI)).toInt().coerceIn(8, 46)
        radialPaint.shader = RadialGradient(
            cx, cy, haloRadius.coerceAtLeast(10f),
            Color.argb(haloAlpha, r, g, b),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, haloRadius, radialPaint)

        // Linhas horizontais finas abrindo do centro
        val halfSpan = (w * 0.44f) * progress
        val lineAlpha = (140 * (1f - kotlin.math.abs(progress - 0.55f))).toInt().coerceIn(25, 160)
        linePaint.strokeWidth = 2f
        linePaint.shader = LinearGradient(
            cx - halfSpan, cy, cx + halfSpan, cy,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(lineAlpha, r, g, b),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        val offset = h * 0.19f
        canvas.drawLine(cx - halfSpan, cy - offset, cx + halfSpan, cy - offset, linePaint)
        canvas.drawLine(cx - halfSpan, cy + offset, cx + halfSpan, cy + offset, linePaint)

        // Feixe luminoso varrendo da esquerda para a direita
        val beamX = w * (progress * 1.4f - 0.2f)
        val beamHalf = w * 0.16f
        val beamAlpha = (90 * kotlin.math.sin(progress * Math.PI)).toInt().coerceIn(0, 90)
        beamPaint.shader = LinearGradient(
            beamX - beamHalf, 0f, beamX + beamHalf, 0f,
            intArrayOf(Color.TRANSPARENT, Color.argb(beamAlpha, r, g, b), Color.TRANSPARENT),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(beamX - beamHalf, cy - offset, beamX + beamHalf, cy + offset, beamPaint)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
