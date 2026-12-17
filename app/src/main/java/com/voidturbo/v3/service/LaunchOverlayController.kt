package com.voidturbo.v3.service

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.ThemeManager

/**
 * Splash rápido "VOID ENGAGE" acelerado por GPU exibido ao iniciar um jogo.
 */
class LaunchOverlayController(private val context: Context) {
    val root = FrameLayout(context)
    private val card = LinearLayout(context)
    private val titleView = TextView(context)
    private val gameView = TextView(context)
    private val stepView = TextView(context)
    private val bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal)

    init {
        root.setBackgroundColor(Color.argb(215, 0, 0, 0))
        val accent = ThemeManager.accent()

        card.orientation = LinearLayout.VERTICAL
        card.gravity = Gravity.CENTER_HORIZONTAL
        card.setPadding(
            ImageUtils.dp(context, 36),
            ImageUtils.dp(context, 28),
            ImageUtils.dp(context, 36),
            ImageUtils.dp(context, 28)
        )
        card.background = ThemeManager.roundRect(
            fill = 0xEE0B0E14.toInt(),
            radiusPx = ImageUtils.dpF(context, 22f),
            strokeColor = ThemeManager.withAlpha(accent, 140),
            strokePx = ImageUtils.dp(context, 1)
        )

        titleView.text = "VOID TURBO ENGAGED"
        titleView.typeface = Typeface.MONOSPACE
        titleView.setTextColor(accent)
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        titleView.letterSpacing = 0.22f

        val icon = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ImageUtils.dp(context, 64),
                ImageUtils.dp(context, 64)
            ).apply {
                topMargin = ImageUtils.dp(context, 14)
                bottomMargin = ImageUtils.dp(context, 10)
            }
            tag = "icon"
        }

        gameView.setTextColor(ThemeManager.TEXT_PRIMARY)
        gameView.typeface = Typeface.DEFAULT_BOLD
        gameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        gameView.gravity = Gravity.CENTER

        stepView.setTextColor(ThemeManager.TEXT_SECONDARY)
        stepView.typeface = Typeface.MONOSPACE
        stepView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        stepView.setPadding(0, ImageUtils.dp(context, 8), 0, ImageUtils.dp(context, 14))

        bar.max = 100
        bar.progress = 15
        bar.progressDrawable?.setTint(accent)
        bar.layoutParams = LinearLayout.LayoutParams(
            ImageUtils.dp(context, 240),
            ImageUtils.dp(context, 6)
        )

        card.addView(titleView)
        card.addView(icon)
        card.addView(gameView)
        card.addView(stepView)
        card.addView(bar)

        val lp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        )
        root.addView(card, lp)
    }

    fun prepare(gamePkg: String, gameLabel: String, presetLabel: String) {
        val icon = card.findViewWithTag<ImageView>("icon")
        icon?.setImageDrawable(ImageUtils.loadAppIcon(context, gamePkg))
        gameView.text = gameLabel
        stepView.text = "Aplicando perfil $presetLabel..."
        root.alpha = 0f
        card.scaleX = 0.88f
        card.scaleY = 0.88f
    }

    fun animateIn() {
        root.animate().alpha(1f).setDuration(180L).start()
        card.animate().scaleX(1f).scaleY(1f).setDuration(220L)
            .setInterpolator(DecelerateInterpolator()).start()
    }

    fun setStep(text: String, progress: Int) {
        stepView.text = text
        bar.progress = progress.coerceIn(0, 100)
    }

    fun animateOut(onDone: () -> Unit) {
        root.animate().alpha(0f).setDuration(200L).withEndAction(onDone).start()
        card.animate().scaleX(1.06f).scaleY(1.06f).setDuration(200L).start()
    }
}
