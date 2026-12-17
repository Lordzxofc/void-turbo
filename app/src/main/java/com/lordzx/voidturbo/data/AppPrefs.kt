package com.lordzx.voidturbo.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object AppPrefs {
    private const val PREF_NAME = "void_turbo_v2_prefs"
    private const val KEY_ONBOARDED = "onboarded"
    private const val KEY_THEME = "theme_config"
    private const val KEY_GAMES = "games_profiles"
    private const val KEY_LAST_GAME = "last_selected_game"
    private const val KEY_HISTORY = "session_history"
    private const val KEY_DOCK = "dock_packages"
    private const val KEY_KILL_LIST = "kill_packages"
    private const val KEY_PENDING_RESTORE = "pending_restore"
    private const val MAX_HISTORY = 60

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    var isOnboarded: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDED, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDED, value).apply()

    var lastSelectedGame: String?
        get() = prefs.getString(KEY_LAST_GAME, null)
        set(value) = prefs.edit().putString(KEY_LAST_GAME, value).apply()

    fun getTheme(): ThemeConfig {
        val raw = prefs.getString(KEY_THEME, null) ?: return ThemeConfig()
        return runCatching {
            val o = JSONObject(raw)
            ThemeConfig(
                isGraphite = o.optBoolean("isGraphite", false),
                accentHex = o.optString("accentHex", "#FFFFFF"),
                handleOnRight = o.optBoolean("handleOnRight", true),
                handleOpacity = o.optInt("handleOpacity", 75).coerceIn(20, 100),
                hudOpacity = o.optInt("hudOpacity", 85).coerceIn(20, 100),
                crosshairStyle = o.optString("crosshairStyle", "HYBRID"),
                crosshairColorHex = o.optString("crosshairColorHex", "#FFFFFF"),
                crosshairSizeDp = o.optInt("crosshairSizeDp", 24).coerceIn(10, 56),
                crosshairOpacity = o.optInt("crosshairOpacity", 90).coerceIn(20, 100),
                shizukuEnabled = o.optBoolean("shizukuEnabled", true),
                autoBoostGlobal = o.optBoolean("autoBoostGlobal", true)
            )
        }.getOrDefault(ThemeConfig())
    }

    fun saveTheme(cfg: ThemeConfig) {
        val o = JSONObject().apply {
            put("isGraphite", cfg.isGraphite)
            put("accentHex", cfg.accentHex)
            put("handleOnRight", cfg.handleOnRight)
            put("handleOpacity", cfg.handleOpacity)
            put("hudOpacity", cfg.hudOpacity)
            put("crosshairStyle", cfg.crosshairStyle)
            put("crosshairColorHex", cfg.crosshairColorHex)
            put("crosshairSizeDp", cfg.crosshairSizeDp)
            put("crosshairOpacity", cfg.crosshairOpacity)
            put("shizukuEnabled", cfg.shizukuEnabled)
            put("autoBoostGlobal", cfg.autoBoostGlobal)
        }
        prefs.edit().putString(KEY_THEME, o.toString()).apply()
    }

    fun getGames(): MutableList<GameProfile> {
        val raw = prefs.getString(KEY_GAMES, null) ?: return mutableListOf()
        val list = mutableListOf<GameProfile>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    GameProfile(
                        packageName = o.getString("packageName"),
                        label = o.optString("label", o.getString("packageName")),
                        autoDnd = o.optBoolean("autoDnd", true),
                        lockBrightness = o.optBoolean("lockBrightness", false),
                        brightnessLevel = o.optInt("brightnessLevel", 185).coerceIn(10, 255),
                        enableHud = o.optBoolean("enableHud", true),
                        enableCrosshair = o.optBoolean("enableCrosshair", false),
                        autoBoost = o.optBoolean("autoBoost", true),
                        refreshRate = o.optInt("refreshRate", 0),
                        useGameModePerformance = o.optBoolean("useGameModePerformance", true)
                    )
                )
            }
        }
        return list
    }

    fun saveGames(list: List<GameProfile>) {
        val arr = JSONArray()
        list.forEach { g ->
            arr.put(JSONObject().apply {
                put("packageName", g.packageName)
                put("label", g.label)
                put("autoDnd", g.autoDnd)
                put("lockBrightness", g.lockBrightness)
                put("brightnessLevel", g.brightnessLevel)
                put("enableHud", g.enableHud)
                put("enableCrosshair", g.enableCrosshair)
                put("autoBoost", g.autoBoost)
                put("refreshRate", g.refreshRate)
                put("useGameModePerformance", g.useGameModePerformance)
            })
        }
        prefs.edit().putString(KEY_GAMES, arr.toString()).apply()
    }

    fun upsertGame(profile: GameProfile) {
        val list = getGames()
        val idx = list.indexOfFirst { it.packageName == profile.packageName }
        if (idx >= 0) list[idx] = profile else list.add(profile)
        saveGames(list)
    }

    fun removeGame(pkg: String) {
        val list = getGames().filterNot { it.packageName == pkg }
        saveGames(list)
    }

    fun getGame(pkg: String): GameProfile? = getGames().firstOrNull { it.packageName == pkg }

    fun getHistory(): MutableList<SessionRecord> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return mutableListOf()
        val list = mutableListOf<SessionRecord>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    SessionRecord(
                        id = o.optLong("id", 0L),
                        packageName = o.optString("packageName", ""),
                        gameLabel = o.optString("gameLabel", ""),
                        startTimeMs = o.optLong("startTimeMs", 0L),
                        durationSec = o.optLong("durationSec", 0L),
                        maxTempC = o.optDouble("maxTempC", 0.0).toFloat(),
                        minFreeRamMb = o.optLong("minFreeRamMb", 0L),
                        avgFps = o.optInt("avgFps", 0),
                        boostCount = o.optInt("boostCount", 0),
                        usedShizuku = o.optBoolean("usedShizuku", false)
                    )
                )
            }
        }
        return list
    }

    fun addSession(record: SessionRecord) {
        val list = getHistory()
        list.add(0, record)
        val trimmed = list.take(MAX_HISTORY)
        val arr = JSONArray()
        trimmed.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("packageName", s.packageName)
                put("gameLabel", s.gameLabel)
                put("startTimeMs", s.startTimeMs)
                put("durationSec", s.durationSec)
                put("maxTempC", s.maxTempC.toDouble())
                put("minFreeRamMb", s.minFreeRamMb)
                put("avgFps", s.avgFps)
                put("boostCount", s.boostCount)
                put("usedShizuku", s.usedShizuku)
            })
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    fun getDockPackages(): List<String> = getStringList(KEY_DOCK)
    fun saveDockPackages(list: List<String>) = saveStringList(KEY_DOCK, list.distinct())

    fun getKillList(): List<String> = getStringList(KEY_KILL_LIST)
    fun saveKillList(list: List<String>) = saveStringList(KEY_KILL_LIST, list.distinct())

    private fun getStringList(key: String): List<String> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        val out = mutableListOf<String>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) out.add(arr.getString(i))
        }
        return out
    }

    private fun saveStringList(key: String, list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    fun getPendingRestore(): PendingRestore? {
        val raw = prefs.getString(KEY_PENDING_RESTORE, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            PendingRestore(
                packageName = o.optString("packageName", ""),
                changedDnd = o.optBoolean("changedDnd", false),
                previousDndFilter = o.optInt("previousDndFilter", -1),
                changedBrightness = o.optBoolean("changedBrightness", false),
                previousBrightnessMode = o.optInt("previousBrightnessMode", -1),
                previousBrightnessValue = o.optInt("previousBrightnessValue", -1),
                changedRefreshRate = o.optBoolean("changedRefreshRate", false),
                previousPeakHz = o.optString("previousPeakHz", ""),
                previousMinHz = o.optString("previousMinHz", ""),
                previousUserHz = o.optString("previousUserHz", ""),
                changedGameMode = o.optBoolean("changedGameMode", false)
            )
        }.getOrNull()
    }

    fun savePendingRestore(data: PendingRestore?) {
        if (data == null) {
            prefs.edit().remove(KEY_PENDING_RESTORE).apply()
            return
        }
        val o = JSONObject().apply {
            put("packageName", data.packageName)
            put("changedDnd", data.changedDnd)
            put("previousDndFilter", data.previousDndFilter)
            put("changedBrightness", data.changedBrightness)
            put("previousBrightnessMode", data.previousBrightnessMode)
            put("previousBrightnessValue", data.previousBrightnessValue)
            put("changedRefreshRate", data.changedRefreshRate)
            put("previousPeakHz", data.previousPeakHz)
            put("previousMinHz", data.previousMinHz)
            put("previousUserHz", data.previousUserHz)
            put("changedGameMode", data.changedGameMode)
        }
        prefs.edit().putString(KEY_PENDING_RESTORE, o.toString()).apply()
    }
}
