package com.lordzx.voidturbo.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import com.lordzx.voidturbo.R

class DockAppAdapter(
    private val context: Context,
    private val packages: List<String>,
    private val onClick: (String) -> Unit
) : RecyclerView.Adapter<DockAppAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.imgDockIcon)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_dock_app, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val pkg = packages[position]
        runCatching {
            holder.icon.setImageDrawable(context.packageManager.getApplicationIcon(pkg))
        }.onFailure {
            holder.icon.setImageResource(R.drawable.ic_apps)
        }
        holder.itemView.setOnClickListener { onClick(pkg) }
    }

    override fun getItemCount(): Int = packages.size
}
