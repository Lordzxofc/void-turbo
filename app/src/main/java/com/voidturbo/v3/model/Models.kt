package com.voidturbo.v3.model

import org.json.JSONArray
import org.json.JSONObject

enum class AccentTheme(val id: String, val label: String, val colorHex: Int) {
    CYAN("cyan", "Ciano VOID", 0xFF00E5FF.toInt()),
    MONO("mono", "Mono Branco", 0xFFE2E8F0.toInt()),
    CRIMSON("crimson", "Carmesim", 0xFFFF3B5C.toInt()),
    AMBER("amber", "Âmbar", 0xFFFFB020.toInt());

    companion object {
        fun fromId(id: String?): AccentTheme = values().firstOrNull { it.id == id } ?: CYAN
    }
}

enum class ProfilePreset(val id: String, val label: String) {
    COOL("cool", "Frio"),
    BALANCED("balanced", "Padrão"),
    COMPETITIVE("competitive", "Competitivo"),
    CUSTOM("custom", "Custom");

    companion object {
        fun fromId(id: String?): ProfilePreset = values().firstOrNull { it.id == id } ?: COMPETITIVE
    }
}

enum class RefreshMode(val id: String, val label: String, val hz: Int) {
    SYSTEM("system", "Sistema", 0),
    HZ_60("hz60", "60 Hz", 60),
    HZ_120("hz120", "120 Hz", 120);

    companion object {
        fun fromId(id: String?): RefreshMode = values().firstOrNull { it.id == id } ?: HZ_120
    }
}

enum class HudStyle(val id: String, val label: String) {
    FULL("full", "Completo"),
    COMPACT("compact", "FPS + °C"),
    HIDDEN("hidden", "Oculto");

    companion object {
        fun fromId(id: String?): HudStyle = values().firstOrNull { it.id == id } ?: FULL
    }
}

enum class SidebarSide(val id: String, val label: String) {
    RIGHT("right", "Direita"),
    LEFT("left", "Esquerda");

    companion object {
        fun fromId(id: String?): SidebarSide = values().firstOrNull { it.id == id } ?: RIGHT
    }
}

enum class CrosshairStyle(val id: String, val label: String) {
    DOT("dot", "Ponto"),
    CROSS("cross", "Cruz"),
    CIRCLE("circle", "Círculo"),
    TACTICAL("tactical", "Tático"),
    X_MARK("xmark", "X");

    companion object {
        fun fromId(id: String?): CrosshairStyle = values().firstOrNull { it.id == id } ?: TACTICAL
    }
}

enum class KillMode(val id: String, val label: String) {
    NONE("none", "Não fechar"),
    LIGHT("light", "Leve (cache)"),
    SELECTIVE("selective", "Seletivo (seguro)");

    companion object {
        fun fromId(id: String?): KillMode = values().firstOrNull { it.id == id } ?: SELECTIVE
    }
}

data class CrosshairConfig(
    var enabled: Boolean = false,
    var style: CrosshairStyle = CrosshairStyle.TACTICAL,
    var color: Int = 0xFF00E5FF.toInt(),
    var sizeDp: Int = 18,
    var thicknessDp: Int = 2,
    var gapDp: Int = 4,
    var opacityPct: Int = 85,
    var offsetX: Int = 0,
    var offsetY: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("style", style.id)
        put("color", color)
        put("sizeDp", sizeDp)
        put("thicknessDp", thicknessDp)
        put("gapDp", gapDp)
        put("opacityPct", opacityPct)
        put("offsetX", offsetX)
        put("offsetY", offsetY)
    }

    companion object {
        fun fromJson(o: JSONObject?): CrosshairConfig {
            if (o == null) return CrosshairConfig()
            return CrosshairConfig(
                enabled = o.optBoolean("enabled", false),
                style = CrosshairStyle.fromId(o.optString("style")),
                color = o.optInt("color", 0xFF00E5FF.toInt()),
                sizeDp = o.optInt("sizeDp", 18).coerceIn(6, 48),
                thicknessDp = o.optInt("thicknessDp", 2).coerceIn(1, 6),
                gapDp = o.optInt("gapDp", 4).coerceIn(0, 16),
                opacityPct = o.optInt("opacityPct", 85).coerceIn(20, 100),
                offsetX = o.optInt("offsetX", 0).coerceIn(-120, 120),
                offsetY = o.optInt("offsetY", 0).coerceIn(-120, 120)
            )
        }
    }
}

