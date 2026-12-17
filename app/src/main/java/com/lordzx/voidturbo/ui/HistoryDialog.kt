package com.lordzx.voidturbo.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.lordzx.voidturbo.R
import com.lordzx.voidturbo.data.AppPrefs
import com.lordzx.voidturbo.data.ThemeManager

object HistoryDialog {

    fun show(context: Context) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val v = LayoutInflater.from(context).inflate(R.layout.dialog_history, null)
        dialog.setContentView(v)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val accent = ThemeManager.accentColor()
        val closeBtn = v.findViewById<TextView>(R.id.btnHistClose)
        closeBtn.background = ThemeManager.roundedDrawable(accent, 10f, context)
        closeBtn.setTextColor(ThemeManager.contrastOn(accent))

        val rv = v.findViewById<RecyclerView>(R.id.rvHistory)
        val empty = v.findViewById<View>(R.id.txtHistEmpty)
        rv.layoutManager = LinearLayoutManager(context)

        val records = AppPrefs.getHistory()
        val adapter = HistoryAdapter(records)
        rv.adapter = adapter
        if (records.isEmpty()) {
            rv.visibility = View.GONE
            empty.visibility = View.VISIBLE
        }

        v.findViewById<View>(R.id.btnHistClear).setOnClickListener {
            AppPrefs.clearHistory()
            adapter.update(emptyList())
            rv.visibility = View.GONE
            empty.visibility = View.VISIBLE
        }
        closeBtn.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }
}
