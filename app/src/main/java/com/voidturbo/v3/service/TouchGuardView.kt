package com.voidturbo.v3.service

import android.content.Context
import android.graphics.Color
import android.view.MotionEvent
import android.view.View

/**
 * Escudo fino de borda que absorve toques acidentais da palma da mão durante jogos.
 */
class TouchGuardView(context: Context) : View(context) {
    init {
        setBackgroundColor(Color.argb(18, 0, 229, 255))
        setOnTouchListener { _, event ->
            event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE
        }
    }
}
