package com.voidturbo.v3.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import com.voidturbo.v3.R
import com.voidturbo.v3.core.HapticManager
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.Sfx
import com.voidturbo.v3.core.SoundManager
import com.voidturbo.v3.core.ThemeManager

object UiFactory {

    fun pressAnim(v: View) {
        v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(65L).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).setDuration(110L).start()
        }.start()
    }

    fun topBar(context: Context, title: String, subtitle: String? = null, onBack: () -> Unit): LinearLayout {
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ImageUtils.dp(context, 16), ImageUtils.dp(context, 10), ImageUtils.dp(context, 16), ImageUtils.dp(context, 10))
            setBackgroundColor(ThemeManager.SURFACE)
        }
        val back = ImageView(context).apply {
            setImageResource(R.drawable.ic_back)
            imageTintList = ColorStateList.valueOf(ThemeManager.TEXT_PRIMARY)
            val p = ImageUtils.dp(context, 7)
            setPadding(p, p, p, p)
            background = ThemeManager.roundRect(ThemeManager.CARD_ELEVATED, ImageUtils.dpF(context, 12f), ThemeManager.BORDER, 1)
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(context, 38), ImageUtils.dp(context, 38))
            setOnClickListener {
                HapticManager.tick(context)
                SoundManager.play(Sfx.CLICK)
                onBack()
            }
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ImageUtils.dp(context, 12), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(context).apply {
            text = title
            setTextColor(ThemeManager.TEXT_PRIMARY)
            typeface = Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        })
        if (!subtitle.isNullOrBlank()) {
            col.addView(TextView(context).apply {
                text = subtitle
                setTextColor(ThemeManager.TEXT_SECONDARY)
                typeface = Typeface.MONOSPACE
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            })
        }
        bar.addView(back)
        bar.addView(col)
        return bar
    }

    fun card(context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val p = ImageUtils.dp(context, 14)
        setPadding(p, p, p, p)
        background = ThemeManager.roundRect(ThemeManager.CARD, ImageUtils.dpF(context, 16f), ThemeManager.BORDER, 1)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = ImageUtils.dp(context, 10)
        }
    }

    fun sectionTitle(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        typeface = Typeface.MONOSPACE
        setTextColor(ThemeManager.accent())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        letterSpacing = 0.12f
        setPadding(0, 0, 0, ImageUtils.dp(context, 8))
    }

    fun toggleRow(context: Context, title: String, desc: String?, checked: Boolean, onToggle: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ImageUtils.dp(context, 7), 0, ImageUtils.dp(context, 7))
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = ImageUtils.dp(context, 12)
            }
        }
        col.addView(TextView(context).apply {
            text = title
            setTextColor(ThemeManager.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        })
        if (!desc.isNullOrBlank()) {
            col.addView(TextView(context).apply {
                text = desc
                setTextColor(ThemeManager.TEXT_SECONDARY)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            })
        }
        val sw = Switch(context).apply {
            isChecked = checked
            thumbTintList = ColorStateList.valueOf(if (checked) ThemeManager.accent() else ThemeManager.TEXT_SECONDARY)
            trackTintList = ColorStateList.valueOf(if (checked) ThemeManager.accentWithAlpha(95) else ThemeManager.BORDER)
            setOnCheckedChangeListener { _, isOn ->
                thumbTintList = ColorStateList.valueOf(if (isOn) ThemeManager.accent() else ThemeManager.TEXT_SECONDARY)
                trackTintList = ColorStateList.valueOf(if (isOn) ThemeManager.accentWithAlpha(95) else ThemeManager.BORDER)
                HapticManager.tick(context)
                SoundManager.play(if (isOn) Sfx.TOGGLE_ON else Sfx.TOGGLE_OFF)
                onToggle(isOn)
            }
        }
        row.addView(col)
        row.addView(sw)
        return row
    }

    fun sliderRow(
        context: Context,
        title: String,
        min: Int,
        max: Int,
        current: Int,
        suffix: String,
        onChange: (Int) -> Unit
    ): LinearLayout {
        val wrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, ImageUtils.dp(context, 6), 0, ImageUtils.dp(context, 6))
        }
        val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val titleTv = TextView(context).apply {
            text = title
            setTextColor(ThemeManager.TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val valTv = TextView(context).apply {
            text = "$current$suffix"
            typeface = Typeface.MONOSPACE
            setTextColor(ThemeManager.accent())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        }
        header.addView(titleTv)
        header.addView(valTv)

        val seek = SeekBar(context).apply {
            this.max = (max - min).coerceAtLeast(1)
            progress = (current - min).coerceIn(0, this.max)
            progressTintList = ColorStateList.valueOf(ThemeManager.accent())
            thumbTintList = ColorStateList.valueOf(ThemeManager.accent())
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    val v = p + min
                    valTv.text = "$v$suffix"
                    if (fromUser) onChange(v)
                }
                override fun onStartTrackingTouch(s: SeekBar?) = Unit
                override fun onStopTrackingTouch(s: SeekBar?) = Unit
            })
        }
        wrap.addView(header)
        wrap.addView(seek)
        return wrap
    }

    fun <T> pillSelector(
        context: Context,
        options: List<Pair<T, String>>,
        selected: T,
        onSelect: (T) -> Unit
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = ThemeManager.roundRect(ThemeManager.SURFACE, ImageUtils.dpF(context, 12f), ThemeManager.BORDER, 1)
            val p = ImageUtils.dp(context, 3)
            setPadding(p, p, p, p)
        }
        val views = mutableListOf<Pair<T, TextView>>()
        fun paint(sel: T) {
            val accent = ThemeManager.accent()
            views.forEach { (item, tv) ->
                val active = item == sel
                tv.background = if (active) ThemeManager.roundRect(accent, ImageUtils.dpF(context, 9f)) else null
                tv.setTextColor(if (active) 0xFF000000.toInt() else ThemeManager.TEXT_SECONDARY)
            }
        }
        options.forEach { (item, label) ->
            val tv = TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(ImageUtils.dp(context, 6), ImageUtils.dp(context, 9), ImageUtils.dp(context, 6), ImageUtils.dp(context, 9))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    HapticManager.tick(context)
                    SoundManager.play(Sfx.CLICK)
                    paint(item)
                    onSelect(item)
                }
            }
            views.add(item to tv)
            row.addView(tv)
        }
        paint(selected)
        return row
    }

    fun actionBtn(context: Context, text: String, primary: Boolean = false, onClick: () -> Unit): TextView = TextView(context).apply {
        this.text = text
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        setPadding(ImageUtils.dp(context, 12), ImageUtils.dp(context, 11), ImageUtils.dp(context, 12), ImageUtils.dp(context, 11))
        if (primary) {
            setTextColor(0xFF000000.toInt())
            background = ThemeManager.roundRect(ThemeManager.accent(), ImageUtils.dpF(context, 12f))
        } else {
            setTextColor(ThemeManager.TEXT_PRIMARY)
            background = ThemeManager.roundRect(ThemeManager.CARD_ELEVATED, ImageUtils.dpF(context, 12f), ThemeManager.BORDER, 1)
        }
        setOnClickListener {
            HapticManager.tick(context)
            SoundManager.play(Sfx.CLICK)
            pressAnim(this)
            onClick()
        }
    }
}
