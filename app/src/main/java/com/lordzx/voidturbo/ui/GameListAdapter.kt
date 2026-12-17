package com.lordzx.voidturbo.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.lordzx.voidturbo.R
import com.lordzx.voidturbo.data.GameProfile
import com.lordzx.voidturbo.data.ThemeManager

class GameListAdapter(
    private val context: Context,
    private var games: List<GameProfile>,
    private var selectedPkg: String?,
    private val onSelect: (GameProfile) -> Unit
) : RecyclerView.Adapter<GameListAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val root: View = view.findViewById(R.id.gameItemRoot)
        val icon: ImageView = view.findViewById(R.id.imgGameIcon)
        val label: TextView = view.findViewById(R.id.txtGameLabel)
    }

    fun update(newGames: List<GameProfile>, newSelectedPkg: String?) {
        games = newGames
        selectedPkg = newSelectedPkg
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_game_rail, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = games[position]
        val isSelected = item.packageName == selectedPkg
        val accent = ThemeManager.accentColor()

        holder.label.text = item.label
        holder.label.setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#B3FFFFFF"))

        runCatching {
            holder.icon.setImageDrawable(context.packageManager.getApplicationIcon(item.packageName))
        }.onFailure {
            holder.icon.setImageResource(R.drawable.ic_gamepad)
        }

        if (isSelected) {
            holder.root.background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(ThemeManager.withAlpha(accent, 34), ThemeManager.withAlpha(accent, 6))
            ).apply {
                cornerRadius = ThemeManager.dp(context, 12f).toFloat()
                setStroke(ThemeManager.dp(context, 1f).coerceAtLeast(1), ThemeManager.withAlpha(accent, 52))
            }
        } else {
            holder.root.setBackgroundResource(R.drawable.bg_game_item_normal)
        }

        holder.root.setOnClickListener { onSelect(item) }
    }

    override fun getItemCount(): Int = games.size
}
