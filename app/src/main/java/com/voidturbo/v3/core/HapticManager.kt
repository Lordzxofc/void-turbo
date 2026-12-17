package com.voidturbo.v3.core

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.voidturbo.v3.data.AppPrefs

object HapticManager {
    private fun vibrator(context: Context): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }.getOrNull()

    fun tick(context: Context) {
        if (!AppPrefs.getSettings().hapticsEnabled) return
        val v = vibrator(context) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else {
                v.vibrate(VibrationEffect.createOneShot(18L, 120))
            }
        }
    }

    fun heavy(context: Context) {
        if (!AppPrefs.getSettings().hapticsEnabled) return
        val v = vibrator(context) ?: return
        runCatching {
            v.vibrate(VibrationEffect.createOneShot(38L, 200))
        }
    }
}
