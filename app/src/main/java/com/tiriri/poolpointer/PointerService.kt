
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
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class PointerService : Service() {

    private lateinit var wm: WindowManager
    private var guide: GuideView? = null
    private var panel: LinearLayout? = null
    private var startHandle: View? = null
    private var endHandle: View? = null

    private var pointX = 0f
    private var pointY = 0f
    private var endX = 0f
    private var endY = 0f
    private var visible = true

    private var startParams: WindowManager.LayoutParams? = null
    private var endParams: WindowManager.LayoutParams? = null

    override fun onCreate() {
        super.onCreate()

        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        pointX = resources.displayMetrics.widthPixels * 0.25f
        pointY = resources.displayMetrics.heightPixels * 0.60f
        endX = resources.displayMetrics.widthPixels * 0.75f
        endY = pointY

        showGuide()
        showControls()
        showStartHandle()
        showEndHandle()
    }

    private fun showGuide() {
        guide = GuideView(this)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        wm.addView(guide, params)
        updateGuide()
    }

    private fun showControls() {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.DKGRAY)
        }

        bar.addView(Button(this).apply {
            text = "LINE"
            setOnClickListener {
                visible = !visible
                updateGuide()
                startHandle?.visibility =
                    if (visible) View.VISIBLE else View.GONE
                endHandle?.visibility =
                    if (visible) View.VISIBLE else View.GONE
            }
        })

        bar.addView(Button(this).apply {
            text = "X"
            setOnClickListener { stopSelf() }
        })

        panel = bar

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = 40
        }

        wm.addView(bar, params)
    }

    private fun makeHandle(color: Int): View {
        return object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                canvas.drawCircle(
                    width / 2f,
                    height / 2f,
                    25f,
                    paint
                )
                paint.color = Color.WHITE
                canvas.drawCircle(
                    width / 2f,
                    height / 2f,
                    9f,
                    paint
                )
            }
        }
    }

    private fun makeParams(x: Float, y: Float):
        WindowManager.LayoutParams {

        return WindowManager.LayoutParams(
            72,
            72,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            this.x = (x - 36).toInt()
            this.y = (y - 36).toInt()
        }
    }

    private fun showStartHandle() {
        val dot = makeHandle(Color.rgb(0, 220, 100))
        startHandle = dot

        val params = makeParams(pointX, pointY)
        startParams = params

        dot.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> true

                MotionEvent.ACTION_MOVE,
                MotionEvent.ACTION_UP -> {
                    pointX = event.rawX
                    pointY = event.rawY

                    params.x = (pointX - 36).toInt()
                    params.y = (pointY - 36).toInt()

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
        val dot = makeHandle(Color.RED)
        endHandle = dot

        val params = makeParams(endX, endY)
        endParams = params

        dot.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> true

                MotionEvent.ACTION_MOVE,
                MotionEvent.ACTION_UP -> {
                    endX = event.rawX
                    endY = event.rawY

                    params.x = (endX - 36).toInt()
                    params.y = (endY - 36).toInt()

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

        params.x = (endX - 36).toInt()
        params.y = (endY - 36).toInt()

        wm.updateViewLayout(dot, params)
    }

    private fun updateGuide() {
        val dx = endX - pointX
        val dy = endY - pointY
        val length = hypot(dx, dy)
        val angle = Math.toDegrees(
            atan2(dy.toDouble(), dx.toDouble())
        ).toFloat()

        guide?.setGuide(
            angle,
            length,
            visible,
            pointX,
            pointY
        )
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
