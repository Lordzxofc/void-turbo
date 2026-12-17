package com.voidturbo.v3.core

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.voidturbo.v3.R
import com.voidturbo.v3.data.AppPrefs

enum class Sfx {
    CLICK,
    TOGGLE_ON,
    TOGGLE_OFF,
    PANEL_OPEN,
    PANEL_CLOSE,
    BOOST,
    LAUNCH,
    COMPLETE,
    ALERT_THERMAL,
    SCREENSHOT
}

object SoundManager {
    private var pool: SoundPool? = null
    private val map = HashMap<Sfx, Int>()
    private var ready = false

    fun init(context: Context) {
        if (pool != null) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val sp = SoundPool.Builder()
            .setMaxStreams(5)
            .setAudioAttributes(attrs)
            .build()

        sp.setOnLoadCompleteListener { _, _, status ->
            if (status == 0) ready = true
        }

        val app = context.applicationContext
        map[Sfx.CLICK] = sp.load(app, R.raw.sfx_click, 1)
        map[Sfx.TOGGLE_ON] = sp.load(app, R.raw.sfx_toggle_on, 1)
        map[Sfx.TOGGLE_OFF] = sp.load(app, R.raw.sfx_toggle_off, 1)
        map[Sfx.PANEL_OPEN] = sp.load(app, R.raw.sfx_panel_open, 1)
        map[Sfx.PANEL_CLOSE] = sp.load(app, R.raw.sfx_panel_close, 1)
        map[Sfx.BOOST] = sp.load(app, R.raw.sfx_boost, 1)
        map[Sfx.LAUNCH] = sp.load(app, R.raw.sfx_launch, 1)
        map[Sfx.COMPLETE] = sp.load(app, R.raw.sfx_complete, 1)
        map[Sfx.ALERT_THERMAL] = sp.load(app, R.raw.sfx_alert_thermal, 1)
        map[Sfx.SCREENSHOT] = sp.load(app, R.raw.sfx_screenshot, 1)
        pool = sp
    }

    fun play(sfx: Sfx, forcePreview: Boolean = false) {
        val settings = AppPrefs.getSettings()
        if (!forcePreview && !settings.soundEnabled) return
        val sp = pool ?: return
        val id = map[sfx] ?: return
        if (!ready && id == 0) return
        val vol = (settings.soundVolumePct / 100f).coerceIn(0f, 1f)
        if (vol <= 0f && !forcePreview) return
        val finalVol = if (forcePreview && vol < 0.25f) 0.55f else vol
        runCatching {
            sp.play(id, finalVol, finalVol, 1, 0, 1.0f)
        }
    }

    fun release() {
        runCatching { pool?.release() }
        pool = null
        map.clear()
        ready = false
    }
}
