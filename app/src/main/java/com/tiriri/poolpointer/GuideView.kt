
package com.tiriri.poolpointer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.view.View
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.hypot
import kotlin.math.atan2
import kotlin.math.PI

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
    private var collisionMode = false

    private var objectX = 0f
    private var objectY = 0f
    private var bounceX = 0f
    private var bounceY = 0f
    private var pocketX = 0f
    private var pocketY = 0f

    private var cueX = 0f
    private var cueY = 0f
    private var targetX = 0f
    private var targetY = 0f
    private var targetPocketX = 0f
    private var targetPocketY = 0f
    private var ballRadius = 18f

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
        collisionMode = false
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
        collisionMode = false
        shown = visible

        objectX = startX
        objectY = startY
        bounceX = cushionX
        bounceY = cushionY
        pocketX = targetX
        pocketY = targetY

        postInvalidate()
    }

    fun setCollisionGuide(
        visible: Boolean,
        cueBallX: Float,
        cueBallY: Float,
        objectBallX: Float,
        objectBallY: Float,
        pocketX: Float,
        pocketY: Float,
        radius: Float
    ) {
        collisionMode = true
        bankMode = false
        shown = visible

        cueX = cueBallX
        cueY = cueBallY
        targetX = objectBallX
        targetY = objectBallY
        targetPocketX = pocketX
        targetPocketY = pocketY
        ballRadius = radius.coerceAtLeast(1f)

        postInvalidate()
    }

    // Draw a route line with a clear direction arrow at its destination.
    private fun drawArrow(
        canvas: Canvas,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        headLength: Float = 22f
    ) {
        canvas.drawLine(startX, startY, endX, endY, paint)

        val angle = atan2(
            (endY - startY).toDouble(),
            (endX - startX).toDouble()
        )
        val spread = 0.55
        val leftX = endX - (headLength * kotlin.math.cos(angle - spread)).toFloat()
        val leftY = endY - (headLength * kotlin.math.sin(angle - spread)).toFloat()
        val rightX = endX - (headLength * kotlin.math.cos(angle + spread)).toFloat()
        val rightY = endY - (headLength * kotlin.math.sin(angle + spread)).toFloat()

        canvas.drawLine(endX, endY, leftX, leftY, paint)
        canvas.drawLine(endX, endY, rightX, rightY, paint)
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

        if (collisionMode) {

            val dx = targetPocketX - targetX
            val dy = targetPocketY - targetY
            val distance = hypot(dx, dy)

            if (distance < 1f) return

            val ux = dx / distance
            val uy = dy / distance

            // Extend the path beyond the near pocket lip.
            val clearanceDistance = ballRadius * 1.25f

            val entryX =
                targetPocketX + ux * clearanceDistance

            val entryY =
                targetPocketY + uy * clearanceDistance

            // Calculate the ghost-ball centre.
            val ghostX =
                targetX - ux * ballRadius * 2f

            val ghostY =
                targetY - uy * ballRadius * 2f

            // Object-ball contact point.
            val contactX =
                targetX - ux * ballRadius

            val contactY =
                targetY - uy * ballRadius

            // Object ball travel line through pocket entry.
            paint.color = Color.CYAN
            paint.strokeWidth = 6f
            drawArrow(
                canvas,
                targetX, targetY,
                entryX, entryY
            )

            // Cue ball aiming line.
            paint.color = Color.YELLOW
            paint.strokeWidth = 5f
            drawArrow(
                canvas,
                cueX, cueY,
                ghostX, ghostY
            )

            // Ghost ball.
            paint.style = Paint.Style.STROKE
            paint.color = Color.GREEN
            paint.strokeWidth = 4f
            canvas.drawCircle(
                ghostX, ghostY, ballRadius, paint
            )

            // Object ball.
            paint.color = Color.RED
            canvas.drawCircle(
                targetX, targetY, ballRadius, paint
            )

            // Contact point.
            paint.style = Paint.Style.FILL
            paint.color = Color.YELLOW
            canvas.drawCircle(
                contactX, contactY, 7f, paint
            )

            // Cue ball centre.
            paint.color = Color.WHITE
            canvas.drawCircle(cueX, cueY, 5f, paint)

            // Pocket marker.
            paint.color = Color.MAGENTA
            canvas.drawCircle(
                targetPocketX, targetPocketY, 8f, paint
            )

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
