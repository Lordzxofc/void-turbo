package com.lordzx.voidturbo.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import com.lordzx.voidturbo.R
import com.lordzx.voidturbo.data.GameProfile
import com.lordzx.voidturbo.data.ThemeManager

object GameProfileDialog {

    fun show(
        context: Context,
        profile: GameProfile,
        onSave: (GameProfile) -> Unit,
        onRemove: () -> Unit
    ) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val v = LayoutInflater.from(context).inflate(R.layout.dialog_game_profile, null)
        dialog.setContentView(v)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val accent = ThemeManager.accentColor()
        val btnSave = v.findViewById<TextView>(R.id.btnProfSave)
        btnSave.background = ThemeManager.roundedDrawable(accent, 10f, context)
        btnSave.setTextColor(ThemeManager.contrastOn(accent))

        v.findViewById<TextView>(R.id.txtProfTitle).text = "Perfil: ${profile.label}"
        val swDnd = v.findViewById<SwitchCompat>(R.id.swProfDnd).apply { isChecked = profile.autoDnd }
        val swHud = v.findViewById<SwitchCompat>(R.id.swProfHud).apply { isChecked = profile.enableHud }
        val swCross = v.findViewById<SwitchCompat>(R.id.swProfCrosshair).apply { isChecked = profile.enableCrosshair }
        val swBoost = v.findViewById<SwitchCompat>(R.id.swProfAutoBoost).apply { isChecked = profile.autoBoost }
        val swBright = v.findViewById<SwitchCompat>(R.id.swProfBrightness).apply { isChecked = profile.lockBrightness }
        val swMode = v.findViewById<SwitchCompat>(R.id.swProfGameMode).apply { isChecked = profile.useGameModePerformance }

        val txtBright = v.findViewById<TextView>(R.id.txtProfBrightness)
        val seekBright = v.findViewById<SeekBar>(R.id.seekProfBrightness).apply {
            progress = profile.brightnessLevel
        }
        txtBright.text = "Nível do brilho: ${profile.brightnessLevel * 100 / 255}%"
        seekBright.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                txtBright.text = "Nível do brilho: ${p.coerceAtLeast(10) * 100 / 255}%"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val rgHz = v.findViewById<RadioGroup>(R.id.rgProfHz)
        when (profile.refreshRate) {
            60 -> rgHz.check(R.id.rbHz60)
            90 -> rgHz.check(R.id.rbHz90)
            120 -> rgHz.check(R.id.rbHz120)
            else -> rgHz.check(R.id.rbHzDefault)
        }

        v.findViewById<View>(R.id.btnProfCancel).setOnClickListener { dialog.dismiss() }
        v.findViewById<View>(R.id.btnProfRemove).setOnClickListener {
            onRemove()
            dialog.dismiss()
        }
        btnSave.setOnClickListener {
            val hz = when (rgHz.checkedRadioButtonId) {
                R.id.rbHz60 -> 60
                R.id.rbHz90 -> 90
                R.id.rbHz120 -> 120
                else -> 0
            }
            onSave(
                profile.copy(
                    autoDnd = swDnd.isChecked,
                    enableHud = swHud.isChecked,
                    enableCrosshair = swCross.isChecked,
                    autoBoost = swBoost.isChecked,
                    lockBrightness = swBright.isChecked,
                    brightnessLevel = seekBright.progress.coerceIn(10, 255),
                    useGameModePerformance = swMode.isChecked,
                    refreshRate = hz
                )
            )
            dialog.dismiss()
        }
        dialog.show()
    }
}
