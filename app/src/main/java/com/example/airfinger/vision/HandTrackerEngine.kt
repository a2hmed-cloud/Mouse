package com.example.airfinger.vision

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import com.example.airfinger.data.AirFingerRuntimeState
import com.example.airfinger.model.HandLandmarksFrame
import com.example.airfinger.model.LandmarkPoint
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.util.concurrent.atomic.AtomicBoolean

/**
 * On-device Google MediaPipe Hand Landmarker wrapper.
 * Runs strictly locally using bundled assets/hand_landmarker.task — zero network calls.
 * Attempts GPU acceleration first and falls back cleanly to CPU if unsupported.
 */
class HandTrackerEngine(
    private val context: Context,
    private val onResult: (HandLandmarksFrame?) -> Unit,
    private val onError: (String) -> Unit
) {
    private var handLandmarker: HandLandmarker? = null
    private val isClosed = AtomicBoolean(false)
    private val lastTimestampMap = java.util.concurrent.ConcurrentHashMap<Long, Triple<Long, Float, Boolean>>()

    @Volatile
    var isInitialized: Boolean = false
        private set

    @Volatile
    var activeDelegateName: String = "None"
        private set

    fun initialize(): Boolean {
        if (isInitialized) return true
        isClosed.set(false)

        // Try GPU first, fallback to CPU automatically
        val delegates = listOf(Delegate.GPU to "GPU", Delegate.CPU to "CPU")
        var lastException: Exception? = null

        for ((delegate, name) in delegates) {
            try {
                val baseOptions = BaseOptions.builder()
                    .setModelAssetPath(MODEL_PATH)
                    .setDelegate(delegate)
                    .build()

                val options = HandLandmarker.HandLandmarkerOptions.builder()
                    .setBaseOptions(baseOptions)
                    .setMinHandDetectionConfidence(0.55f)
                    .setMinHandPresenceConfidence(0.55f)
                    .setMinTrackingConfidence(0.5f)
                    .setNumHands(1)
                    .setRunningMode(RunningMode.LIVE_STREAM)
                    .setResultListener(this::handleLandmarkerResult)
                    .setErrorListener { error ->
                        val msg = error.message ?: "MediaPipe inference error"
                        AirFingerRuntimeState.log("MediaPipe", msg, isError = true)
                        onError(msg)
                    }
                    .build()

                handLandmarker = HandLandmarker.createFromOptions(context, options)
                activeDelegateName = name
                isInitialized = true
                AirFingerRuntimeState.log("MediaPipe", "Hand Landmarker ready ($name delegate, on-device)")
                return true
            } catch (e: Exception) {
                lastException = e
                AirFingerRuntimeState.log("MediaPipe", "$name delegate unavailable: ${e.message}")
            }
        }

        val errMsg = "Failed to initialize Hand Landmarker: ${lastException?.message ?: "unknown error"}"
        onError(errMsg)
        return false
    }

    fun detectAsync(bitmap: Bitmap, luminance: Float, isFrontMirrored: Boolean = true) {
        val landmarker = handLandmarker ?: return
        if (isClosed.get()) return

        val timestampMs = SystemClock.uptimeMillis()
        lastTimestampMap[timestampMs] = Triple(timestampMs, luminance, isFrontMirrored)
        // Prevent unbounded map growth if a frame is dropped
        if (lastTimestampMap.size > 16) {
            val oldest = lastTimestampMap.keys.minOrNull()
            if (oldest != null) lastTimestampMap.remove(oldest)
        }

        try {
            val mpImage = BitmapImageBuilder(bitmap).build()
            landmarker.detectAsync(mpImage, timestampMs)
        } catch (e: Exception) {
            lastTimestampMap.remove(timestampMs)
            AirFingerRuntimeState.log("MediaPipe", "Frame dispatch error: ${e.message}", isError = true)
        }
    }

    private fun handleLandmarkerResult(result: HandLandmarkerResult, inputImage: com.google.mediapipe.framework.image.MPImage) {
        if (isClosed.get()) return
        val ts = result.timestampMs()
        val meta = lastTimestampMap.remove(ts)
        val latencyMs = (SystemClock.uptimeMillis() - ts).coerceAtLeast(0L)
        val luminance = meta?.second ?: 128f
        val mirrored = meta?.third ?: true

        val firstHand = result.landmarks().firstOrNull()
        if (firstHand == null || firstHand.size < 21) {
            onResult(null)
            return
        }

        val points = firstHand.map { lm ->
            LandmarkPoint(x = lm.x(), y = lm.y(), z = lm.z())
        }

        onResult(
            HandLandmarksFrame(
                landmarks = points,
                timestampMs = ts,
                luminance = luminance,
                inferenceLatencyMs = latencyMs,
                isFrontCameraMirrored = mirrored
            )
        )
    }

    fun close() {
        isClosed.set(true)
        isInitialized = false
        lastTimestampMap.clear()
        runCatching { handLandmarker?.close() }
        handLandmarker = null
    }

    companion object {
        const val MODEL_PATH = "hand_landmarker.task"
    }
}
