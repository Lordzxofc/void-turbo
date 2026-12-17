package com.voidturbo.v3.data

import android.content.Context
import android.content.SharedPreferences
import com.voidturbo.v3.model.AppSettings
import com.voidturbo.v3.model.GameEntry
import com.voidturbo.v3.model.SessionRecord
import org.json.JSONArray
import org.json.JSONObject

object AppPrefs {
    private const val PREF_NAME = "void_turbo_v3_prefs"
    private const val KEY_SETTINGS = "settings_json"
    private const val KEY_GAMES = "games_json"
    private const val KEY_DOCK = "dock_json"
    private const val KEY_PROTECTED = "protected_json"
    private const val KEY_SESSIONS = "sessions_json"
    private const val KEY_SELECTED_GAME = "selected_game"
    private const val KEY_DISPLAY_BACKUP = "display_hz_backup"
    private const val KEY_DND_BACKUP = "dnd_backup_filter"

    // Apps essenciais protegidos por padrão para não matar mensagens, música ou o próprio Shizuku.
    private val defaultProtected = setOf(
        "moe.shizuku.privileged.api",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "com.discord",
        "com.voidturbo.v3"
    )

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    fun getSettings(): AppSettings = runCatching {
        val raw = prefs.getString(KEY_SETTINGS, null)
        AppSettings.fromJson(raw?.let { JSONObject(it) })
    }.getOrDefault(AppSettings())

    fun saveSettings(s: AppSettings) {
        prefs.edit().putString(KEY_SETTINGS, s.toJson().toString()).apply()
    }

    fun getGames(): MutableList<GameEntry> = runCatching {
        val raw = prefs.getString(KEY_GAMES, null) ?: return mutableListOf()
        val arr = JSONArray(raw)
        val out = mutableListOf<GameEntry>()
        for (i in 0 until arr.length()) {
            out.add(GameEntry.fromJson(arr.getJSONObject(i)))
        }
        out.sortedBy { it.label.lowercase() }.toMutableList()
    }.getOrDefault(mutableListOf())

    fun saveGames(list: List<GameEntry>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_GAMES, arr.toString()).apply()
    }

    fun upsertGame(entry: GameEntry) {
        val list = getGames()
        val idx = list.indexOfFirst { it.packageName == entry.packageName }
        if (idx >= 0) list[idx] = entry else list.add(entry)
        saveGames(list)
    }

    fun removeGame(packageName: String) {
        saveGames(getGames().filterNot { it.packageName == packageName })
    }

    fun getGame(packageName: String?): GameEntry? {
        if (packageName.isNullOrBlank()) return null
        return getGames().firstOrNull { it.packageName == packageName }
    }

    fun getSelectedGamePkg(): String? = prefs.getString(KEY_SELECTED_GAME, null)
    fun setSelectedGamePkg(pkg: String?) {
        prefs.edit().putString(KEY_SELECTED_GAME, pkg).apply()
    }

    fun getDockApps(): MutableList<String> = runCatching {
        val raw = prefs.getString(KEY_DOCK, null) ?: return mutableListOf()
        val arr = JSONArray(raw)
        MutableList(arr.length()) { arr.getString(it) }
    }.getOrDefault(mutableListOf())

    fun saveDockApps(list: List<String>) {
        prefs.edit().putString(KEY_DOCK, JSONArray(list.distinct().take(6)).toString()).apply()
    }

    fun getProtectedApps(): MutableSet<String> = runCatching {
        val raw = prefs.getString(KEY_PROTECTED, null) ?: return defaultProtected.toMutableSet()
        val arr = JSONArray(raw)
        val out = mutableSetOf<String>()
        for (i in 0 until arr.length()) out.add(arr.getString(i))
        out.add("moe.shizuku.privileged.api")
        out.add("com.voidturbo.v3")
        out
    }.getOrDefault(defaultProtected.toMutableSet())

    fun saveProtectedApps(pkgs: Set<String>) {
        val finalSet = pkgs.toMutableSet()
        finalSet.add("moe.shizuku.privileged.api")
        finalSet.add("com.voidturbo.v3")
        prefs.edit().putString(KEY_PROTECTED, JSONArray(finalSet.toList()).toString()).apply()
    }

    fun getSessions(): MutableList<SessionRecord> = runCatching {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return mutableListOf()
        val arr = JSONArray(raw)
        val out = mutableListOf<SessionRecord>()
        for (i in 0 until arr.length()) out.add(SessionRecord.fromJson(arr.getJSONObject(i)))
        out
    }.getOrDefault(mutableListOf())

    fun addSession(record: SessionRecord) {
        val list = getSessions()
        list.add(0, record)
        val trimmed = list.take(60)
        val arr = JSONArray()
        trimmed.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_SESSIONS, arr.toString()).apply()
    }

    fun clearSessions() {
        prefs.edit().remove(KEY_SESSIONS).apply()
    }

    fun saveDisplayBackupJson(json: String?) {
        if (json == null) prefs.edit().remove(KEY_DISPLAY_BACKUP).apply()
        else prefs.edit().putString(KEY_DISPLAY_BACKUP, json).apply()
    }

    fun getDisplayBackupJson(): String? = prefs.getString(KEY_DISPLAY_BACKUP, null)

    fun saveDndBackup(filter: Int?) {
        if (filter == null) prefs.edit().remove(KEY_DND_BACKUP).apply()
        else prefs.edit().putInt(KEY_DND_BACKUP, filter).apply()
    }

    fun getDndBackup(): Int? = if (prefs.contains(KEY_DND_BACKUP)) prefs.getInt(KEY_DND_BACKUP, -1) else null

    fun exportRawBundle(): JSONObject = JSONObject().apply {
        put("version", 300)
        put("settings", getSettings().toJson())
        put("games", JSONArray().apply { getGames().forEach { put(it.toJson()) } })
        put("dock", JSONArray(getDockApps()))
        put("protected", JSONArray(getProtectedApps().toList()))
        put("sessions", JSONArray().apply { getSessions().forEach { put(it.toJson()) } })
    }

    fun importRawBundle(root: JSONObject) {
        root.optJSONObject("settings")?.let { saveSettings(AppSettings.fromJson(it)) }
        root.optJSONArray("games")?.let { arr ->
            val list = mutableListOf<GameEntry>()
            for (i in 0 until arr.length()) list.add(GameEntry.fromJson(arr.getJSONObject(i)))
            saveGames(list)
        }
        root.optJSONArray("dock")?.let { arr ->
            saveDockApps(List(arr.length()) { arr.getString(it) })
        }
        root.optJSONArray("protected")?.let { arr ->
            saveProtectedApps(List(arr.length()) { arr.getString(it) }.toSet())
        }
        root.optJSONArray("sessions")?.let { arr ->
            val out = mutableListOf<SessionRecord>()
            for (i in 0 until arr.length()) out.add(SessionRecord.fromJson(arr.getJSONObject(i)))
            val clean = JSONArray()
            out.take(60).forEach { clean.put(it.toJson()) }
            prefs.edit().putString(KEY_SESSIONS, clean.toString()).apply()
        }
    }
}
