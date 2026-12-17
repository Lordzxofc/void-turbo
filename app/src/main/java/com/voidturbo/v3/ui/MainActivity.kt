package com.voidturbo.v3.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.voidturbo.v3.R
import com.voidturbo.v3.core.HapticManager
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.PermissionHelper
import com.voidturbo.v3.core.Sfx
import com.voidturbo.v3.core.SoundManager
import com.voidturbo.v3.core.SystemMonitor
import com.voidturbo.v3.core.ThemeManager
import com.voidturbo.v3.data.AppPrefs
import com.voidturbo.v3.model.GameEntry
import com.voidturbo.v3.model.ProfilePreset
import com.voidturbo.v3.service.OverlayService
import com.voidturbo.v3.shizuku.BoostEngine
import com.voidturbo.v3.shizuku.DisplaySafetyController
import com.voidturbo.v3.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var adapter: GameListAdapter
    private var games: MutableList<GameEntry> = mutableListOf()
    private var selectedGame: GameEntry? = null

    private lateinit var batPill: TextView
    private lateinit var tempPill: TextView
    private lateinit var ramPill: TextView
    private lateinit var hzPill: TextView
    private lateinit var shizukuPill: TextView

    private lateinit var stageWrap: LinearLayout
    private lateinit var stageIconRing: FrameLayout
    private lateinit var stageIcon: ImageView
    private lateinit var stageTitle: TextView
    private lateinit var stageChips: TextView
    private lateinit var stageSession: TextView
    private lateinit var stagePresetRow: LinearLayout
    private lateinit var playBtn: TextView
    private lateinit var compileBtn: TextView
    private lateinit var emptyNotice: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val statusListener: () -> Unit = {
        handler.post {
            refreshHeader()
            // Se houve encerramento inesperado com backup de Hz ativo, restaura automaticamente ao reconectar.
            if (ShizukuManager.isReady() && DisplaySafetyController.hasPendingRefreshBackup()) {
                lifecycleScope.launch(Dispatchers.IO) {
                    DisplaySafetyController.restoreRefreshRate()
                }
            }
        }
    }

    private val headerTick = object : Runnable {
        override fun run() {
            refreshHeader()
            handler.postDelayed(this, 2500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()
        if (PermissionHelper.needsNotificationPermission()) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
        buildUi()
        ShizukuManager.addStatusListener(statusListener)
        ShizukuManager.bindServiceIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        reloadGames()
        refreshHeader()
        handler.removeCallbacks(headerTick)
        handler.post(headerTick)
    }

    override fun onPause() {
        handler.removeCallbacks(headerTick)
        super.onPause()
    }

    override fun onDestroy() {
        ShizukuManager.removeStatusListener(statusListener)
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ThemeManager.BG)
        }

        // Top Bar
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ImageUtils.dp(this@MainActivity, 18), ImageUtils.dp(this@MainActivity, 12), ImageUtils.dp(this@MainActivity, 18), ImageUtils.dp(this@MainActivity, 8))
        }
        batPill = makePill("--%")
        tempPill = makePill("--°C")
        ramPill = makePill("RAM --%")
        hzPill = makePill("--Hz")
        shizukuPill = makePill("SHIZUKU").apply {
            setOnClickListener {
                HapticManager.tick(this@MainActivity)
                SoundManager.play(Sfx.CLICK)
                ShizukuManager.requestPermissionOrBind()
                refreshHeader()
            }
        }
        top.addView(batPill)
        top.addView(tempPill)
        top.addView(ramPill)
        top.addView(hzPill)
        top.addView(shizukuPill)
        top.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        top.addView(iconBtn(R.drawable.ic_history) {
            startActivity(Intent(this, SessionHistoryActivity::class.java))
        })
        top.addView(iconBtn(R.drawable.ic_add) {
            openAddGamePicker()
        })
        top.addView(iconBtn(R.drawable.ic_settings) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        root.addView(top)

        // Conteúdo 3 colunas
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(ImageUtils.dp(this@MainActivity, 18), ImageUtils.dp(this@MainActivity, 6), ImageUtils.dp(this@MainActivity, 18), ImageUtils.dp(this@MainActivity, 14))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        // Coluna Esquerda: Biblioteca
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(this@MainActivity, 210), LinearLayout.LayoutParams.MATCH_PARENT)
        }
        left.addView(TextView(this).apply {
            text = "BIBLIOTECA"
            typeface = Typeface.MONOSPACE
            setTextColor(ThemeManager.TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            letterSpacing = 0.14f
            setPadding(ImageUtils.dp(this@MainActivity, 4), 0, 0, ImageUtils.dp(this@MainActivity, 8))
        })
        adapter = GameListAdapter { entry ->
            HapticManager.tick(this)
            SoundManager.play(Sfx.CLICK)
            selectGame(entry, animate = true)
        }
        val rv = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            this.adapter = this@MainActivity.adapter
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        left.addView(rv)
        body.addView(left)

        // Coluna Central: Palco do Jogo
        val centerCard = FrameLayout(this).apply {
            background = ThemeManager.roundRect(ThemeManager.SURFACE, ImageUtils.dpF(this@MainActivity, 20f), ThemeManager.BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                leftMargin = ImageUtils.dp(this@MainActivity, 14)
                rightMargin = ImageUtils.dp(this@MainActivity, 14)
            }
        }
        stageWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(ImageUtils.dp(this@MainActivity, 20), ImageUtils.dp(this@MainActivity, 14), ImageUtils.dp(this@MainActivity, 20), ImageUtils.dp(this@MainActivity, 14))
        }
        stageIconRing = FrameLayout(this).apply {
            val p = ImageUtils.dp(this@MainActivity, 10)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(this@MainActivity, 92), ImageUtils.dp(this@MainActivity, 92))
        }
        stageIcon = ImageView(this)
        stageIconRing.addView(stageIcon, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        stageTitle = TextView(this).apply {
            setTextColor(ThemeManager.TEXT_PRIMARY)
            typeface = Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            gravity = Gravity.CENTER
            setPadding(0, ImageUtils.dp(this@MainActivity, 10), 0, ImageUtils.dp(this@MainActivity, 4))
        }
        stageChips = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setTextColor(ThemeManager.TEXT_SECONDARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
        }
        stageSession = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            setTextColor(ThemeManager.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
            setPadding(ImageUtils.dp(this@MainActivity, 14), ImageUtils.dp(this@MainActivity, 7), ImageUtils.dp(this@MainActivity, 14), ImageUtils.dp(this@MainActivity, 7))
            background = ThemeManager.roundRect(ThemeManager.CARD, ImageUtils.dpF(this@MainActivity, 12f), ThemeManager.BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ImageUtils.dp(this@MainActivity, 10)
                bottomMargin = ImageUtils.dp(this@MainActivity, 12)
            }
        }
        stagePresetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(this@MainActivity, 270), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

        stageWrap.addView(stageIconRing)
        stageWrap.addView(stageTitle)
        stageWrap.addView(stageChips)
        stageWrap.addView(stageSession)
        stageWrap.addView(stagePresetRow)
        centerCard.addView(stageWrap, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        emptyNotice = TextView(this).apply {
            text = "Toque no + no topo para adicionar seus jogos"
            setTextColor(ThemeManager.TEXT_SECONDARY)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            visibility = View.GONE
        }
        centerCard.addView(emptyNotice, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        body.addView(centerCard)

        // Coluna Direita: Ações
        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(this@MainActivity, 200), LinearLayout.LayoutParams.MATCH_PARENT)
        }
        playBtn = TextView(this).apply {
            text = "⚡  JOGAR\nVOID TURBO ENGAGED"
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(0xFF000000.toInt())
            setPadding(ImageUtils.dp(this@MainActivity, 10), ImageUtils.dp(this@MainActivity, 18), ImageUtils.dp(this@MainActivity, 10), ImageUtils.dp(this@MainActivity, 18))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = ImageUtils.dp(this@MainActivity, 10)
            }
            setOnClickListener {
                UiFactory.pressAnim(this)
                HapticManager.heavy(this@MainActivity)
                launchSelectedGame()
            }
        }
        right.addView(playBtn)

        right.addView(sideActionBtn("PERFIL DO JOGO") {
            val g = selectedGame ?: return@sideActionBtn toast("Adicione um jogo primeiro")
            startActivity(Intent(this, GameProfileActivity::class.java).putExtra("pkg", g.packageName))
        })
        right.addView(sideActionBtn("ATIVAR BARRA LATERAL") {
            startSidebarOnly()
        })
        compileBtn = sideActionBtn("COMPILAR SPEED") {
            compileSelectedGame()
        }
        right.addView(compileBtn)

        body.addView(right)
        root.addView(body)
        setContentView(root)
    }

    private fun sideActionBtn(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        setTextColor(ThemeManager.TEXT_PRIMARY)
        setPadding(ImageUtils.dp(this@MainActivity, 8), ImageUtils.dp(this@MainActivity, 12), ImageUtils.dp(this@MainActivity, 8), ImageUtils.dp(this@MainActivity, 12))
        background = ThemeManager.roundRect(ThemeManager.CARD, ImageUtils.dpF(this@MainActivity, 12f), ThemeManager.BORDER, 1)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ImageUtils.dp(this@MainActivity, 8)
        }
        setOnClickListener {
            UiFactory.pressAnim(this)
            HapticManager.tick(this@MainActivity)
            SoundManager.play(Sfx.CLICK)
            onClick()
        }
    }

    private fun makePill(text: String): TextView = TextView(this).apply {
        this.text = text
        typeface = Typeface.MONOSPACE
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        setTextColor(ThemeManager.TEXT_PRIMARY)
        setPadding(ImageUtils.dp(this@MainActivity, 11), ImageUtils.dp(this@MainActivity, 6), ImageUtils.dp(this@MainActivity, 11), ImageUtils.dp(this@MainActivity, 6))
        background = ThemeManager.roundRect(ThemeManager.SURFACE, ImageUtils.dpF(this@MainActivity, 18f), ThemeManager.BORDER, 1)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            rightMargin = ImageUtils.dp(this@MainActivity, 7)
        }
    }

    private fun iconBtn(res: Int, onClick: () -> Unit): ImageView = ImageView(this).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(ThemeManager.TEXT_PRIMARY)
        val p = ImageUtils.dp(this@MainActivity, 8)
        setPadding(p, p, p, p)
        background = ThemeManager.roundRect(ThemeManager.SURFACE, ImageUtils.dpF(this@MainActivity, 12f), ThemeManager.BORDER, 1)
        layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(this@MainActivity, 36), ImageUtils.dp(this@MainActivity, 36)).apply {
            leftMargin = ImageUtils.dp(this@MainActivity, 7)
        }
        setOnClickListener {
            UiFactory.pressAnim(this)
            HapticManager.tick(this@MainActivity)
            SoundManager.play(Sfx.CLICK)
            onClick()
        }
    }

    private fun refreshHeader() {
        val snap = SystemMonitor.snapshot(this)
        val settings = AppPrefs.getSettings()
        val accent = ThemeManager.accent()
        batPill.text = "${if (snap.charging) "⚡ " else ""}${snap.batteryPct}%"
        tempPill.text = String.format("%.1f°C", snap.tempC)
        tempPill.setTextColor(if (snap.tempC >= settings.thermalAlertC) ThemeManager.WARN else ThemeManager.TEXT_PRIMARY)
        ramPill.text = "RAM ${snap.ramUsedPct}% (${snap.ramAvailMb} MB)"
        hzPill.text = "${snap.currentHz}Hz"

        val ready = ShizukuManager.isReady()
        shizukuPill.text = "● ${ShizukuManager.statusLabel()}"
        shizukuPill.setTextColor(if (ready) ThemeManager.OK else if (ShizukuManager.isBinderAlive()) ThemeManager.WARN else ThemeManager.TEXT_SECONDARY)
        playBtn.background = ThemeManager.roundRect(accent, ImageUtils.dpF(this, 16f))
        stageIconRing.background = ThemeManager.roundRect(ThemeManager.CARD, ImageUtils.dpF(this, 24f), accent, ImageUtils.dp(this, 2))
    }

    private fun reloadGames() {
        games = AppPrefs.getGames()
        val savedPkg = AppPrefs.getSelectedGamePkg()
        val target = games.firstOrNull { it.packageName == savedPkg } ?: games.firstOrNull()
        selectGame(target, animate = false)
    }

    private fun selectGame(entry: GameEntry?, animate: Boolean) {
        selectedGame = entry
        AppPrefs.setSelectedGamePkg(entry?.packageName)
        adapter.submit(games, entry?.packageName)

        if (entry == null) {
            stageWrap.visibility = View.GONE
            emptyNotice.visibility = View.VISIBLE
            return
        }
        stageWrap.visibility = View.VISIBLE
        emptyNotice.visibility = View.GONE

        val applyBlock = {
            stageIcon.setImageDrawable(ImageUtils.loadAppIcon(this, entry.packageName))
            ImageUtils.applyMono(stageIcon, AppPrefs.getSettings().monochromeIcons)
            stageTitle.text = entry.label
            val p = entry.profile
            val dndTxt = if (p.dndEnabled) "DND" else "Normal"
            stageChips.text = "${p.refreshMode.label}  •  $dndTxt  •  ${p.compileStatus}"

            val last = AppPrefs.getSessions().firstOrNull { it.packageName == entry.packageName }
            stageSession.text = if (last != null) {
                "Última: ${last.avgFps.toInt()} FPS méd • ${last.minFps.toInt()} low • ${"%.1f".format(last.maxTempC)}°C • ${last.durationSec / 60}m${last.durationSec % 60}s"
            } else {
                "Nenhuma sessão registrada ainda"
            }

            stagePresetRow.removeAllViews()
            stagePresetRow.addView(
                UiFactory.pillSelector(
                    context = this,
                    options = listOf(
                        ProfilePreset.COOL to "Frio",
                        ProfilePreset.BALANCED to "Padrão",
                        ProfilePreset.COMPETITIVE to "Competitivo"
                    ),
                    selected = p.preset
                ) { chosen ->
                    entry.profile.applyPreset(chosen)
                    AppPrefs.upsertGame(entry)
                    selectGame(entry, animate = false)
                },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            )
        }

        if (animate && !AppPrefs.getSettings().reduceAnimations) {
            stageWrap.animate().alpha(0f).translationY(10f).setDuration(90L).withEndAction {
                applyBlock()
                stageWrap.translationY = -8f
                stageWrap.animate().alpha(1f).translationY(0f).setDuration(150L)
                    .setInterpolator(DecelerateInterpolator()).start()
            }.start()
        } else {
            applyBlock()
        }
    }

    private fun openAddGamePicker() {
        val existing = games.map { it.packageName }.toSet()
        AppPickerDialog.show(this, "Adicionar jogo à biblioteca", existing) { picked ->
            val defaultMode = AppPrefs.getSettings().defaultRefreshMode
            val entry = GameEntry(picked.packageName, picked.label)
            entry.profile.refreshMode = defaultMode
            AppPrefs.upsertGame(entry)
            reloadGames()
            selectGame(entry, animate = true)
            toast("${picked.label} adicionado!")
        }
    }

    private fun launchSelectedGame() {
        val g = selectedGame ?: return toast("Adicione um jogo primeiro")
        if (!PermissionHelper.canDrawOverlays(this)) {
            toast("Ative 'Exibir sobre outros apps'")
            PermissionHelper.openOverlaySettings(this)
            return
        }
        val i = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_LAUNCH_GAME
            putExtra(OverlayService.EXTRA_PACKAGE, g.packageName)
        }
        startOverlaySafe(i)
    }

    private fun startSidebarOnly() {
        if (!PermissionHelper.canDrawOverlays(this)) {
            toast("Ative 'Exibir sobre outros apps'")
            PermissionHelper.openOverlaySettings(this)
            return
        }
        val i = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_START
            selectedGame?.let { putExtra(OverlayService.EXTRA_PACKAGE, it.packageName) }
        }
        startOverlaySafe(i)
        toast("Barra lateral ativada!")
    }

    private fun compileSelectedGame() {
        val g = selectedGame ?: return toast("Selecione um jogo")
        if (!ShizukuManager.isReady()) {
            ShizukuManager.requestPermissionOrBind()
            toast("Ative e autorize o Shizuku primeiro")
            return
        }
        compileBtn.text = "COMPILANDO..."
        compileBtn.isEnabled = false
        lifecycleScope.launch(Dispatchers.IO) {
            val res = BoostEngine.compileSpeed(g.packageName)
            g.profile.compileStatus = res.second
            AppPrefs.upsertGame(g)
            withContext(Dispatchers.Main) {
                compileBtn.isEnabled = true
                compileBtn.text = "COMPILAR SPEED"
                SoundManager.play(if (res.first) Sfx.COMPLETE else Sfx.TOGGLE_OFF)
                toast(res.second)
                selectGame(g, animate = false)
            }
        }
    }

    private fun startOverlaySafe(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent)
        else startService(intent)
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
