package com.lordzx.voidturbo.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.lordzx.voidturbo.R
import com.lordzx.voidturbo.data.SessionRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HistoryAdapter(
    private var items: List<SessionRecord>
) : RecyclerView.Adapter<HistoryAdapter.VH>() {

    private val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val game: TextView = v.findViewById(R.id.txtHistGame)
        val date: TextView = v.findViewById(R.id.txtHistDate)
        val stats: TextView = v.findViewById(R.id.txtHistStats)
    }

    fun update(newItems: List<SessionRecord>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        return VH(LayoutInflater.from(parent.context).inflate(R.layout.item_history, parent, false))
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val s = items[position]
        holder.game.text = s.gameLabel + if (s.usedShizuku) "  •  Shizuku" else ""
        holder.date.text = fmt.format(Date(s.startTimeMs))
        val mins = s.durationSec / 60
        val secs = s.durationSec % 60
        val fpsPart = if (s.avgFps > 0) "${s.avgFps} FPS médio" else "FPS —"
        val ramPart = if (s.minFreeRamMb > 0) "Mín RAM livre: ${s.minFreeRamMb} MB" else "RAM —"
        holder.stats.text = String.format(
            "Duração: %dm %ds  •  Pico: %.1f°C  •  %s  •  %s  •  Boosts: %d",
            mins, secs, s.maxTempC, fpsPart, ramPart, s.boostCount
        )
    }

    override fun getItemCount(): Int = items.size
}
