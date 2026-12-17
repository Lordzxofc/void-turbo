package com.voidturbo.v3.ui

import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.ThemeManager
import com.voidturbo.v3.data.AppPrefs
import com.voidturbo.v3.model.GameEntry

class GameListAdapter(
    private val onClick: (GameEntry) -> Unit
) : RecyclerView.Adapter<GameListAdapter.VH>() {

    private var items: List<GameEntry> = emptyList()
    private var selectedPkg: String? = null

    fun submit(list: List<GameEntry>, selected: String?) {
        items = list
        selectedPkg = selected
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val ctx = parent.context
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(ImageUtils.dp(ctx, 10), ImageUtils.dp(ctx, 8), ImageUtils.dp(ctx, 10), ImageUtils.dp(ctx, 8))
            layoutParams = RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.MATCH_PARENT,
                RecyclerView.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = ImageUtils.dp(ctx, 6)
            }
        }
        val icon = ImageView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(ctx, 36), ImageUtils.dp(ctx, 36))
        }
        val textCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ImageUtils.dp(ctx, 10), 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val title = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val sub = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.MONOSPACE
            maxLines = 1
        }
        textCol.addView(title)
        textCol.addView(sub)
        val dot = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ImageUtils.dp(ctx, 6), ImageUtils.dp(ctx, 6))
        }
        row.addView(icon)
        row.addView(textCol)
        row.addView(dot)
        return VH(row, icon, title, sub, dot)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val entry = items[position]
        val ctx = holder.row.context
        val selected = entry.packageName == selectedPkg
        val accent = ThemeManager.accent()
        val mono = AppPrefs.getSettings().monochromeIcons

        holder.row.background = if (selected) {
            ThemeManager.roundRect(ThemeManager.withAlpha(accent, 34), ImageUtils.dpF(ctx, 12f), accent, ImageUtils.dp(ctx, 1))
        } else {
            ThemeManager.roundRect(ThemeManager.CARD, ImageUtils.dpF(ctx, 12f), ThemeManager.BORDER, 1)
        }

        holder.icon.setImageDrawable(ImageUtils.loadAppIcon(ctx, entry.packageName))
        ImageUtils.applyMono(holder.icon, mono && !selected)
        holder.title.text = entry.label
        holder.title.setTextColor(if (selected) ThemeManager.TEXT_PRIMARY else ThemeManager.TEXT_SECONDARY)
        holder.sub.text = "${entry.profile.preset.label} • ${entry.profile.refreshMode.label}"
        holder.sub.setTextColor(if (selected) accent else ThemeManager.TEXT_MUTED)
        holder.dot.background = ThemeManager.roundRect(
            if (selected) accent else 0x00000000,
            ImageUtils.dpF(ctx, 4f)
        )
        holder.row.setOnClickListener {
            UiFactory.pressAnim(holder.row)
            onClick(entry)
        }
    }

    class VH(
        val row: LinearLayout,
        val icon: ImageView,
        val title: TextView,
        val sub: TextView,
        val dot: View
    ) : RecyclerView.ViewHolder(row)
}