data class GameProfile(
    var preset: ProfilePreset = ProfilePreset.COMPETITIVE,
    var refreshMode: RefreshMode = RefreshMode.HZ_120,
    var dndEnabled: Boolean = true,
    var hudStyle: HudStyle = HudStyle.FULL,
    var killMode: KillMode = KillMode.SELECTIVE,
    var lockBrightness: Boolean = false,
    var brightnessPct: Int = 60,
    var adjustMediaVolume: Boolean = false,
    var mediaVolumePct: Int = 70,
    var edgeTouchGuard: Boolean = false,
    var crosshair: CrosshairConfig = CrosshairConfig(),
    var compileStatus: String = "Não verificado"
) {
    fun applyPreset(target: ProfilePreset) {
        preset = target
        when (target) {
            ProfilePreset.COOL -> {
                refreshMode = RefreshMode.HZ_60
                dndEnabled = true
                killMode = KillMode.LIGHT
                lockBrightness = true
                brightnessPct = 45
                hudStyle = HudStyle.COMPACT
            }
            ProfilePreset.BALANCED -> {
                refreshMode = RefreshMode.SYSTEM
                dndEnabled = false
                killMode = KillMode.LIGHT
                lockBrightness = false
                hudStyle = HudStyle.COMPACT
            }
            ProfilePreset.COMPETITIVE -> {
                refreshMode = RefreshMode.HZ_120
                dndEnabled = true
                killMode = KillMode.SELECTIVE
                lockBrightness = false
                hudStyle = HudStyle.FULL
            }
            ProfilePreset.CUSTOM -> Unit
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("preset", preset.id)
        put("refreshMode", refreshMode.id)
        put("dndEnabled", dndEnabled)
        put("hudStyle", hudStyle.id)
        put("killMode", killMode.id)
        put("lockBrightness", lockBrightness)
        put("brightnessPct", brightnessPct)
        put("adjustMediaVolume", adjustMediaVolume)
        put("mediaVolumePct", mediaVolumePct)
        put("edgeTouchGuard", edgeTouchGuard)
        put("crosshair", crosshair.toJson())
        put("compileStatus", compileStatus)
    }

    companion object {
        fun fromJson(o: JSONObject?): GameProfile {
            if (o == null) return GameProfile()
            return GameProfile(
                preset = ProfilePreset.fromId(o.optString("preset")),
                refreshMode = RefreshMode.fromId(o.optString("refreshMode")),
                dndEnabled = o.optBoolean("dndEnabled", true),
                hudStyle = HudStyle.fromId(o.optString("hudStyle")),
                killMode = KillMode.fromId(o.optString("killMode")),
                lockBrightness = o.optBoolean("lockBrightness", false),
                brightnessPct = o.optInt("brightnessPct", 60).coerceIn(10, 100),
                adjustMediaVolume = o.optBoolean("adjustMediaVolume", false),
                mediaVolumePct = o.optInt("mediaVolumePct", 70).coerceIn(0, 100),
                edgeTouchGuard = o.optBoolean("edgeTouchGuard", false),
                crosshair = CrosshairConfig.fromJson(o.optJSONObject("crosshair")),
                compileStatus = o.optString("compileStatus", "Não verificado")
            )
        }
    }
}

data class GameEntry(
    val packageName: String,
    var label: String,
    var profile: GameProfile = GameProfile()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("packageName", packageName)
        put("label", label)
        put("profile", profile.toJson())
    }

    companion object {
        fun fromJson(o: JSONObject): GameEntry = GameEntry(
            packageName = o.getString("packageName"),
            label = o.optString("label", o.getString("packageName")),
            profile = GameProfile.fromJson(o.optJSONObject("profile"))
        )
    }
}

