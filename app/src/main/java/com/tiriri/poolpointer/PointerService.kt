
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
private var reopenButton: View? = null
    private var visible = true
    private var mode = 0

    // Direct mode
    private var startX = 0f
    private var startY = 0f
    private var endX = 0f
    private var endY = 0f

    // Bank mode
    private var objectX = 0f
    private var objectY = 0f
    private var bounceX = 0f
    private var bounceY = 0f
    private var pocketX = 0f
    private var pocketY = 0f

    // Collision mode
    private var cueX = 0f
    private var cueY = 0f
    private var targetX = 0f
    private var targetY = 0f
    private var targetPocketX = 0f
    private var targetPocketY = 0f

    private val handles = mutableListOf<View>()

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

        cueX = width * 0.20f
        cueY = height * 0.65f
        targetX = width * 0.50f
        targetY = height * 0.45f
        targetPocketX = width * 0.80f
        targetPocketY = height * 0.25f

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

        // Direct mode handles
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

        // Bank mode handles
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

        // Collision mode handles
        addHandle(Color.GREEN, cueX, cueY) { x, y ->
            cueX = x
            cueY = y
            updateGuide()
        }

        addHandle(Color.BLUE, targetX, targetY) { x, y ->
            targetX = x
            targetY = y
            updateGuide()
        }

        addHandle(Color.RED, targetPocketX, targetPocketY) { x, y ->
            targetPocketX = x
            targetPocketY = y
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

        fun addButton(label: String, action: () -> Unit) {
            bar.addView(Button(this).apply {
                text = label
                textSize = 10f
                setOnClickListener { action() }
            })
        }

        addButton("DIRECT") {
            mode = 0
            updateVisibility()
            updateGuide()
        }

        addButton("BANK") {
            mode = 1
            updateVisibility()
            updateGuide()
        }

        addButton("COLLISION") {
            mode = 2
            updateVisibility()
            updateGuide()
        }

        addButton("LINE") {
            visible = !visible
            updateVisibility()
            updateGuide()
        }

        addButton("X") {
            stopSelf()
        }

        val moveButton = Button(this).apply {
    text = "MOVE"
    textSize = 10f
}
bar.addView(moveButton, 0)

panel = bar

val params = WindowManager.LayoutParams(
    WindowManager.LayoutParams.WRAP_CONTENT,
    WindowManager.LayoutParams.WRAP_CONTENT,
    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
    PixelFormat.TRANSLUCENT
).apply {
    gravity = Gravity.TOP or Gravity.LEFT
    x = 20
    y = 100
}

var startTouchX = 0f
var startTouchY = 0f
var startWindowX = 0
var startWindowY = 0

moveButton.setOnTouchListener { _, event ->
    when (event.action) {
        MotionEvent.ACTION_DOWN -> {
            startTouchX = event.rawX
            startTouchY = event.rawY
            startWindowX = params.x
            startWindowY = params.y
            true
        }

        MotionEvent.ACTION_MOVE -> {
            params.x = startWindowX +
                (event.rawX - startTouchX).toInt()
            params.y = startWindowY +
                (event.rawY - startTouchY).toInt()
            wm.updateViewLayout(bar, params)
            true
        }

        else -> true
    }
}

wm.addView(bar, params)
val hideButton = Button(this).apply {
    text = "HIDE"
    textSize = 12f
}

bar.addView(hideButton)

hideButton.setOnClickListener {
    bar.visibility = View.GONE
}

val reopen = Button(this).apply {
    text = "T"
    textSize = 14f
}

val reopenParams = WindowManager.LayoutParams(
    60,
    60,
    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
    PixelFormat.TRANSLUCENT
).apply {
    gravity = Gravity.TOP or Gravity.RIGHT
    x = 20
    y = 250
}

reopen.setOnClickListener {
    bar.visibility = View.VISIBLE
}

reopenButton = reopen
wm.addView(reopen, reopenParams)
val reopen = Button(this).apply {
    text = "T"
    textSize = 14f
}

val reopenParams = WindowManager.LayoutParams(
    60,
    60,
    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
    PixelFormat.TRANSLUCENT
).apply {
    gravity = Gravity.TOP or Gravity.RIGHT
    x = 20
    y = 250
}

reopen.setOnClickListener {
    bar.visibility = View.VISIBLE
}

reopenButton = reopen
wm.addView(reopen, reopenParams)
val hideButton = Button(this).apply {
    text = "HIDE"
    textSize = 10f
}

bar.addView(hideButton)

hideButton.setOnClickListener {
    bar.visibility = View.GONE
}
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

                else -> false
            }
        }

        handles.add(dot)
        wm.addView(dot, params)
    }

    private fun updateVisibility() {
        for (i in handles.indices) {
            val belongsToMode = when (mode) {
                0 -> i < 2
                1 -> i in 2..4
                else -> i in 5..7
            }

            handles[i].visibility =
                if (visible && belongsToMode) {
                    View.VISIBLE
                } else {
                    View.GONE
                }
        }
    }

    private fun updateGuide() {
        when (mode) {
            0 -> {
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

            1 -> {
                guide.setBankPath(
                    visible,
                    objectX,
                    objectY,
                    bounceX,
                    bounceY,
                    pocketX,
                    pocketY
                )
            }

            2 -> {
                guide.setCollisionGuide(
                    visible,
                    cueX,
                    cueY,
                    targetX,
                    targetY,
                    targetPocketX,
                    targetPocketY,
                    18f
                )
            }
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
