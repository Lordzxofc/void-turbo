package com.lordzx.voidturbo.system

import com.lordzx.voidturbo.shizuku.ShizukuManager

/**
 * Leitor real de FPS via Shizuku (sem Root):
 * 1) Tenta dumpsys gfxinfo <pkg> framestats
 * 2) Se retornar 0 quadros (comum em jogos OpenGL/Vulkan com SurfaceView),
 *    usa dumpsys SurfaceFlinger --list + --latency na layer do jogo.
 */
object FpsReader {

    suspend fun readFps(packageName: String?): Int? {
        if (packageName.isNullOrBlank() || !ShizukuManager.isActive()) return null

        val gfx = readFromGfxInfo(packageName)
        if (gfx != null && gfx in 1..144) return gfx

        val sf = readFromSurfaceFlinger(packageName)
        if (sf != null && sf in 1..144) return sf

        return null
    }

    private suspend fun readFromGfxInfo(pkg: String): Int? {
        val res = ShizukuManager.exec("dumpsys gfxinfo $pkg framestats", timeoutMs = 4_000L)
        if (!res.isOk || res.output.isBlank()) return null

        val timestamps = mutableListOf<Long>()
        var inProfile = false
        for (line in res.output.lineSequence()) {
            if (line.startsWith("---PROFILEDATA---")) {
                inProfile = !inProfile
                continue
            }
            if (!inProfile || line.startsWith("Flags")) continue
            val cols = line.split(',')
            if (cols.size >= 14) {
                val frameDoneNs = cols[13].trim().toLongOrNull() ?: continue
                if (frameDoneNs > 1_000_000_000L && frameDoneNs < Long.MAX_VALUE / 2) {
                    timestamps.add(frameDoneNs)
                }
            }
        }
        return computeFpsFromNs(timestamps)
    }

    private suspend fun readFromSurfaceFlinger(pkg: String): Int? {
        val listRes = ShizukuManager.exec("dumpsys SurfaceFlinger --list", timeoutMs = 4_000L)
        if (!listRes.isOk || listRes.output.isBlank()) return null

        val candidates = listRes.output.lineSequence()
            .map { it.trim() }
            .filter { it.contains(pkg, ignoreCase = true) }
            .sortedByDescending {
                when {
                    it.contains("SurfaceView", true) -> 3
                    it.contains("BLAST", true) -> 2
                    else -> 1
                }
            }
            .take(3)
            .toList()

        for (layer in candidates) {
            val safeLayer = layer.replace("\"", "").replace("$", "").replace("`", "")
            val latRes = ShizukuManager.exec("dumpsys SurfaceFlinger --latency \"$safeLayer\"", timeoutMs = 4_000L)
            if (!latRes.isOk || latRes.output.isBlank()) continue

            val timestamps = mutableListOf<Long>()
            val lines = latRes.output.lines()
            for (i in 1 until lines.size) {
                val parts = lines[i].trim().split(Regex("\\s+"))
                if (parts.size >= 3) {
                    val presentNs = parts[1].toLongOrNull() ?: continue
                    if (presentNs > 1_000_000_000L && presentNs < Long.MAX_VALUE / 2) {
                        timestamps.add(presentNs)
                    }
                }
            }
            val fps = computeFpsFromNs(timestamps)
            if (fps != null && fps in 5..144) return fps
        }
        return null
    }

    private fun computeFpsFromNs(raw: List<Long>): Int? {
        if (raw.size < 4) return null
        val sorted = raw.sorted()
        val latest = sorted.last()
        val windowNs = 1_500_000_000L
        val recent = sorted.filter { latest - it in 0..windowNs }
        if (recent.size < 3) return null
        val spanSec = (recent.last() - recent.first()) / 1_000_000_000.0
        if (spanSec < 0.2) return null
        return ((recent.size - 1) / spanSec).toInt().coerceIn(1, 144)
    }
}
