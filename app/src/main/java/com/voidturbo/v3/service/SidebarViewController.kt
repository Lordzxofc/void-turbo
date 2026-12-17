package com.voidturbo.v3.service

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.voidturbo.v3.R
import com.voidturbo.v3.core.HapticManager
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.Sfx
import com.voidturbo.v3.core.SoundManager
import com.voidturbo.v3.core.ThemeManager
import com.voidturbo.v3.data.AppPrefs
import com.voidturbo.v3.model.AccentTheme
import com.voidturbo.v3.model.CrosshairConfig
import com.voidturbo.v3.model.CrosshairStyle
import com.voidturbo.v3.model.GameProfile
import com.voidturbo.v3.model.HudStyle
import com.voidturbo.v3.model.ProfilePreset
import com.voidturbo.v3.model.RefreshMode
import com.voidturbo.v3.model.SidebarSide
import com.voidturbo.v3.model.SystemSnapshot

/**
 * Painel lateral translúcido construído apenas com Views nativas do Android
 * para evitar crashes de tema Material/MIUI dentro de um Service.
 */
class SidebarViewController(
    private val context: Context,
    private val callbacks: Callbacks
) {
    interface Callbacks {
        fun onCloseRequested()
        fun onPresetSelected(preset: ProfilePreset)
        fun onBoostClicked()
        fun onToggleCrosshair()
        fun onCrosshairChanged(cfg: CrosshairConfig)
        fun onToggleDnd()
        fun onScreenshotClicked()
        fun onToggleTouchGuard()
        fun onRestoreDisplay()
        fun onCycleHudStyle()
        fun onHudStyleSelected(style: HudStyle)
        fun onRefreshModeSelected(mode: RefreshMode)
        fun onBrightnessChanged(pct: Int)
        fun onVolumeChanged(pct: Int)
        fun onDockAppClicked(pkg: String)
        fun onOpenSettingsClicked()
        fun onToggleSound()
        fun onAccentChanged(theme: AccentTheme)
        fun onHandleMoved(yFraction: Float)
        fun onOpenPanel()
    }

    private enum class Page { MAIN, CROSSHAIR, QUICK_CFG }

    // --- ALÇA (HANDLE) ---
    val handleContainer = FrameLayout(context)
    private val handlePill = View(context)
    private var handleStartRawY = 0f
    private var handleDragged = false

    // --- PAINEL (OVERLAY FLUTUANTE) ---
    val overlayRoot = FrameLayout(context)
    private val scrim = View(context)
    private val panelCard = LinearLayout(context)
    private val mainPage = LinearLayout(context)
    private val crosshairPage = LinearLayout(context)
    private val quickCfgPage = LinearLayout(context)
    private var currentPage = Page.MAIN

    // Elementos dinâmicos da página principal
    private val gameTitleTv = TextView(context)
    private val timerTv = TextView(context)
    private val fpsPill = TextView(context)
    private val tempPill = TextView(context)
    private val ramPill = TextView(context)
    private val hzPill = TextView(context)
    private val feedbackTv = TextView(context)

    private val presetViews = mutableMapOf<ProfilePreset, TextView>()
    private val tileBg = mutableMapOf<String, GradientDrawable>()
    private val tileIcon = mutableMapOf<String, ImageView>()
    private val tileLabel = mutableMapOf<String, TextView>()

    private val brightnessSeek = SeekBar(context)
    private val brightnessValTv = TextView(context)
    private val volumeSeek = SeekBar(context)
    private val volumeValTv = TextView(context)
    private val dockRow = LinearLayout(context)

    // Elementos do submenu de Mira
    private val chStyleViews = mutableMapOf<CrosshairStyle, TextView>()
    private val chColorViews = mutableMapOf<Int, View>()
    private val chSizeSeek = SeekBar(context)
    private val chThickSeek = SeekBar(context)
    private val chGapSeek = SeekBar(context)
    private val chAlphaSeek = SeekBar(context)
    private var currentCh = CrosshairConfig()
    private var currentRefreshMode = RefreshMode.HZ_120

    // Elementos de Config Rápida
    private val qHudViews = mutableMapOf<HudStyle, TextView>()
    private val qHzViews = mutableMapOf<RefreshMode, TextView>()
    private val qSoundBtn = TextView(context)
    private val qAccentViews = mutableMapOf<AccentTheme, View>()

    private var isAnimating = false

    init {
        buildHandle()
        buildOverlayPanel()
    }

    private fun buildHandle() {
        val w = ImageUtils.dp(context, 28) // Área invisível larga para facilitar toque no dedo
        val h = ImageUtils.dp(context, 92)
        handleContainer.layoutParams = FrameLayout.LayoutParams(w, h)

        val pillLp = FrameLayout.LayoutParams(ImageUtils.dp(context, 5), ImageUtils.dp(context, 56)).apply {
            gravity = Gravity.CENTER
        }
        handlePill.background = ThemeManager.roundRect(ThemeManager.accent(), ImageUtils.dpF(context, 4f))
        handlePill.alpha = AppPrefs.getSettings().handleOpacityPct / 100f
        handleContainer.addView(handlePill, pillLp)

        handleContainer.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    handleStartRawY = ev.rawY
                    handleDragged = false
                    handlePill.animate().alpha(0.95f).scaleX(1.35f).setDuration(90L).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (kotlin.math.abs(ev.rawY - handleStartRawY) > ImageUtils.dp(context, 14)) {
                        handleDragged = true
                        val screenH = context.resources.displayMetrics.heightPixels.coerceAtLeast(1)
                        val frac = (ev.rawY / screenH).coerceIn(0.12f, 0.84f)
                        callbacks.onHandleMoved(frac)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handlePill.animate()
                        .alpha(AppPrefs.getSettings().handleOpacityPct / 100f)
                        .scaleX(1f)
                        .setDuration(180L)
                        .start()
                    if (!handleDragged) {
                        HapticManager.tick(context)
                        callbacks.onOpenPanel()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun buildOverlayPanel() {
        scrim.setBackgroundColor(Color.argb(120, 0, 0, 0))
        scrim.setOnClickListener {
            HapticManager.tick(context)
            callbacks.onCloseRequested()
        }
        overlayRoot.addView(
            scrim,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        val panelW = ImageUtils.dp(context, 296)
        panelCard.orientation = LinearLayout.VERTICAL
        val pad = ImageUtils.dp(context, 14)
        panelCard.setPadding(pad, ImageUtils.dp(context, 12), pad, ImageUtils.dp(context, 12))
        panelCard.background = ThemeManager.roundRect(
            fill = 0xE8090C12.toInt(),
            radiusPx = ImageUtils.dpF(context, 22f),
            strokeColor = ThemeManager.withAlpha(ThemeManager.accent(), 90),
            strokePx = ImageUtils.dp(context, 1)
        )
        panelCard.elevation = ImageUtils.dpF(context, 12f)
        // Impede clique no cartão de fechar o overlay pelo scrim.
        panelCard.isClickable = true
        panelCard.isFocusable = true
        panelCard.isFocusableInTouchMode = true
        panelCard.setOnKeyListener { _, keyCode, event ->
            if (keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP) {
                callbacks.onCloseRequested()
                true
            } else false
        }

        buildMainPage()
        buildCrosshairPage()
        buildQuickCfgPage()

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val stack = FrameLayout(context)
        stack.addView(mainPage)
        stack.addView(crosshairPage)
        stack.addView(quickCfgPage)
        crosshairPage.visibility = View.GONE
        quickCfgPage.visibility = View.GONE
        scroll.addView(stack)
        panelCard.addView(
            scroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        // Rodapé de feedback rápido
        feedbackTv.setTextColor(ThemeManager.accent())
        feedbackTv.typeface = Typeface.MONOSPACE
        feedbackTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        feedbackTv.gravity = Gravity.CENTER
        feedbackTv.setPadding(0, ImageUtils.dp(context, 6), 0, 0)
        feedbackTv.text = "VOID Turbo V3 pronto"
        panelCard.addView(feedbackTv)

        val side = AppPrefs.getSettings().sidebarSide
        val margin = ImageUtils.dp(context, 12)
        val lp = FrameLayout.LayoutParams(panelW, FrameLayout.LayoutParams.MATCH_PARENT).apply {
            gravity = if (side == SidebarSide.RIGHT) Gravity.END else Gravity.START
            topMargin = margin
            bottomMargin = margin
            leftMargin = margin
            rightMargin = margin
        }
        overlayRoot.addView(panelCard, lp)
    }

    private fun buildMainPage() {
        mainPage.orientation = LinearLayout.VERTICAL

        // Cabeçalho
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        gameTitleTv.text = "VOID Turbo"
        gameTitleTv.setTextColor(ThemeManager.TEXT_PRIMARY)
        gameTitleTv.typeface = Typeface.DEFAULT_BOLD
        gameTitleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        gameTitleTv.maxLines = 1
        timerTv.text = "SESSÃO 00:00"
        timerTv.typeface = Typeface.MONOSPACE
        timerTv.setTextColor(ThemeManager.TEXT_SECONDARY)
        timerTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        titleCol.addView(gameTitleTv)
        titleCol.addView(timerTv)

        val closeBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_close)
            imageTintList = ColorStateList.valueOf(ThemeManager.TEXT_SECONDARY)
            val p = ImageUtils.dp(context, 6)
            setPadding(p, p, p, p)
            background = ThemeManager.roundRect(ThemeManager.CARD_ELEVATED, ImageUtils.dpF(context, 12f))
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(context, 30), ImageUtils.dp(context, 30))
            setOnClickListener {
                HapticManager.tick(context)
                callbacks.onCloseRequested()
            }
        }
        header.addView(titleCol)
        header.addView(closeBtn)
        mainPage.addView(header)

        // Pílulas de telemetria
        val pillsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, ImageUtils.dp(context, 10), 0, ImageUtils.dp(context, 8))
        }
        listOf(fpsPill, tempPill, ramPill, hzPill).forEachIndexed { idx, tv ->
            tv.typeface = Typeface.MONOSPACE
            tv.setTextColor(ThemeManager.TEXT_PRIMARY)
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            tv.gravity = Gravity.CENTER
            tv.setPadding(ImageUtils.dp(context, 4), ImageUtils.dp(context, 6), ImageUtils.dp(context, 4), ImageUtils.dp(context, 6))
            tv.background = ThemeManager.roundRect(ThemeManager.SURFACE, ImageUtils.dpF(context, 10f), ThemeManager.BORDER, 1)
            tv.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) leftMargin = ImageUtils.dp(context, 4)
            }
            pillsRow.addView(tv)
        }
        fpsPill.text = "-- FPS"
        tempPill.text = "--°C"
        ramPill.text = "RAM --%"
        hzPill.text = "--Hz"
        mainPage.addView(pillsRow)

        // Seletor segmentado de perfis
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = ThemeManager.roundRect(ThemeManager.SURFACE, ImageUtils.dpF(context, 12f), ThemeManager.BORDER, 1)
            setPadding(ImageUtils.dp(context, 3), ImageUtils.dp(context, 3), ImageUtils.dp(context, 3), ImageUtils.dp(context, 3))
        }
        listOf(ProfilePreset.COOL, ProfilePreset.BALANCED, ProfilePreset.COMPETITIVE).forEach { p ->
            val tv = TextView(context).apply {
                text = when (p) {
                    ProfilePreset.COOL -> "Frio"
                    ProfilePreset.BALANCED -> "Padrão"
                    else -> "Comp."
                }
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, ImageUtils.dp(context, 7), 0, ImageUtils.dp(context, 7))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    HapticManager.tick(context)
                    SoundManager.play(Sfx.CLICK)
                    callbacks.onPresetSelected(p)
                }
            }
            presetViews[p] = tv
            presetRow.addView(tv)
        }
        mainPage.addView(presetRow)

        // Grade 2x4 de atalhos
        val grid = GridLayout(context).apply {
            columnCount = 4
            rowCount = 2
            setPadding(0, ImageUtils.dp(context, 10), 0, ImageUtils.dp(context, 6))
        }
        addTile(grid, "boost", R.drawable.ic_bolt, "Otimizar", { callbacks.onBoostClicked() })
        addTile(grid, "mira", R.drawable.ic_crosshair, "Mira", { callbacks.onToggleCrosshair() }) {
            HapticManager.heavy(context)
            SoundManager.play(Sfx.CLICK)
            switchPage(Page.CROSSHAIR)
            true
        }
        addTile(grid, "dnd", R.drawable.ic_dnd, "DND", { callbacks.onToggleDnd() })
        addTile(grid, "shot", R.drawable.ic_camera, "Print", { callbacks.onScreenshotClicked() })
        addTile(grid, "guard", R.drawable.ic_shield, "Borda", { callbacks.onToggleTouchGuard() })
        addTile(grid, "restore", R.drawable.ic_restore, "Tela Orig.", { callbacks.onRestoreDisplay() })
        addTile(grid, "hud", R.drawable.ic_chart, "HUD", { callbacks.onCycleHudStyle() })
        addTile(grid, "cfg", R.drawable.ic_sliders, "Ajustes", { switchPage(Page.QUICK_CFG) })
        mainPage.addView(grid)

        // Sliders compactos de Brilho e Volume
        mainPage.addView(buildSliderRow(R.drawable.ic_sun, "Brilho", brightnessSeek, brightnessValTv) { pct ->
            callbacks.onBrightnessChanged(pct)
        })
        mainPage.addView(buildSliderRow(R.drawable.ic_volume, "Volume", volumeSeek, volumeValTv) { pct ->
            callbacks.onVolumeChanged(pct)
        })

        // Dica discreta
        val tip = TextView(context).apply {
            text = "Segure em 'Mira' para ajustar forma e posição"
            setTextColor(ThemeManager.TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            gravity = Gravity.CENTER
            setPadding(0, ImageUtils.dp(context, 4), 0, ImageUtils.dp(context, 6))
        }
        mainPage.addView(tip)

        // Dock de apps rápidos
        dockRow.orientation = LinearLayout.HORIZONTAL
        dockRow.gravity = Gravity.CENTER
        dockRow.setPadding(0, ImageUtils.dp(context, 2), 0, ImageUtils.dp(context, 2))
        mainPage.addView(dockRow)
    }

    private fun addTile(
        grid: GridLayout,
        key: String,
        iconRes: Int,
        label: String,
        onClick: () -> Unit,
        onLongClick: (() -> Boolean)? = null
    ) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(ImageUtils.dp(context, 4), ImageUtils.dp(context, 9), ImageUtils.dp(context, 4), ImageUtils.dp(context, 9))
        }
        val bg = ThemeManager.roundRect(ThemeManager.CARD, ImageUtils.dpF(context, 12f), ThemeManager.BORDER, 1)
        box.background = bg

        val iv = ImageView(context).apply {
            setImageResource(iconRes)
            imageTintList = ColorStateList.valueOf(ThemeManager.TEXT_PRIMARY)
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(context, 20), ImageUtils.dp(context, 20))
        }
        val tv = TextView(context).apply {
            text = label
            setTextColor(ThemeManager.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            maxLines = 1
            gravity = Gravity.CENTER
            setPadding(0, ImageUtils.dp(context, 4), 0, 0)
        }
        box.addView(iv)
        box.addView(tv)

        box.setOnClickListener {
            HapticManager.tick(context)
            box.animate().scaleX(0.92f).scaleY(0.92f).setDuration(70L).withEndAction {
                box.animate().scaleX(1f).scaleY(1f).setDuration(100L).start()
            }.start()
            onClick()
        }
        if (onLongClick != null) box.setOnLongClickListener { onLongClick() }

        val lp = GridLayout.LayoutParams().apply {
            width = 0
            columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            val m = ImageUtils.dp(context, 3)
            setMargins(m, m, m, m)
        }
        grid.addView(box, lp)
        tileBg[key] = bg
        tileIcon[key] = iv
        tileLabel[key] = tv
    }

    private fun buildSliderRow(
        iconRes: Int,
        title: String,
        seek: SeekBar,
        valTv: TextView,
        onChange: (Int) -> Unit
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ImageUtils.dp(context, 6), ImageUtils.dp(context, 4), ImageUtils.dp(context, 6), ImageUtils.dp(context, 4))
            background = ThemeManager.roundRect(ThemeManager.SURFACE, ImageUtils.dpF(context, 12f), ThemeManager.BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ImageUtils.dp(context, 5)
            }
        }
        val iv = ImageView(context).apply {
            setImageResource(iconRes)
            imageTintList = ColorStateList.valueOf(ThemeManager.TEXT_SECONDARY)
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(context, 18), ImageUtils.dp(context, 18)).apply {
                leftMargin = ImageUtils.dp(context, 4)
            }
        }
        seek.max = 100
        seek.progressTintList = ColorStateList.valueOf(ThemeManager.accent())
        seek.thumbTintList = ColorStateList.valueOf(ThemeManager.accent())
        seek.contentDescription = title
        seek.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        valTv.typeface = Typeface.MONOSPACE
        valTv.setTextColor(ThemeManager.TEXT_PRIMARY)
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        valTv.gravity = Gravity.END
        valTv.layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(context, 38), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            rightMargin = ImageUtils.dp(context, 4)
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, progress: Int, fromUser: Boolean) {
                valTv.text = "$progress%"
                if (fromUser) onChange(progress)
            }
            override fun onStartTrackingTouch(s: SeekBar?) = Unit
            override fun onStopTrackingTouch(s: SeekBar?) = Unit
        })
        row.addView(iv)
        row.addView(seek)
        row.addView(valTv)
        return row
    }

    private fun buildCrosshairPage() {
        crosshairPage.orientation = LinearLayout.VERTICAL
        crosshairPage.addView(buildSubHeader("Ajuste de Mira") { switchPage(Page.MAIN) })

        // Estilo
        crosshairPage.addView(sectionLabel("ESTILO"))
        val styleRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        CrosshairStyle.values().forEach { st ->
            val tv = TextView(context).apply {
                text = st.label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                setPadding(ImageUtils.dp(context, 4), ImageUtils.dp(context, 7), ImageUtils.dp(context, 4), ImageUtils.dp(context, 7))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(2, 0, 2, 0)
                }
                setOnClickListener {
                    HapticManager.tick(context)
                    SoundManager.play(Sfx.CLICK)
                    currentCh.style = st
                    currentCh.enabled = true
                    pushCh()
                }
            }
            chStyleViews[st] = tv
            styleRow.addView(tv)
        }
        crosshairPage.addView(styleRow)

        // Cor
        crosshairPage.addView(sectionLabel("COR"))
        val colors = listOf(0xFF00E5FF.toInt(), 0xFF22C55E.toInt(), 0xFFFF3B5C.toInt(), 0xFFFFD600.toInt(), 0xFFFFFFFF.toInt())
        val colorRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, ImageUtils.dp(context, 4), 0, ImageUtils.dp(context, 6))
        }
        colors.forEach { c ->
            val v = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(context, 28), ImageUtils.dp(context, 28)).apply {
                    setMargins(ImageUtils.dp(context, 7), 0, ImageUtils.dp(context, 7), 0)
                }
                setOnClickListener {
                    HapticManager.tick(context)
                    SoundManager.play(Sfx.CLICK)
                    currentCh.color = c
                    currentCh.enabled = true
                    pushCh()
                }
            }
            chColorViews[c] = v
            colorRow.addView(v)
        }
        crosshairPage.addView(colorRow)

        // Sliders
        crosshairPage.addView(miniSlider("Tamanho", chSizeSeek, 42) { currentCh.sizeDp = it + 6; currentCh.enabled = true; pushCh() })
        crosshairPage.addView(miniSlider("Espessura", chThickSeek, 5) { currentCh.thicknessDp = it + 1; currentCh.enabled = true; pushCh() })
        crosshairPage.addView(miniSlider("Abertura", chGapSeek, 16) { currentCh.gapDp = it; currentCh.enabled = true; pushCh() })
        crosshairPage.addView(miniSlider("Opacidade", chAlphaSeek, 80) { currentCh.opacityPct = it + 20; currentCh.enabled = true; pushCh() })

        // Ajuste X / Y
        crosshairPage.addView(sectionLabel("POSIÇÃO FINA (X / Y)"))
        val nudgeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, ImageUtils.dp(context, 4), 0, 0)
        }
        listOf(
            "←" to { currentCh.offsetX = (currentCh.offsetX - 2).coerceIn(-120, 120) },
            "↑" to { currentCh.offsetY = (currentCh.offsetY - 2).coerceIn(-120, 120) },
            "Centro" to { currentCh.offsetX = 0; currentCh.offsetY = 0 },
            "↓" to { currentCh.offsetY = (currentCh.offsetY + 2).coerceIn(-120, 120) },
            "→" to { currentCh.offsetX = (currentCh.offsetX + 2).coerceIn(-120, 120) }
        ).forEach { (txt, action) ->
            val btn = TextView(context).apply {
                text = txt
                setTextColor(ThemeManager.TEXT_PRIMARY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                gravity = Gravity.CENTER
                background = ThemeManager.roundRect(ThemeManager.CARD_ELEVATED, ImageUtils.dpF(context, 10f), ThemeManager.BORDER, 1)
                setPadding(ImageUtils.dp(context, 10), ImageUtils.dp(context, 7), ImageUtils.dp(context, 10), ImageUtils.dp(context, 7))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(ImageUtils.dp(context, 3), 0, ImageUtils.dp(context, 3), 0)
                }
                setOnClickListener {
                    HapticManager.tick(context)
                    action()
                    currentCh.enabled = true
                    pushCh()
                }
            }
            nudgeRow.addView(btn)
        }
        crosshairPage.addView(nudgeRow)
    }

    private fun buildQuickCfgPage() {
        quickCfgPage.orientation = LinearLayout.VERTICAL
        quickCfgPage.addView(buildSubHeader("Ajustes Rápidos") { switchPage(Page.MAIN) })

        quickCfgPage.addView(sectionLabel("ESTILO DO HUD"))
        val hudRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        HudStyle.values().forEach { hs ->
            val tv = TextView(context).apply {
                text = hs.label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(0, ImageUtils.dp(context, 8), 0, ImageUtils.dp(context, 8))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(3, 0, 3, 0)
                }
                setOnClickListener {
                    HapticManager.tick(context)
                    SoundManager.play(Sfx.CLICK)
                    callbacks.onHudStyleSelected(hs)
                    refreshQuickCfg()
                }
            }
            qHudViews[hs] = tv
            hudRow.addView(tv)
        }
        quickCfgPage.addView(hudRow)

        quickCfgPage.addView(sectionLabel("TAXA DE ATUALIZAÇÃO (SEGURA)"))
        val hzRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        RefreshMode.values().forEach { rm ->
            val tv = TextView(context).apply {
                text = rm.label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(0, ImageUtils.dp(context, 8), 0, ImageUtils.dp(context, 8))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(3, 0, 3, 0)
                }
                setOnClickListener {
                    HapticManager.tick(context)
                    SoundManager.play(Sfx.CLICK)
                    currentRefreshMode = rm
                    callbacks.onRefreshModeSelected(rm)
                    refreshQuickCfg()
                }
            }
            qHzViews[rm] = tv
            hzRow.addView(tv)
        }
        quickCfgPage.addView(hzRow)

        quickCfgPage.addView(sectionLabel("SONS & COR DO TEMA"))
        qSoundBtn.gravity = Gravity.CENTER
        qSoundBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        qSoundBtn.typeface = Typeface.DEFAULT_BOLD
        qSoundBtn.setPadding(0, ImageUtils.dp(context, 9), 0, ImageUtils.dp(context, 9))
        qSoundBtn.setOnClickListener {
            HapticManager.tick(context)
            callbacks.onToggleSound()
            refreshQuickCfg()
        }
        quickCfgPage.addView(qSoundBtn)

        val accentRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, ImageUtils.dp(context, 10), 0, ImageUtils.dp(context, 10))
        }
        AccentTheme.values().forEach { t ->
            val v = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(context, 32), ImageUtils.dp(context, 32)).apply {
                    setMargins(ImageUtils.dp(context, 8), 0, ImageUtils.dp(context, 8), 0)
                }
                setOnClickListener {
                    HapticManager.tick(context)
                    SoundManager.play(Sfx.CLICK)
                    callbacks.onAccentChanged(t)
                    refreshAccentStyles()
                    refreshQuickCfg()
                }
            }
            qAccentViews[t] = v
            accentRow.addView(v)
        }
        quickCfgPage.addView(accentRow)

        val openFullBtn = TextView(context).apply {
            text = "ABRIR CONFIGURAÇÕES COMPLETAS"
            gravity = Gravity.CENTER
            setTextColor(0xFF000000.toInt())
            typeface = Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, ImageUtils.dp(context, 11), 0, ImageUtils.dp(context, 11))
            background = ThemeManager.roundRect(ThemeManager.accent(), ImageUtils.dpF(context, 12f))
            setOnClickListener {
                HapticManager.tick(context)
                SoundManager.play(Sfx.CLICK)
                callbacks.onOpenSettingsClicked()
            }
        }
        quickCfgPage.addView(openFullBtn)
    }

    private fun buildSubHeader(title: String, onBack: () -> Unit): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, ImageUtils.dp(context, 10))
        }
        val back = ImageView(context).apply {
            setImageResource(R.drawable.ic_back)
            imageTintList = ColorStateList.valueOf(ThemeManager.TEXT_PRIMARY)
            val p = ImageUtils.dp(context, 5)
            setPadding(p, p, p, p)
            background = ThemeManager.roundRect(ThemeManager.CARD_ELEVATED, ImageUtils.dpF(context, 10f))
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(context, 30), ImageUtils.dp(context, 30))
            setOnClickListener {
                HapticManager.tick(context)
                SoundManager.play(Sfx.CLICK)
                onBack()
            }
        }
        val tv = TextView(context).apply {
            text = title
            setTextColor(ThemeManager.TEXT_PRIMARY)
            typeface = Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(ImageUtils.dp(context, 10), 0, 0, 0)
        }
        row.addView(back)
        row.addView(tv)
        return row
    }

    private fun sectionLabel(text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(ThemeManager.TEXT_MUTED)
        typeface = Typeface.MONOSPACE
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        letterSpacing = 0.08f
        setPadding(0, ImageUtils.dp(context, 8), 0, ImageUtils.dp(context, 4))
    }

    private fun miniSlider(label: String, seek: SeekBar, maxVal: Int, onChange: (Int) -> Unit): LinearLayout {
        val wrap = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val tv = TextView(context).apply {
            text = label
            setTextColor(ThemeManager.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setPadding(0, ImageUtils.dp(context, 4), 0, 0)
        }
        seek.max = maxVal
        seek.progressTintList = ColorStateList.valueOf(ThemeManager.accent())
        seek.thumbTintList = ColorStateList.valueOf(ThemeManager.accent())
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) onChange(p)
            }
            override fun onStartTrackingTouch(s: SeekBar?) = Unit
            override fun onStopTrackingTouch(s: SeekBar?) = Unit
        })
        wrap.addView(tv)
        wrap.addView(seek)
        return wrap
    }

    private fun pushCh() {
        syncCrosshairUi()
        callbacks.onCrosshairChanged(currentCh.copy())
    }

    private fun switchPage(target: Page) {
        if (currentPage == target) return
        val fromView = pageView(currentPage)
        val toView = pageView(target)
        currentPage = target
        if (target == Page.CROSSHAIR) syncCrosshairUi()
        if (target == Page.QUICK_CFG) refreshQuickCfg()

        if (AppPrefs.getSettings().reduceAnimations) {
            fromView.visibility = View.GONE
            toView.visibility = View.VISIBLE
            return
        }
        val dir = if (target == Page.MAIN) -32f else 32f
        fromView.animate().alpha(0f).setDuration(90L).withEndAction {
            fromView.visibility = View.GONE
            fromView.alpha = 1f
            toView.alpha = 0f
            toView.translationX = dir
            toView.visibility = View.VISIBLE
            toView.animate().alpha(1f).translationX(0f).setDuration(150L)
                .setInterpolator(DecelerateInterpolator()).start()
        }.start()
    }

    private fun pageView(p: Page): View = when (p) {
        Page.MAIN -> mainPage
        Page.CROSSHAIR -> crosshairPage
        Page.QUICK_CFG -> quickCfgPage
    }

    fun animateOpen() {
        if (isAnimating) return
        switchPage(Page.MAIN)
        refreshAccentStyles()
        panelCard.requestFocus()
        val settings = AppPrefs.getSettings()
        val side = settings.sidebarSide
        val lp = panelCard.layoutParams as FrameLayout.LayoutParams
        lp.gravity = if (side == SidebarSide.RIGHT) Gravity.END else Gravity.START
        panelCard.layoutParams = lp

        if (settings.reduceAnimations) {
            scrim.alpha = 1f
            panelCard.alpha = 1f
            panelCard.translationX = 0f
            return
        }
        isAnimating = true
        val startX = if (side == SidebarSide.RIGHT) 260f else -260f
        scrim.alpha = 0f
        panelCard.alpha = 0.2f
        panelCard.translationX = startX
        scrim.animate().alpha(1f).setDuration(170L).start()
        panelCard.animate().alpha(1f).translationX(0f).setDuration(210L)
            .setInterpolator(DecelerateInterpolator())
            .withEndAction { isAnimating = false }
            .start()
    }

    fun animateClose(onEnd: () -> Unit) {
        if (isAnimating) {
            onEnd()
            return
        }
        val settings = AppPrefs.getSettings()
        if (settings.reduceAnimations) {
            onEnd()
            return
        }
        isAnimating = true
        val endX = if (settings.sidebarSide == SidebarSide.RIGHT) 260f else -260f
        scrim.animate().alpha(0f).setDuration(140L).start()
        panelCard.animate().alpha(0f).translationX(endX).setDuration(150L)
            .withEndAction {
                isAnimating = false
                onEnd()
            }.start()
    }

    fun setFeedback(msg: String) {
        feedbackTv.text = msg
        feedbackTv.setTextColor(ThemeManager.accent())
    }

    fun updateState(
        gameTitle: String,
        elapsedSec: Int,
        profile: GameProfile,
        snap: SystemSnapshot,
        fps: Int,
        dndOn: Boolean,
        guardOn: Boolean,
        brightnessPct: Int,
        volumePct: Int
    ) {
        gameTitleTv.text = gameTitle
        val m = elapsedSec / 60
        val s = elapsedSec % 60
        timerTv.text = String.format("SESSÃO %02d:%02d", m, s)
        fpsPill.text = if (fps > 0) "$fps FPS" else "-- FPS"
        tempPill.text = String.format("%.1f°C", snap.tempC)
        val hot = snap.tempC >= AppPrefs.getSettings().thermalAlertC
        tempPill.setTextColor(if (hot) ThemeManager.WARN else ThemeManager.TEXT_PRIMARY)
        ramPill.text = "RAM ${snap.ramUsedPct}%"
        hzPill.text = "${snap.currentHz}Hz"

        currentCh = profile.crosshair.copy()
        currentRefreshMode = profile.refreshMode

        val accent = ThemeManager.accent()
        presetViews.forEach { (p, tv) ->
            val active = p == profile.preset
            tv.background = if (active) ThemeManager.roundRect(accent, ImageUtils.dpF(context, 9f)) else null
            tv.setTextColor(if (active) 0xFF000000.toInt() else ThemeManager.TEXT_SECONDARY)
        }

        styleTile("mira", profile.crosshair.enabled)
        styleTile("dnd", dndOn)
        styleTile("guard", guardOn)
        styleTile("hud", AppPrefs.getSettings().hudStyle != HudStyle.HIDDEN)

        brightnessSeek.progress = brightnessPct
        brightnessValTv.text = "$brightnessPct%"
        volumeSeek.progress = volumePct
        volumeValTv.text = "$volumePct%"

        rebuildDock()
    }

    private fun styleTile(key: String, active: Boolean) {
        val accent = ThemeManager.accent()
        val bg = tileBg[key] ?: return
        val iv = tileIcon[key] ?: return
        val tv = tileLabel[key] ?: return
        if (active) {
            bg.setColor(ThemeManager.withAlpha(accent, 42))
            bg.setStroke(ImageUtils.dp(context, 1), accent)
            iv.imageTintList = ColorStateList.valueOf(accent)
            tv.setTextColor(accent)
        } else {
            bg.setColor(ThemeManager.CARD)
            bg.setStroke(ImageUtils.dp(context, 1), ThemeManager.BORDER)
            iv.imageTintList = ColorStateList.valueOf(ThemeManager.TEXT_PRIMARY)
            tv.setTextColor(ThemeManager.TEXT_SECONDARY)
        }
    }

    private fun syncCrosshairUi() {
        val accent = ThemeManager.accent()
        chStyleViews.forEach { (st, tv) ->
            val act = st == currentCh.style
            tv.background = ThemeManager.roundRect(
                if (act) accent else ThemeManager.CARD,
                ImageUtils.dpF(context, 9f),
                if (act) accent else ThemeManager.BORDER,
                1
            )
            tv.setTextColor(if (act) 0xFF000000.toInt() else ThemeManager.TEXT_SECONDARY)
        }
        chColorViews.forEach { (c, v) ->
            val act = c == currentCh.color
            v.background = ThemeManager.roundRect(c, ImageUtils.dpF(context, 16f), if (act) 0xFFFFFFFF.toInt() else 0x55000000, ImageUtils.dp(context, if (act) 2 else 1))
        }
        chSizeSeek.progress = (currentCh.sizeDp - 6).coerceIn(0, 42)
        chThickSeek.progress = (currentCh.thicknessDp - 1).coerceIn(0, 5)
        chGapSeek.progress = currentCh.gapDp.coerceIn(0, 16)
        chAlphaSeek.progress = (currentCh.opacityPct - 20).coerceIn(0, 80)
    }

    private fun refreshQuickCfg() {
        val s = AppPrefs.getSettings()
        val accent = ThemeManager.accent()
        qHudViews.forEach { (hs, tv) ->
            val act = s.hudStyle == hs
            tv.background = ThemeManager.roundRect(if (act) accent else ThemeManager.CARD, ImageUtils.dpF(context, 9f), if (act) accent else ThemeManager.BORDER, 1)
            tv.setTextColor(if (act) 0xFF000000.toInt() else ThemeManager.TEXT_SECONDARY)
        }
        val activeHz = currentRefreshMode
        qHzViews.forEach { (rm, tv) ->
            val act = activeHz == rm
            tv.background = ThemeManager.roundRect(if (act) accent else ThemeManager.CARD, ImageUtils.dpF(context, 9f), if (act) accent else ThemeManager.BORDER, 1)
            tv.setTextColor(if (act) 0xFF000000.toInt() else ThemeManager.TEXT_SECONDARY)
        }
        qSoundBtn.text = if (s.soundEnabled) "SONS DO GAMETURBO: LIGADO (${s.soundVolumePct}%)" else "SONS DO GAMETURBO: DESLIGADO"
        qSoundBtn.background = ThemeManager.roundRect(if (s.soundEnabled) ThemeManager.withAlpha(accent, 42) else ThemeManager.CARD, ImageUtils.dpF(context, 10f), if (s.soundEnabled) accent else ThemeManager.BORDER, 1)
        qSoundBtn.setTextColor(if (s.soundEnabled) accent else ThemeManager.TEXT_SECONDARY)
        qAccentViews.forEach { (t, v) ->
            val act = s.accentTheme == t
            v.background = ThemeManager.roundRect(t.colorHex, ImageUtils.dpF(context, 16f), if (act) 0xFFFFFFFF.toInt() else 0, ImageUtils.dp(context, if (act) 2 else 0))
        }
    }

    private fun refreshAccentStyles() {
        val accent = ThemeManager.accent()
        handlePill.background = ThemeManager.roundRect(accent, ImageUtils.dpF(context, 4f))
        panelCard.background = ThemeManager.roundRect(0xE8090C12.toInt(), ImageUtils.dpF(context, 22f), ThemeManager.withAlpha(accent, 90), ImageUtils.dp(context, 1))
        brightnessSeek.progressTintList = ColorStateList.valueOf(accent)
        brightnessSeek.thumbTintList = ColorStateList.valueOf(accent)
        volumeSeek.progressTintList = ColorStateList.valueOf(accent)
        volumeSeek.thumbTintList = ColorStateList.valueOf(accent)
        feedbackTv.setTextColor(accent)
    }

    private fun rebuildDock() {
        dockRow.removeAllViews()
        val apps = AppPrefs.getDockApps().take(5)
        if (apps.isEmpty()) return
        apps.forEach { pkg ->
            val icon = ImageUtils.loadAppIcon(context, pkg) ?: return@forEach
            val iv = ImageView(context).apply {
                setImageDrawable(icon)
                val p = ImageUtils.dp(context, 6)
                setPadding(p, p, p, p)
                background = ThemeManager.roundRect(ThemeManager.CARD, ImageUtils.dpF(context, 12f), ThemeManager.BORDER, 1)
                layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(context, 42), ImageUtils.dp(context, 42)).apply {
                    setMargins(ImageUtils.dp(context, 4), 0, ImageUtils.dp(context, 4), 0)
                }
                setOnClickListener {
                    HapticManager.tick(context)
                    SoundManager.play(Sfx.CLICK)
                    callbacks.onDockAppClicked(pkg)
                }
            }
            dockRow.addView(iv)
        }
    }
}
