package com.voidturbo.v3.data

import com.voidturbo.v3.model.SessionRecord
import kotlin.math.max

class SessionTracker {
    private var active = false
    private var pkg = ""
    private var label = ""
    private var preset = ""
    private var refreshLabel = ""
    private var startMs = 0L

    private val fpsSamples = mutableListOf<Int>()
    private val tempSamples = mutableListOf<Float>()
    private val ramSamples = mutableListOf<Int>()

    fun start(packageName: String, gameLabel: String, presetLabel: String, refreshModeLabel: String) {
        active = true
        pkg = packageName
        label = gameLabel
        preset = presetLabel
        refreshLabel = refreshModeLabel
        startMs = System.currentTimeMillis()
        fpsSamples.clear()
        tempSamples.clear()
        ramSamples.clear()
    }

    fun isRunning(): Boolean = active

    fun elapsedSec(): Int = if (!active) 0 else ((System.currentTimeMillis() - startMs) / 1000L).toInt()

    fun sample(fps: Int, tempC: Float, ramPct: Int) {
        if (!active) return
        if (fps in 1..240) fpsSamples.add(fps)
        if (tempC in 10f..90f) tempSamples.add(tempC)
        if (ramPct in 1..100) ramSamples.add(ramPct)
    }

    fun finishAndSave(): SessionRecord? {
        if (!active) return null
        active = false
        val duration = max(1, ((System.currentTimeMillis() - startMs) / 1000L).toInt())
        if (duration < 8 && fpsSamples.size < 2) return null

        val sortedFps = fpsSamples.sorted()
        val avgFps = if (sortedFps.isNotEmpty()) sortedFps.average().toFloat() else 0f
        val minFps = if (sortedFps.size >= 5) {
            val lowCount = max(1, sortedFps.size / 10)
            sortedFps.take(lowCount).average().toFloat()
        } else {
            sortedFps.firstOrNull()?.toFloat() ?: 0f
        }
        val maxFps = sortedFps.lastOrNull()?.toFloat() ?: 0f
        val maxTemp = tempSamples.maxOrNull() ?: 0f
        val avgRam = if (ramSamples.isNotEmpty()) ramSamples.average().toInt() else 0
        val maxRam = ramSamples.maxOrNull() ?: 0

        val record = SessionRecord(
            id = System.currentTimeMillis(),
            packageName = pkg,
            gameLabel = label,
            presetLabel = preset,
            refreshModeLabel = refreshLabel,
            startTimeMs = startMs,
            durationSec = duration,
            avgFps = avgFps,
            minFps = minFps,
            maxFps = maxFps,
            maxTempC = maxTemp,
            avgRamPct = avgRam,
            maxRamPct = maxRam,
            fpsSamples = downsampleInt(fpsSamples, 48),
            tempSamples = downsampleFloat(tempSamples, 48)
        )
        AppPrefs.addSession(record)
        AppLogger.info("Sessão salva: $label (${duration}s, avg=${avgFps.toInt()} FPS, max=${"%.1f".format(maxTemp)}°C)")
        return record
    }

    private fun downsampleInt(src: List<Int>, maxPoints: Int): List<Int> {
        if (src.size <= maxPoints) return src.toList()
        val step = src.size.toFloat() / maxPoints
        return List(maxPoints) { i -> src[(i * step).toInt().coerceIn(0, src.lastIndex)] }
    }

    private fun downsampleFloat(src: List<Float>, maxPoints: Int): List<Float> {
        if (src.size <= maxPoints) return src.toList()
        val step = src.size.toFloat() / maxPoints
        return List(maxPoints) { i -> src[(i * step).toInt().coerceIn(0, src.lastIndex)] }
    }
}
