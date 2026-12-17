package com.lordzx.voidturbo.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONArray
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {
    private const val PREF_NAME = "void_turbo_logs"
    private const val KEY_LOGS = "entries"
    private const val MAX_ENTRIES = 120

    private var prefs: SharedPreferences? = null
    private val lock = Any()
    private val entries = mutableListOf<String>()
    private val timeFmt = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault())

    fun init(context: Context) {
        synchronized(lock) {
            prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            entries.clear()
            val raw = prefs?.getString(KEY_LOGS, null) ?: return
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    entries.add(arr.getString(i))
                }
            }
        }
    }

    fun info(tag: String, msg: String) {
        Log.i("VOID-$tag", msg)
        append("I", tag, msg)
    }

    fun warn(tag: String, msg: String) {
        Log.w("VOID-$tag", msg)
        append("W", tag, msg)
    }

    fun error(tag: String, msg: String, throwable: Throwable? = null) {
        Log.e("VOID-$tag", msg, throwable)
        val detail = if (throwable != null) {
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            val trace = sw.toString().lines().take(6).joinToString(" | ")
            "$msg -> $trace"
        } else msg
        append("E", tag, detail)
    }

    private fun append(level: String, tag: String, msg: String) {
        synchronized(lock) {
            val stamp = timeFmt.format(Date())
            entries.add("[$stamp] [$level/$tag] $msg")
            while (entries.size > MAX_ENTRIES) {
                entries.removeAt(0)
            }
            val arr = JSONArray()
            entries.forEach { arr.put(it) }
            prefs?.edit()?.putString(KEY_LOGS, arr.toString())?.apply()
        }
    }

    fun getAllText(): String {
        synchronized(lock) {
            if (entries.isEmpty()) return "Nenhum evento ou erro registrado ainda."
            return entries.asReversed().joinToString("\n\n")
        }
    }

    fun clear() {
        synchronized(lock) {
            entries.clear()
            prefs?.edit()?.remove(KEY_LOGS)?.apply()
        }
    }
}
