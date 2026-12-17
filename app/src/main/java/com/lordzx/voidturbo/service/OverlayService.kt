package com.lordzx.voidturbo.service

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.SwitchCompat
import androidx.core.app.NotificationCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.lordzx.voidturbo.R
import com.lordzx.voidturbo.VoidTurboApp
import com.lordzx.voidturbo.data.AppLogger
import com.lordzx.voidturbo.data.AppPrefs
import com.lordzx.voidturbo.data.ThemeManager
import com.lordzx.voidturbo.shizuku.ShizukuManager
import com.lordzx.voidturbo.system.BoostEngine
import com.lordzx.voidturbo.system.FpsReader
import com.lordzx.voidturbo.system.PermissionHelper
import com.lordzx.voidturbo.system.SessionTracker
import com.lordzx.voidturbo.system.SystemMonitor
import com.lordzx.voidturbo.ui.CrosshairView
import com.lordzx.voidturbo.ui.DockAppAdapter
import com.lordzx.voidturbo.ui.MainActivity
import com.lordzx.voidturbo.ui.SettingsActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

class OverlayService : Service() {

    companion object {
        const val ACTION_START = "com.lordzx.voidturbo.OVERLAY_START"
        const val ACTION_STOP = "com.lordzx.voidturbo.OVERLAY_STOP"
        const val ACTION_REFRESH_THEME = "com.lordzx.voidturbo.OVERLAY_REFRESH"
        const val EXTRA_GAME_PKG = "extra_game_pkg"
        const val EXTRA_GAME_LABEL = "extra_game_label"
        const val EXTRA_ENABLE_HUD = "extra_enable_hud"
        const val EXTRA_ENABLE_CROSSHAIR = "extra_enable_crosshair"
        const val EXTRA_AUTO_BOOST = "extra_auto_boost"

        private const val NOTIF_ID = 4201

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(
            context: Context,
            gamePkg: String? = null,
            gameLabel: String? = null,
            enableHud: Boolean = true,
            enableCrosshair: Boolean = false,
            autoBoost: Boolean = false
        ) {
            val intent = Intent(context, OverlayService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_GAME_PKG, gamePkg)
                putExtra(EXTRA_GAME_LABEL, gameLabel)
                putExtra(EXTRA_ENABLE_HUD, enableHud)
                putExtra(EXTRA_ENABLE_CROSSHAIR, enableCrosshair)
                putExtra(EXTRA_AUTO_BOOST, autoBoost)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(Intent(context, OverlayService::class.java).apply {
                action = ACTION_STOP
            })
        }

        fun refreshTheme(context: Context) {
            if (!isRunning) return
            context.startService(Intent(context, OverlayService::class.java).apply {
                action = ACTION_REFRESH_THEME
            })
        }
    }

    private lateinit var wm: WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var telemetryJob: Job? = null
    private var timerJob: Job? = null

    // Overlay views + attached flags (evita IllegalArgumentException em removeView)
    private var handleView: View? = null
    private var handleParams: WindowManager.LayoutParams? = null
    private var handleAttached = false

    private var scrimView: View? = null
    private var scrimAttached = false

    private var sidebarView: View? = null
    private var sidebarParams: WindowManager.LayoutParams? = null
    private var sidebarAttached = false

    private var hudView: View? = null
    private var hudParams: WindowManager.LayoutParams? = null
    private var hudAttached = false

    private var crosshairView: CrosshairView? = null
    private var crosshairParams: WindowManager.LayoutParams? = null
    private var crosshairAttached = false

    private var timerView: View? = null
    private var timerParams: WindowManager.LayoutParams? = null
    private var timerAttached = false

    private var touchLockView: View? = null
    private var touchLockAttached = false

