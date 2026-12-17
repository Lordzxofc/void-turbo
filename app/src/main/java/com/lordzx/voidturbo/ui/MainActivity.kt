package com.lordzx.voidturbo.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.lordzx.voidturbo.R
import com.lordzx.voidturbo.data.AppPrefs
import com.lordzx.voidturbo.data.GameProfile
import com.lordzx.voidturbo.data.ShizukuState
import com.lordzx.voidturbo.data.ThemeManager
import com.lordzx.voidturbo.databinding.ActivityMainBinding
import com.lordzx.voidturbo.service.OverlayService
import com.lordzx.voidturbo.shizuku.ShizukuManager
import com.lordzx.voidturbo.system.ImageUtils
import com.lordzx.voidturbo.system.PermissionHelper
import com.lordzx.voidturbo.system.SessionTracker
import com.lordzx.voidturbo.system.SystemMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: GameListAdapter
    private var games: MutableList<GameProfile> = mutableListOf()
    private var selectedGame: GameProfile? = null
    private var telemetryJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        hideSystemBars()

        binding.rvGames.layoutManager = LinearLayoutManager(this)
        adapter = GameListAdapter(this, emptyList(), null) { game ->
            selectGame(game)
        }
        binding.rvGames.adapter = adapter

        seedDetectedGamesIfEmpty()
        setupClicks()
        observeShizuku()
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        applyTheme()
        ShizukuManager.refreshState()
        reloadGames()
        updateOverlayButtonLabel()
        startTelemetry()
    }

    override fun onPause() {
        telemetryJob?.cancel()
        super.onPause()
    }

    private fun seedDetectedGamesIfEmpty() {
        if (AppPrefs.getGames().isNotEmpty()) return
        lifecycleScope.launch {
            val detected = withContext(Dispatchers.IO) {
                AppPickerDialog.loadLaunchableApps(this@MainActivity)
                    .filter { it.isGame }
                    .take(12)
                    .map { GameProfile(packageName = it.packageName, label = it.label) }
            }
            if (detected.isNotEmpty() && AppPrefs.getGames().isEmpty()) {
                AppPrefs.saveGames(detected)
                reloadGames()
            }
        }
    }

    private fun applyTheme() {
        val cfg = AppPrefs.getTheme()
        val bg = ThemeManager.bgColor(cfg)
        val accent = ThemeManager.accentColor(cfg)
        val onAccent = ThemeManager.contrastOn(accent)

        binding.mainRoot.setBackgroundColor(bg)
        binding.btnPlayGame.background = ThemeManager.roundedDrawable(accent, 16f, this)
        binding.txtPlayLabel.setTextColor(onAccent)
        binding.imgPlayBolt.setColorFilter(onAccent)
        binding.txtPlaySub.setTextColor(ThemeManager.withAlpha(onAccent, 72))

        binding.heroIconFrame.background = ThemeManager.roundedDrawable(
            fillColor = Color.parseColor("#FF0E1015"),
            radiusDp = 22f,
            context = this,
            strokeColor = ThemeManager.withAlpha(accent, 55),
            strokeWidthDp = 2f
        )
    }

    private fun setupClicks() {
        binding.btnTopAdd.setOnClickListener {
            val current = AppPrefs.getGames().map { it.packageName }.toSet()
            AppPickerDialog.show(this, "Gerenciar jogos no Hub", current) { chosen ->
                val existingMap = AppPrefs.getGames().associateBy { it.packageName }
                val merged = chosen.map { entry ->
                    existingMap[entry.packageName] ?: GameProfile(entry.packageName, entry.label)
                }
                AppPrefs.saveGames(merged)
                reloadGames()
            }
        }

        binding.btnTopHistory.setOnClickListener { HistoryDialog.show(this) }
        binding.btnTopSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.badgeShizuku.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.btnPlayGame.setOnClickListener { launchSelectedGame() }

        binding.btnGameProfile.setOnClickListener {
            val game = selectedGame ?: run {
                Toast.makeText(this, "Adicione e selecione um jogo primeiro.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            GameProfileDialog.show(
                context = this,
                profile = game,
                onSave = { updated ->
                    AppPrefs.upsertGame(updated)
                    reloadGames(preferredPkg = updated.packageName)
                },
                onRemove = {
                    AppPrefs.removeGame(game.packageName)
                    reloadGames()
                }
            )
        }

        binding.btnQuickOverlayOnly.setOnClickListener {
            if (!PermissionHelper.hasOverlay(this)) {
                Toast.makeText(this, "Libere 'Sobrepor a outros apps' primeiro.", Toast.LENGTH_SHORT).show()
                PermissionHelper.openOverlaySettings(this)
                return@setOnClickListener
            }
            if (OverlayService.isRunning) {
                OverlayService.stop(this)
                binding.btnQuickOverlayOnly.postDelayed({ updateOverlayButtonLabel() }, 250L)
            } else {
                val g = selectedGame
                OverlayService.start(
                    context = this,
                    gamePkg = g?.packageName,
                    gameLabel = g?.label ?: "Modo Livre",
                    enableHud = g?.enableHud ?: true,
                    enableCrosshair = g?.enableCrosshair ?: false,
                    autoBoost = false
                )
                binding.btnQuickOverlayOnly.postDelayed({ updateOverlayButtonLabel() }, 250L)
                Toast.makeText(this, "Barra lateral ativada na borda!", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnCompileSpeed.setOnClickListener {
            val game = selectedGame ?: return@setOnClickListener
            if (!ShizukuManager.isActive()) {
                Toast.makeText(this, "Ative o Shizuku em Configurações para usar Compilação Speed.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            binding.txtCompileSpeed.text = "COMPILANDO..."
            binding.btnCompileSpeed.isEnabled = false
            lifecycleScope.launch {
                val res = ShizukuManager.compileSpeed(game.packageName)
                binding.btnCompileSpeed.isEnabled = true
                binding.txtCompileSpeed.text = "COMPILAR SPEED (SHIZUKU)"
                Toast.makeText(
                    this@MainActivity,
                    if (res.isOk) "Compilação speed concluída para ${game.label}!" else "Falhou: ${res.output}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun reloadGames(preferredPkg: String? = AppPrefs.lastSelectedGame) {
        games = AppPrefs.getGames()
        if (games.isEmpty()) {
            selectedGame = null
            binding.rvGames.visibility = View.GONE
            binding.txtEmptyRail.visibility = View.VISIBLE
            adapter.update(emptyList(), null)
            renderEmptyHero()
            return
        }
        binding.rvGames.visibility = View.VISIBLE
        binding.txtEmptyRail.visibility = View.GONE
        val target = games.firstOrNull { it.packageName == preferredPkg } ?: games.first()
        selectGame(target)
    }

    private fun selectGame(game: GameProfile) {
        selectedGame = game
        AppPrefs.lastSelectedGame = game.packageName
        adapter.update(games, game.packageName)

        binding.txtHeroName.text = game.label
        val chips = mutableListOf<String>()
        if (game.autoDnd) chips.add("DND")
        if (game.enableHud) chips.add("HUD")
        if (game.enableCrosshair) chips.add("MIRA")
        if (game.lockBrightness) chips.add("BRILHO")
        if (game.refreshRate > 0) chips.add("${game.refreshRate}Hz")
        if (game.useGameModePerformance && ShizukuManager.isActive()) chips.add("PERF")
        binding.txtHeroProfileChips.text = if (chips.isEmpty()) "Perfil padrão" else chips.joinToString("  •  ")

        val last = AppPrefs.getHistory().firstOrNull { it.packageName == game.packageName }
        binding.txtHeroLastSession.text = if (last != null) {
            val mins = (last.durationSec / 60).coerceAtLeast(1)
            val fpsText = if (last.avgFps > 0) " • ${last.avgFps} FPS" else ""
            String.format("Última: %dm • %.1f°C%s", mins, last.maxTempC, fpsText)
        } else {
            "Nenhuma sessão registrada"
        }

        // Load icon and dynamic blurred backdrop on IO thread
        lifecycleScope.launch {
            val iconDrawable = withContext(Dispatchers.IO) {
                runCatching { packageManager.getApplicationIcon(game.packageName) }.getOrNull()
            }
            if (iconDrawable != null) {
                binding.imgHeroIcon.setImageDrawable(iconDrawable)
                val backdrop = withContext(Dispatchers.IO) {
                    runCatching { ImageUtils.createSoftBackdrop(iconDrawable) }.getOrNull()
                }
                if (backdrop != null) binding.imgHeroBg.setImageBitmap(backdrop)
            } else {
                binding.imgHeroIcon.setImageResource(R.drawable.ic_gamepad)
                binding.imgHeroBg.setImageDrawable(null)
            }
        }
    }

    private fun renderEmptyHero() {
        binding.txtHeroName.text = "VOID TURBO"
        binding.txtHeroProfileChips.text = "Adicione jogos pelo botão + no topo"
        binding.txtHeroLastSession.text = "Pronto para iniciar"
        binding.imgHeroIcon.setImageResource(R.drawable.ic_void_logo)
        binding.imgHeroBg.setImageDrawable(null)
    }

    private fun launchSelectedGame() {
        val game = selectedGame ?: run {
            Toast.makeText(this, "Toque em + para adicionar um jogo primeiro.", Toast.LENGTH_SHORT).show()
            return
        }
        val launchIntent = packageManager.getLaunchIntentForPackage(game.packageName)
        if (launchIntent == null) {
            Toast.makeText(this, "App não encontrado no aparelho.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!PermissionHelper.hasOverlay(this)) {
            Toast.makeText(this, "Ative 'Sobrepor a outros apps' para a barra lateral aparecer no jogo.", Toast.LENGTH_LONG).show()
            PermissionHelper.openOverlaySettings(this)
            return
        }

        val doBoost = game.autoBoost && AppPrefs.getTheme().autoBoostGlobal
        lifecycleScope.launch {
            SessionTracker.startSession(this@MainActivity, game)
            OverlayService.start(
                context = this@MainActivity,
                gamePkg = game.packageName,
                gameLabel = game.label,
                enableHud = game.enableHud,
                enableCrosshair = game.enableCrosshair,
                autoBoost = doBoost
            )
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launchIntent)
        }
    }

    private fun updateOverlayButtonLabel() {
        binding.txtToggleOverlay.text = if (OverlayService.isRunning) "ENCERRAR BARRA LATERAL" else "ATIVAR BARRA LATERAL"
    }

    private fun observeShizuku() {
        lifecycleScope.launch {
            ShizukuManager.state.collect { st ->
                val color = when (st) {
                    ShizukuState.ACTIVE -> Color.parseColor("#4ADE80")
                    ShizukuState.CONNECTING, ShizukuState.NO_PERMISSION -> Color.parseColor("#FACC15")
                    else -> Color.parseColor("#73FFFFFF")
                }
                binding.dotShizuku.background = ThemeManager.roundedDrawable(color, 10f, this@MainActivity)
                binding.txtTopShizuku.text = when (st) {
                    ShizukuState.ACTIVE -> "SHIZUKU ATIVO"
                    ShizukuState.NO_PERMISSION -> "AUTORIZAR SHIZUKU"
                    ShizukuState.CONNECTING -> "CONECTANDO..."
                    else -> "MODO PADRÃO"
                }
                binding.txtCompileSpeed.setTextColor(
                    if (st == ShizukuState.ACTIVE) Color.WHITE else Color.parseColor("#80FFFFFF")
                )
            }
        }
    }

    private fun startTelemetry() {
        telemetryJob?.cancel()
        telemetryJob = lifecycleScope.launch {
            while (isActive) {
                val snap = withContext(Dispatchers.IO) { SystemMonitor.readSnapshot(this@MainActivity) }
                binding.txtTopBattery.text = if (snap.isCharging) "${snap.batteryPct}%⚡" else "${snap.batteryPct}%"
                binding.txtTopTemp.text = String.format("%.1f°C", snap.tempC)
                binding.txtTopRam.text = "RAM ${snap.ramUsedPct}% (${snap.ramFreeMb} MB)"
                updateOverlayButtonLabel()
                delay(2_500L)
            }
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
