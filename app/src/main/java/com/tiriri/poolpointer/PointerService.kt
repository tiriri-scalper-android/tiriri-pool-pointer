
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

class PointerService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var guide: GuideView

    private var panel: LinearLayout? = null

    private var visible = true
    private var bankMode = false

    private var startX = 0f
    private var startY = 0f
    private var endX = 0f
    private var endY = 0f

    private var objectX = 0f
    private var objectY = 0f
    private var bounceX = 0f
    private var bounceY = 0f
    private var pocketX = 0f
    private var pocketY = 0f

    private val handles = mutableListOf<View>()
    private val handleParams =
        mutableListOf<WindowManager.LayoutParams>()

    override fun onCreate() {
        super.onCreate()

        wm = getSystemService(WINDOW_SERVICE) as WindowManager

        val width = resources.displayMetrics.widthPixels.toFloat()
        val height = resources.displayMetrics.heightPixels.toFloat()

        startX = width * 0.25f
        startY = height * 0.60f
        endX = width * 0.70f
        endY = height * 0.60f

        objectX = width * 0.30f
        objectY = height * 0.45f
        bounceX = width * 0.75f
        bounceY = height * 0.45f
        pocketX = width * 0.80f
        pocketY = height * 0.75f

        guide = GuideView(this)

        val guideParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )

        wm.addView(guide, guideParams)

        showControls()

        addHandle(Color.GREEN, startX, startY) { x, y ->
            startX = x
            startY = y
            updateGuide()
        }

        addHandle(Color.RED, endX, endY) { x, y ->
            endX = x
            endY = y
            updateGuide()
        }

        addHandle(Color.GREEN, objectX, objectY) { x, y ->
            objectX = x
            objectY = y
            updateGuide()
        }

        addHandle(Color.YELLOW, bounceX, bounceY) { x, y ->
            bounceX = x
            bounceY = y
            updateGuide()
        }

        addHandle(Color.RED, pocketX, pocketY) { x, y ->
            pocketX = x
            pocketY = y
            updateGuide()
        }

        updateVisibility()
        updateGuide()
    }

    private fun showControls() {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.DKGRAY)
        }

        bar.addView(Button(this).apply {
            text = "DIRECT"
            setOnClickListener {
                bankMode = false
                updateVisibility()
                updateGuide()
            }
        })

        bar.addView(Button(this).apply {
            text = "BANK"
            setOnClickListener {
                bankMode = true
                updateVisibility()
                updateGuide()
            }
        })

        bar.addView(Button(this).apply {
            text = "LINE"
            setOnClickListener {
                visible = !visible
                updateVisibility()
                updateGuide()
            }
        })

        bar.addView(Button(this).apply {
            text = "X"
            setOnClickListener {
                stopSelf()
            }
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

    private fun addHandle(
        color: Int,
        initialX: Float,
        initialY: Float,
        onMove: (Float, Float) -> Unit
    ) {
        val dot = object : View(this) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }

            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                paint.color = color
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

        val params = WindowManager.LayoutParams(
            72,
            72,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = (initialX - 36).toInt()
            y = (initialY - 36).toInt()
        }

        dot.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> true

                MotionEvent.ACTION_MOVE,
                MotionEvent.ACTION_UP -> {
                    val x = event.rawX
                    val y = event.rawY

                    params.x = (x - 36).toInt()
                    params.y = (y - 36).toInt()

                    wm.updateViewLayout(dot, params)
                    onMove(x, y)
                    true
                }

                else -> true
            }
        }

        handles.add(dot)
        handleParams.add(params)
        wm.addView(dot, params)
    }

    private fun updateVisibility() {
        for (i in handles.indices) {
            val directHandle = i < 2
            val show = visible &&
                if (bankMode) !directHandle else directHandle

            handles[i].visibility =
                if (show) View.VISIBLE else View.GONE
        }
    }

    private fun updateGuide() {
        if (bankMode) {
            guide.setBankPath(
                visible,
                objectX,
                objectY,
                bounceX,
                bounceY,
                pocketX,
                pocketY
            )
        } else {
            val dx = endX - startX
            val dy = endY - startY
            val length = kotlin.math.hypot(dx, dy)

            val angle = Math.toDegrees(
                kotlin.math.atan2(
                    dy.toDouble(),
                    dx.toDouble()
                )
            ).toFloat()

            guide.setGuide(
                angle,
                length,
                visible,
                startX,
                startY
            )
        }
    }

    override fun onDestroy() {
        try {
            wm.removeView(guide)
        } catch (_: Exception) {}

        panel?.let {
            try {
                wm.removeView(it)
            } catch (_: Exception) {}
        }

        handles.forEach {
            try {
                wm.removeView(it)
            } catch (_: Exception) {}
        }

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
