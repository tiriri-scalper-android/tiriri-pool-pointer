package com.tiriri.poolpointer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

class GuideView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 70, 190)
        strokeWidth = 6f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private var angleDeg = 0f
    private var lineLength = 520f
    private var shown = true
    private var pointX = 0f
    private var pointY = 0f

    fun setGuide(
        angle: Float,
        length: Float,
        visible: Boolean,
        x: Float,
        y: Float
    ) {
        angleDeg = angle
        lineLength = length
        shown = visible
        pointX = x
        pointY = y
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!shown) return

        val startX = pointX
        val startY = pointY
        val radians = Math.toRadians(angleDeg.toDouble())

        val endX = startX + (cos(radians) * lineLength).toFloat()
        val endY = startY + (sin(radians) * lineLength).toFloat()

        paint.alpha = 230
        canvas.drawLine(startX, startY, endX, endY, paint)

        paint.style = Paint.Style.FILL
        canvas.drawCircle(startX, startY, 8f, paint)
        canvas.drawCircle(endX, endY, 7f, paint)

        paint.style = Paint.Style.STROKE
    }
}
