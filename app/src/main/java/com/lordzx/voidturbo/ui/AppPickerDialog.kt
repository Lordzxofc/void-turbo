package com.lordzx.voidturbo.ui

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.lordzx.voidturbo.R
import com.lordzx.voidturbo.data.AppEntry
import com.lordzx.voidturbo.data.ThemeManager

object AppPickerDialog {

    fun loadLaunchableApps(context: Context): List<AppEntry> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(mainIntent, 0)
        val seen = mutableSetOf<String>()
        val list = mutableListOf<AppEntry>()
        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue
            val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
            val isGame = runCatching {
                val ai = ri.activityInfo.applicationInfo
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ai.category == ApplicationInfo.CATEGORY_GAME
                } else false
            }.getOrDefault(false)
            list.add(AppEntry(pkg, label, isGame))
        }
        return list.sortedWith(compareByDescending<AppEntry> { it.isGame }.thenBy { it.label.lowercase() })
    }

    fun show(
        context: Context,
        title: String,
        preselected: Set<String>,
        onSave: (List<AppEntry>) -> Unit
    ) {
        val allApps = loadLaunchableApps(context)
        val selected = preselected.toMutableSet()
        var filtered = allApps

        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_app_picker, null)
        dialog.setContentView(view)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        view.findViewById<TextView>(R.id.txtPickerTitle).text = title
        val saveBtn = view.findViewById<TextView>(R.id.btnPickerSave)
        val accent = ThemeManager.accentColor()
        saveBtn.background = ThemeManager.roundedDrawable(accent, 10f, context)
        saveBtn.setTextColor(ThemeManager.contrastOn(accent))

        val rv = view.findViewById<RecyclerView>(R.id.rvPicker)
        rv.layoutManager = LinearLayoutManager(context)

        val adapter = object : RecyclerView.Adapter<PickerVH>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PickerVH {
                return PickerVH(LayoutInflater.from(parent.context).inflate(R.layout.item_app_picker, parent, false))
            }

            override fun onBindViewHolder(holder: PickerVH, position: Int) {
                val app = filtered[position]
                holder.name.text = if (app.isGame) "${app.label}  ★" else app.label
                holder.pkg.text = app.packageName
                runCatching {
                    holder.icon.setImageDrawable(context.packageManager.getApplicationIcon(app.packageName))
                }.onFailure {
                    holder.icon.setImageResource(R.drawable.ic_apps)
                }
                holder.cb.setOnCheckedChangeListener(null)
                holder.cb.isChecked = app.packageName in selected
                holder.itemView.setOnClickListener {
                    val now = app.packageName !in selected
                    if (now) selected.add(app.packageName) else selected.remove(app.packageName)
                    holder.cb.isChecked = now
                }
                holder.cb.setOnCheckedChangeListener { _, checked ->
                    if (checked) selected.add(app.packageName) else selected.remove(app.packageName)
                }
            }

            override fun getItemCount(): Int = filtered.size
        }
        rv.adapter = adapter

        view.findViewById<EditText>(R.id.etPickerSearch).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val q = s?.toString()?.trim().orEmpty()
                filtered = if (q.isEmpty()) allApps else allApps.filter {
                    it.label.contains(q, true) || it.packageName.contains(q, true)
                }
                adapter.notifyDataSetChanged()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        view.findViewById<View>(R.id.btnPickerCancel).setOnClickListener { dialog.dismiss() }
        saveBtn.setOnClickListener {
            onSave(allApps.filter { it.packageName in selected })
            dialog.dismiss()
        }
        dialog.show()
    }

    private class PickerVH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.imgPickIcon)
        val name: TextView = v.findViewById(R.id.txtPickName)
        val pkg: TextView = v.findViewById(R.id.txtPickPkg)
        val cb: CheckBox = v.findViewById(R.id.cbPickSelected)
    }
}
