package com.tiriri.poolpointer

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.RectF
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.min

data class BallCandidate(
    val center: PointF,
    val radius: Float,
    val likelyCueBall: Boolean
)

data class PoolVisionResult(
    val tableBounds: RectF?,
    val ballCenters: List<PointF>,
    val cueBall: PointF?,
    val objectBalls: List<BallCandidate>,
    val ballRadius: Float
)

/**
 * First automatic classification stage. A unique low-saturation bright ball is
 * treated as a cue-ball candidate. This heuristic requires real-game validation.
 */
object PoolVision {
    fun detect(bitmap: Bitmap): PoolVisionResult? {
        val rgba = Mat()
        val hsv = Mat()
        val mask = Mat()
        val hierarchy = Mat()
        val contours = ArrayList<MatOfPoint>()
        val circles = Mat()
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, hsv, Imgproc.COLOR_RGB2HSV)
            Core.inRange(hsv, Scalar(85.0, 45.0, 25.0), Scalar(140.0, 255.0, 255.0), mask)
            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, org.opencv.core.Size(9.0, 9.0))
            Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_CLOSE, kernel)
            Imgproc.findContours(mask, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)

            val largest = contours.maxByOrNull { Imgproc.contourArea(it) }
            var bounds: RectF? = null
            val candidates = ArrayList<BallCandidate>()

            if (largest != null && Imgproc.contourArea(largest) > bitmap.width * bitmap.height * 0.08) {
                val rect: Rect = Imgproc.boundingRect(largest)
                bounds = RectF(rect.x.toFloat(), rect.y.toFloat(), (rect.x + rect.width).toFloat(), (rect.y + rect.height).toFloat())
                val table = rgba.submat(rect)
                val gray = Mat()
                try {
                    Imgproc.cvtColor(table, gray, Imgproc.COLOR_RGBA2GRAY)
                    Imgproc.GaussianBlur(gray, gray, org.opencv.core.Size(7.0, 7.0), 1.5)
                    Imgproc.HoughCircles(gray, circles, Imgproc.HOUGH_GRADIENT, 1.2, 18.0, 100.0, 17.0, 5, 24)

                    for (i in 0 until circles.cols()) {
                        val c = circles.get(0, i) ?: continue
                        if (c.size < 3) continue
                        val localX = c[0].toInt()
                        val localY = c[1].toInt()
                        val radius = c[2].toFloat()
                        val sampleRadius = max(2, (radius * 0.55f).toInt())
                        val x1 = max(0, localX - sampleRadius)
                        val y1 = max(0, localY - sampleRadius)
                        val x2 = min(hsv.cols() - rect.x, localX + sampleRadius + 1)
                        val y2 = min(hsv.rows() - rect.y, localY + sampleRadius + 1)
                        if (x2 <= x1 || y2 <= y1) continue
                        val roi = hsv.submat(Rect(rect.x + x1, rect.y + y1, x2 - x1, y2 - y1))
                        val mean = Core.mean(roi)
                        roi.release()
                        val likelyCue = mean.\`val\`[1] < 72.0 && mean.\`val\`[2] > 135.0
                        candidates.add(BallCandidate(PointF(c[0].toFloat() + rect.x, c[1].toFloat() + rect.y), radius, likelyCue))
                    }
                } finally {
                    gray.release()
                    table.release()
                }
            }

            val whiteCandidates = candidates.filter { it.likelyCueBall }
            val cue = if (whiteCandidates.size == 1) whiteCandidates.first().center else null
            val objects = candidates.filterNot { cue != null && it.center == cue }
            val averageRadius = if (candidates.isEmpty()) 12f else candidates.map { it.radius }.average().toFloat()
            return PoolVisionResult(bounds, candidates.map { it.center }, cue, objects, averageRadius)
        } finally {
            contours.forEach { it.release() }
            rgba.release()
            hsv.release()
            mask.release()
            hierarchy.release()
            circles.release()
        }
    }
}
