package com.tiriri.poolpointer

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.RectF
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfFloat
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc

data class PoolVisionResult(
    val tableBounds: RectF?,
    val ballCenters: List<PointF>
)

/**
 * First-stage screen vision: find the blue felt region and circular ball candidates.
 * This is diagnostic only; it does not select a target ball or pocket.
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
            Imgproc.cvtColor(rgba, hsv, Imgproc.COLOR_RGBA2HSV)
            Core.inRange(
                hsv,
                Scalar(85.0, 45.0, 25.0),
                Scalar(140.0, 255.0, 255.0),
                mask
            )
            val kernel = Imgproc.getStructuringElement(
                Imgproc.MORPH_RECT,
                org.opencv.core.Size(9.0, 9.0)
            )
            Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_CLOSE, kernel)
            Imgproc.findContours(
                mask,
                contours,
                hierarchy,
                Imgproc.RETR_EXTERNAL,
                Imgproc.CHAIN_APPROX_SIMPLE
            )
            val largest = contours.maxByOrNull { Imgproc.contourArea(it) }
            var bounds: RectF? = null
            var ballPoints = emptyList<PointF>()
            if (largest != null && Imgproc.contourArea(largest) > bitmap.width * bitmap.height * 0.08) {
                val rect: Rect = Imgproc.boundingRect(largest)
                bounds = RectF(
                    rect.x.toFloat(), rect.y.toFloat(),
                    (rect.x + rect.width).toFloat(),
                    (rect.y + rect.height).toFloat()
                )
                val table = rgba.submat(rect)
                val gray = Mat()
                try {
                    Imgproc.cvtColor(table, gray, Imgproc.COLOR_RGBA2GRAY)
                    Imgproc.GaussianBlur(gray, gray, org.opencv.core.Size(7.0, 7.0), 1.5)
                    Imgproc.HoughCircles(
                        gray, circles, Imgproc.HOUGH_GRADIENT,
                        1.2, 12.0, 100.0, 17.0, 4, 22
                    )
                    val found = ArrayList<PointF>()
                    for (i in 0 until circles.cols()) {
                        val c = circles.get(0, i) ?: continue
                        if (c.size >= 3) {
                            found.add(PointF(c[0].toFloat() + rect.x, c[1].toFloat() + rect.y))
                        }
                    }
                    ballPoints = found
                } finally {
                    gray.release()
                    table.release()
                }
            }
            return PoolVisionResult(bounds, ballPoints)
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
