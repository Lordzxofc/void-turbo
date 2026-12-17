package com.voidturbo.v3.ui

import android.content.Context
import android.widget.ImageView
import android.widget.LinearLayout
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.ThemeManager

object DockAppAdapter {
    fun buildMiniIcon(context: Context, pkg: String, onRemove: (() -> Unit)? = null): ImageView {
        return ImageView(context).apply {
            setImageDrawable(ImageUtils.loadAppIcon(context, pkg))
            val p = ImageUtils.dp(context, 6)
            setPadding(p, p, p, p)
            background = ThemeManager.roundRect(ThemeManager.CARD_ELEVATED, ImageUtils.dpF(context, 10f), ThemeManager.BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(context, 42), ImageUtils.dp(context, 42)).apply {
                rightMargin = ImageUtils.dp(context, 6)
            }
            if (onRemove != null) setOnClickListener { onRemove() }
        }
    }
}
