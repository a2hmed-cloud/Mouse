package com.example.airfinger.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import com.example.airfinger.data.AirFingerRuntimeState
import java.lang.ref.WeakReference
import java.util.ArrayDeque
import kotlin.math.abs

/**
 * System-wide touch gesture dispatcher backed by Android AccessibilityService.
 *
 * IMPORTANT: This does NOT create or move a native hardware mouse cursor.
 * It injects simulated touchscreen MotionEvents via dispatchGesture(), serialized
 * through a queue with a watchdog timeout to avoid InputDispatcher pointer-desync bugs.
 */
class AirFingerAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val gestureQueue = ArrayDeque<GestureDescription>()
    private var isDispatching = false
    private val watchdogRunnable = Runnable {
        if (isDispatching) {
            isDispatching = false
            AirFingerRuntimeState.log("Accessibility", "Gesture callback timeout; queue unlocked", isError = true)
            drainQueue()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        AirFingerRuntimeState.setAccessibilityConnected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Least-privilege: we intentionally do NOT read window content or keystrokes.
    }

    override fun onInterrupt() {
        gestureQueue.clear()
        isDispatching = false
        mainHandler.removeCallbacks(watchdogRunnable)
    }

    override fun onDestroy() {
        super.onDestroy()
        gestureQueue.clear()
        isDispatching = false
        mainHandler.removeCallbacks(watchdogRunnable)
        instanceRef = null
        AirFingerRuntimeState.setAccessibilityConnected(false)
    }

    fun dispatchSingleClick(x: Float, y: Float) {
        val safeX = x.coerceAtLeast(1f)
        val safeY = y.coerceAtLeast(1f)
        val path = Path().apply { moveTo(safeX, safeY) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 45L)
        enqueueGesture(GestureDescription.Builder().addStroke(stroke).build(), "SingleClick")
    }

    fun dispatchDoubleClick(x: Float, y: Float) {
        val safeX = x.coerceAtLeast(1f)
        val safeY = y.coerceAtLeast(1f)
        val path1 = Path().apply { moveTo(safeX, safeY) }
        val path2 = Path().apply { moveTo(safeX, safeY) }
        val stroke1 = GestureDescription.StrokeDescription(path1, 0L, 38L)
        val stroke2 = GestureDescription.StrokeDescription(path2, 95L, 38L)
        enqueueGesture(
            GestureDescription.Builder()
                .addStroke(stroke1)
                .addStroke(stroke2)
                .build(),
            "DoubleClick"
        )
    }

    /**
     * Scrolls vertically around the current cursor position.
     * Positive distancePx = finger moved down -> swipe upward to scroll page downward.
     */
    fun dispatchScroll(x: Float, y: Float, distancePx: Float, screenHeight: Int) {
        val clampedX = x.coerceAtLeast(4f)
        val maxSwipe = (screenHeight * 0.42f).coerceAtLeast(160f)
        val swipeDelta = distancePx.coerceIn(-maxSwipe, maxSwipe)
        if (abs(swipeDelta) < 25f) return

        val margin = (screenHeight * 0.14f).coerceAtLeast(100f)
        val startY = y.coerceIn(margin, (screenHeight - margin).coerceAtLeast(margin + 10f))
        val endY = (startY - swipeDelta).coerceIn(margin * 0.5f, screenHeight - margin * 0.5f)
        if (abs(endY - startY) < 18f) return

        val path = Path().apply {
            moveTo(clampedX, startY)
            lineTo(clampedX, endY)
        }
        val durationMs = (130L + (abs(endY - startY) * 0.25f).toLong()).coerceIn(130L, 320L)
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        enqueueGesture(GestureDescription.Builder().addStroke(stroke).build(), "Scroll")
    }

    private fun enqueueGesture(gesture: GestureDescription, label: String) {
        mainHandler.post {
            // Keep queue responsive and bounded
            if (gestureQueue.size >= 4) {
                gestureQueue.pollFirst()
            }
            gestureQueue.addLast(gesture)
            drainQueue(label)
        }
    }

    private fun drainQueue(label: String = "Gesture") {
        if (isDispatching) return
        val next = gestureQueue.pollFirst() ?: return
        isDispatching = true
        mainHandler.removeCallbacks(watchdogRunnable)
        mainHandler.postDelayed(watchdogRunnable, 650L)

        val dispatched = dispatchGesture(
            next,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    mainHandler.removeCallbacks(watchdogRunnable)
                    isDispatching = false
                    drainQueue()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    mainHandler.removeCallbacks(watchdogRunnable)
                    isDispatching = false
                    drainQueue()
                }
            },
            mainHandler
        )

        if (!dispatched) {
            mainHandler.removeCallbacks(watchdogRunnable)
            isDispatching = false
            AirFingerRuntimeState.log("Accessibility", "$label dispatch rejected by OS", isError = true)
        }
    }

    companion object {
        @Volatile
        private var instanceRef: WeakReference<AirFingerAccessibilityService>? = null

        fun getInstance(): AirFingerAccessibilityService? = instanceRef?.get()
    }
}
