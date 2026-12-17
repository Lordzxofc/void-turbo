package com.voidturbo.v3.ui

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.voidturbo.v3.core.HapticManager
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.Sfx
import com.voidturbo.v3.core.SoundManager
import com.voidturbo.v3.core.ThemeManager

data class AppItem(val packageName: String, val label: String)

object AppPickerDialog {

    fun show(
        context: Context,
        title: String,
        excludedPkgs: Set<String> = emptySet(),
        onPick: (AppItem) -> Unit
    ) {
        val pm = context.packageManager
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = runCatching {
            pm.queryIntentActivities(launchIntent, 0)
                .map { ri ->
                    val pkg = ri.activityInfo.packageName
                    val label = ri.loadLabel(pm).toString()
                    AppItem(pkg, label)
                }
                .distinctBy { it.packageName }
                .filter { it.packageName != context.packageName && it.packageName !in excludedPkgs }
                .sortedBy { it.label.lowercase() }
        }.getOrDefault(emptyList())

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ImageUtils.dp(context, 16), ImageUtils.dp(context, 12), ImageUtils.dp(context, 16), ImageUtils.dp(context, 12))
            setBackgroundColor(ThemeManager.SURFACE)
        }
        val search = EditText(context).apply {
            hint = "Buscar app ou jogo..."
            setHintTextColor(ThemeManager.TEXT_MUTED)
            setTextColor(ThemeManager.TEXT_PRIMARY)
            setSingleLine(true)
            background = ThemeManager.roundRect(ThemeManager.CARD, ImageUtils.dpF(context, 10f), ThemeManager.BORDER, 1)
            setPadding(ImageUtils.dp(context, 12), ImageUtils.dp(context, 8), ImageUtils.dp(context, 12), ImageUtils.dp(context, 8))
        }
        container.addView(search)

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                ImageUtils.dp(context, 230)
            ).apply {
                topMargin = ImageUtils.dp(context, 10)
            }
        }
        val listLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listLayout)
        container.addView(scroll)

        val dialog = AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(title)
            .setView(container)
            .setNegativeButton("Fechar", null)
            .create()

        fun render(filter: String) {
            listLayout.removeAllViews()
            val q = filter.trim().lowercase()
            val filtered = if (q.isEmpty()) apps else apps.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
            filtered.take(100).forEach { app ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(ImageUtils.dp(context, 8), ImageUtils.dp(context, 7), ImageUtils.dp(context, 8), ImageUtils.dp(context, 7))
                    background = ThemeManager.roundRect(ThemeManager.CARD, ImageUtils.dpF(context, 10f))
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = ImageUtils.dp(context, 5)
                    }
                    setOnClickListener {
                        HapticManager.tick(context)
                        SoundManager.play(Sfx.CLICK)
                        onPick(app)
                        dialog.dismiss()
                    }
                }
                val icon = ImageView(context).apply {
                    setImageDrawable(ImageUtils.loadAppIcon(context, app.packageName))
                    layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(context, 30), ImageUtils.dp(context, 30))
                }
                val col = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(ImageUtils.dp(context, 10), 0, 0, 0)
                }
                col.addView(TextView(context).apply {
                    text = app.label
                    setTextColor(ThemeManager.TEXT_PRIMARY)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                })
                col.addView(TextView(context).apply {
                    text = app.packageName
                    setTextColor(ThemeManager.TEXT_MUTED)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                })
                row.addView(icon)
                row.addView(col)
                listLayout.addView(row)
            }
        }

        render("")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = render(s?.toString().orEmpty())
            override fun afterTextChanged(s: Editable?) = Unit
        })
        dialog.show()
    }
}
