package com.voidturbo.v3.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.Sfx
import com.voidturbo.v3.core.SoundManager
import com.voidturbo.v3.core.ThemeManager
import com.voidturbo.v3.data.AppPrefs
import com.voidturbo.v3.model.CrosshairStyle
import com.voidturbo.v3.model.GameEntry
import com.voidturbo.v3.model.HudStyle
import com.voidturbo.v3.model.KillMode
import com.voidturbo.v3.model.ProfilePreset
import com.voidturbo.v3.model.RefreshMode
import com.voidturbo.v3.service.CrosshairView
import com.voidturbo.v3.shizuku.BoostEngine
import com.voidturbo.v3.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GameProfileActivity : AppCompatActivity() {
    private lateinit var game: GameEntry
    private lateinit var compileStatusTv: TextView
    private lateinit var chPreview: CrosshairView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()
        val pkg = intent.getStringExtra("pkg")
        val found = AppPrefs.getGame(pkg)
        if (found == null) {
            finish()
            return
        }
        game = found
        buildUi()
    }

    private fun save() {
        AppPrefs.upsertGame(game)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ThemeManager.BG)
        }
        root.addView(UiFactory.topBar(this, game.label, game.packageName) { finish() })

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ImageUtils.dp(this@GameProfileActivity, 18), ImageUtils.dp(this@GameProfileActivity, 12), ImageUtils.dp(this@GameProfileActivity, 18), ImageUtils.dp(this@GameProfileActivity, 18))
        }

        // Card 1: Preset e Tela
        val c1 = UiFactory.card(this)
        c1.addView(UiFactory.sectionTitle(this, "PERFIL E TAXA DE ATUALIZAÇÃO (SEGURA)"))
        c1.addView(UiFactory.pillSelector(
            this,
            listOf(
                ProfilePreset.COOL to "Frio",
                ProfilePreset.BALANCED to "Padrão",
                ProfilePreset.COMPETITIVE to "Competitivo",
                ProfilePreset.CUSTOM to "Custom"
            ),
            game.profile.preset
        ) { preset ->
            game.profile.applyPreset(preset)
            save()
            buildUi()
        })
        c1.addView(UiFactory.sectionTitle(this, "TAXA DO PAINEL").apply {
            setPadding(0, ImageUtils.dp(this@GameProfileActivity, 12), 0, ImageUtils.dp(this@GameProfileActivity, 6))
        })
        c1.addView(UiFactory.pillSelector(
            this,
            listOf(
                RefreshMode.SYSTEM to "Sistema",
                RefreshMode.HZ_60 to "60 Hz",
                RefreshMode.HZ_120 to "120 Hz (padrão)"
            ),
            game.profile.refreshMode
        ) { rm ->
            game.profile.refreshMode = rm
            game.profile.preset = ProfilePreset.CUSTOM
            save()
        })
        c1.addView(TextView(this).apply {
            text = "Somente modos nativos (60/120 Hz). Restaura automaticamente ao sair do jogo."
            setTextColor(ThemeManager.TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setPadding(0, ImageUtils.dp(this@GameProfileActivity, 6), 0, 0)
        })
        content.addView(c1)

        // Card 2: Áudio, Brilho, HUD e Limpeza
        val c2 = UiFactory.card(this)
        c2.addView(UiFactory.sectionTitle(this, "CONTROLES DA SESSÃO"))
        c2.addView(UiFactory.toggleRow(this, "Não Perturbe (DND)", "Silencia notificações durante a partida", game.profile.dndEnabled) {
            game.profile.dndEnabled = it; game.profile.preset = ProfilePreset.CUSTOM; save()
        })
        c2.addView(UiFactory.toggleRow(this, "Trava de Borda", "Bloqueia toques acidentais da palma nas laterais", game.profile.edgeTouchGuard) {
            game.profile.edgeTouchGuard = it; save()
        })
        c2.addView(UiFactory.toggleRow(this, "Travar Brilho ao Abrir", "Define um brilho fixo confortável", game.profile.lockBrightness) {
            game.profile.lockBrightness = it; save()
        })
        c2.addView(UiFactory.sliderRow(this, "Brilho do Perfil", 15, 95, game.profile.brightnessPct, "%") {
            game.profile.brightnessPct = it; save()
        })
        c2.addView(UiFactory.toggleRow(this, "Ajustar Volume de Mídia", "Aplica volume automático ao iniciar", game.profile.adjustMediaVolume) {
            game.profile.adjustMediaVolume = it; save()
        })
        c2.addView(UiFactory.sliderRow(this, "Volume de Mídia", 0, 100, game.profile.mediaVolumePct, "%") {
            game.profile.mediaVolumePct = it; save()
        })
        c2.addView(UiFactory.sectionTitle(this, "ESTILO DO HUD").apply {
            setPadding(0, ImageUtils.dp(this@GameProfileActivity, 10), 0, ImageUtils.dp(this@GameProfileActivity, 6))
        })
        c2.addView(UiFactory.pillSelector(this, HudStyle.values().map { it to it.label }, game.profile.hudStyle) {
            game.profile.hudStyle = it; save()
        })
        c2.addView(UiFactory.sectionTitle(this, "OTIMIZAÇÃO AO JOGAR").apply {
            setPadding(0, ImageUtils.dp(this@GameProfileActivity, 10), 0, ImageUtils.dp(this@GameProfileActivity, 6))
        })
        c2.addView(UiFactory.pillSelector(this, KillMode.values().map { it to it.label }, game.profile.killMode) {
            game.profile.killMode = it; save()
        })
        content.addView(c2)

        // Card 3: Mira com preview ao vivo
        val c3 = UiFactory.card(this)
        c3.addView(UiFactory.sectionTitle(this, "MIRA TÁTICA (PREVIEW AO VIVO)"))
        val previewBox = FrameLayout(this).apply {
            background = ThemeManager.roundRect(0xFF06080B.toInt(), ImageUtils.dpF(this@GameProfileActivity, 12f), ThemeManager.BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ImageUtils.dp(this@GameProfileActivity, 92)).apply {
                bottomMargin = ImageUtils.dp(this@GameProfileActivity, 8)
            }
        }
        chPreview = CrosshairView(this)
        previewBox.addView(chPreview, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        chPreview.update(game.profile.crosshair)
        c3.addView(previewBox)

        c3.addView(UiFactory.toggleRow(this, "Ativar Mira neste Jogo", "Você também pode ajustar ao vivo segurando 'Mira' na barra lateral", game.profile.crosshair.enabled) {
            game.profile.crosshair.enabled = it
            chPreview.update(game.profile.crosshair)
            save()
        })
        c3.addView(UiFactory.pillSelector(this, CrosshairStyle.values().map { it to it.label }, game.profile.crosshair.style) {
            game.profile.crosshair.style = it
            game.profile.crosshair.enabled = true
            chPreview.update(game.profile.crosshair)
            save()
        })
        c3.addView(UiFactory.sliderRow(this, "Tamanho", 6, 48, game.profile.crosshair.sizeDp, "dp") {
            game.profile.crosshair.sizeDp = it; chPreview.update(game.profile.crosshair); save()
        })
        c3.addView(UiFactory.sliderRow(this, "Espessura", 1, 6, game.profile.crosshair.thicknessDp, "dp") {
            game.profile.crosshair.thicknessDp = it; chPreview.update(game.profile.crosshair); save()
        })
        c3.addView(UiFactory.sliderRow(this, "Abertura Central", 0, 16, game.profile.crosshair.gapDp, "dp") {
            game.profile.crosshair.gapDp = it; chPreview.update(game.profile.crosshair); save()
        })
        content.addView(c3)

        // Card 4: Compilação ART & Ações
        val c4 = UiFactory.card(this)
        c4.addView(UiFactory.sectionTitle(this, "COMPILAÇÃO ART (SHIZUKU)"))
        compileStatusTv = TextView(this).apply {
            text = "Status atual: ${game.profile.compileStatus}"
            setTextColor(ThemeManager.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, 0, 0, ImageUtils.dp(this@GameProfileActivity, 10))
        }
        c4.addView(compileStatusTv)

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(UiFactory.actionBtn(this, "VER STATUS") {
            if (!ShizukuManager.isReady()) return@actionBtn toast("Ative o Shizuku primeiro")
            lifecycleScope.launch(Dispatchers.IO) {
                val st = BoostEngine.readCompileStatus(game.packageName)
                game.profile.compileStatus = st
                save()
                withContext(Dispatchers.Main) { compileStatusTv.text = "Status atual: $st" }
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = ImageUtils.dp(this@GameProfileActivity, 6) }
        })
        btnRow.addView(UiFactory.actionBtn(this, "COMPILAR SPEED", primary = true) {
            if (!ShizukuManager.isReady()) return@actionBtn toast("Ative o Shizuku primeiro")
            compileStatusTv.text = "Compilando... aguarde alguns segundos"
            lifecycleScope.launch(Dispatchers.IO) {
                val res = BoostEngine.compileSpeed(game.packageName)
                game.profile.compileStatus = res.second
                save()
                withContext(Dispatchers.Main) {
                    compileStatusTv.text = "Status atual: ${res.second}"
                    SoundManager.play(if (res.first) Sfx.COMPLETE else Sfx.TOGGLE_OFF)
                    toast(res.second)
                }
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = ImageUtils.dp(this@GameProfileActivity, 6) }
        })
        c4.addView(btnRow)

        val extraRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, ImageUtils.dp(this@GameProfileActivity, 10), 0, 0)
        }
        extraRow.addView(UiFactory.actionBtn(this, "VER GRÁFICOS DESTE JOGO") {
            startActivity(Intent(this, SessionHistoryActivity::class.java).putExtra("pkg", game.packageName))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = ImageUtils.dp(this@GameProfileActivity, 6) }
        })
        extraRow.addView(UiFactory.actionBtn(this, "REMOVER DA BIBLIOTECA") {
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Remover ${game.label}?")
                .setMessage("O app continuará instalado no celular; só será removido do VOID Turbo.")
                .setPositiveButton("Remover") { _, _ ->
                    AppPrefs.removeGame(game.packageName)
                    finish()
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }.apply {
            setTextColor(ThemeManager.DANGER)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = ImageUtils.dp(this@GameProfileActivity, 6) }
        })
        c4.addView(extraRow)
        content.addView(c4)

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).let { c ->
            c.hide(WindowInsetsCompat.Type.systemBars())
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
