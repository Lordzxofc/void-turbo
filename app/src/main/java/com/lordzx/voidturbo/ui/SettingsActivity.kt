package com.lordzx.voidturbo.ui

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.lordzx.voidturbo.R
import com.lordzx.voidturbo.data.AppLogger
import com.lordzx.voidturbo.data.AppPrefs
import com.lordzx.voidturbo.data.ShizukuState
import com.lordzx.voidturbo.data.ThemeManager
import com.lordzx.voidturbo.databinding.ActivitySettingsBinding
import com.lordzx.voidturbo.service.OverlayService
import com.lordzx.voidturbo.shizuku.ShizukuManager
import com.lordzx.voidturbo.system.PermissionHelper
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        hideSystemBars()

        binding.btnSettingsBack.setOnClickListener { finish() }
        setupThemeSection()
        setupOverlaySection()
        setupShizukuSection()
        setupBoostAndDiagnostics()
        observeShizuku()
    }

    override fun onResume() {
        super.onResume()
        ShizukuManager.refreshState()
        refreshThemeButtons()
        refreshKillListLabel()
    }

    private fun setupThemeSection() {
        val cfg = AppPrefs.getTheme()
        binding.etCustomHex.setText(cfg.accentHex)

        binding.btnStyleAmoled.setOnClickListener {
            AppPrefs.saveTheme(AppPrefs.getTheme().copy(isGraphite = false))
            refreshThemeButtons()
            OverlayService.refreshTheme(this)
        }
        binding.btnStyleGraphite.setOnClickListener {
            AppPrefs.saveTheme(AppPrefs.getTheme().copy(isGraphite = true))
            refreshThemeButtons()
            OverlayService.refreshTheme(this)
        }

        // 8 color preset swatches
        binding.presetColorsRow.removeAllViews()
        for (hex in ThemeManager.PRESET_COLORS) {
            val dot = View(this).apply {
                val sz = ThemeManager.dp(this@SettingsActivity, 26f)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                    marginEnd = ThemeManager.dp(this@SettingsActivity, 8f)
                }
                background = ThemeManager.roundedDrawable(
                    fillColor = ThemeManager.parseColorSafe(hex),
                    radiusDp = 13f,
                    context = this@SettingsActivity,
                    strokeColor = Color.parseColor("#55FFFFFF"),
                    strokeWidthDp = 1.5f
                )
                setOnClickListener {
                    binding.etCustomHex.setText(hex)
                    AppPrefs.saveTheme(AppPrefs.getTheme().copy(accentHex = hex))
                    refreshThemeButtons()
                    OverlayService.refreshTheme(this@SettingsActivity)
                }
            }
            binding.presetColorsRow.addView(dot)
        }

        binding.btnApplyHex.setOnClickListener {
            val raw = binding.etCustomHex.text.toString().trim()
            val normalized = if (raw.startsWith("#")) raw else "#$raw"
            if (runCatching { Color.parseColor(normalized) }.isFailure) {
                Toast.makeText(this, "Cor inválida. Use formato #RRGGBB.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            AppPrefs.saveTheme(AppPrefs.getTheme().copy(accentHex = normalized.uppercase()))
            refreshThemeButtons()
            OverlayService.refreshTheme(this)
            Toast.makeText(this, "Cor aplicada!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupOverlaySection() {
        val cfg = AppPrefs.getTheme()
        binding.btnSideLeft.setOnClickListener {
            AppPrefs.saveTheme(AppPrefs.getTheme().copy(handleOnRight = false))
            refreshThemeButtons()
            OverlayService.refreshTheme(this)
        }
        binding.btnSideRight.setOnClickListener {
            AppPrefs.saveTheme(AppPrefs.getTheme().copy(handleOnRight = true))
            refreshThemeButtons()
            OverlayService.refreshTheme(this)
        }

        binding.seekHandleOpacity.progress = (cfg.handleOpacity - 20).coerceIn(0, 80)
        binding.txtHandleOpacityLabel.text = "Opacidade da alça: ${cfg.handleOpacity}%"
        binding.seekHandleOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                val value = 20 + p
                binding.txtHandleOpacityLabel.text = "Opacidade da alça: $value%"
                if (fromUser) {
                    AppPrefs.saveTheme(AppPrefs.getTheme().copy(handleOpacity = value))
                    OverlayService.refreshTheme(this@SettingsActivity)
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        binding.seekHudOpacity.progress = (cfg.hudOpacity - 20).coerceIn(0, 80)
        binding.txtHudOpacityLabel.text = "Opacidade do mini HUD: ${cfg.hudOpacity}%"
        binding.seekHudOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                val value = 20 + p
                binding.txtHudOpacityLabel.text = "Opacidade do mini HUD: $value%"
                if (fromUser) {
                    AppPrefs.saveTheme(AppPrefs.getTheme().copy(hudOpacity = value))
                    OverlayService.refreshTheme(this@SettingsActivity)
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        binding.btnConfigCrosshair.setOnClickListener { showCrosshairDialog() }
        binding.btnConfigDock.setOnClickListener {
            AppPickerDialog.show(
                this,
                "Atalhos rápidos da barra lateral",
                AppPrefs.getDockPackages().toSet()
            ) { chosen ->
                AppPrefs.saveDockPackages(chosen.map { it.packageName })
                Toast.makeText(this, "${chosen.size} atalhos salvos!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupShizukuSection() {
        binding.switchShizuku.isChecked = AppPrefs.getTheme().shizukuEnabled
        binding.switchShizuku.setOnCheckedChangeListener { _, checked ->
            AppPrefs.saveTheme(AppPrefs.getTheme().copy(shizukuEnabled = checked))
            val st = ShizukuManager.refreshState()
            if (checked && st == ShizukuState.NO_PERMISSION) {
                ShizukuManager.requestPermissionOrConnect()
            }
        }

        binding.btnShizukuRequest.setOnClickListener {
            if (!AppPrefs.getTheme().shizukuEnabled) {
                binding.switchShizuku.isChecked = true
            }
            ShizukuManager.requestPermissionOrConnect()
            val st = ShizukuManager.refreshState()
            val tip = when (st) {
                ShizukuState.NOT_INSTALLED -> "Instale o app Shizuku primeiro."
                ShizukuState.NOT_RUNNING -> "Abra o Shizuku e inicie via Depuração sem fio."
                ShizukuState.ACTIVE -> "Shizuku conectado e pronto!"
                else -> "Solicitando conexão / permissão..."
            }
            Toast.makeText(this, tip, Toast.LENGTH_SHORT).show()
        }

        binding.btnShizukuWhitelist.setOnClickListener {
            if (!ShizukuManager.isActive()) {
                Toast.makeText(this, "Conecte o Shizuku primeiro.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            lifecycleScope.launch {
                val res = ShizukuManager.whitelistSelf()
                Toast.makeText(
                    this@SettingsActivity,
                    if (res.isOk) "Overlay blindado na whitelist do deviceidle!" else "Falhou: ${res.output}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun setupBoostAndDiagnostics() {
        binding.switchAutoBoost.isChecked = AppPrefs.getTheme().autoBoostGlobal
        binding.switchAutoBoost.setOnCheckedChangeListener { _, checked ->
            AppPrefs.saveTheme(AppPrefs.getTheme().copy(autoBoostGlobal = checked))
        }

        binding.btnConfigKillList.setOnClickListener {
            AppPickerDialog.show(
                this,
                "Apps para encerrar no Boost",
                AppPrefs.getKillList().toSet()
            ) { chosen ->
                AppPrefs.saveKillList(chosen.map { it.packageName })
                refreshKillListLabel()
            }
        }

        binding.btnOpenPermissions.setOnClickListener {
            startActivity(Intent(this, OnboardingActivity::class.java))
        }
        binding.btnOpenA11y.setOnClickListener {
            PermissionHelper.openAccessibilitySettings(this)
        }
        binding.btnOpenLogs.setOnClickListener { showLogViewer() }
    }

    private fun refreshKillListLabel() {
        val count = AppPrefs.getKillList().size
        binding.btnConfigKillList.text = "Apps para encerrar no Boost ($count selecionados)"
    }

    private fun refreshThemeButtons() {
        val cfg = AppPrefs.getTheme()
        val accent = ThemeManager.accentColor(cfg)
        val onAccent = ThemeManager.contrastOn(accent)
        binding.settingsRoot.setBackgroundColor(ThemeManager.bgColor(cfg))

        fun styleToggle(v: TextView, selected: Boolean) {
            if (selected) {
                v.background = ThemeManager.roundedDrawable(accent, 10f, this)
                v.setTextColor(onAccent)
            } else {
                v.setBackgroundResource(R.drawable.bg_btn_outline)
                v.setTextColor(Color.WHITE)
            }
        }

        styleToggle(binding.btnStyleAmoled, !cfg.isGraphite)
        styleToggle(binding.btnStyleGraphite, cfg.isGraphite)
        styleToggle(binding.btnSideLeft, !cfg.handleOnRight)
        styleToggle(binding.btnSideRight, cfg.handleOnRight)
    }

    private fun observeShizuku() {
        lifecycleScope.launch {
            ShizukuManager.state.collect { st ->
                val color = when (st) {
                    ShizukuState.ACTIVE -> Color.parseColor("#4ADE80")
                    ShizukuState.CONNECTING, ShizukuState.NO_PERMISSION -> Color.parseColor("#FACC15")
                    else -> Color.parseColor("#F87171")
                }
                binding.txtShizukuStatusDetail.text = "Status: ${st.label}"
                binding.txtShizukuStatusDetail.setTextColor(color)
            }
        }
    }

    private fun showCrosshairDialog() {
        val cfg = AppPrefs.getTheme()
        var chosenColor = cfg.crosshairColorHex
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val v = LayoutInflater.from(this).inflate(R.layout.dialog_crosshair_settings, null)
        dialog.setContentView(v)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val rg = v.findViewById<RadioGroup>(R.id.rgCrossStyle)
        when (cfg.crosshairStyle) {
            "DOT" -> rg.check(R.id.rbCrossDot)
            "PLUS" -> rg.check(R.id.rbCrossPlus)
            "CIRCLE" -> rg.check(R.id.rbCrossCircle)
            else -> rg.check(R.id.rbCrossHybrid)
        }

        val txtSz = v.findViewById<TextView>(R.id.txtCrossSizeLabel)
        val seekSz = v.findViewById<SeekBar>(R.id.seekCrossSize).apply {
            progress = (cfg.crosshairSizeDp - 10).coerceIn(0, 40)
        }
        txtSz.text = "Tamanho: ${10 + seekSz.progress} dp"
        seekSz.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, f: Boolean) { txtSz.text = "Tamanho: ${10 + p} dp" }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val txtAl = v.findViewById<TextView>(R.id.txtCrossAlphaLabel)
        val seekAl = v.findViewById<SeekBar>(R.id.seekCrossAlpha).apply {
            progress = (cfg.crosshairOpacity - 20).coerceIn(0, 80)
        }
        txtAl.text = "Opacidade: ${20 + seekAl.progress}%"
        seekAl.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, f: Boolean) { txtAl.text = "Opacidade: ${20 + p}%" }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val row = v.findViewById<LinearLayout>(R.id.crossColorsRow)
        for (hex in ThemeManager.PRESET_COLORS) {
            row.addView(View(this).apply {
                val sz = ThemeManager.dp(this@SettingsActivity, 24f)
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                    marginEnd = ThemeManager.dp(this@SettingsActivity, 8f)
                }
                background = ThemeManager.roundedDrawable(ThemeManager.parseColorSafe(hex), 12f, this@SettingsActivity)
                setOnClickListener {
                    chosenColor = hex
                    Toast.makeText(this@SettingsActivity, "Cor da mira: $hex", Toast.LENGTH_SHORT).show()
                }
            })
        }

        val btnSave = v.findViewById<TextView>(R.id.btnCrossSave)
        val accent = ThemeManager.accentColor()
        btnSave.background = ThemeManager.roundedDrawable(accent, 10f, this)
        btnSave.setTextColor(ThemeManager.contrastOn(accent))
        btnSave.setOnClickListener {
            val style = when (rg.checkedRadioButtonId) {
                R.id.rbCrossDot -> "DOT"
                R.id.rbCrossPlus -> "PLUS"
                R.id.rbCrossCircle -> "CIRCLE"
                else -> "HYBRID"
            }
            AppPrefs.saveTheme(
                AppPrefs.getTheme().copy(
                    crosshairStyle = style,
                    crosshairColorHex = chosenColor,
                    crosshairSizeDp = 10 + seekSz.progress,
                    crosshairOpacity = 20 + seekAl.progress
                )
            )
            OverlayService.refreshTheme(this)
            dialog.dismiss()
        }
        dialog.show()
    }

    private fun showLogViewer() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val v = LayoutInflater.from(this).inflate(R.layout.dialog_log_viewer, null)
        dialog.setContentView(v)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val body = v.findViewById<TextView>(R.id.txtLogBody)
        body.text = AppLogger.getAllText()

        v.findViewById<View>(R.id.btnLogClear).setOnClickListener {
            AppLogger.clear()
            body.text = AppLogger.getAllText()
        }
        v.findViewById<View>(R.id.btnLogCopy).setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("VOID Turbo Logs", AppLogger.getAllText()))
            Toast.makeText(this, "Logs copiados!", Toast.LENGTH_SHORT).show()
        }
        val close = v.findViewById<TextView>(R.id.btnLogClose)
        val accent = ThemeManager.accentColor()
        close.background = ThemeManager.roundedDrawable(accent, 10f, this)
        close.setTextColor(ThemeManager.contrastOn(accent))
        close.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
