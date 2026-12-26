package com.example.report_scanner

import android.app.Activity
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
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
import androidx.core.app.ServiceCompat
import com.example.core.AdminToolsHub
import com.example.core.DetectionSource
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * OCR fallback Foreground Service using MediaProjection API + Google ML Kit Text Recognition.
 * Crops frames strictly to the user-saved ScanZone (scaled for current orientation/resolution),
 * skips unchanged images via quick pixel hash, and handles projection revocation cleanly.
 */
class ReportScannerService : Service() {

    companion object {
        const val ACTION_START = "com.example.action.START_OCR_SCANNER"
        const val ACTION_STOP = "com.example.action.STOP_OCR_SCANNER"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        fun stopIntent(context: Context): Intent =
            Intent(context, ReportScannerService::class.java).apply { action = ACTION_STOP }

        fun stop(context: Context) {
            context.stopService(Intent(context, ReportScannerService::class.java))
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var textRecognizer: TextRecognizer? = null
    private var scanJob: Job? = null

    private var captureWidth = 0
    private var captureHeight = 0
    private var lastFrameHash = 0
    private var projectionStopped = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            projectionStopped = true
            AdminToolsHub.updateServiceStatus {
                it.copy(ocrRunning = false, lastError = "Захват экрана остановлен системой")
            }
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AdminToolsHub.init(applicationContext)
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                startAsForeground()
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val dataIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || dataIntent == null) {
                    AdminToolsHub.updateServiceStatus {
                        it.copy(ocrRunning = false, lastError = "Разрешение на захват экрана не получено")
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }

                initProjectionAndLoop(resultCode, dataIntent)
            }
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val notification = NotificationHelper.buildScannerNotification(this, stopIntent(this))
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        } else {
            0
        }
        ServiceCompat.startForeground(this, NotificationHelper.NOTIF_ID_SCANNER, notification, fgsType)
    }

    private fun initProjectionAndLoop(resultCode: Int, dataIntent: Intent) {
        releaseCaptureResources()
        projectionStopped = false
        try {
            val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mpManager.getMediaProjection(resultCode, dataIntent)
                ?: throw IllegalStateException("MediaProjection недоступен")
            mediaProjection = projection
            projection.registerCallback(projectionCallback, mainHandler)

            val metrics = ScreenMetricsHelper.getCurrentMetrics(this)
            captureWidth = metrics.widthPx
            captureHeight = metrics.heightPx

            val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
            imageReader = reader

            virtualDisplay = projection.createVirtualDisplay(
                "AdminToolsReportOCR",
                captureWidth,
                captureHeight,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                mainHandler
            )

            textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            AdminToolsHub.updateServiceStatus {
                it.copy(ocrRunning = true, lastError = null)
            }

            startScanningLoop()
        } catch (e: Exception) {
            AdminToolsHub.updateServiceStatus {
                it.copy(ocrRunning = false, lastError = "Ошибка OCR: ${e.message ?: "неизвестно"}")
            }
            stopSelf()
        }
    }

    private fun startScanningLoop() {
        scanJob?.cancel()
        scanJob = serviceScope.launch {
            while (isActive && !projectionStopped) {
                val settings = AdminToolsHub.settings.value
                val interval = settings.scanIntervalMs.coerceIn(600L, 5000L)
                if (settings.scannerEnabled && settings.ocrEnabled) {
                    processSingleFrame()
                }
                delay(interval)
            }
        }
    }

    private suspend fun processSingleFrame() {
        val reader = imageReader ?: return
        val recognizer = textRecognizer ?: return
        val image = try {
            reader.acquireLatestImage()
        } catch (_: Exception) {
            null
        } ?: return

        var fullBitmap: Bitmap? = null
        var croppedBitmap: Bitmap? = null
        try {
            val plane = image.planes.firstOrNull() ?: return
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * captureWidth
            val paddedWidth = captureWidth + rowPadding / pixelStride

            fullBitmap = Bitmap.createBitmap(paddedWidth, captureHeight, Bitmap.Config.ARGB_8888)
            fullBitmap.copyPixelsFromBuffer(plane.buffer)

            val metrics = ScreenMetricsHelper.getCurrentMetrics(this)
            val settings = AdminToolsHub.settings.value
            val zoneRect = settings.scanZone?.toRectForScreen(captureWidth, captureHeight)
                ?: com.example.core.ScanZone.defaultForScreen(metrics.widthPx, metrics.heightPx, metrics.densityScale)
                    .toRectForScreen(captureWidth, captureHeight)

            val left = zoneRect.left.coerceIn(0, captureWidth - 1)
            val top = zoneRect.top.coerceIn(0, captureHeight - 1)
            val width = zoneRect.width().coerceIn(16, captureWidth - left)
            val height = zoneRect.height().coerceIn(16, captureHeight - top)

            croppedBitmap = Bitmap.createBitmap(fullBitmap, left, top, width, height)

            // Fast visual fingerprint skip so identical frames aren't sent to ML Kit repeatedly
            val quickHash = computeBitmapFingerprint(croppedBitmap)
            if (quickHash == lastFrameHash) return
            lastFrameHash = quickHash

            val lines = recognizeLines(recognizer, croppedBitmap)
            if (lines.isNotEmpty()) {
                AdminToolsHub.processIncomingLines(lines, DetectionSource.OCR)
            }
        } catch (e: Exception) {
            AdminToolsHub.updateServiceStatus {
                it.copy(lastError = "OCR кадр: ${e.message ?: "ошибка обработки"}")
            }
        } finally {
            image.close()
            croppedBitmap?.takeIf { it !== fullBitmap }?.recycle()
            fullBitmap?.recycle()
        }
    }

    private fun computeBitmapFingerprint(bitmap: Bitmap): Int {
        var hash = 17
        val stepX = (bitmap.width / 16).coerceAtLeast(1)
        val stepY = (bitmap.height / 12).coerceAtLeast(1)
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                hash = 31 * hash + bitmap.getPixel(x, y)
                x += stepX
            }
            y += stepY
        }
        return hash
    }

    private suspend fun recognizeLines(recognizer: TextRecognizer, bitmap: Bitmap): List<String> =
        suspendCancellableCoroutine { cont ->
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    val mergedLines = visionText.textBlocks.flatMap { block ->
                        block.lines.map { it.text.trim() }
                    }.filter { it.isNotBlank() }
                    if (cont.isActive) cont.resume(mergedLines)
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(emptyList())
                }
        }

    private fun releaseCaptureResources() {
        scanJob?.cancel()
        scanJob = null
        try { virtualDisplay?.release() } catch (_: Exception) {}
        virtualDisplay = null
        try { imageReader?.close() } catch (_: Exception) {}
        imageReader = null
        try { textRecognizer?.close() } catch (_: Exception) {}
        textRecognizer = null
        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {}
        mediaProjection = null
    }

    override fun onDestroy() {
        releaseCaptureResources()
        serviceScope.cancel()
        AdminToolsHub.updateServiceStatus { it.copy(ocrRunning = false) }
        super.onDestroy()
    }
}
