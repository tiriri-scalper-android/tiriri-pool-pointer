
package com.tiriri.poolpointer

import android.app.Service
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import android.util.Log
import android.graphics.RectF
import android.graphics.PointF
import org.opencv.android.OpenCVLoader
import java.util.concurrent.Executors
class PointerService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var guide: GuideView
    private var panel: LinearLayout? = null
    private var reopenButton: View? = null

    private var visible = true
    private var mode = 0

    // Screen capture
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private val captureHandler = Handler(Looper.getMainLooper())

    private var detectedPower = -1
    private var isProcessingImage = false
    private var visionEnabled = false
    private var lastVisionTime = 0L
    private val visionExecutor = Executors.newSingleThreadExecutor()
private val textRecognizer by lazy {
    TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
}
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
    private val calibrationHandles = mutableListOf<View>()
    private var calibrationRect = RectF()
    private var calibratingTable = false
    private var latestVision: PoolVisionResult? = null
    private var manualTargetIndex = -1
    private val targetMarkers = mutableListOf<View>()
    private var autoShotEnabled = true
    private var visionScaleX = 1f
    private var visionScaleY = 1f
    private var previousVision: PoolVisionResult? = null
    private var stableVisionFrames = 0
    private var autoTargetCenter: PointF? = null

    private fun loadTableCalibration() {
        val prefs = getSharedPreferences("tiriri_pool", Context.MODE_PRIVATE)
        if (prefs.getBoolean("table_calibrated", false)) {
            calibrationRect = RectF(
                prefs.getFloat("left", 0f), prefs.getFloat("top", 0f),
                prefs.getFloat("right", 0f), prefs.getFloat("bottom", 0f)
            )
        }
    }

    private fun saveTableCalibration() {
        getSharedPreferences("tiriri_pool", Context.MODE_PRIVATE).edit()
            .putBoolean("table_calibrated", true)
            .putFloat("left", calibrationRect.left)
            .putFloat("top", calibrationRect.top)
            .putFloat("right", calibrationRect.right)
            .putFloat("bottom", calibrationRect.bottom)
            .apply()
        calibratingTable = false
        calibrationHandles.forEach { it.visibility = View.GONE }
        guide.setVisionDebug(RectF(calibrationRect), emptyList())
    }

    private fun showTableCalibration() {
        if (calibrationRect.isEmpty) {
            val w = resources.displayMetrics.widthPixels.toFloat()
            val h = resources.displayMetrics.heightPixels.toFloat()
            calibrationRect = RectF(w * 0.08f, h * 0.18f, w * 0.92f, h * 0.88f)
        }
        calibratingTable = true
        if (calibrationHandles.isEmpty()) {
            val colors = listOf(Color.CYAN, Color.CYAN, Color.CYAN, Color.CYAN)
            repeat(4) { index ->
                val dot = View(this).apply {
                    setBackgroundColor(colors[index])
                    setOnTouchListener { view, event ->
                        when (event.action) {
                            MotionEvent.ACTION_DOWN -> true
                            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                                val x = event.rawX
                                val y = event.rawY
                                when (index) {
                                    0 -> { calibrationRect.left = x; calibrationRect.top = y }
                                    1 -> { calibrationRect.right = x; calibrationRect.top = y }
                                    2 -> { calibrationRect.right = x; calibrationRect.bottom = y }
                                    3 -> { calibrationRect.left = x; calibrationRect.bottom = y }
                                }
                                normalizeCalibrationRect()
                                positionCalibrationHandles()
                                guide.setVisionDebug(RectF(calibrationRect), emptyList())
                                true
                            }
                            else -> false
                        }
                    }
                }
                val lp = WindowManager.LayoutParams(
                    48, 48,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply { gravity = Gravity.TOP or Gravity.LEFT }
                wm.addView(dot, lp)
                calibrationHandles.add(dot)
            }
        }
        calibrationHandles.forEach { it.visibility = View.VISIBLE }
        positionCalibrationHandles()
        guide.setVisionDebug(RectF(calibrationRect), emptyList())
    }

    private fun normalizeCalibrationRect() {
        val l = minOf(calibrationRect.left, calibrationRect.right)
        val r = maxOf(calibrationRect.left, calibrationRect.right)
        val t = minOf(calibrationRect.top, calibrationRect.bottom)
        val b = maxOf(calibrationRect.top, calibrationRect.bottom)
        calibrationRect.set(l, t, r, b)
    }

    private fun positionCalibrationHandles() {
        val points = listOf(
            Pair(calibrationRect.left, calibrationRect.top),
            Pair(calibrationRect.right, calibrationRect.top),
            Pair(calibrationRect.right, calibrationRect.bottom),
            Pair(calibrationRect.left, calibrationRect.bottom)
        )
        calibrationHandles.forEachIndexed { i, view ->
            val lp = view.layoutParams as WindowManager.LayoutParams
            lp.x = (points[i].first - 24f).toInt()
            lp.y = (points[i].second - 24f).toInt()
            wm.updateViewLayout(view, lp)
        }
    }

    override fun onCreate() {
        super.onCreate()

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        loadTableCalibration()
        visionEnabled = OpenCVLoader.initLocal()
        Log.d("TiririVision", "OpenCV ready: $visionEnabled")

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

    private fun createCaptureNotification(): Notification {
        val channelId = "tiriri_screen_capture"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Pool Pointer Screen Reading",
                NotificationManager.IMPORTANCE_LOW
            )

            val manager = getSystemService(
                NotificationManager::class.java
            )

            manager.createNotificationChannel(channel)
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
                .setContentTitle("Tiriri Pool Pointer")
                .setContentText("Screen capture is active")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setOngoing(true)
                .build()
        } else {
            Notification.Builder(this)
                .setContentTitle("Tiriri Pool Pointer")
                .setContentText("Screen capture is active")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .build()
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        startForeground(
            1,
            createCaptureNotification()
        )

        val resultCode = intent?.getIntExtra(
            "captureResultCode",
            0
        ) ?: 0

        @Suppress("DEPRECATION")
        val captureData = intent?.getParcelableExtra<Intent>(
            "captureData"
        )

        if (resultCode != 0 && captureData != null) {
            startScreenCapture(resultCode, captureData)
        }

        return START_NOT_STICKY
    }

    private fun startScreenCapture(
        resultCode: Int,
        data: Intent
    ) {
        val manager = getSystemService(
            Context.MEDIA_PROJECTION_SERVICE
        ) as MediaProjectionManager

        mediaProjection = manager.getMediaProjection(
            resultCode,
            data
        )

        val metrics = resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        val density = metrics.densityDpi

        imageReader = ImageReader.newInstance(
            width,
            height,
            PixelFormat.RGBA_8888,
            2
        )

        mediaProjection?.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    virtualDisplay?.release()
                    virtualDisplay = null

                    imageReader?.close()
                    imageReader = null

                    mediaProjection = null
                }
            },
            captureHandler
        )

        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "TiririPoolCapture",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader?.surface,
            null,
            captureHandler
        )
        imageReader?.setOnImageAvailableListener({ reader ->
    val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener

    if (isProcessingImage) {
        image.close()
        return@setOnImageAvailableListener
    }

    isProcessingImage = true

    try {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width
        val paddedWidth = image.width + rowPadding / pixelStride

        val bitmap = Bitmap.createBitmap(
            paddedWidth,
            image.height,
            Bitmap.Config.ARGB_8888
        )

        buffer.rewind()
        bitmap.copyPixelsFromBuffer(buffer)
        image.close()

        val left = (imageReader!!.width * 0.04f).toInt()
        val top = (imageReader!!.height * 0.75f).toInt()
        val right = (imageReader!!.width * 0.11f).toInt()
        val bottom = (imageReader!!.height * 0.84f).toInt()

        if (visionEnabled && System.currentTimeMillis() - lastVisionTime > 700L) {
            lastVisionTime = System.currentTimeMillis()
            val visionCopy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
            // Exclude ImageReader row-padding pixels from screen-coordinate scaling.
            val frameWidth = imageReader?.width ?: visionCopy.width
            val frameHeight = imageReader?.height ?: visionCopy.height
            visionExecutor.execute {
                try {
                    val rawResult = PoolVision.detect(visionCopy)
                    captureHandler.post {
                        val result = stabilizeVision(rawResult)
                        latestVision = result
                        val scaleX = resources.displayMetrics.widthPixels.toFloat() / frameWidth.toFloat()
                        val scaleY = resources.displayMetrics.heightPixels.toFloat() / frameHeight.toFloat()
                        visionScaleX = scaleX
                        visionScaleY = scaleY
                        guide.setVisionDebug(if (!calibrationRect.isEmpty) RectF(calibrationRect) else result?.tableBounds?.let {
                            RectF(it.left * scaleX, it.top * scaleY, it.right * scaleX, it.bottom * scaleY)
                        }, emptyList())
                        updateTargetMarkers(result, scaleX, scaleY)
                        if (mode == 2 && autoShotEnabled && stableVisionFrames >= 2) updateAutomaticAim()
                    }
                } catch (e: Exception) {
                    Log.e("TiririVision", "Frame analysis failed", e)
                } finally {
                    visionCopy.recycle()
                }
            }
        }

        val crop = Bitmap.createBitmap(
            bitmap,
            left,
            top,
            right - left,
            bottom - top
        )

        bitmap.recycle()

        val input = InputImage.fromBitmap(crop, 0)

        textRecognizer.process(input)
            .addOnSuccessListener { result ->
                val match = Regex("\\b(100|[1-9]?\\d)\\b")
                    .find(result.text)

                if (match != null) {
                    detectedPower = match.value.toInt()
                    Log.d("TiririPower", "Power: $detectedPower")
                }
            }
            .addOnCompleteListener {
                crop.recycle()
                isProcessingImage = false
            }

    } catch (e: Exception) {
        image.close()
        isProcessingImage = false
        Log.e("TiririPower", "OCR error", e)
    }

}, captureHandler)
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

        addButton("AUTO AIM") {
            mode = 2
            autoShotEnabled = true
            manualTargetIndex = -1
            autoTargetCenter = null
            updateVisibility()
            updateAutomaticAim()
        }

        addButton("AUTO") {
            autoShotEnabled = true
            manualTargetIndex = -1
            autoTargetCenter = null
            updateAutomaticAim()
        }

        addButton("TABLE") {
            showTableCalibration()
        }

        addButton("SAVE") {
            if (calibratingTable && calibrationRect.width() > 100f && calibrationRect.height() > 100f) {
                saveTableCalibration()
            }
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

        val hideButton = Button(this).apply {
            text = "HIDE"
            textSize = 12f
        }

        bar.addView(hideButton)

        hideButton.setOnClickListener {
            bar.visibility = View.GONE
        }

        wm.addView(bar, params)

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


    private fun pointDistance(a: PointF, b: PointF): Float =
        kotlin.math.hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()

    private fun stabilizeVision(raw: PoolVisionResult?): PoolVisionResult? {
        if (raw == null || raw.cueBall == null || raw.objectBalls.isEmpty()) {
            stableVisionFrames = 0
            previousVision = raw
            return raw
        }
        val ordered = raw.objectBalls.sortedWith(compareBy<BallCandidate> { it.center.y }.thenBy { it.center.x })
        val previous = previousVision
        var stable = false
        var smooth = false
        if (previous?.cueBall != null && previous.objectBalls.size == ordered.size) {
            val previousObjects = previous.objectBalls.sortedWith(compareBy<BallCandidate> { it.center.y }.thenBy { it.center.x })
            val maxMovement = maxOf(
                pointDistance(previous.cueBall, raw.cueBall),
                ordered.indices.maxOfOrNull { pointDistance(previousObjects[it].center, ordered[it].center) } ?: 0f
            )
            stable = maxMovement < 11f
            smooth = maxMovement < 48f
        }
        stableVisionFrames = if (stable) (stableVisionFrames + 1).coerceAtMost(10) else 0
        val previousObjects = previous?.objectBalls?.sortedWith(compareBy<BallCandidate> { it.center.y }.thenBy { it.center.x })
        val cue = if (smooth && previous?.cueBall != null) {
            PointF(previous.cueBall.x * 0.65f + raw.cueBall.x * 0.35f, previous.cueBall.y * 0.65f + raw.cueBall.y * 0.35f)
        } else raw.cueBall
        val objects = ordered.mapIndexed { index, ball ->
            val old = previousObjects?.getOrNull(index)
            if (smooth && old != null) BallCandidate(
                PointF(old.center.x * 0.65f + ball.center.x * 0.35f, old.center.y * 0.65f + ball.center.y * 0.35f),
                old.radius * 0.65f + ball.radius * 0.35f,
                false
            ) else ball
        }
        val result = PoolVisionResult(raw.tableBounds, listOf(cue) + objects.map { it.center }, cue, objects, raw.ballRadius)
        previousVision = result
        return result
    }

    private fun updateTargetMarkers(result: PoolVisionResult?, scaleX: Float, scaleY: Float) {
        val balls = result?.objectBalls ?: emptyList()
        while (targetMarkers.size < balls.size) {
            val index = targetMarkers.size
            val marker = object : View(this) {
                private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                override fun onDraw(canvas: Canvas) {
                    super.onDraw(canvas)
                    markerPaint.style = Paint.Style.STROKE
                    markerPaint.strokeWidth = if (manualTargetIndex == index) 3f else 2f
                    markerPaint.color = if (manualTargetIndex == index) Color.YELLOW else Color.CYAN
                    canvas.drawCircle(width / 2f, height / 2f, if (manualTargetIndex == index) 12f else 9f, markerPaint)
                }
            }
            marker.setOnClickListener {
                manualTargetIndex = index
                autoShotEnabled = false
                updateAutomaticAim()
                targetMarkers.forEach { it.invalidate() }
            }
            val lp = WindowManager.LayoutParams(
                40, 40,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.LEFT }
            wm.addView(marker, lp)
            targetMarkers.add(marker)
        }
        targetMarkers.forEachIndexed { i, marker ->
            if (i < balls.size) {
                val center = balls[i].center
                val lp = marker.layoutParams as WindowManager.LayoutParams
                lp.x = (center.x * scaleX - 20f).toInt()
                lp.y = (center.y * scaleY - 20f).toInt()
                marker.visibility = if (mode == 2 && stableVisionFrames >= 2) View.VISIBLE else View.GONE
                wm.updateViewLayout(marker, lp)
            } else {
                marker.visibility = View.GONE
            }
        }
    }

    private fun distanceToSegment(point: PointF, a: PointF, b: PointF): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared <= 0.001f) {
            return kotlin.math.hypot((point.x - a.x).toDouble(), (point.y - a.y).toDouble()).toFloat()
        }
        val t = (((point.x - a.x) * dx + (point.y - a.y) * dy) / lengthSquared).coerceIn(0f, 1f)
        val px = a.x + t * dx
        val py = a.y + t * dy
        return kotlin.math.hypot((point.x - px).toDouble(), (point.y - py).toDouble()).toFloat()
    }

    private fun updateAutomaticAim() {
        val result = latestVision ?: return
        val cue = result.cueBall ?: return
        val balls = result.objectBalls
        if (balls.isEmpty()) return

        val cueScreen = PointF(cue.x * visionScaleX, cue.y * visionScaleY)
        val table = if (!calibrationRect.isEmpty) RectF(calibrationRect) else result.tableBounds?.let {
            RectF(it.left * visionScaleX, it.top * visionScaleY, it.right * visionScaleX, it.bottom * visionScaleY)
        } ?: return
        val pockets = listOf(
            PointF(table.left, table.top),
            PointF((table.left + table.right) / 2f, table.top),
            PointF(table.right, table.top),
            PointF(table.left, table.bottom),
            PointF((table.left + table.right) / 2f, table.bottom),
            PointF(table.right, table.bottom)
        )

        data class Shot(val index: Int, val pocket: PointF, val score: Float)
        val shots = ArrayList<Shot>()
        val averageScale = (visionScaleX + visionScaleY) / 2f

        balls.forEachIndexed { index, ball ->
            val obj = PointF(ball.center.x * visionScaleX, ball.center.y * visionScaleY)
            val radius = (ball.radius * averageScale).coerceAtLeast(5f)
            pockets.forEach { pocket ->
                val dx = pocket.x - obj.x
                val dy = pocket.y - obj.y
                val objectDistance = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                val ux = dx / objectDistance
                val uy = dy / objectDistance
                val ghost = PointF(obj.x - ux * radius * 2f, obj.y - uy * radius * 2f)
                val cueDistance = kotlin.math.hypot((ghost.x - cueScreen.x).toDouble(), (ghost.y - cueScreen.y).toDouble()).toFloat()
                val cueDx = ghost.x - cueScreen.x
                val cueDy = ghost.y - cueScreen.y
                val cueLength = kotlin.math.hypot(cueDx.toDouble(), cueDy.toDouble()).toFloat().coerceAtLeast(1f)
                val alignment = ((cueDx / cueLength) * ux + (cueDy / cueLength) * uy).coerceIn(-1f, 1f)
                val cutPenalty = (1f - alignment) * 180f

                var blocked = false
                balls.forEachIndexed { otherIndex, other ->
                    if (otherIndex != index) {
                        val blocker = PointF(other.center.x * visionScaleX, other.center.y * visionScaleY)
                        val clearance = radius * 2.05f
                        if (distanceToSegment(blocker, cueScreen, ghost) < clearance ||
                            distanceToSegment(blocker, obj, pocket) < clearance
                        ) blocked = true
                    }
                }

                val margin = radius
                val ghostInside = ghost.x > table.left + margin &&
                    ghost.x < table.right - margin &&
                    ghost.y > table.top + margin &&
                    ghost.y < table.bottom - margin
                val blockedPenalty = if (blocked || !ghostInside) 12000f else 0f
                val score = cueDistance + objectDistance + cutPenalty + blockedPenalty
                shots.add(Shot(index, pocket, score))
            }
        }

        var chosen = if (!autoShotEnabled && manualTargetIndex in balls.indices) {
            shots.filter { it.index == manualTargetIndex }.minByOrNull { it.score }
        } else {
            shots.minByOrNull { it.score }
        } ?: return

        // Keep the current automatic target while it remains visible; do not jump
        // between balls because of tiny frame-to-frame score changes.
        if (autoShotEnabled) {
            val locked = autoTargetCenter
            if (locked != null) {
                val nearestIndex = balls.indices.minByOrNull { index ->
                    val p = PointF(balls[index].center.x * visionScaleX, balls[index].center.y * visionScaleY)
                    pointDistance(p, locked)
                }
                if (nearestIndex != null) {
                    val p = PointF(balls[nearestIndex].center.x * visionScaleX, balls[nearestIndex].center.y * visionScaleY)
                    if (pointDistance(p, locked) < maxOf(55f, result.ballRadius * visionScaleX * 3.5f)) {
                        chosen = shots.filter { it.index == nearestIndex }.minByOrNull { it.score } ?: chosen
                    } else autoTargetCenter = null
                }
            }
        }

        val target = balls[chosen.index]
        val pocket = chosen.pocket
        cueX = cueScreen.x
        cueY = cueScreen.y
        targetX = target.center.x * visionScaleX
        targetY = target.center.y * visionScaleY
        targetPocketX = pocket.x
        targetPocketY = pocket.y
        if (autoShotEnabled) autoTargetCenter = PointF(targetX, targetY)
        val radiusOnScreen = target.radius * averageScale
        guide.setCollisionGuide(
            visible, cueX, cueY, targetX, targetY,
            targetPocketX, targetPocketY, radiusOnScreen.coerceAtLeast(8f)
        )
    }

    private fun updateVisibility() {
        for (i in handles.indices) {
            val belongsToMode = when (mode) {
                0 -> i < 2
                1 -> i in 2..4
                else -> false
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
            visionExecutor.shutdownNow()
            textRecognizer.close()
            mediaProjection?.stop()
        } catch (_: Exception) {}

        try {
            virtualDisplay?.release()
        } catch (_: Exception) {}

        try {
            imageReader?.close()
        } catch (_: Exception) {}

        try {
            wm.removeView(guide)
        } catch (_: Exception) {}

        panel?.let {
            try {
                wm.removeView(it)
            } catch (_: Exception) {}
        }

        reopenButton?.let {
            try {
                wm.removeView(it)
            } catch (_: Exception) {}
        }

        calibrationHandles.forEach { try { wm.removeView(it) } catch (_: Exception) {} }
        targetMarkers.forEach { try { wm.removeView(it) } catch (_: Exception) {} }

        handles.forEach {
            try {
                wm.removeView(it)
            } catch (_: Exception) {}
        }

        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
