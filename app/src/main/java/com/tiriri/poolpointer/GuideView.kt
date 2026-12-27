
package com.tiriri.poolpointer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.RectF
import android.graphics.PointF
import android.view.View
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.hypot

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
    private var detectedTable: RectF? = null
    private var detectedBalls: List<PointF> = emptyList()

    fun setVisionDebug(table: RectF?, balls: List<PointF>) {
        detectedTable = table
        detectedBalls = balls
        postInvalidate()
    }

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

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if (!shown) return

        // Vision diagnostics: magenta table boundary and white candidate ball centres.
        detectedTable?.let { bounds ->
            paint.color = Color.MAGENTA
            paint.strokeWidth = 4f
            paint.style = Paint.Style.STROKE
            canvas.drawRect(bounds, paint)
        }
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
            canvas.drawLine(
                targetX, targetY,
                entryX, entryY, paint
            )

            // Calculated cue direction: from cue-ball centre to the ghost-ball centre.
            val aimDx = ghostX - cueX
            val aimDy = ghostY - cueY
            val aimLength = hypot(aimDx, aimDy).coerceAtLeast(1f)
            val aimUx = aimDx / aimLength
            val aimUy = aimDy / aimLength

            // Automatic virtual aiming arm (cue shaft). It is recalculated from
            // the detected cue ball and the calculated ghost-ball contact point.
            val cueTipX = cueX - aimUx * ballRadius * 0.92f
            val cueTipY = cueY - aimUy * ballRadius * 0.92f
            val armLength = (ballRadius * 5.5f).coerceAtLeast(55f)
            val armEndX = cueX - aimUx * armLength
            val armEndY = cueY - aimUy * armLength

            paint.color = Color.rgb(225, 190, 135)
            paint.strokeWidth = (ballRadius * 0.48f).coerceIn(5f, 12f)
            canvas.drawLine(armEndX, armEndY, cueTipX, cueTipY, paint)

            // Dark handle band makes the rear of the virtual cue easier to see.
            paint.color = Color.rgb(95, 55, 30)
            paint.strokeWidth = (ballRadius * 0.62f).coerceIn(6f, 14f)
            val handleStartX = armEndX + aimUx * armLength * 0.12f
            val handleStartY = armEndY + aimUy * armLength * 0.12f
            canvas.drawLine(armEndX, armEndY, handleStartX, handleStartY, paint)

            // Fine centre line shows the exact corrected aiming direction.
            paint.color = Color.YELLOW
            paint.strokeWidth = 4f
            canvas.drawLine(cueX, cueY, ghostX, ghostY, paint)

            // Cue tip marker at the calculated contact-side edge of the cue ball.
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            canvas.drawCircle(cueTipX, cueTipY, (ballRadius * 0.22f).coerceAtLeast(3f), paint)
            paint.style = Paint.Style.STROKE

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
