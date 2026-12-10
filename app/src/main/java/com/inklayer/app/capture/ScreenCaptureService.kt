package com.inklayer.app.capture

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.inklayer.app.InkLayerApp
import com.inklayer.app.R
import com.inklayer.app.core.StrokeSerializer
import com.inklayer.app.data.AnnotationRepository
import com.inklayer.app.data.AppDatabase
import com.inklayer.app.drawing.StrokeRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

/**
 * One-shot foreground service: grabs a single frame of the real screen via MediaProjection,
 * composites it with the currently visible ink strokes, and writes the result to app storage.
 * The capture surface is torn down immediately after the single frame is captured.
 */
class ScreenCaptureService : Service() {

    private val scope = CoroutineScope(Dispatchers.IO)
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var offsetX = 0
    private var offsetY = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val resultData = intent?.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        val strokesJson = intent?.getStringExtra(EXTRA_STROKES_JSON) ?: "[]"
        offsetX = intent?.getIntExtra(EXTRA_OFFSET_X, 0) ?: 0
        offsetY = intent?.getIntExtra(EXTRA_OFFSET_Y, 0) ?: 0

        if (resultData == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        val projection = projectionManager.getMediaProjection(resultCode, resultData) ?: run {
            stopSelf()
            return START_NOT_STICKY
        }
        mediaProjection = projection
        // Android 14+ refuses to start capture unless a callback is registered first.
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() = restoreOverlays()
        }, mainHandler)

        // Hide every InkLayer window (toolbar, bubble, live ink) so the screenshot shows only the
        // app underneath; the ink is then drawn onto it exactly once from the stroke data. The
        // delay also lets the system consent dialog finish disappearing.
        CaptureSignals.hideOverlays.value = true
        mainHandler.postDelayed({ captureOneFrame(strokesJson) }, SETTLE_DELAY_MS)
        return START_NOT_STICKY
    }

    private fun restoreOverlays() {
        CaptureSignals.hideOverlays.value = false
    }

    private fun captureOneFrame(strokesJson: String) {
        val bounds = getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds
        val width = bounds.width()
        val height = bounds.height()
        val density = resources.displayMetrics.densityDpi

        val reader = ImageReader.newInstance(width, height, android.graphics.PixelFormat.RGBA_8888, 2)
        imageReader = reader

        val projection = mediaProjection ?: run { stopSelf(); return }
        virtualDisplay = projection.createVirtualDisplay(
            "InkLayerCapture", width, height, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface, null, null
        )

        reader.setOnImageAvailableListener({ r ->
            val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            r.setOnImageAvailableListener(null, null)
            val bitmap = imageToBitmap(image, width, height)
            image.close()
            restoreOverlays()
            teardownProjection()
            onFrameCaptured(bitmap, width, height, strokesJson)
        }, mainHandler)
    }

    private fun imageToBitmap(image: android.media.Image, width: Int, height: Int): Bitmap {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * width
        val bitmap = Bitmap.createBitmap(width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888)
        bitmap.copyPixelsFromBuffer(buffer)
        return if (rowPadding == 0) bitmap else Bitmap.createBitmap(bitmap, 0, 0, width, height)
    }

    private fun onFrameCaptured(screenshot: Bitmap, width: Int, height: Int, strokesJson: String) {
        val composed = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(composed)
        canvas.drawBitmap(screenshot, 0f, 0f, null)
        val strokes = StrokeSerializer.fromJson(strokesJson)
        canvas.save()
        canvas.translate(offsetX.toFloat(), offsetY.toFloat())
        StrokeRenderer.draw(canvas, strokes)
        canvas.restore()

        val dir = File(filesDir, "annotations").apply { mkdirs() }
        val file = File(dir, "annotation_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out -> composed.compress(Bitmap.CompressFormat.PNG, 100, out) }

        val repository = AnnotationRepository(AppDatabase.getInstance(applicationContext).annotationDao())
        scope.launch {
            repository.save(file.absolutePath, strokes, width, height)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun teardownProjection() {
        virtualDisplay?.release()
        imageReader?.close()
        mediaProjection?.stop()
        virtualDisplay = null
        imageReader = null
        mediaProjection = null
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        restoreOverlays()
        teardownProjection()
        super.onDestroy()
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, InkLayerApp.CHANNEL_CAPTURE)
            .setContentTitle("Saving annotation")
            .setSmallIcon(R.drawable.ic_notification)
            .build()

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_STROKES_JSON = "strokes_json"
        const val EXTRA_OFFSET_X = "offset_x"
        const val EXTRA_OFFSET_Y = "offset_y"
        private const val NOTIFICATION_ID = 2001
        private const val SETTLE_DELAY_MS = 450L
    }
}