data class SessionRecord(
    val id: Long,
    val packageName: String,
    val gameLabel: String,
    val presetLabel: String,
    val refreshModeLabel: String,
    val startTimeMs: Long,
    val durationSec: Int,
    val avgFps: Float,
    val minFps: Float,
    val maxFps: Float,
    val maxTempC: Float,
    val avgRamPct: Int,
    val maxRamPct: Int,
    val fpsSamples: List<Int> = emptyList(),
    val tempSamples: List<Float> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("packageName", packageName)
        put("gameLabel", gameLabel)
        put("presetLabel", presetLabel)
        put("refreshModeLabel", refreshModeLabel)
        put("startTimeMs", startTimeMs)
        put("durationSec", durationSec)
        put("avgFps", avgFps.toDouble())
        put("minFps", minFps.toDouble())
        put("maxFps", maxFps.toDouble())
        put("maxTempC", maxTempC.toDouble())
        put("avgRamPct", avgRamPct)
        put("maxRamPct", maxRamPct)
        put("fpsSamples", JSONArray(fpsSamples))
        put("tempSamples", JSONArray(tempSamples.map { it.toDouble() }))
    }

    companion object {
        fun fromJson(o: JSONObject): SessionRecord {
            val fpsArr = o.optJSONArray("fpsSamples")
            val fpsList = mutableListOf<Int>()
            if (fpsArr != null) {
                for (i in 0 until fpsArr.length()) fpsList.add(fpsArr.optInt(i))
            }
            val tmpArr = o.optJSONArray("tempSamples")
            val tmpList = mutableListOf<Float>()
            if (tmpArr != null) {
                for (i in 0 until tmpArr.length()) tmpList.add(tmpArr.optDouble(i).toFloat())
            }
            return SessionRecord(
                id = o.optLong("id", System.currentTimeMillis()),
                packageName = o.optString("packageName"),
                gameLabel = o.optString("gameLabel"),
                presetLabel = o.optString("presetLabel", "Padrão"),
                refreshModeLabel = o.optString("refreshModeLabel", "120 Hz"),
                startTimeMs = o.optLong("startTimeMs", 0L),
                durationSec = o.optInt("durationSec", 0),
                avgFps = o.optDouble("avgFps", 0.0).toFloat(),
                minFps = o.optDouble("minFps", 0.0).toFloat(),
                maxFps = o.optDouble("maxFps", 0.0).toFloat(),
                maxTempC = o.optDouble("maxTempC", 0.0).toFloat(),
                avgRamPct = o.optInt("avgRamPct", 0),
                maxRamPct = o.optInt("maxRamPct", 0),
                fpsSamples = fpsList,
                tempSamples = tmpList
            )
        }
    }
}

