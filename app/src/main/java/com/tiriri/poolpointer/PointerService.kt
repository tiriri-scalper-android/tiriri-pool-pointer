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
import kotlin.math.atan2
import kotlin.math.hypot

class PointerService : Service() {

    private lateinit var wm: WindowManager
    private var guide: GuideView? = null
    private var panel: LinearLayout? = null
    private var startHandle: View? = null
    private var endHandle: View? = null

    private var angle = 0f
    private var length = 520f
    private var visible = true
    private var pointX = 0f
    private var pointY = 0f

    private var startParams: WindowManager.LayoutParams? = null
    private var endParams: WindowManager.LayoutParams? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        pointX = resources.displayMetrics.widthPixels * 0.30f
        pointY = resources.displayMetrics.heightPixels * 0.67f

        showGuide()
        showControls()
        showStartHandle()
        showEndHandle()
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

        addButton("LINE") {
            visible = !visible
            updateGuide()
            updateHandlesVisibility()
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

    private fun makeHandle(): View {
        return object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 70, 190)
                style = Paint.Style.FILL
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                canvas.drawCircle(width / 2f, height / 2f, 18f, paint)
            }
        }
    }

    private fun makeParams(x: Float, y: Float): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            64,
            64,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            this.x = (x - 32).toInt()
            this.y = (y - 32).toInt()
        }
    }

    private fun showStartHandle() {
        val dot = makeHandle()
        startHandle = dot
        val params = makeParams(pointX, pointY)
        startParams = params

        dot.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> true

                MotionEvent.ACTION_MOVE -> {
                    pointX = event.rawX
                    pointY = event.rawY
                    params.x = (pointX - 32).toInt()
                    params.y = (pointY - 32).toInt()
                    wm.updateViewLayout(dot, params)
                    updateGuide()
                    updateEndHandle()
                    true
                }

                else -> true
            }
        }

        wm.addView(dot, params)
    }

    private fun showEndHandle() {
        val dot = makeHandle()
        endHandle = dot

        val endX = pointX + length
        val endY = pointY

        val params = makeParams(endX, endY)
        endParams = params

        dot.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> true

                MotionEvent.ACTION_MOVE -> {
                    val endXNow = event.rawX
                    val endYNow = event.rawY

                    val dx = endXNow - pointX
                    val dy = endYNow - pointY

                    length = hypot(dx, dy).coerceAtLeast(40f)
                    angle = Math.toDegrees(
                        atan2(dy.toDouble(), dx.toDouble())
                    ).toFloat()

                    params.x = (endXNow - 32).toInt()
                    params.y = (endYNow - 32).toInt()

                    wm.updateViewLayout(dot, params)
                    updateGuide()
                    true
                }

                else -> true
            }
        }

        wm.addView(dot, params)
    }

    private fun updateEndHandle() {
        val params = endParams ?: return
        val dot = endHandle ?: return

        val radians = Math.toRadians(angle.toDouble())
        val endX = pointX + kotlin.math.cos(radians).toFloat() * length
        val endY = pointY + kotlin.math.sin(radians).toFloat() * length

        params.x = (endX - 32).toInt()
        params.y = (endY - 32).toInt()

        wm.updateViewLayout(dot, params)
    }

    private fun updateGuide() {
        guide?.setGuide(angle, length, visible, pointX, pointY)
    }

    private fun updateHandlesVisibility() {
        startHandle?.visibility = if (visible) View.VISIBLE else View.GONE
        endHandle?.visibility = if (visible) View.VISIBLE else View.GONE
    }

    override fun onDestroy() {
        guide?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }

        panel?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }

        startHandle?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }

        endHandle?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
