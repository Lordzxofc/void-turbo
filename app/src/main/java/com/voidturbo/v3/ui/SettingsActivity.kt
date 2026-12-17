package com.voidturbo.v3.ui

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.voidturbo.v3.core.HapticManager
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.PermissionHelper
import com.voidturbo.v3.core.Sfx
import com.voidturbo.v3.core.SoundManager
import com.voidturbo.v3.core.ThemeManager
import com.voidturbo.v3.data.AppLogger
import com.voidturbo.v3.data.AppPrefs
import com.voidturbo.v3.data.BackupManager
import com.voidturbo.v3.model.AccentTheme
import com.voidturbo.v3.model.HudStyle
import com.voidturbo.v3.model.RefreshMode
import com.voidturbo.v3.model.SidebarSide
import com.voidturbo.v3.shizuku.DisplaySafetyController
import com.voidturbo.v3.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : AppCompatActivity() {

    private enum class Tab(val label: String) {
        GENERAL("Geral"),
        DISPLAY("Tela & Calor"),
        HUD("HUD & Barra"),
        AUDIO("Som & Visual"),
        SYSTEM("Log & Backup")
    }

    private var activeTab = Tab.GENERAL
    private lateinit var bodyContainer: LinearLayout
    private val tabViews = mutableMapOf<Tab, TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()
        buildShell()
        renderTab(Tab.GENERAL)
    }

    private fun saveSettings(mut: (com.voidturbo.v3.model.AppSettings) -> Unit) {
        val s = AppPrefs.getSettings()
        mut(s)
        AppPrefs.saveSettings(s)
    }

    private fun buildShell() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ThemeManager.BG)
        }
        root.addView(UiFactory.topBar(this, "Configurações", "VOID Turbo V3.0.0") { finish() })

        val split = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            setPadding(ImageUtils.dp(this@SettingsActivity, 14), ImageUtils.dp(this@SettingsActivity, 10), ImageUtils.dp(this@SettingsActivity, 14), ImageUtils.dp(this@SettingsActivity, 10))
        }

        // Abas à esquerda
        val tabCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(this@SettingsActivity, 165), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                rightMargin = ImageUtils.dp(this@SettingsActivity, 12)
            }
        }
        Tab.values().forEach { tab ->
            val tv = TextView(this).apply {
                text = tab.label
                typeface = Typeface.DEFAULT_BOLD
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setPadding(ImageUtils.dp(this@SettingsActivity, 14), ImageUtils.dp(this@SettingsActivity, 12), ImageUtils.dp(this@SettingsActivity, 12), ImageUtils.dp(this@SettingsActivity, 12))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = ImageUtils.dp(this@SettingsActivity, 6)
                }
                setOnClickListener {
                    HapticManager.tick(this@SettingsActivity)
                    SoundManager.play(Sfx.CLICK)
                    renderTab(tab)
                }
            }
            tabViews[tab] = tv
            tabCol.addView(tv)
        }
        split.addView(tabCol)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        bodyContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(bodyContainer)
        split.addView(scroll)

        root.addView(split)
        setContentView(root)
    }

    private fun renderTab(tab: Tab) {
        activeTab = tab
        val accent = ThemeManager.accent()
        tabViews.forEach { (t, tv) ->
            val sel = t == tab
            tv.background = ThemeManager.roundRect(
                if (sel) ThemeManager.withAlpha(accent, 38) else ThemeManager.CARD,
                ImageUtils.dpF(this, 12f),
                if (sel) accent else ThemeManager.BORDER,
                1
            )
            tv.setTextColor(if (sel) accent else ThemeManager.TEXT_SECONDARY)
        }

        bodyContainer.removeAllViews()
        val s = AppPrefs.getSettings()
        when (tab) {
            Tab.GENERAL -> buildGeneral(s)
            Tab.DISPLAY -> buildDisplay(s)
            Tab.HUD -> buildHud(s)
            Tab.AUDIO -> buildAudio(s)
            Tab.SYSTEM -> buildSystem()
        }
    }

    private fun buildGeneral(s: com.voidturbo.v3.model.AppSettings) {
        val c1 = UiFactory.card(this)
        c1.addView(UiFactory.sectionTitle(this, "STATUS & PERMISSÕES"))
        c1.addView(statusActionRow("Shizuku", ShizukuManager.statusLabel(), ShizukuManager.isReady()) {
            ShizukuManager.requestPermissionOrBind()
        })
        c1.addView(statusActionRow("Sobreposição", if (PermissionHelper.canDrawOverlays(this)) "OK" else "Ativar", PermissionHelper.canDrawOverlays(this)) {
            PermissionHelper.openOverlaySettings(this)
        })
        c1.addView(statusActionRow("Não Perturbe (DND)", if (PermissionHelper.hasDndAccess(this)) "OK" else "Liberar", PermissionHelper.hasDndAccess(this)) {
            PermissionHelper.openDndSettings(this)
        })
        c1.addView(statusActionRow("Alterar Brilho", if (PermissionHelper.canWriteSettings(this)) "OK" else "Liberar", PermissionHelper.canWriteSettings(this)) {
            PermissionHelper.openWriteSettings(this)
        })
        c1.addView(statusActionRow("Acessibilidade (Auto-HUD)", if (PermissionHelper.isAccessibilityEnabled(this)) "Ativo" else "Ativar", PermissionHelper.isAccessibilityEnabled(this)) {
            PermissionHelper.openAccessibilitySettings(this)
        })
        bodyContainer.addView(c1)

        val c2 = UiFactory.card(this)
        c2.addView(UiFactory.sectionTitle(this, "COMPORTAMENTO"))
        c2.addView(UiFactory.toggleRow(this, "Detectar jogos automaticamente", "Abre HUD e aplica perfil ao iniciar um jogo da biblioteca", s.autoDetectGames) {
            saveSettings { st -> st.autoDetectGames = it }
        })
        c2.addView(UiFactory.sliderRow(this, "Lembrete de pausa (0 = off)", 0, 180, s.breakReminderMin, " min") {
            saveSettings { st -> st.breakReminderMin = it }
        })
        bodyContainer.addView(c2)

        // Dock
        val c3 = UiFactory.card(this)
        c3.addView(UiFactory.sectionTitle(this, "DOCK DA BARRA LATERAL (ATÉ 6 APPS)"))
        val dockRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        AppPrefs.getDockApps().forEach { pkg ->
            dockRow.addView(DockAppAdapter.buildMiniIcon(this, pkg) {
                val cur = AppPrefs.getDockApps().filterNot { it == pkg }
                AppPrefs.saveDockApps(cur)
                renderTab(Tab.GENERAL)
            })
        }
        dockRow.addView(UiFactory.actionBtn(this, "+ APP") {
            AppPickerDialog.show(this, "Adicionar ao Dock", AppPrefs.getDockApps().toSet()) { item ->
                val cur = AppPrefs.getDockApps()
                cur.add(item.packageName)
                AppPrefs.saveDockApps(cur)
                renderTab(Tab.GENERAL)
            }
        })
        c3.addView(dockRow)
        c3.addView(TextView(this).apply {
            text = "Toque em um ícone para removê-lo do Dock."
            setTextColor(ThemeManager.TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            setPadding(0, ImageUtils.dp(this@SettingsActivity, 6), 0, 0)
        })
        bodyContainer.addView(c3)

        // Protegidos
        val c4 = UiFactory.card(this)
        c4.addView(UiFactory.sectionTitle(this, "APPS PROTEGIDOS (NUNCA FECHADOS NO BOOST)"))
        val protText = TextView(this).apply {
            text = AppPrefs.getProtectedApps().joinToString(", ") { ImageUtils.loadAppLabel(this@SettingsActivity, it) }
            setTextColor(ThemeManager.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, 0, 0, ImageUtils.dp(this@SettingsActivity, 8))
        }
        c4.addView(protText)
        c4.addView(UiFactory.actionBtn(this, "+ PROTEGER APP") {
            AppPickerDialog.show(this, "Proteger app do Boost", AppPrefs.getProtectedApps()) { item ->
                val cur = AppPrefs.getProtectedApps()
                cur.add(item.packageName)
                AppPrefs.saveProtectedApps(cur)
                renderTab(Tab.GENERAL)
            }
        })
        bodyContainer.addView(c4)
    }

    private fun buildDisplay(s: com.voidturbo.v3.model.AppSettings) {
        val c1 = UiFactory.card(this)
        c1.addView(UiFactory.sectionTitle(this, "120 HZ SEGURO & RESTAURAÇÃO"))
        c1.addView(TextView(this).apply {
            text = "Usa apenas modos nativos (60/120 Hz) via Shizuku, salva backup antes e NUNCA desativa PowerKeeper/Joyose nem altera resolução."
            setTextColor(ThemeManager.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, 0, 0, ImageUtils.dp(this@SettingsActivity, 8))
        })
        c1.addView(UiFactory.pillSelector(this, RefreshMode.values().map { it to it.label }, s.defaultRefreshMode) { rm ->
            saveSettings { st -> st.defaultRefreshMode = rm }
        })
        c1.addView(UiFactory.toggleRow(this, "Restaurar Hz ao sair do jogo", "Reverte automaticamente para a configuração do sistema", s.autoRestoreRefreshOnExit) {
            saveSettings { st -> st.autoRestoreRefreshOnExit = it }
        })
        c1.addView(UiFactory.actionBtn(this, "RESTAURAR TELA AGORA", primary = true) {
            lifecycleScope.launch(Dispatchers.IO) {
                val ok = DisplaySafetyController.restoreRefreshRate()
                DisplaySafetyController.setDnd(this@SettingsActivity, false)
                withContext(Dispatchers.Main) {
                    SoundManager.play(Sfx.COMPLETE)
                    toast(if (ok) "Tela restaurada para o original!" else "Nenhum ajuste pendente")
                }
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ImageUtils.dp(this@SettingsActivity, 8)
            }
        })
        bodyContainer.addView(c1)

        val c2 = UiFactory.card(this)
        c2.addView(UiFactory.sectionTitle(this, "PROTEÇÃO TÉRMICA"))
        c2.addView(UiFactory.sliderRow(this, "Limite de alerta térmico", 38, 46, s.thermalAlertC.toInt(), "°C") {
            saveSettings { st -> st.thermalAlertC = it.toFloat() }
        })
        c2.addView(UiFactory.toggleRow(this, "Aviso sonoro ao esquentar", "Toca alerta suave se passar do limite", s.thermalSoundAlert) {
            saveSettings { st -> st.thermalSoundAlert = it }
        })
        c2.addView(UiFactory.toggleRow(this, "Reduzir brilho automaticamente", "Diminui um pouco o brilho se estiver quente demais", s.thermalAutoDim) {
            saveSettings { st -> st.thermalAutoDim = it }
        })
        bodyContainer.addView(c2)
    }

    private fun buildHud(s: com.voidturbo.v3.model.AppSettings) {
        val c1 = UiFactory.card(this)
        c1.addView(UiFactory.sectionTitle(this, "HUD FLUTUANTE"))
        c1.addView(UiFactory.pillSelector(this, HudStyle.values().map { it to it.label }, s.hudStyle) { hs ->
            saveSettings { st -> st.hudStyle = hs }
        })
        c1.addView(UiFactory.toggleRow(this, "Mostrar FPS", null, s.hudShowFps) { saveSettings { st -> st.hudShowFps = it } })
        c1.addView(UiFactory.toggleRow(this, "Mostrar frametime (ms)", null, s.hudShowFrameMs) { saveSettings { st -> st.hudShowFrameMs = it } })
        c1.addView(UiFactory.toggleRow(this, "Mostrar temperatura (°C)", null, s.hudShowTemp) { saveSettings { st -> st.hudShowTemp = it } })
        c1.addView(UiFactory.toggleRow(this, "Mostrar RAM (%)", null, s.hudShowRam) { saveSettings { st -> st.hudShowRam = it } })
        c1.addView(UiFactory.toggleRow(this, "Mostrar Hz atual", null, s.hudShowHz) { saveSettings { st -> st.hudShowHz = it } })
        c1.addView(UiFactory.toggleRow(this, "Mostrar Bateria", null, s.hudShowBattery) { saveSettings { st -> st.hudShowBattery = it } })
        c1.addView(UiFactory.toggleRow(this, "Mostrar Relógio", null, s.hudShowClock) { saveSettings { st -> st.hudShowClock = it } })
        c1.addView(UiFactory.toggleRow(this, "Proteção anti-burn-in (pixel shift)", "Desloca 1–2 px a cada 3 minutos na tela AMOLED", s.hudPixelShift) { saveSettings { st -> st.hudPixelShift = it } })
        c1.addView(UiFactory.sliderRow(this, "Opacidade do fundo", 25, 95, s.hudOpacityPct, "%") { saveSettings { st -> st.hudOpacityPct = it } })
        c1.addView(UiFactory.sliderRow(this, "Escala do HUD", 75, 130, s.hudScalePct, "%") { saveSettings { st -> st.hudScalePct = it } })
        c1.addView(UiFactory.sliderRow(this, "Intervalo de atualização", 500, 2000, s.hudIntervalMs, " ms") { saveSettings { st -> st.hudIntervalMs = it } })
        bodyContainer.addView(c1)

        val c2 = UiFactory.card(this)
        c2.addView(UiFactory.sectionTitle(this, "BARRA LATERAL"))
        c2.addView(UiFactory.pillSelector(this, SidebarSide.values().map { it to it.label }, s.sidebarSide) { side ->
            saveSettings { st -> st.sidebarSide = side }
        })
        c2.addView(UiFactory.sliderRow(this, "Opacidade da alça em repouso", 12, 85, s.handleOpacityPct, "%") { saveSettings { st -> st.handleOpacityPct = it } })
        c2.addView(UiFactory.sliderRow(this, "Auto-recolher painel (0 = manual)", 0, 30, s.autoCloseSidebarSec, "s") { saveSettings { st -> st.autoCloseSidebarSec = it } })
        bodyContainer.addView(c2)
    }

    private fun buildAudio(s: com.voidturbo.v3.model.AppSettings) {
        val c1 = UiFactory.card(this)
        c1.addView(UiFactory.sectionTitle(this, "SONS DO GAMETURBO"))
        c1.addView(UiFactory.toggleRow(this, "Efeitos sonoros", "Sons curtos ao abrir barra, ativar modo, otimizar e iniciar jogo", s.soundEnabled) {
            saveSettings { st -> st.soundEnabled = it }
        })
        c1.addView(UiFactory.sliderRow(this, "Volume dos efeitos", 0, 100, s.soundVolumePct, "%") {
            saveSettings { st -> st.soundVolumePct = it }
        })
        val sfxRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, ImageUtils.dp(this@SettingsActivity, 8), 0, 0)
        }
        listOf("Launch" to Sfx.LAUNCH, "Boost" to Sfx.BOOST, "Painel" to Sfx.PANEL_OPEN, "Alerta" to Sfx.ALERT_THERMAL).forEachIndexed { idx, (lbl, sfx) ->
            sfxRow.addView(UiFactory.actionBtn(this, lbl) {
                SoundManager.play(sfx, forcePreview = true)
            }.apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) leftMargin = ImageUtils.dp(this@SettingsActivity, 6)
                }
            })
        }
        c1.addView(sfxRow)
        bodyContainer.addView(c1)

        val c2 = UiFactory.card(this)
        c2.addView(UiFactory.sectionTitle(this, "VISUAL & ANIMAÇÕES"))
        c2.addView(UiFactory.pillSelector(this, AccentTheme.values().map { it to it.label }, s.accentTheme) { t ->
            saveSettings { st -> st.accentTheme = t }
            renderTab(Tab.AUDIO)
        })
        c2.addView(UiFactory.toggleRow(this, "Animação 'VOID ENGAGED' ao jogar", "Sequência visual rápida antes de abrir o jogo", s.launchAnimationEnabled) {
            saveSettings { st -> st.launchAnimationEnabled = it }
        })
        c2.addView(UiFactory.toggleRow(this, "Ícones monocromáticos na lista", "Visual minimalista preto e branco nos jogos não selecionados", s.monochromeIcons) {
            saveSettings { st -> st.monochromeIcons = it }
        })
        c2.addView(UiFactory.toggleRow(this, "Reduzir animações", "Desativa transições para máxima leveza", s.reduceAnimations) {
            saveSettings { st -> st.reduceAnimations = it }
        })
        c2.addView(UiFactory.toggleRow(this, "Vibração tátil (Haptics)", "Retorno curto ao tocar em botões", s.hapticsEnabled) {
            saveSettings { st -> st.hapticsEnabled = it }
        })
        bodyContainer.addView(c2)
    }

    private fun buildSystem() {
        val c1 = UiFactory.card(this)
        c1.addView(UiFactory.sectionTitle(this, "DIAGNÓSTICO E LOG DE CRASH"))
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnRow.addView(UiFactory.actionBtn(this, "COPIAR ÚLTIMO ERRO", primary = true) {
            copyToClipboard("VOID Erro", AppLogger.getLastError())
            toast("Último erro copiado!")
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = ImageUtils.dp(this@SettingsActivity, 6) }
        })
        btnRow.addView(UiFactory.actionBtn(this, "COPIAR TUDO") {
            copyToClipboard("VOID Log", AppLogger.getAllText())
            toast("Log completo copiado!")
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = ImageUtils.dp(this@SettingsActivity, 6) }
        })
        btnRow.addView(UiFactory.actionBtn(this, "LIMPAR") {
            AppLogger.clear()
            renderTab(Tab.SYSTEM)
        })
        c1.addView(btnRow)
        c1.addView(TextView(this).apply {
            text = AppLogger.getAllText()
            typeface = Typeface.MONOSPACE
            setTextColor(ThemeManager.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            setPadding(0, ImageUtils.dp(this@SettingsActivity, 10), 0, 0)
        })
        bodyContainer.addView(c1)

        val c2 = UiFactory.card(this)
        c2.addView(UiFactory.sectionTitle(this, "BACKUP DE PERFIS & BIBLIOTECA (JSON)"))
        val bRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bRow.addView(UiFactory.actionBtn(this, "COPIAR BACKUP JSON") {
            copyToClipboard("VOID Backup", BackupManager.exportPrettyJson())
            SoundManager.play(Sfx.COMPLETE)
            toast("Backup JSON copiado!")
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = ImageUtils.dp(this@SettingsActivity, 6) }
        })
        bRow.addView(UiFactory.actionBtn(this, "IMPORTAR JSON") {
            val edit = EditText(this).apply {
                hint = "Cole o JSON do backup aqui"
                setTextColor(ThemeManager.TEXT_PRIMARY)
                setHintTextColor(ThemeManager.TEXT_MUTED)
                minLines = 4
            }
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Importar Backup")
                .setView(edit)
                .setPositiveButton("Importar") { _, _ ->
                    BackupManager.importJson(edit.text.toString())
                        .onSuccess { count -> toast("Backup restaurado ($count jogos)!") }
                        .onFailure { toast("JSON inválido: ${it.message}") }
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = ImageUtils.dp(this@SettingsActivity, 6) }
        })
        c2.addView(bRow)
        bodyContainer.addView(c2)
    }

    private fun statusActionRow(label: String, status: String, ok: Boolean, onClick: () -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ImageUtils.dp(this@SettingsActivity, 6), 0, ImageUtils.dp(this@SettingsActivity, 6))
        }
        row.addView(TextView(this).apply {
            text = label
            setTextColor(ThemeManager.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val badge = TextView(this).apply {
            text = status
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTextColor(if (ok) ThemeManager.OK else ThemeManager.WARN)
            setPadding(ImageUtils.dp(this@SettingsActivity, 10), ImageUtils.dp(this@SettingsActivity, 6), ImageUtils.dp(this@SettingsActivity, 10), ImageUtils.dp(this@SettingsActivity, 6))
            background = ThemeManager.roundRect(ThemeManager.SURFACE, ImageUtils.dpF(this@SettingsActivity, 10f), if (ok) ThemeManager.OK else ThemeManager.WARN, 1)
            setOnClickListener {
                HapticManager.tick(this@SettingsActivity)
                SoundManager.play(Sfx.CLICK)
                onClick()
            }
        }
        row.addView(badge)
        return row
    }

    private fun copyToClipboard(label: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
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
