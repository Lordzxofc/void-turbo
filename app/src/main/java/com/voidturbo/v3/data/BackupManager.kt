package com.voidturbo.v3.data

import org.json.JSONObject

object BackupManager {
    fun exportPrettyJson(): String = AppPrefs.exportRawBundle().toString(2)

    fun importJson(raw: String): Result<Int> = runCatching {
        val obj = JSONObject(raw.trim())
        val gamesCount = obj.optJSONArray("games")?.length() ?: 0
        AppPrefs.importRawBundle(obj)
        AppLogger.info("Backup importado ($gamesCount jogos)")
        gamesCount
    }
}
