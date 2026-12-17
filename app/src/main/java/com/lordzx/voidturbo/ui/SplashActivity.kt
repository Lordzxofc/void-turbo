package com.lordzx.voidturbo.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.lordzx.voidturbo.data.AppPrefs
import com.lordzx.voidturbo.data.ThemeManager
import com.lordzx.voidturbo.databinding.ActivitySplashBinding

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private val handler = Handler(Looper.getMainLooper())
    private var navigated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)
        hideSystemBars()

        val cfg = AppPrefs.getTheme()
        val bg = ThemeManager.bgColor(cfg)
        val accent = ThemeManager.accentColor(cfg)
        binding.splashRoot.setBackgroundColor(bg)
        binding.imgSplashIcon.setColorFilter(accent)

        binding.splashBeam.startBeam(1500L)

        binding.splashBrandGroup.scaleX = 0.90f
        binding.splashBrandGroup.scaleY = 0.90f
        binding.splashBrandGroup.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setStartDelay(180L)
            .setDuration(680L)
            .start()

        binding.txtSplashSub.animate()
            .alpha(0.75f)
            .setStartDelay(480L)
            .setDuration(520L)
            .start()

        // Pula ao tocar se o usuário quiser entrar na hora
        binding.splashRoot.setOnClickListener { goNext() }
        handler.postDelayed({ goNext() }, 1850L)
    }

    private fun goNext() {
        if (navigated) return
        navigated = true
        handler.removeCallbacksAndMessages(null)
        val target = if (AppPrefs.isOnboarded) MainActivity::class.java else OnboardingActivity::class.java
        startActivity(Intent(this, target))
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
