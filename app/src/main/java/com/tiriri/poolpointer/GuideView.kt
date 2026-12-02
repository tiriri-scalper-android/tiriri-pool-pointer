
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
        strokeWidth = 5f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private var angleDeg = 0f
    private var lineLength = 520f
    private var shown = true
    private var pointX = 0f
    private var pointY = 0f

    private var bankMode = false
    private var objectX = 0f
    private var objectY = 0f
    private var bounceX = 0f
    private var bounceY = 0f
    private var pocketX = 0f
    private var pocketY = 0f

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
        bankMode = false
        postInvalidate()
    }

    fun setBankPath(
        visible: Boolean,
        startX: Float,
        startY: Float,
        cushionX: Float,
        cushionY: Float,
        targetX: Float,
        targetY: Float
    ) {
        bankMode = true
        shown = visible

        objectX = startX
        objectY = startY
        bounceX = cushionX
        bounceY = cushionY
        pocketX = targetX
        pocketY = targetY

        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if (!shown) return

        if (bankMode) {
            paint.color = Color.YELLOW
            paint.strokeWidth = 6f
            canvas.drawLine(
                objectX, objectY,
                bounceX, bounceY, paint
            )

            paint.color = Color.CYAN
            canvas.drawLine(
                bounceX, bounceY,
                pocketX, pocketY, paint
            )

            paint.style = Paint.Style.FILL

            paint.color = Color.GREEN
            canvas.drawCircle(objectX, objectY, 13f, paint)

            paint.color = Color.YELLOW
            canvas.drawCircle(bounceX, bounceY, 13f, paint)

            paint.color = Color.RED
            canvas.drawCircle(pocketX, pocketY, 13f, paint)

            paint.style = Paint.Style.STROKE
            return
        }

        val radians = Math.toRadians(angleDeg.toDouble())

        val endX = pointX +
            (cos(radians) * lineLength).toFloat()

        val endY = pointY +
            (sin(radians) * lineLength).toFloat()

        paint.color = Color.rgb(255, 70, 190)
        paint.strokeWidth = 6f

        canvas.drawLine(
            pointX, pointY,
            endX, endY, paint
        )

        paint.style = Paint.Style.FILL
        canvas.drawCircle(pointX, pointY, 8f, paint)
        canvas.drawCircle(endX, endY, 7f, paint)

        paint.style = Paint.Style.STROKE
    }
}
