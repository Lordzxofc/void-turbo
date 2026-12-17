package com.lordzx.voidturbo.ui

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.lordzx.voidturbo.data.AppPrefs
import com.lordzx.voidturbo.data.ThemeManager
import com.lordzx.voidturbo.databinding.ActivityOnboardingBinding
import com.lordzx.voidturbo.system.PermissionHelper

class OnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingBinding

    private val notifLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { renderPermissions() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)
        hideSystemBars()

        val cfg = AppPrefs.getTheme()
        val accent = ThemeManager.accentColor(cfg)
        val onAccent = ThemeManager.contrastOn(accent)
        binding.onboardingRoot.setBackgroundColor(ThemeManager.bgColor(cfg))
        binding.btnOnboardEnter.background = ThemeManager.roundedDrawable(accent, 10f, this)
        binding.btnOnboardEnter.setTextColor(onAccent)

        binding.btnOnboardMiui.setOnClickListener { PermissionHelper.openAppDetails(this) }
        binding.btnOnboardEnter.setOnClickListener {
            AppPrefs.isOnboarded = true
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        renderPermissions()
    }

    private fun renderPermissions() {
        val c = binding.permListContainer
        c.removeAllViews()

        addPermRow("Sobrepor a outros apps (Essencial)", "Permite desenhar a barra lateral, mira e HUD por cima dos jogos.", PermissionHelper.hasOverlay(this)) {
            PermissionHelper.openOverlaySettings(this)
        }
        addPermRow("Acesso de uso", "Usado para monitorar o jogo ativo durante a sessão.", PermissionHelper.hasUsageStats(this)) {
            PermissionHelper.openUsageSettings(this)
        }
        addPermRow("Não Perturbe (DND)", "Ativa e restaura o silêncio de notificações ao jogar.", PermissionHelper.hasDnd(this)) {
            PermissionHelper.openDndSettings(this)
        }
        addPermRow("Modificar configurações do sistema", "Permite travar o brilho durante o jogo e restaurar ao sair.", PermissionHelper.hasWriteSettings(this)) {
            PermissionHelper.openWriteSettings(this)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            addPermRow("Notificações (Android 13+)", "Mantém o serviço da barra lateral estável em primeiro plano.", PermissionHelper.hasNotifications(this)) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        addPermRow("Ignorar otimização de bateria", "Evita que o Android/HyperOS feche a barra no meio da partida.", PermissionHelper.isBatteryIgnored(this)) {
            PermissionHelper.openBatterySettings(this)
        }
        addPermRow("Acessibilidade — Atalho de Print (Opcional)", "Usado apenas para capturar a tela pelo botão Print. Não lê sua tela.", PermissionHelper.isAccessibilityEnabled()) {
            PermissionHelper.openAccessibilitySettings(this)
        }
    }

    private fun addPermRow(title: String, desc: String, granted: Boolean, onClick: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ThemeManager.roundedDrawable(
                fillColor = Color.parseColor(if (granted) "#1A4ADE80" else "#14FFFFFF"),
                radiusDp = 12f,
                context = this@OnboardingActivity,
                strokeColor = Color.parseColor(if (granted) "#554ADE80" else "#22FFFFFF"),
                strokeWidthDp = 1f
            )
            setPadding(ThemeManager.dp(this@OnboardingActivity, 12f), ThemeManager.dp(this@OnboardingActivity, 9f), ThemeManager.dp(this@OnboardingActivity, 12f), ThemeManager.dp(this@OnboardingActivity, 9f))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = ThemeManager.dp(this@OnboardingActivity, 8f) }
            setOnClickListener { if (!granted) onClick() }
        }

        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(TextView(this).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 12f
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        texts.addView(TextView(this).apply {
            text = desc
            setTextColor(Color.parseColor("#B3FFFFFF"))
            textSize = 10f
        })

        val badge = TextView(this).apply {
            text = if (granted) "OK" else "LIBERAR"
            textSize = 10f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(if (granted) Color.parseColor("#4ADE80") else Color.BLACK)
            background = ThemeManager.roundedDrawable(
                fillColor = if (granted) Color.TRANSPARENT else ThemeManager.accentColor(),
                radiusDp = 8f,
                context = this@OnboardingActivity
            )
            setPadding(ThemeManager.dp(this@OnboardingActivity, 10f), ThemeManager.dp(this@OnboardingActivity, 5f), ThemeManager.dp(this@OnboardingActivity, 10f), ThemeManager.dp(this@OnboardingActivity, 5f))
            setOnClickListener { onClick() }
        }

        row.addView(texts)
        row.addView(badge)
        binding.permListContainer.addView(row)
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
