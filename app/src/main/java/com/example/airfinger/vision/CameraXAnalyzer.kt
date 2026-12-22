package com.example.airfinger.vision

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.core.graphics.createBitmap
import java.nio.ByteBuffer

/**
 * Low-latency CameraX ImageAnalysis analyzer with:
 * - Safe RGBA_8888 extraction handling rowStride/pixelStride padding
 * - Hardware sensor rotation + front-camera horizontal mirroring
 * - Fast sampled luminance estimation for adaptive low-light warnings
 * - Battery-aware dynamic frame throttling when idle/no hand detected
 * - Scaled preview thumbnail export for the Dynamic Island floating overlay
 */
class CameraXAnalyzer(
    private val isPausedProvider: () -> Boolean,
    private val isBatterySaverProvider: () -> Boolean,
    private val isHandCurrentlyDetectedProvider: () -> Boolean,
    private val emitThumbnail: Boolean = true,
    private val onFrameReady: (analysisBitmap: Bitmap, thumbnailBitmap: Bitmap?, luminance: Float) -> Unit
) : ImageAnalysis.Analyzer {

    private var lastProcessedMs: Long = 0L
    private var reusableBuffer: ByteBuffer? = null
    private var reusableSourceBitmap: Bitmap? = null

    override fun analyze(imageProxy: ImageProxy) {
        try {
            if (isPausedProvider()) {
                return
            }

            val nowMs = SystemClock.uptimeMillis()
            val minIntervalMs = if (isBatterySaverProvider() && !isHandCurrentlyDetectedProvider()) {
                95L // ~10 FPS eco-polling while searching for a hand
            } else {
                32L // ~30 FPS low-latency active tracking
            }

            if (nowMs - lastProcessedMs < minIntervalMs) {
                return
            }
            lastProcessedMs = nowMs

            val sourceBitmap = imageProxyToBitmap(imageProxy) ?: return
            val rotationDegrees = imageProxy.imageInfo.rotationDegrees

            val matrix = Matrix().apply {
                if (rotationDegrees != 0) {
                    postRotate(rotationDegrees.toFloat())
                }
                // Mirror horizontally so the front-camera mini preview matches natural mirror intuition
                postScale(-1f, 1f)
            }

            val oriented = Bitmap.createBitmap(
                sourceBitmap,
                0,
                0,
                sourceBitmap.width,
                sourceBitmap.height,
                matrix,
                false
            )

            val luminance = estimateLuminance(oriented)
            val thumbnail = if (emitThumbnail) {
                Bitmap.createScaledBitmap(oriented, 160, 120, true)
            } else {
                null
            }

            // Already mirrored visually via Matrix, so isFrontCameraMirrored = false inside frame
            onFrameReady(oriented, thumbnail, luminance)
        } finally {
            imageProxy.close()
        }
    }

    private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
        val plane = imageProxy.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val width = imageProxy.width
        val height = imageProxy.height
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * width

        return if (rowPadding == 0) {
            val bitmap = ensureSourceBitmap(width, height)
            buffer.rewind()
            bitmap.copyPixelsFromBuffer(buffer)
            bitmap
        } else {
            val paddedWidth = width + rowPadding / pixelStride
            val padded = createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
            buffer.rewind()
            padded.copyPixelsFromBuffer(buffer)
            Bitmap.createBitmap(padded, 0, 0, width, height)
        }
    }

    private fun ensureSourceBitmap(width: Int, height: Int): Bitmap {
        val existing = reusableSourceBitmap
        if (existing != null && !existing.isRecycled && existing.width == width && existing.height == height) {
            return existing
        }
        val created = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        reusableSourceBitmap = created
        return created
    }

    /**
     * Sub-sampled Rec.601 luminance estimate (0..255) taking < 0.2ms per frame.
     */
    private fun estimateLuminance(bitmap: Bitmap): Float {
        val stepX = (bitmap.width / 12).coerceAtLeast(1)
        val stepY = (bitmap.height / 12).coerceAtLeast(1)
        var sum = 0.0
        var count = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val px = bitmap.getPixel(x, y)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                sum += 0.299 * r + 0.587 * g + 0.114 * b
                count++
                x += stepX
            }
            y += stepY
        }
        return if (count > 0) (sum / count).toFloat() else 128f
    }

    fun release() {
        reusableBuffer = null
        reusableSourceBitmap?.recycle()
        reusableSourceBitmap = null
    }
}
