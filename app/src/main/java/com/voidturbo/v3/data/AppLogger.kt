package com.voidturbo.v3.data

import android.content.Context
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLogger {
    private const val TAG = "VOIDTurboV3"
    private const val MAX_LINES = 180
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    private val lines = ArrayDeque<String>()
    private var logFile: File? = null

    fun init(context: Context) {
        logFile = File(context.filesDir, "void_v3_log.txt")
        synchronized(lines) {
            lines.clear()
            logFile?.takeIf { it.exists() }?.readLines()?.takeLast(MAX_LINES)?.forEach {
                lines.addLast(it)
            }
        }
    }

    fun info(msg: String) = append("INFO", msg)
    fun warn(msg: String) = append("WARN", msg)
    fun error(msg: String, t: Throwable? = null) {
        val extra = t?.let { " | ${it.javaClass.simpleName}: ${it.message}" }.orEmpty()
        append("ERRO", msg + extra)
        if (t != null) Log.e(TAG, msg, t)
    }

    fun crash(title: String, t: Throwable) {
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        val compact = sw.toString().lines().take(12).joinToString(" -> ")
        append("CRASH", "$title | $compact")
    }

    private fun append(level: String, msg: String) {
        val entry = "[${fmt.format(Date())}] [$level] $msg"
        Log.d(TAG, entry)
        synchronized(lines) {
            lines.addLast(entry)
            while (lines.size > MAX_LINES) lines.removeFirst()
            runCatching {
                logFile?.writeText(lines.joinToString("\n"))
            }
        }
    }

    fun getAllText(): String = synchronized(lines) {
        if (lines.isEmpty()) "Sem registros ainda." else lines.reversed().joinToString("\n")
    }

    fun getLastError(): String = synchronized(lines) {
        lines.lastOrNull { it.contains("[ERRO]") || it.contains("[CRASH]") }
            ?: "Nenhum erro ou crash registrado."
    }

    fun clear() {
        synchronized(lines) {
            lines.clear()
            runCatching { logFile?.delete() }
        }
    }
}
