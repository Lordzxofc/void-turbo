package com.voidturbo.v3.core

import com.voidturbo.v3.shizuku.ShizukuManager

/**
 * Lê o FPS real da janela ativa via Shizuku usando SurfaceFlinger / dumpsys gfxinfo.
 * Se Shizuku não estiver ativo ou o jogo não reportar frames, retorna valores seguros (0).
 */
object FpsReader {
    data class FpsResult(val fps: Int, val frameMs: Float, val source: String)

    private var lastLayer: String? = null
    private var lastTimestampNs: Long = 0L

    fun read(activePackage: String?): FpsResult {
        if (!ShizukuManager.isReady()) return FpsResult(0, 0f, "no-shizuku")

        // Método 1: SurfaceFlinger latency (mais próximo do FPS real renderizado em jogos OpenGL/Vulkan).
        val sfResult = readSurfaceFlinger()
        if (sfResult.fps in 1..240) return sfResult

        // Método 2: Fallback via dumpsys gfxinfo para apps/jogos que expõem framestats.
        if (!activePackage.isNullOrBlank()) {
            val gfx = readGfxInfo(activePackage)
            if (gfx.fps in 1..240) return gfx
        }
        return FpsResult(0, 0f, "idle")
    }

    private fun readSurfaceFlinger(): FpsResult {
        val listOut = ShizukuManager.exec("dumpsys SurfaceFlinger --list 2>/dev/null | grep -E 'SurfaceView|BBQ|BLAST' | tail -n 12")
        val layer = listOut.lines()
            .map { it.trim() }
            .lastOrNull { it.isNotEmpty() && !it.contains("StatusBar") && !it.contains("NavigationBar") && !it.contains("VOID") }
            ?: lastLayer
            ?: return FpsResult(0, 0f, "no-layer")

        lastLayer = layer
        val safeLayer = layer.replace("'", "")
        val raw = ShizukuManager.exec("dumpsys SurfaceFlinger --latency '$safeLayer' 2>/dev/null")
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 4) return FpsResult(0, 0f, "short-sf")

        val presentTimes = mutableListOf<Long>()
        for (i in 1 until lines.size) {
            val cols = lines[i].split("\\s+".toRegex())
            if (cols.size >= 3) {
                val present = cols[1].toLongOrNull() ?: continue
                if (present > 0L && present < Long.MAX_VALUE / 2) {
                    presentTimes.add(present)
                }
            }
        }
        if (presentTimes.size < 4) return FpsResult(0, 0f, "few-frames")

        val latest = presentTimes.last()
        val windowStart = latest - 1_000_000_000L // últimos 1s
        val inWindow = presentTimes.filter { it >= windowStart }
        if (inWindow.size < 2) {
            // Se não atualizou no último segundo, jogo pode estar pausado ou estático.
            if (latest == lastTimestampNs) return FpsResult(0, 0f, "static")
            lastTimestampNs = latest
            return FpsResult(0, 0f, "slow")
        }

        lastTimestampNs = latest
        val spanNs = (inWindow.last() - inWindow.first()).coerceAtLeast(1L)
        val fps = ((inWindow.size - 1) * 1_000_000_000.0 / spanNs).toInt().coerceIn(1, 240)
        val frameMs = (1000f / fps.toFloat()).coerceIn(1f, 250f)
        return FpsResult(fps, frameMs, "sf")
    }

    private fun readGfxInfo(pkg: String): FpsResult {
        val safePkg = pkg.replace("[^A-Za-z0-9._]".toRegex(), "")
        val out = ShizukuManager.exec("dumpsys gfxinfo $safePkg 2>/dev/null | head -n 40")
        val regex = Regex("(\\d+(?:\\.\\d+)?)th percentile:\\s*(\\d+)ms")
        val m = regex.find(out) ?: return FpsResult(0, 0f, "gfx-none")
        val ms = m.groupValues[2].toFloatOrNull() ?: return FpsResult(0, 0f, "gfx-err")
        if (ms <= 0f) return FpsResult(0, 0f, "gfx-zero")
        val fps = (1000f / ms).toInt().coerceIn(1, 144)
        return FpsResult(fps, ms, "gfx")
    }
}