data class AppSettings(
    var accentTheme: AccentTheme = AccentTheme.CYAN,
    var soundEnabled: Boolean = true,
    var soundVolumePct: Int = 65,
    var hapticsEnabled: Boolean = true,
    var reduceAnimations: Boolean = false,
    var launchAnimationEnabled: Boolean = true,
    var monochromeIcons: Boolean = false,
    var defaultRefreshMode: RefreshMode = RefreshMode.HZ_120,
    var autoRestoreRefreshOnExit: Boolean = true,
    var thermalAlertC: Float = 42.0f,
    var thermalAutoDim: Boolean = true,
    var thermalSoundAlert: Boolean = true,
    var breakReminderMin: Int = 60,
    var hudStyle: HudStyle = HudStyle.FULL,
    var hudShowFps: Boolean = true,
    var hudShowFrameMs: Boolean = true,
    var hudShowTemp: Boolean = true,
    var hudShowRam: Boolean = true,
    var hudShowHz: Boolean = true,
    var hudShowBattery: Boolean = false,
    var hudShowClock: Boolean = false,
    var hudOpacityPct: Int = 68,
    var hudScalePct: Int = 100,
    var hudIntervalMs: Int = 1000,
    var hudPixelShift: Boolean = true,
    var sidebarSide: SidebarSide = SidebarSide.RIGHT,
    var handleOpacityPct: Int = 30,
    var handleYFraction: Float = 0.35f,
    var autoDetectGames: Boolean = true,
    var autoCloseSidebarSec: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("accentTheme", accentTheme.id)
        put("soundEnabled", soundEnabled)
        put("soundVolumePct", soundVolumePct)
        put("hapticsEnabled", hapticsEnabled)
        put("reduceAnimations", reduceAnimations)
        put("launchAnimationEnabled", launchAnimationEnabled)
        put("monochromeIcons", monochromeIcons)
        put("defaultRefreshMode", defaultRefreshMode.id)
        put("autoRestoreRefreshOnExit", autoRestoreRefreshOnExit)
        put("thermalAlertC", thermalAlertC.toDouble())
        put("thermalAutoDim", thermalAutoDim)
        put("thermalSoundAlert", thermalSoundAlert)
        put("breakReminderMin", breakReminderMin)
        put("hudStyle", hudStyle.id)
        put("hudShowFps", hudShowFps)
        put("hudShowFrameMs", hudShowFrameMs)
        put("hudShowTemp", hudShowTemp)
        put("hudShowRam", hudShowRam)
        put("hudShowHz", hudShowHz)
        put("hudShowBattery", hudShowBattery)
        put("hudShowClock", hudShowClock)
        put("hudOpacityPct", hudOpacityPct)
        put("hudScalePct", hudScalePct)
        put("hudIntervalMs", hudIntervalMs)
        put("hudPixelShift", hudPixelShift)
        put("sidebarSide", sidebarSide.id)
        put("handleOpacityPct", handleOpacityPct)
        put("handleYFraction", handleYFraction.toDouble())
        put("autoDetectGames", autoDetectGames)
        put("autoCloseSidebarSec", autoCloseSidebarSec)
    }

    companion object {
        fun fromJson(o: JSONObject?): AppSettings {
            if (o == null) return AppSettings()
            return AppSettings(
                accentTheme = AccentTheme.fromId(o.optString("accentTheme")),
                soundEnabled = o.optBoolean("soundEnabled", true),
                soundVolumePct = o.optInt("soundVolumePct", 65).coerceIn(0, 100),
                hapticsEnabled = o.optBoolean("hapticsEnabled", true),
                reduceAnimations = o.optBoolean("reduceAnimations", false),
                launchAnimationEnabled = o.optBoolean("launchAnimationEnabled", true),
                monochromeIcons = o.optBoolean("monochromeIcons", false),
                defaultRefreshMode = RefreshMode.fromId(o.optString("defaultRefreshMode")),
                autoRestoreRefreshOnExit = o.optBoolean("autoRestoreRefreshOnExit", true),
                thermalAlertC = o.optDouble("thermalAlertC", 42.0).toFloat().coerceIn(36f, 48f),
                thermalAutoDim = o.optBoolean("thermalAutoDim", true),
                thermalSoundAlert = o.optBoolean("thermalSoundAlert", true),
                breakReminderMin = o.optInt("breakReminderMin", 60).coerceIn(0, 180),
                hudStyle = HudStyle.fromId(o.optString("hudStyle")),
                hudShowFps = o.optBoolean("hudShowFps", true),
                hudShowFrameMs = o.optBoolean("hudShowFrameMs", true),
                hudShowTemp = o.optBoolean("hudShowTemp", true),
                hudShowRam = o.optBoolean("hudShowRam", true),
                hudShowHz = o.optBoolean("hudShowHz", true),
                hudShowBattery = o.optBoolean("hudShowBattery", false),
                hudShowClock = o.optBoolean("hudShowClock", false),
                hudOpacityPct = o.optInt("hudOpacityPct", 68).coerceIn(25, 95),
                hudScalePct = o.optInt("hudScalePct", 100).coerceIn(75, 135),
                hudIntervalMs = o.optInt("hudIntervalMs", 1000).coerceIn(500, 2500),
                hudPixelShift = o.optBoolean("hudPixelShift", true),
                sidebarSide = SidebarSide.fromId(o.optString("sidebarSide")),
                handleOpacityPct = o.optInt("handleOpacityPct", 30).coerceIn(12, 85),
                handleYFraction = o.optDouble("handleYFraction", 0.35).toFloat().coerceIn(0.10f, 0.85f),
                autoDetectGames = o.optBoolean("autoDetectGames", true),
                autoCloseSidebarSec = o.optInt("autoCloseSidebarSec", 0).coerceIn(0, 60)
            )
        }
    }
}

data class SystemSnapshot(
    val batteryPct: Int = 0,
    val tempC: Float = 0f,
    val charging: Boolean = false,
    val ramUsedPct: Int = 0,
    val ramAvailMb: Int = 0,
    val ramTotalMb: Int = 0,
    val currentHz: Int = 60,
    val clockText: String = "00:00"
)
