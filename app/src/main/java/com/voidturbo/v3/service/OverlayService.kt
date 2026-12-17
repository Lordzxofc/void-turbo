package com.voidturbo.v3.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.voidturbo.v3.R
import com.voidturbo.v3.core.FpsReader
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.PermissionHelper
import com.voidturbo.v3.core.Sfx
import com.voidturbo.v3.core.SoundManager
import com.voidturbo.v3.core.SystemMonitor
import com.voidturbo.v3.data.AppLogger
import com.voidturbo.v3.data.AppPrefs
import com.voidturbo.v3.data.SessionTracker
import com.voidturbo.v3.model.AccentTheme
import com.voidturbo.v3.model.CrosshairConfig
import com.voidturbo.v3.model.GameEntry
import com.voidturbo.v3.model.GameProfile
import com.voidturbo.v3.model.HudStyle
import com.voidturbo.v3.model.ProfilePreset
import com.voidturbo.v3.model.RefreshMode
import com.voidturbo.v3.model.SidebarSide
import com.voidturbo.v3.shizuku.BoostEngine
import com.voidturbo.v3.shizuku.DisplaySafetyController
import com.voidturbo.v3.shizuku.ShizukuManager
import com.voidturbo.v3.ui.MainActivity
import com.voidturbo.v3.ui.SettingsActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OverlayService : Service() {

    companion object {
        const val ACTION_START = "com.voidturbo.v3.START"
        const val ACTION_LAUNCH_GAME = "com.voidturbo.v3.LAUNCH_GAME"
        const val ACTION_SHOW_FOR_GAME = "com.voidturbo.v3.SHOW_FOR_GAME"
        const val ACTION_EXIT_GAME = "com.voidturbo.v3.EXIT_GAME"
        const val ACTION_STOP = "com.voidturbo.v3.STOP"
        const val EXTRA_PACKAGE = "extra_pkg"
        private const val NOTIF_ID = 3003
        private const val CHANNEL_ID = "void_turbo_overlay_v3"
    }

    private lateinit var wm: WindowManager
    private lateinit var themedCtx: Context
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var hudController: HudViewController? = null
    private var sidebarController: SidebarViewController? = null
    private var crosshairView: CrosshairView? = null
    private var touchGuardLeft: TouchGuardView? = null
    private var touchGuardRight: TouchGuardView? = null
    private var launchOverlay: LaunchOverlayController? = null

    private var isPanelOpen = false
    private var currentGamePkg: String? = null
    private var currentGameLabel = "VOID Turbo"
    private var currentProfile = GameProfile()
    private val sessionTracker = SessionTracker()

    private var lastThermalSoundMs = 0L
    private var breakNotified = false
    private var autoCloseRunnable: Runnable? = null

    private var hudLp: WindowManager.LayoutParams? = null
    private var handleLp: WindowManager.LayoutParams? = null

    private val tickRunnable = object : Runnable {
        override fun run() {
            updateTelemetryTick()
            val delay = AppPrefs.getSettings().hudIntervalMs.toLong().coerceIn(500L, 2500L)
            mainHandler.postDelayed(this, delay)
        }
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        themedCtx = ContextThemeWrapper(this, R.style.Theme_VoidTurbo)
        ensureChannel()
        startForegroundSafe()
        ShizukuManager.bindServiceIfNeeded()
        AppLogger.info("OverlayService iniciado")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        runCatching {
            if (!PermissionHelper.canDrawOverlays(this)) {
                AppLogger.warn("Permissão de sobreposição ausente")
                stopSelf()
                return START_NOT_STICKY
            }

            when (intent?.action ?: ACTION_START) {
                ACTION_STOP -> {
                    finishSessionAndRestore()
                    stopSelf()
                }
                ACTION_EXIT_GAME -> {
                    finishSessionAndRestore()
                }
                ACTION_LAUNCH_GAME -> {
                    val pkg = intent?.getStringExtra(EXTRA_PACKAGE)
                    if (!pkg.isNullOrBlank()) {
                        launchGameWithSequence(pkg)
                    }
                }
                ACTION_SHOW_FOR_GAME -> {
                    val pkg = intent?.getStringExtra(EXTRA_PACKAGE)
                    loadGameContext(pkg)
                    ensureOverlayViews()
                    applyGameProfileAsync(currentGamePkg, currentProfile, runBoost = false)
                }
                else -> {
                    val pkg = intent?.getStringExtra(EXTRA_PACKAGE) ?: AppPrefs.getSelectedGamePkg()
                    loadGameContext(pkg)
                    ensureOverlayViews()
                }
            }
        }.onFailure {
            AppLogger.error("Erro em OverlayService.onStartCommand", it)
        }
        return START_STICKY
    }

    private fun startForegroundSafe() {
        val openPi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPi = PendingIntent.getService(
            this, 1, Intent(this, OverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle("VOID Turbo ativo")
            .setContentText("HUD e barra lateral prontos")
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(R.drawable.ic_close, "Parar", stopPi)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun loadGameContext(pkg: String?) {
        currentGamePkg = pkg
        val entry = AppPrefs.getGame(pkg)
        if (entry != null) {
            currentGameLabel = entry.label
            currentProfile = entry.profile.copy(crosshair = entry.profile.crosshair.copy())
        } else {
            currentGameLabel = pkg?.let { ImageUtils.loadAppLabel(this, it) } ?: "VOID Turbo"
            currentProfile = GameProfile(refreshMode = AppPrefs.getSettings().defaultRefreshMode)
        }
        breakNotified = false
        if (!pkg.isNullOrBlank()) {
            sessionTracker.start(pkg, currentGameLabel, currentProfile.preset.label, currentProfile.refreshMode.label)
        }
    }

    private fun ensureOverlayViews() {
        if (hudController == null) {
            hudController = HudViewController(themedCtx)
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = ImageUtils.dp(themedCtx, 18)
                y = ImageUtils.dp(themedCtx, 10)
            }
            hudLp = lp
            safeAddView(hudController!!.root, lp)
        }

        if (crosshairView == null) {
            crosshairView = CrosshairView(themedCtx)
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            safeAddView(crosshairView!!, lp)
        }
        crosshairView?.update(currentProfile.crosshair)

        if (sidebarController == null) {
            sidebarController = SidebarViewController(themedCtx, sidebarCallbacks)
        }
        attachHandle()
        applyTouchGuard(currentProfile.edgeTouchGuard)

        mainHandler.removeCallbacks(tickRunnable)
        mainHandler.post(tickRunnable)
    }

    private fun attachHandle() {
        val sb = sidebarController ?: return
        val s = AppPrefs.getSettings()
        val screenH = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        val lp = WindowManager.LayoutParams(
            ImageUtils.dp(themedCtx, 28),
            ImageUtils.dp(themedCtx, 92),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or if (s.sidebarSide == SidebarSide.RIGHT) Gravity.END else Gravity.START
            x = 0
            y = (screenH * s.handleYFraction).toInt().coerceIn(ImageUtils.dp(themedCtx, 24), screenH - ImageUtils.dp(themedCtx, 110))
        }
        handleLp = lp
        if (sb.handleContainer.isAttachedToWindow) {
            safeUpdateView(sb.handleContainer, lp)
        } else {
            safeAddView(sb.handleContainer, lp)
        }
        sb.handleContainer.visibility = View.VISIBLE
    }

    private fun openSidebar() {
        runCatching {
            val sb = sidebarController ?: return
            if (isPanelOpen) return
            isPanelOpen = true
            sb.handleContainer.visibility = View.GONE
            refreshSidebarContent()
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            if (!sb.overlayRoot.isAttachedToWindow) {
                safeAddView(sb.overlayRoot, lp)
            }
            SoundManager.play(Sfx.PANEL_OPEN)
            sb.animateOpen()
            scheduleAutoClose()
        }.onFailure {
            isPanelOpen = false
            AppLogger.error("Falha protegida ao abrir barra lateral", it)
            sidebarController?.handleContainer?.visibility = View.VISIBLE
        }
    }

    private fun closeSidebar() {
        runCatching {
            val sb = sidebarController ?: return
            if (!isPanelOpen) return
            autoCloseRunnable?.let { mainHandler.removeCallbacks(it) }
            SoundManager.play(Sfx.PANEL_CLOSE)
            sb.animateClose {
                isPanelOpen = false
                safeRemoveView(sb.overlayRoot)
                sb.handleContainer.visibility = View.VISIBLE
            }
        }.onFailure {
            isPanelOpen = false
            AppLogger.error("Falha protegida ao fechar barra lateral", it)
        }
    }

    private fun scheduleAutoClose() {
        autoCloseRunnable?.let { mainHandler.removeCallbacks(it) }
        val sec = AppPrefs.getSettings().autoCloseSidebarSec
        if (sec > 0) {
            val r = Runnable { if (isPanelOpen) closeSidebar() }
            autoCloseRunnable = r
            mainHandler.postDelayed(r, sec * 1000L)
        }
    }

    private fun applyTouchGuard(enable: Boolean) {
        if (!enable) {
            touchGuardLeft?.let { safeRemoveView(it) }
            touchGuardRight?.let { safeRemoveView(it) }
            touchGuardLeft = null
            touchGuardRight = null
            return
        }
        val stripW = ImageUtils.dp(themedCtx, 14)
        if (touchGuardLeft == null) {
            val v = TouchGuardView(themedCtx)
            val lp = WindowManager.LayoutParams(
                stripW,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.START }
            if (safeAddView(v, lp)) touchGuardLeft = v
        }
        if (touchGuardRight == null) {
            val v = TouchGuardView(themedCtx)
            val lp = WindowManager.LayoutParams(
                stripW,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.END
                y = ImageUtils.dp(themedCtx, 16)
            }
            if (safeAddView(v, lp)) touchGuardRight = v
        }
    }

    private fun launchGameWithSequence(pkg: String) {
        loadGameContext(pkg)
        ensureOverlayViews()
        val settings = AppPrefs.getSettings()
        if (!settings.launchAnimationEnabled || settings.reduceAnimations) {
            SoundManager.play(Sfx.LAUNCH)
            applyGameProfileAsync(pkg, currentProfile, runBoost = true)
            openApp(pkg)
            return
        }

        val lo = LaunchOverlayController(themedCtx)
        launchOverlay = lo
        lo.prepare(pkg, currentGameLabel, currentProfile.preset.label)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        safeAddView(lo.root, lp)
        lo.animateIn()
        SoundManager.play(Sfx.LAUNCH)

        scope.launch {
            withContext(Dispatchers.Main) { lo.setStep("Preparando perfil & DND...", 25) }
            if (currentProfile.dndEnabled) DisplaySafetyController.setDnd(this@OverlayService, true)
            if (currentProfile.lockBrightness) DisplaySafetyController.applyBrightness(this@OverlayService, currentProfile.brightnessPct)
            if (currentProfile.adjustMediaVolume) DisplaySafetyController.applyMediaVolume(this@OverlayService, currentProfile.mediaVolumePct)

            withContext(Dispatchers.Main) { lo.setStep("Otimizando memória segura...", 55) }
            val boost = BoostEngine.boost(this@OverlayService, pkg, currentProfile.killMode)

            withContext(Dispatchers.Main) { lo.setStep("Configurando ${currentProfile.refreshMode.label}...", 80) }
            DisplaySafetyController.applyRefreshMode(currentProfile.refreshMode)

            withContext(Dispatchers.Main) {
                lo.setStep("Pronto! (+${boost.freedMb} MB livres)", 100)
                mainHandler.postDelayed({
                    openApp(pkg)
                    lo.animateOut {
                        safeRemoveView(lo.root)
                        launchOverlay = null
                    }
                }, 420L)
            }
        }
    }

    private fun applyGameProfileAsync(pkg: String?, profile: GameProfile, runBoost: Boolean) {
        scope.launch {
            if (profile.dndEnabled) DisplaySafetyController.setDnd(this@OverlayService, true)
            if (profile.lockBrightness) DisplaySafetyController.applyBrightness(this@OverlayService, profile.brightnessPct)
            if (profile.adjustMediaVolume) DisplaySafetyController.applyMediaVolume(this@OverlayService, profile.mediaVolumePct)
            if (runBoost) BoostEngine.boost(this@OverlayService, pkg, profile.killMode)
            DisplaySafetyController.applyRefreshMode(profile.refreshMode)
        }
    }

    private fun openApp(pkg: String) {
        runCatching {
            val launch = packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                startActivity(launch)
            }
        }.onFailure {
            AppLogger.error("Não foi possível abrir $pkg", it)
        }
    }

    private fun saveCurrentProfile() {
        val pkg = currentGamePkg ?: return
        val existing = AppPrefs.getGame(pkg)
        if (existing != null) {
            existing.profile = currentProfile.copy(crosshair = currentProfile.crosshair.copy())
            AppPrefs.upsertGame(existing)
        }
    }

    private fun refreshSidebarContent(fps: Int = 0) {
        val sb = sidebarController ?: return
        val snap = SystemMonitor.snapshot(this)
        sb.updateState(
            gameTitle = currentGameLabel,
            elapsedSec = sessionTracker.elapsedSec(),
            profile = currentProfile,
            snap = snap,
            fps = fps,
            dndOn = DisplaySafetyController.isDndActive(this),
            guardOn = currentProfile.edgeTouchGuard,
            brightnessPct = DisplaySafetyController.readBrightnessPct(this),
            volumePct = DisplaySafetyController.readMediaVolumePct(this)
        )
    }

    private fun updateTelemetryTick() {
        scope.launch {
            val snap = SystemMonitor.snapshot(this@OverlayService)
            val fpsRes = FpsReader.read(currentGamePkg)
            sessionTracker.sample(fpsRes.fps, snap.tempC, snap.ramUsedPct)

            val settings = AppPrefs.getSettings()
            if (snap.tempC >= settings.thermalAlertC) {
                val now = System.currentTimeMillis()
                if (now - lastThermalSoundMs > 120_000L) {
                    lastThermalSoundMs = now
                    if (settings.thermalSoundAlert) SoundManager.play(Sfx.ALERT_THERMAL)
                    if (settings.thermalAutoDim) {
                        val cur = DisplaySafetyController.readBrightnessPct(this@OverlayService)
                        if (cur > 55) DisplaySafetyController.applyBrightness(this@OverlayService, cur - 10)
                    }
                    withContext(Dispatchers.Main) {
                        sidebarController?.setFeedback("Alerta térmico: ${"%.1f".format(snap.tempC)}°C")
                    }
                }
            }

            if (settings.breakReminderMin > 0 && !breakNotified && sessionTracker.elapsedSec() >= settings.breakReminderMin * 60) {
                breakNotified = true
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@OverlayService, "VOID Turbo: ${settings.breakReminderMin} min de sessão — hora de respirar!", Toast.LENGTH_LONG).show()
                }
            }

            withContext(Dispatchers.Main) {
                hudController?.update(settings, currentProfile.hudStyle, snap, fpsRes.fps, fpsRes.frameMs)
                if (isPanelOpen) refreshSidebarContent(fpsRes.fps)
            }
        }
    }

    private fun finishSessionAndRestore() {
        sessionTracker.finishAndSave()
        if (AppPrefs.getSettings().autoRestoreRefreshOnExit) {
            scope.launch {
                DisplaySafetyController.restoreRefreshRate()
            }
        }
        DisplaySafetyController.setDnd(this, false)
    }

    private val sidebarCallbacks = object : SidebarViewController.Callbacks {
        override fun onCloseRequested() = closeSidebar()

        override fun onPresetSelected(preset: ProfilePreset) {
            currentProfile.applyPreset(preset)
            saveCurrentProfile()
            applyGameProfileAsync(currentGamePkg, currentProfile, runBoost = false)
            sidebarController?.setFeedback("Perfil: ${preset.label}")
            refreshSidebarContent()
        }

        override fun onBoostClicked() {
            SoundManager.play(Sfx.BOOST)
            sidebarController?.setFeedback("Otimizando memória...")
            scope.launch {
                val res = BoostEngine.boost(this@OverlayService, currentGamePkg, currentProfile.killMode)
                withContext(Dispatchers.Main) {
                    sidebarController?.setFeedback("+${res.freedMb} MB livres (${res.killedCount} apps)")
                    refreshSidebarContent()
                }
            }
        }

        override fun onToggleCrosshair() {
            currentProfile.crosshair.enabled = !currentProfile.crosshair.enabled
            SoundManager.play(if (currentProfile.crosshair.enabled) Sfx.TOGGLE_ON else Sfx.TOGGLE_OFF)
            crosshairView?.update(currentProfile.crosshair)
            saveCurrentProfile()
            sidebarController?.setFeedback(if (currentProfile.crosshair.enabled) "Mira ativada" else "Mira oculta")
            refreshSidebarContent()
        }

        override fun onCrosshairChanged(cfg: CrosshairConfig) {
            currentProfile.crosshair = cfg
            crosshairView?.update(cfg)
            saveCurrentProfile()
        }

        override fun onToggleDnd() {
            val next = !DisplaySafetyController.isDndActive(this@OverlayService)
            val ok = DisplaySafetyController.setDnd(this@OverlayService, next)
            if (ok) {
                SoundManager.play(if (next) Sfx.TOGGLE_ON else Sfx.TOGGLE_OFF)
                currentProfile.dndEnabled = next
                saveCurrentProfile()
                sidebarController?.setFeedback(if (next) "Não Perturbe ON" else "Não Perturbe OFF")
            } else {
                sidebarController?.setFeedback("Libere permissão DND nas Config.")
            }
            refreshSidebarContent()
        }

        override fun onScreenshotClicked() {
            closeSidebar()
            mainHandler.postDelayed({
                scope.launch {
                    val res = BoostEngine.takeScreenshot()
                    SoundManager.play(Sfx.SCREENSHOT)
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@OverlayService, res.second, Toast.LENGTH_SHORT).show()
                    }
                }
            }, 260L)
        }

        override fun onToggleTouchGuard() {
            currentProfile.edgeTouchGuard = !currentProfile.edgeTouchGuard
            applyTouchGuard(currentProfile.edgeTouchGuard)
            saveCurrentProfile()
            SoundManager.play(if (currentProfile.edgeTouchGuard) Sfx.TOGGLE_ON else Sfx.TOGGLE_OFF)
            sidebarController?.setFeedback(if (currentProfile.edgeTouchGuard) "Trava de borda ON" else "Trava de borda OFF")
            refreshSidebarContent()
        }

        override fun onRestoreDisplay() {
            scope.launch {
                val ok = DisplaySafetyController.restoreRefreshRate()
                DisplaySafetyController.setDnd(this@OverlayService, false)
                withContext(Dispatchers.Main) {
                    SoundManager.play(Sfx.COMPLETE)
                    sidebarController?.setFeedback(if (ok) "Tela restaurada!" else "Tela já está no padrão")
                    refreshSidebarContent()
                }
            }
        }

        override fun onHudStyleSelected(style: HudStyle) {
            currentProfile.hudStyle = style
            saveCurrentProfile()
            val s = AppPrefs.getSettings()
            s.hudStyle = style
            AppPrefs.saveSettings(s)
            sidebarController?.setFeedback("HUD: ${style.label}")
            refreshSidebarContent()
        }

        override fun onCycleHudStyle() {
            val next = when (currentProfile.hudStyle) {
                HudStyle.FULL -> HudStyle.COMPACT
                HudStyle.COMPACT -> HudStyle.HIDDEN
                HudStyle.HIDDEN -> HudStyle.FULL
            }
            currentProfile.hudStyle = next
            saveCurrentProfile()
            SoundManager.play(Sfx.CLICK)
            sidebarController?.setFeedback("HUD: ${next.label}")
            refreshSidebarContent()
        }

        override fun onRefreshModeSelected(mode: RefreshMode) {
            currentProfile.refreshMode = mode
            saveCurrentProfile()
            scope.launch {
                val ok = DisplaySafetyController.applyRefreshMode(mode)
                withContext(Dispatchers.Main) {
                    sidebarController?.setFeedback(if (ok || mode == RefreshMode.SYSTEM) "Tela: ${mode.label}" else "Ative o Shizuku p/ Hz")
                }
            }
        }

        override fun onBrightnessChanged(pct: Int) {
            DisplaySafetyController.applyBrightness(this@OverlayService, pct)
        }

        override fun onVolumeChanged(pct: Int) {
            DisplaySafetyController.applyMediaVolume(this@OverlayService, pct)
        }

        override fun onDockAppClicked(pkg: String) {
            closeSidebar()
            openApp(pkg)
        }

        override fun onOpenSettingsClicked() {
            closeSidebar()
            val i = Intent(this@OverlayService, SettingsActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { startActivity(i) }
        }

        override fun onToggleSound() {
            val s = AppPrefs.getSettings()
            s.soundEnabled = !s.soundEnabled
            AppPrefs.saveSettings(s)
            if (s.soundEnabled) SoundManager.play(Sfx.TOGGLE_ON, forcePreview = true)
            sidebarController?.setFeedback(if (s.soundEnabled) "Sons ativados" else "Sons mutados")
        }

        override fun onAccentChanged(theme: AccentTheme) {
            val s = AppPrefs.getSettings()
            s.accentTheme = theme
            AppPrefs.saveSettings(s)
            sidebarController?.setFeedback("Tema: ${theme.label}")
        }

        override fun onHandleMoved(yFraction: Float) {
            val s = AppPrefs.getSettings()
            s.handleYFraction = yFraction
            AppPrefs.saveSettings(s)
            val lp = handleLp ?: return
            val sb = sidebarController ?: return
            val screenH = resources.displayMetrics.heightPixels.coerceAtLeast(1)
            lp.y = (screenH * yFraction).toInt().coerceIn(ImageUtils.dp(themedCtx, 24), screenH - ImageUtils.dp(themedCtx, 110))
            safeUpdateView(sb.handleContainer, lp)
        }

        override fun onOpenPanel() = openSidebar()
    }

    private fun safeAddView(view: View, lp: WindowManager.LayoutParams): Boolean = runCatching {
        if (!view.isAttachedToWindow) wm.addView(view, lp)
        true
    }.onFailure {
        AppLogger.error("WindowManager.addView falhou", it)
    }.getOrDefault(false)

    private fun safeRemoveView(view: View) {
        runCatching {
            if (view.isAttachedToWindow) wm.removeView(view)
        }.onFailure {
            AppLogger.warn("removeView ignorado: ${it.message}")
        }
    }

    private fun safeUpdateView(view: View, lp: WindowManager.LayoutParams) {
        runCatching {
            if (view.isAttachedToWindow) wm.updateViewLayout(view, lp)
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        hudController?.let {
            it.release()
            safeRemoveView(it.root)
        }
        crosshairView?.let { safeRemoveView(it) }
        sidebarController?.let {
            safeRemoveView(it.handleContainer)
            safeRemoveView(it.overlayRoot)
        }
        touchGuardLeft?.let { safeRemoveView(it) }
        touchGuardRight?.let { safeRemoveView(it) }
        launchOverlay?.let { safeRemoveView(it.root) }
        scope.cancel()
        AppLogger.info("OverlayService encerrado")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
