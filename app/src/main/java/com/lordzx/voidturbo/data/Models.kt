package com.lordzx.voidturbo.data

data class GameProfile(
    val packageName: String,
    val label: String,
    val autoDnd: Boolean = true,
    val lockBrightness: Boolean = false,
    val brightnessLevel: Int = 185,
    val enableHud: Boolean = true,
    val enableCrosshair: Boolean = false,
    val autoBoost: Boolean = true,
    val refreshRate: Int = 0, // 0 = padrão do sistema, 60, 90 ou 120
    val useGameModePerformance: Boolean = true
)

data class SessionRecord(
    val id: Long,
    val packageName: String,
    val gameLabel: String,
    val startTimeMs: Long,
    val durationSec: Long,
    val maxTempC: Float,
    val minFreeRamMb: Long,
    val avgFps: Int,
    val boostCount: Int,
    val usedShizuku: Boolean
)

data class ThemeConfig(
    val isGraphite: Boolean = false,
    val accentHex: String = "#FFFFFF",
    val handleOnRight: Boolean = true,
    val handleOpacity: Int = 75, // 20..100
    val hudOpacity: Int = 85,    // 20..100
    val crosshairStyle: String = "HYBRID", // DOT, PLUS, CIRCLE, HYBRID
    val crosshairColorHex: String = "#FFFFFF",
    val crosshairSizeDp: Int = 24,
    val crosshairOpacity: Int = 90,
    val shizukuEnabled: Boolean = true,
    val autoBoostGlobal: Boolean = true
)

data class PendingRestore(
    val packageName: String,
    val changedDnd: Boolean = false,
    val previousDndFilter: Int = -1,
    val changedBrightness: Boolean = false,
    val previousBrightnessMode: Int = -1,
    val previousBrightnessValue: Int = -1,
    val changedRefreshRate: Boolean = false,
    val previousPeakHz: String = "",
    val previousMinHz: String = "",
    val previousUserHz: String = "",
    val changedGameMode: Boolean = false
)

data class AppEntry(
    val packageName: String,
    val label: String,
    val isGame: Boolean
)

data class TelemetrySnapshot(
    val batteryPct: Int,
    val isCharging: Boolean,
    val tempC: Float,
    val ramUsedPct: Int,
    val ramFreeMb: Long,
    val ramTotalMb: Long,
    val pingMs: Int
)

data class BoostReport(
    val stoppedCount: Int,
    val freedMb: Long,
    val usedShizuku: Boolean,
    val message: String
)

enum class ShizukuState(val label: String) {
    DISABLED("Desativado nas configs"),
    NOT_INSTALLED("Não instalado"),
    NOT_RUNNING("Shizuku fechado"),
    NO_PERMISSION("Sem permissão"),
    CONNECTING("Conectando serviço..."),
    ACTIVE("Ativo (UID 2000)")
}
