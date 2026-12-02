package com.tiriri.poolpointer

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.graphics.Color
import kotlin.math.max
import kotlin.math.min

class PointerService : Service() {

    private lateinit var wm: WindowManager
    private var guide: GuideView? = null
    private var panel: LinearLayout? = null
    private var angle = 0f
    private var length = 520f
    private var visible = true

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        showGuide()
        showControls()
    }

    private fun showGuide() {
        val view = GuideView(this)
        guide = view

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        wm.addView(view, params)
        updateGuide()
    }

    private fun showControls() {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(4, 4, 4, 4)
            setBackgroundColor(Color.DKGRAY)
        }

        fun addButton(label: String, action: () -> Unit) {
            bar.addView(Button(this).apply {
                text = label
                textSize = 11f
                setOnClickListener { action() }
            })
        }

        addButton("−") {
            angle -= 2f
            updateGuide()
        }

        addButton("+") {
            angle += 2f
            updateGuide()
        }

        addButton("LEN−") {
            length = max(120f, length - 60f)
            updateGuide()
        }

        addButton("LEN+") {
            length = min(1200f, length + 60f)
            updateGuide()
        }

        addButton("LINE") {
            visible = !visible
            updateGuide()
        }

        addButton("X") {
            stopSelf()
        }

        panel = bar

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 60
        }

        wm.addView(bar, params)
    }

    private fun updateGuide() {
        guide?.setGuide(angle, length, visible)
    }

    override fun onDestroy() {
        guide?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }

        panel?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
