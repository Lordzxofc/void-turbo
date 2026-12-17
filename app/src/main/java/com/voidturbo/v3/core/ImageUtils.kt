package com.voidturbo.v3.core

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.Drawable
import android.widget.ImageView

object ImageUtils {
    fun loadAppIcon(context: Context, packageName: String): Drawable? = runCatching {
        context.packageManager.getApplicationIcon(packageName)
    }.getOrNull()

    fun loadAppLabel(context: Context, packageName: String): String = runCatching {
        val ai = context.packageManager.getApplicationInfo(packageName, 0)
        context.packageManager.getApplicationLabel(ai).toString()
    }.getOrDefault(packageName)

    fun isPackageInstalled(context: Context, packageName: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES)
        true
    }.getOrDefault(false)

    fun applyMono(iv: ImageView, mono: Boolean) {
        if (mono) {
            val cm = ColorMatrix().apply { setSaturation(0f) }
            iv.colorFilter = ColorMatrixColorFilter(cm)
        } else {
            iv.clearColorFilter()
        }
    }

    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()

    fun dpF(context: Context, value: Float): Float =
        value * context.resources.displayMetrics.density
}
