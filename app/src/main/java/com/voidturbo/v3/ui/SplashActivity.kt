package com.voidturbo.v3.ui

import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.voidturbo.v3.R
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.Sfx
import com.voidturbo.v3.core.SoundManager
import com.voidturbo.v3.core.ThemeManager
import com.voidturbo.v3.data.AppPrefs

class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()

        val root = FrameLayout(this).apply { setBackgroundColor(ThemeManager.BG) }
        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            alpha = 0f
            scaleX = 0.88f
            scaleY = 0.88f
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_fg)
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(this@SplashActivity, 88), ImageUtils.dp(this@SplashActivity, 88))
        }
        val title = TextView(this).apply {
            text = "VOID TURBO"
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ThemeManager.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
            letterSpacing = 0.24f
            setPadding(0, ImageUtils.dp(this@SplashActivity, 6), 0, 0)
        }
        val ver = TextView(this).apply {
            text = "V3.0 • ENGINE READY"
            typeface = Typeface.MONOSPACE
            setTextColor(ThemeManager.accent())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            letterSpacing = 0.22f
            setPadding(0, ImageUtils.dp(this@SplashActivity, 6), 0, 0)
        }
        center.addView(logo)
        center.addView(title)
        center.addView(ver)
        root.addView(center, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        setContentView(root)

        val delay = if (AppPrefs.getSettings().reduceAnimations) 250L else 1050L
        center.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(420L)
            .setInterpolator(DecelerateInterpolator())
            .start()

        Handler(Looper.getMainLooper()).postDelayed({
            SoundManager.play(Sfx.PANEL_OPEN)
            startActivity(Intent(this, MainActivity::class.java))
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
            finish()
        }, delay)
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).let { c ->
            c.hide(WindowInsetsCompat.Type.systemBars())
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