    // Runtime state
    private var activeGamePkg: String? = null
    private var activeGameLabel: String = "Modo Jogo"
    private var latestFps: Int? = null
    private var timerSecondsLeft = 60
    private var timerRunning = false
    private var isBrightnessLocked = false
    private var isDndOn = false
    private var handleYRatio = 0.35f // mantém posição proporcional ao girar a tela

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForegroundSafe()
        isRunning = true
        AppLogger.info("Overlay", "OverlayService criado")
    }

    private fun startForegroundSafe() {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif: Notification = NotificationCompat.Builder(this, VoidTurboApp.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_void_logo)
            .setContentTitle("VOID Turbo ativo")
            .setContentText("Toque para abrir o hub ou encerre a barra lateral")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(R.drawable.ic_exit, "Encerrar", stopIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                shutdownService()
                return START_NOT_STICKY
            }
            ACTION_REFRESH_THEME -> {
                applyThemeToAll()
                return START_STICKY
            }
        }

        if (!PermissionHelper.hasOverlay(this)) {
            AppLogger.warn("Overlay", "Permissão de sobreposição ausente")
            Toast.makeText(this, "Ative 'Sobrepor a outros apps' para usar a barra lateral.", Toast.LENGTH_LONG).show()
            shutdownService()
            return START_NOT_STICKY
        }

        val pkg = intent?.getStringExtra(EXTRA_GAME_PKG)
        val label = intent?.getStringExtra(EXTRA_GAME_LABEL)
        val enableHud = intent?.getBooleanExtra(EXTRA_ENABLE_HUD, true) ?: true
        val enableCross = intent?.getBooleanExtra(EXTRA_ENABLE_CROSSHAIR, false) ?: false
        val autoBoost = intent?.getBooleanExtra(EXTRA_AUTO_BOOST, false) ?: false

        if (!pkg.isNullOrBlank()) {
            activeGamePkg = pkg
            activeGameLabel = label ?: pkg
        }

        showHandle()
        if (enableHud) showHud()
        if (enableCross) showCrosshair()
        syncSystemStates()
        startTelemetryLoop()

        if (autoBoost) {
            scope.launch {
                val report = BoostEngine.runBoost(this@OverlayService, activeGamePkg)
                SessionTracker.boostCount++
                Toast.makeText(this@OverlayService, report.message, Toast.LENGTH_SHORT).show()
            }
        }

        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Recalcula todas as posições após rotação retrato <-> paisagem
        mainHandler.postDelayed({
            runCatching {
                clampHandleToBounds()
                clampHudToBounds()
                clampTimerToBounds()
                if (crosshairAttached) {
                    crosshairView?.invalidate()
                    val (w, h) = screenSize()
                    crosshairParams?.let {
                        it.width = w
                        it.height = h
                        wm.updateViewLayout(crosshairView, it)
                    }
                }
                if (sidebarAttached) {
                    hideSidebar()
                    showSidebar()
                }
            }.onFailure {
                AppLogger.error("Overlay", "Erro ao recalcular após rotação", it)
            }
        }, 120L)
    }

    private fun screenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

    private fun syncSystemStates() {
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            isDndOn = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        }
        runCatching {
            val mode = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, 1)
            isBrightnessLocked = mode == Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        }
    }

    // ==================== HANDLE (alça translúcida na borda) ====================
    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun showHandle() {
        if (handleAttached) {
            handleView?.visibility = View.VISIBLE
            clampHandleToBounds()
            applyThemeToHandle()
            return
        }
        runCatching {
            val view = LayoutInflater.from(this).inflate(R.layout.overlay_handle, null)
            val (sw, sh) = screenSize()
            val w = ThemeManager.dp(this, 24f)
            val h = ThemeManager.dp(this, 88f)
            val cfg = AppPrefs.getTheme()

            val params = WindowManager.LayoutParams(
                w, h, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = if (cfg.handleOnRight) (sw - w).coerceAtLeast(0) else 0
                y = (sh * handleYRatio).toInt().coerceIn(ThemeManager.dp(this@OverlayService, 24f), (sh - h - ThemeManager.dp(this@OverlayService, 24f)).coerceAtLeast(24))
            }

            val slop = ViewConfiguration.get(this).scaledTouchSlop
            var downRawX = 0f
            var downRawY = 0f
            var startX = 0
            var startY = 0
            var moved = false

            view.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        startX = params.x
                        startY = params.y
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - downRawX).toInt()
                        val dy = (event.rawY - downRawY).toInt()
                        if (abs(dx) > slop || abs(dy) > slop) moved = true
                        if (moved) {
                            val (cw, ch) = screenSize()
                            params.x = (startX + dx).coerceIn(0, (cw - w).coerceAtLeast(0))
                            val margin = ThemeManager.dp(this@OverlayService, 16f)
                            params.y = (startY + dy).coerceIn(margin, (ch - h - margin).coerceAtLeast(margin))
                            handleYRatio = if (ch > 0) params.y.toFloat() / ch.toFloat() else 0.35f
                            runCatching { wm.updateViewLayout(view, params) }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            // Clique limpo: expande a barra lateral com segurança
                            mainHandler.post { showSidebar() }
                        } else {
                            // Encaixa suavemente na borda mais próxima
                            val (cw, _) = screenSize()
                            val snapRight = params.x + w / 2 >= cw / 2
                            params.x = if (snapRight) (cw - w).coerceAtLeast(0) else 0
                            runCatching { wm.updateViewLayout(view, params) }
                            val updated = AppPrefs.getTheme().copy(handleOnRight = snapRight)
                            AppPrefs.saveTheme(updated)
                        }
                        true
                    }
                    else -> false
                }
            }

            wm.addView(view, params)
            handleView = view
            handleParams = params
            handleAttached = true
            applyThemeToHandle()
        }.onFailure {
            AppLogger.error("Overlay", "Falha ao adicionar alça (handle)", it)
        }
    }

    private fun clampHandleToBounds() {
        val view = handleView ?: return
        val params = handleParams ?: return
        if (!handleAttached) return
        val (sw, sh) = screenSize()
        val cfg = AppPrefs.getTheme()
        val margin = ThemeManager.dp(this, 16f)
        params.x = if (cfg.handleOnRight) (sw - params.width).coerceAtLeast(0) else 0
        params.y = (sh * handleYRatio).toInt().coerceIn(margin, (sh - params.height - margin).coerceAtLeast(margin))
        runCatching { wm.updateViewLayout(view, params) }
            .onFailure { AppLogger.error("Overlay", "Erro clampHandle", it) }
    }

    private fun applyThemeToHandle() {
        val view = handleView ?: return
        val bar = view.findViewById<View>(R.id.handleBar) ?: return
        val cfg = AppPrefs.getTheme()
        val accent = ThemeManager.accentColor(cfg)
        bar.background = ThemeManager.roundedDrawable(
            fillColor = ThemeManager.withAlpha(accent, cfg.handleOpacity),
            radiusDp = 6f,
            context = this
        )
    }

    // ==================== SIDEBAR (Painel expandido em 3 áreas) ====================
    @SuppressLint("InflateParams")
    private fun showSidebar() {
        if (sidebarAttached) return
        runCatching {
            val cfg = AppPrefs.getTheme()
            val accent = ThemeManager.accentColor(cfg)
            val onAccent = ThemeManager.contrastOn(accent)
            val (sw, sh) = screenSize()

            // 1) Scrim clicável atrás da barra para fechar tocando fora
            val scrim = FrameLayout(this).apply {
                setBackgroundColor(Color.parseColor("#55000000"))
                setOnClickListener { hideSidebar() }
            }
            val scrimParams = WindowManager.LayoutParams(
                sw, sh, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            wm.addView(scrim, scrimParams)
            scrimView = scrim
            scrimAttached = true

            // 2) Painel principal
            val panel = LayoutInflater.from(this).inflate(R.layout.overlay_sidebar, null)
            val targetWidth = ThemeManager.dp(this, 376f).coerceAtMost((sw - ThemeManager.dp(this, 24f)).coerceAtLeast(280))
            val margin = ThemeManager.dp(this, 10f)
            val pParams = WindowManager.LayoutParams(
                targetWidth,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = (if (cfg.handleOnRight) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
                x = margin
            }

            bindSidebarUi(panel, accent, onAccent)
            wm.addView(panel, pParams)
            sidebarView = panel
            sidebarParams = pParams
            sidebarAttached = true

            // Só esconde a alça DEPOIS de confirmar que o painel foi anexado!
            handleView?.visibility = View.GONE
        }.onFailure {
            AppLogger.error("Overlay", "Erro ao expandir barra lateral", it)
            hideSidebar()
            handleView?.visibility = View.VISIBLE
            Toast.makeText(this, "Erro na barra lateral — veja Config > Log de Erros", Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideSidebar() {
        runCatching {
            if (sidebarAttached && sidebarView != null) wm.removeView(sidebarView)
        }.onFailure { AppLogger.error("Overlay", "Erro removendo sidebar", it) }
        sidebarView = null
        sidebarParams = null
        sidebarAttached = false

        runCatching {
            if (scrimAttached && scrimView != null) wm.removeView(scrimView)
        }.onFailure { AppLogger.error("Overlay", "Erro removendo scrim", it) }
        scrimView = null
        scrimAttached = false

        if (handleAttached) handleView?.visibility = View.VISIBLE
    }

    private fun bindSidebarUi(panel: View, accent: Int, onAccent: Int) {
        val cfg = AppPrefs.getTheme()
        panel.background = ThemeManager.roundedDrawable(
            fillColor = Color.parseColor("#EB090A0D"),
            radiusDp = 18f,
            context = this,
            strokeColor = ThemeManager.withAlpha(accent, 35),
            strokeWidthDp = 1f
        )

        panel.findViewById<ImageView>(R.id.imgSidebarLogo).setColorFilter(accent)
        panel.findViewById<TextView>(R.id.txtSidebarGameTitle).text =
            if (ShizukuManager.isActive()) "$activeGameLabel  •  Shizuku Ativo" else "$activeGameLabel  •  Modo Padrão"
        updateSidebarTelemetryText(panel)

        panel.findViewById<View>(R.id.btnSidebarClose).setOnClickListener { hideSidebar() }

        // Quick App Dock
        val rvDock = panel.findViewById<RecyclerView>(R.id.rvOverlayDock)
        rvDock.layoutManager = LinearLayoutManager(this)
        val dockPkgs = AppPrefs.getDockPackages().ifEmpty { defaultQuickDockApps() }
        rvDock.adapter = DockAppAdapter(this, dockPkgs) { pkg ->
            hideSidebar()
            launchQuickApp(pkg)
        }
        panel.findViewById<View>(R.id.btnOverlayEditDock).setOnClickListener {
            hideSidebar()
            startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        // Performance switches
        val swAutoBoost = panel.findViewById<SwitchCompat>(R.id.swSidebarAutoBoost)
        swAutoBoost.isChecked = cfg.autoBoostGlobal
        swAutoBoost.setOnCheckedChangeListener { _, checked ->
            AppPrefs.saveTheme(AppPrefs.getTheme().copy(autoBoostGlobal = checked))
        }

        val swHud = panel.findViewById<SwitchCompat>(R.id.swSidebarHud)
        swHud.isChecked = hudAttached
        swHud.setOnCheckedChangeListener { _, checked ->
            if (checked) showHud() else hideHud()
        }

        // Boost button
        val btnBoost = panel.findViewById<TextView>(R.id.btnSidebarBoost)
        val txtResult = panel.findViewById<TextView>(R.id.txtSidebarBoostResult)
        btnBoost.background = ThemeManager.roundedDrawable(accent, 10f, this)
        btnBoost.setTextColor(onAccent)
        btnBoost.setOnClickListener {
            btnBoost.isEnabled = false
            btnBoost.text = "OTIMIZANDO..."
            scope.launch {
                val report = BoostEngine.runBoost(this@OverlayService, activeGamePkg)
                SessionTracker.boostCount++
                if (sidebarAttached) {
                    btnBoost.isEnabled = true
                    btnBoost.text = "BOOST AGORA"
                    txtResult.text = report.message
                    txtResult.visibility = View.VISIBLE
                    updateSidebarTelemetryText(panel)
                }
            }
        }

        // Tool tiles
        styleToolTile(panel.findViewById(R.id.toolDnd), panel.findViewById(R.id.iconDnd), isDndOn, accent, onAccent)
        panel.findViewById<View>(R.id.toolDnd).setOnClickListener {
            toggleDnd()
            styleToolTile(panel.findViewById(R.id.toolDnd), panel.findViewById(R.id.iconDnd), isDndOn, accent, onAccent)
        }

        styleToolTile(panel.findViewById(R.id.toolCrosshair), panel.findViewById(R.id.iconCrosshair), crosshairAttached, accent, onAccent)
        panel.findViewById<View>(R.id.toolCrosshair).setOnClickListener {
            if (crosshairAttached) hideCrosshair() else showCrosshair()
            styleToolTile(panel.findViewById(R.id.toolCrosshair), panel.findViewById(R.id.iconCrosshair), crosshairAttached, accent, onAccent)
        }

        panel.findViewById<View>(R.id.toolTouchLock).setOnClickListener {
            hideSidebar()
            showTouchLock()
        }

        styleToolTile(panel.findViewById(R.id.toolBrightness), panel.findViewById(R.id.iconBrightness), isBrightnessLocked, accent, onAccent)
        panel.findViewById<View>(R.id.toolBrightness).setOnClickListener {
            toggleBrightnessLock()
            styleToolTile(panel.findViewById(R.id.toolBrightness), panel.findViewById(R.id.iconBrightness), isBrightnessLocked, accent, onAccent)
        }

        styleToolTile(panel.findViewById(R.id.toolTimer), panel.findViewById(R.id.iconTimer), timerAttached, accent, onAccent)
        panel.findViewById<View>(R.id.toolTimer).setOnClickListener {
            if (timerAttached) hideTimer() else showTimer()
            styleToolTile(panel.findViewById(R.id.toolTimer), panel.findViewById(R.id.iconTimer), timerAttached, accent, onAccent)
        }

        panel.findViewById<View>(R.id.toolScreenshot).setOnClickListener {
            hideSidebar()
            mainHandler.postDelayed({
                val ok = VoidAccessibilityService.takeScreenshotNow()
                if (!ok) {
                    Toast.makeText(
                        this,
                        "Ative 'VOID Turbo — Atalho de Print' em Acessibilidade (Configurações).",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }, 220L)
        }

        panel.findViewById<View>(R.id.toolSettings).setOnClickListener {
            hideSidebar()
            startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        panel.findViewById<View>(R.id.toolExit).setOnClickListener {
            shutdownService()
        }
    }

    private fun styleToolTile(tile: LinearLayout, icon: ImageView, active: Boolean, accent: Int, onAccent: Int) {
        if (active) {
            tile.background = ThemeManager.roundedDrawable(accent, 11f, this)
            icon.setColorFilter(onAccent)
            val txt = tile.getChildAt(1) as? TextView
            txt?.setTextColor(onAccent)
        } else {
            tile.background = ThemeManager.roundedDrawable(
                fillColor = Color.parseColor("#1AFFFFFF"),
                radiusDp = 11f,
                context = this,
                strokeColor = Color.parseColor("#24FFFFFF"),
                strokeWidthDp = 1f
            )
            icon.setColorFilter(Color.WHITE)
            val txt = tile.getChildAt(1) as? TextView
            txt?.setTextColor(Color.WHITE)
        }
    }

    private fun defaultQuickDockApps(): List<String> {
        val candidates = listOf(
            "com.whatsapp",
            "com.discord",
            "com.spotify.music",
            "com.google.android.youtube",
            "com.android.chrome"
        )
        return candidates.filter { pkg ->
            runCatching { packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
        }
    }

    private fun launchQuickApp(pkg: String) {
        runCatching {
            val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // Tenta janela flutuante quando suportado pelo Android/HyperOS; fallback seguro para launch normal
            val opts = ActivityOptions.makeBasic()
            runCatching {
                val m = ActivityOptions::class.java.getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
                m.invoke(opts, 5) // WINDOWING_MODE_FREEFORM
            }
            startActivity(intent, opts.toBundle())
        }.onFailure {
            AppLogger.warn("Overlay", "Falha freeform, tentando abertura normal: $pkg")
            runCatching {
                packageManager.getLaunchIntentForPackage(pkg)?.let {
                    it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(it)
                }
            }
        }
    }

    private fun toggleDnd() {
        if (!PermissionHelper.hasDnd(this)) {
            Toast.makeText(this, "Libere Não Perturbe nas permissões.", Toast.LENGTH_SHORT).show()
            PermissionHelper.openDndSettings(this)
            return
        }
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            isDndOn = !isDndOn
            nm.setInterruptionFilter(
                if (isDndOn) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                else NotificationManager.INTERRUPTION_FILTER_ALL
            )
        }.onFailure { AppLogger.error("Overlay", "Erro alternando DND", it) }
    }

    private fun toggleBrightnessLock() {
        if (!PermissionHelper.hasWriteSettings(this)) {
            Toast.makeText(this, "Libere 'Modificar configurações do sistema'.", Toast.LENGTH_SHORT).show()
            PermissionHelper.openWriteSettings(this)
            return
        }
        runCatching {
            isBrightnessLocked = !isBrightnessLocked
            Settings.System.putInt(
                contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                if (isBrightnessLocked) Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                else Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
            )
        }.onFailure { AppLogger.error("Overlay", "Erro alternando brilho", it) }
    }

    // ==================== MINI HUD FLUTUANTE ====================
    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun showHud() {
        if (hudAttached) return
        runCatching {
            val view = LayoutInflater.from(this).inflate(R.layout.overlay_hud, null)
            val cfg = AppPrefs.getTheme()
            val (sw, sh) = screenSize()
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = ThemeManager.dp(this@OverlayService, 18f)
                y = ThemeManager.dp(this@OverlayService, 12f)
            }
            view.alpha = cfg.hudOpacity / 100f

            var downX = 0f; var downY = 0f; var sx = 0; var sy = 0
            view.setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { downX = ev.rawX; downY = ev.rawY; sx = params.x; sy = params.y; true }
                    MotionEvent.ACTION_MOVE -> {
                        val (cw, ch) = screenSize()
                        params.x = (sx + (ev.rawX - downX).toInt()).coerceIn(0, (cw - 80).coerceAtLeast(0))
                        params.y = (sy + (ev.rawY - downY).toInt()).coerceIn(0, (ch - 40).coerceAtLeast(0))
                        runCatching { wm.updateViewLayout(view, params) }
                        true
                    }
                    else -> false
                }
            }

            wm.addView(view, params)
            hudView = view
            hudParams = params
            hudAttached = true
            updateHudText()
            if (sw == 0 || sh == 0) return@runCatching
        }.onFailure { AppLogger.error("Overlay", "Erro abrindo mini HUD", it) }
    }

    private fun hideHud() {
        runCatching {
            if (hudAttached && hudView != null) wm.removeView(hudView)
        }
        hudView = null
        hudParams = null
        hudAttached = false
    }

    private fun clampHudToBounds() {
        val view = hudView ?: return
        val params = hudParams ?: return
        if (!hudAttached) return
        val (sw, sh) = screenSize()
        params.x = params.x.coerceIn(0, (sw - 100).coerceAtLeast(0))
        params.y = params.y.coerceIn(0, (sh - 40).coerceAtLeast(0))
        runCatching { wm.updateViewLayout(view, params) }
    }

    // ==================== MIRA CENTRAL (não intercepta toques) ====================
    private fun showCrosshair() {
        if (crosshairAttached) return
        runCatching {
            val (sw, sh) = screenSize()
            val view = CrosshairView(this)
            val params = WindowManager.LayoutParams(
                sw, sh, overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            wm.addView(view, params)
            crosshairView = view
            crosshairParams = params
            crosshairAttached = true
        }.onFailure { AppLogger.error("Overlay", "Erro abrindo mira", it) }
    }

    private fun hideCrosshair() {
        runCatching {
            if (crosshairAttached && crosshairView != null) wm.removeView(crosshairView)
        }
        crosshairView = null
        crosshairParams = null
        crosshairAttached = false
    }

    // ==================== CRONÔMETRO DE RESPAWN ====================
    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun showTimer() {
        if (timerAttached) return
        runCatching {
            val view = LayoutInflater.from(this).inflate(R.layout.overlay_timer, null)
            val (sw, sh) = screenSize()
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (sw / 2 - ThemeManager.dp(this@OverlayService, 70f)).coerceAtLeast(10)
                y = ThemeManager.dp(this@OverlayService, 46f).coerceAtMost((sh - 100).coerceAtLeast(10))
            }

            val display = view.findViewById<TextView>(R.id.txtTimerDisplay)
            val btnToggle = view.findViewById<TextView>(R.id.btnTimerToggle)
            fun render() {
                val m = timerSecondsLeft / 60
                val s = timerSecondsLeft % 60
                display.text = String.format("%02d:%02d", m, s)
                btnToggle.text = if (timerRunning) "PAUSAR" else "INICIAR"
            }

            view.findViewById<View>(R.id.btnT30).setOnClickListener { timerSecondsLeft = 30; timerRunning = false; timerJob?.cancel(); render() }
            view.findViewById<View>(R.id.btnT60).setOnClickListener { timerSecondsLeft = 60; timerRunning = false; timerJob?.cancel(); render() }
            view.findViewById<View>(R.id.btnT90).setOnClickListener { timerSecondsLeft = 90; timerRunning = false; timerJob?.cancel(); render() }
            view.findViewById<View>(R.id.btnT180).setOnClickListener { timerSecondsLeft = 180; timerRunning = false; timerJob?.cancel(); render() }

            btnToggle.setOnClickListener {
                if (timerRunning) {
                    timerRunning = false
                    timerJob?.cancel()
                    render()
                } else {
                    if (timerSecondsLeft <= 0) timerSecondsLeft = 60
                    timerRunning = true
                    render()
                    timerJob = scope.launch {
                        while (isActive && timerRunning && timerSecondsLeft > 0) {
                            delay(1000L)
                            timerSecondsLeft--
                            render()
                        }
                        if (timerSecondsLeft == 0 && timerRunning) {
                            timerRunning = false
                            render()
                            vibrateShort()
                            Toast.makeText(this@OverlayService, "Respawn / Timer finalizado!", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            view.findViewById<View>(R.id.btnTimerClose).setOnClickListener { hideTimer() }

            var downX = 0f; var downY = 0f; var sx = 0; var sy = 0
            view.setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { downX = ev.rawX; downY = ev.rawY; sx = params.x; sy = params.y; false }
                    MotionEvent.ACTION_MOVE -> {
                        val (cw, ch) = screenSize()
                        params.x = (sx + (ev.rawX - downX).toInt()).coerceIn(0, (cw - 120).coerceAtLeast(0))
                        params.y = (sy + (ev.rawY - downY).toInt()).coerceIn(0, (ch - 80).coerceAtLeast(0))
                        runCatching { wm.updateViewLayout(view, params) }
                        true
                    }
                    else -> false
                }
            }

            render()
            wm.addView(view, params)
            timerView = view
            timerParams = params
            timerAttached = true
        }.onFailure { AppLogger.error("Overlay", "Erro abrindo timer", it) }
    }

    private fun hideTimer() {
        timerJob?.cancel()
        timerRunning = false
        runCatching {
            if (timerAttached && timerView != null) wm.removeView(timerView)
        }
        timerView = null
        timerParams = null
        timerAttached = false
    }

    private fun clampTimerToBounds() {
        val view = timerView ?: return
        val params = timerParams ?: return
        if (!timerAttached) return
        val (sw, sh) = screenSize()
        params.x = params.x.coerceIn(0, (sw - 120).coerceAtLeast(0))
        params.y = params.y.coerceIn(0, (sh - 80).coerceAtLeast(0))
        runCatching { wm.updateViewLayout(view, params) }
    }

    private fun vibrateShort() {
        runCatching {
            @Suppress("DEPRECATION")
            val vib = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(250)
            }
        }
    }

    // ==================== BLOQUEIO DE TOQUE ====================
    @SuppressLint("InflateParams", "ClickableViewAccessibility")
    private fun showTouchLock() {
        if (touchLockAttached) return
        runCatching {
            val view = LayoutInflater.from(this).inflate(R.layout.overlay_touch_lock, null)
            val chip = view.findViewById<View>(R.id.unlockChip)
            val hint = view.findViewById<TextView>(R.id.txtUnlockHint)

            val unlockRunnable = Runnable {
                vibrateShort()
                hideTouchLock()
            }
            chip.setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        hint.text = "Continuar segurando..."
                        mainHandler.postDelayed(unlockRunnable, 1500L)
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        mainHandler.removeCallbacks(unlockRunnable)
                        hint.text = "Segure 1,5s para desbloquear"
                        true
                    }
                    else -> true
                }
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            wm.addView(view, params)
            touchLockView = view
            touchLockAttached = true
        }.onFailure { AppLogger.error("Overlay", "Erro abrindo bloqueio de toque", it) }
    }

    private fun hideTouchLock() {
        runCatching {
            if (touchLockAttached && touchLockView != null) wm.removeView(touchLockView)
        }
        touchLockView = null
        touchLockAttached = false
    }

    // ==================== TELEMETRIA EM TEMPO REAL ====================
    private fun startTelemetryLoop() {
        if (telemetryJob?.isActive == true) return
        telemetryJob = scope.launch {
            while (isActive) {
                val snap = withContext(Dispatchers.IO) {
                    SystemMonitor.refreshPingIfNeeded()
                    SystemMonitor.readSnapshot(this@OverlayService)
                }
                val fps = withContext(Dispatchers.IO) {
                    FpsReader.readFps(activeGamePkg)
                }
                latestFps = fps
                SessionTracker.recordSample(snap.tempC, snap.ramFreeMb, fps)

                if (hudAttached) updateHudText(snap)
                if (sidebarAttached) sidebarView?.let { updateSidebarTelemetryText(it, snap) }
                delay(2_000L)
            }
        }
    }

    private fun updateHudText(snap: com.lordzx.voidturbo.data.TelemetrySnapshot = SystemMonitor.readSnapshot(this)) {
        val txt = hudView?.findViewById<TextView>(R.id.txtHudLine) ?: return
        val pingStr = if (snap.pingMs >= 0) "${snap.pingMs}ms" else "--ms"
        val fpsStr = latestFps?.let { "${it} FPS" } ?: if (ShizukuManager.isActive()) "-- FPS" else "STD"
        txt.text = String.format("RAM %d%% | %.1f°C | %d%% | %s | %s", snap.ramUsedPct, snap.tempC, snap.batteryPct, pingStr, fpsStr)
    }

    private fun updateSidebarTelemetryText(panel: View, snap: com.lordzx.voidturbo.data.TelemetrySnapshot = SystemMonitor.readSnapshot(this)) {
        val txt = panel.findViewById<TextView>(R.id.txtSidebarTelemetry) ?: return
        val fpsPart = latestFps?.let { " • ${it}fps" } ?: ""
        txt.text = String.format("RAM %d%% • %.1f°C%s", snap.ramUsedPct, snap.tempC, fpsPart)
    }

    private fun applyThemeToAll() {
        applyThemeToHandle()
        val cfg = AppPrefs.getTheme()
        hudView?.alpha = cfg.hudOpacity / 100f
        crosshairView?.invalidate()
        clampHandleToBounds()
    }

    private fun shutdownService() {
        AppLogger.info("Overlay", "Encerrando OverlayService")
        isRunning = false
        telemetryJob?.cancel()
        timerJob?.cancel()
        hideTouchLock()
        hideTimer()
        hideCrosshair()
        hideHud()
        hideSidebar()
        runCatching {
            if (handleAttached && handleView != null) wm.removeView(handleView)
        }
        handleView = null
        handleAttached = false
        SessionTracker.stopAndRestore(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isRunning = false
        telemetryJob?.cancel()
        timerJob?.cancel()
        scope.cancel()
        hideTouchLock()
        hideTimer()
        hideCrosshair()
        hideHud()
        hideSidebar()
        runCatching {
            if (handleAttached && handleView != null) wm.removeView(handleView)
        }
        handleAttached = false
        super.onDestroy()
    }
}
