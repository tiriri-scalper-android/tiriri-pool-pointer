package com.tiriri.poolpointer

import android.app.Service
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import kotlin.math.max
import kotlin.math.min

class PointerService : Service() {

    private lateinit var wm: WindowManager
    private var guide: GuideView? = null
    private var panel: LinearLayout? = null
    private var handle: View? = null
    private var handleParams: WindowManager.LayoutParams? = null

    private var angle = 0f
    private var length = 520f
    private var visible = true
    private var pointX = 0f
    private var pointY = 0f

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        pointX = resources.displayMetrics.widthPixels * 0.30f
        pointY = resources.displayMetrics.heightPixels * 0.67f

        showGuide()
        showControls()
        showHandle()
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

    private fun showHandle() {
        val dot = object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 70, 190)
                style = Paint.Style.FILL
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                canvas.drawCircle(
                    width / 2f,
                    height / 2f,
                    18f,
                    paint
                )
            }
        }

        handle = dot

        val params = WindowManager.LayoutParams(
            64,
            64,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = (pointX - 32).toInt()
            y = (pointY - 32).toInt()
        }

        handleParams = params

        dot.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> true

                MotionEvent.ACTION_MOVE -> {
                    params.x = (event.rawX - 32).toInt()
                    params.y = (event.rawY - 32).toInt()

                    pointX = params.x + 32f
                    pointY = params.y + 32f

                    wm.updateViewLayout(dot, params)
                    updateGuide()
                    true
                }

                else -> true
            }
        }

        wm.addView(dot, params)
    }

    private fun updateGuide() {
        guide?.setGuide(angle, length, visible, pointX, pointY)
    }

    override fun onDestroy() {
        guide?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }

        panel?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }

        handle?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
