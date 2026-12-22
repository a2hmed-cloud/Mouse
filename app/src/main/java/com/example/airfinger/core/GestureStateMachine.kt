package com.example.airfinger.core

import com.example.airfinger.model.AirFingerSettings
import com.example.airfinger.model.ClickMode
import com.example.airfinger.model.GestureEvent
import com.example.airfinger.model.HandLandmarksFrame
import com.example.airfinger.model.Handedness
import com.example.airfinger.model.TrackingState
import kotlin.math.abs
import kotlin.math.hypot

data class GestureProcessingOutput(
    val trackingState: TrackingState,
    val events: List<GestureEvent>,
    val cursorX: Float,
    val cursorY: Float,
    val pinchDistance: Float,
    val normalizedIndexX: Float,
    val normalizedIndexY: Float
)

/**
 * Deterministic finite state machine translating 21-point hand landmarks into:
 * 1. Relative micro-movement cursor coordinates with dead-zone stabilization & One-Euro smoothing
 * 2. Single Click & Double Click (Index Dip velocity impulse OR Quick Pinch tap) with debounce cooldown
 * 3. Mutual-exclusion Scroll mode triggered strictly by sustained thumb-index pinch hold
 *
 * Pure Kotlin (no Android framework dependencies) for fast, exhaustive JVM unit testing.
 */
class GestureStateMachine(
    private var screenWidth: Int = 1080,
    private var screenHeight: Int = 2400
) {
    private val filter = OneEuroFilter2D()

    private var anchorX: Float = 0.5f
    private var anchorY: Float = 0.5f
    private var hasCalibratedAnchor: Boolean = false

    private var cursorX: Float = screenWidth / 2f
    private var cursorY: Float = screenHeight / 2f
    private var lastFilteredX: Float? = null
    private var lastFilteredY: Float? = null

    // Pinch & Scroll state
    private var isPinching: Boolean = false
    private var pinchStartTimeMs: Long = 0L
    private var isScrollModeActive: Boolean = false
    private var lastScrollFingerRelY: Float = 0f
    private var lastScrollEmitTimeMs: Long = 0L

    // Index Dip tap state
    private var prevTipY: Float? = null
    private var prevTipTimeMs: Long = 0L
    private var dipPeakTimeMs: Long = 0L
    private var dipBaselineY: Float = 0f
    private var dipInProgress: Boolean = false

    // Click debounce & double-click resolution
    private var lastEmittedClickTimeMs: Long = -10_000L
    private var pendingSingleClickTimeMs: Long? = null
    private var pendingClickX: Float = 0f
    private var pendingClickY: Float = 0f

    private val pinchHoldToScrollMs = 260L
    private val minScrollBurstIntervalMs = 85L

    fun updateScreenSize(width: Int, height: Int) {
        if (width > 0 && height > 0) {
            screenWidth = width
            screenHeight = height
            cursorX = cursorX.coerceIn(0f, width.toFloat())
            cursorY = cursorY.coerceIn(0f, height.toFloat())
        }
    }

    fun getAnchor(): Pair<Float, Float> = anchorX to anchorY

    fun calibrateAnchor(x: Float, y: Float) {
        anchorX = x.coerceIn(0.05f, 0.95f)
        anchorY = y.coerceIn(0.05f, 0.95f)
        hasCalibratedAnchor = true
        cursorX = screenWidth / 2f
        cursorY = screenHeight / 2f
        filter.reset()
        lastFilteredX = null
        lastFilteredY = null
        resetGestureTransients()
    }

    fun reset(centerCursor: Boolean = true) {
        hasCalibratedAnchor = false
        filter.reset()
        lastFilteredX = null
        lastFilteredY = null
        if (centerCursor) {
            cursorX = screenWidth / 2f
            cursorY = screenHeight / 2f
        }
        resetGestureTransients()
    }

    private fun resetGestureTransients() {
        isPinching = false
        pinchStartTimeMs = 0L
        isScrollModeActive = false
        dipInProgress = false
        pendingSingleClickTimeMs = null
        prevTipY = null
    }

    fun process(
        frame: HandLandmarksFrame?,
        settings: AirFingerSettings,
        nowMs: Long = frame?.timestampMs ?: System.currentTimeMillis()
    ): GestureProcessingOutput {
        val events = mutableListOf<GestureEvent>()

        // Flush any matured pending single click even if hand disappears briefly
        flushPendingSingleClickIfDue(nowMs, settings.doubleClickWindowMs, events)

        if (frame == null || frame.indexTip == null || frame.thumbTip == null) {
            isPinching = false
            isScrollModeActive = false
            dipInProgress = false
            return GestureProcessingOutput(
                trackingState = TrackingState.SEARCHING,
                events = events,
                cursorX = cursorX,
                cursorY = cursorY,
                pinchDistance = 1.0f,
                normalizedIndexX = anchorX,
                normalizedIndexY = anchorY
            )
        }

        val rawIndex = frame.indexTip!!
        val rawThumb = frame.thumbTip!!

        // Mirror horizontal axis for intuitive front-camera UX & Left/Right handedness consistency
        val normIndexX = applyHorizontalMapping(rawIndex.x, settings.handedness, frame.isFrontCameraMirrored)
        val normIndexY = rawIndex.y.coerceIn(0f, 1f)
        val normThumbX = applyHorizontalMapping(rawThumb.x, settings.handedness, frame.isFrontCameraMirrored)
        val normThumbY = rawThumb.y.coerceIn(0f, 1f)

        if (!hasCalibratedAnchor) {
            anchorX = settings.anchorX.takeIf { it in 0.1f..0.9f } ?: normIndexX
            anchorY = settings.anchorY.takeIf { it in 0.1f..0.9f } ?: normIndexY
            hasCalibratedAnchor = true
            // Snap neutral anchor directly to first comfortable hand sightline
            anchorX = normIndexX
            anchorY = normIndexY
            events.add(GestureEvent.AnchorCalibrated(anchorX, anchorY))
        }

        // Apply One-Euro temporal filtering
        filter.configureFromSmoothingLevel(settings.smoothingLevel)
        val (filteredX, filteredY) = filter.filter(normIndexX, normIndexY, nowMs)

        // Compute normalized index-to-thumb distance (scale-invariant when wrist-to-MCP is available)
        val rawPinchDist = hypot(normIndexX - normThumbX, normIndexY - normThumbY)
        val handScale = frame.wrist?.let { w ->
            frame.indexMcp?.let { mcp ->
                hypot(w.x - mcp.x, w.y - mcp.y).coerceIn(0.08f, 0.45f)
            }
        } ?: 0.22f
        val normalizedPinchDist = (rawPinchDist / (handScale / 0.22f)).coerceIn(0f, 1.5f)

        // 1. Scroll / Pinch Hysteresis Detection
        val enterThreshold = settings.pinchEnterThreshold
        val exitThreshold = settings.pinchExitThreshold.coerceAtLeast(enterThreshold + 0.015f)
        val relFingerYToThumb = normIndexY - normThumbY

        if (!isPinching && normalizedPinchDist <= enterThreshold) {
            isPinching = true
            pinchStartTimeMs = nowMs
            lastScrollFingerRelY = relFingerYToThumb
        } else if (isPinching && normalizedPinchDist >= exitThreshold) {
            val pinchDurationMs = nowMs - pinchStartTimeMs
            val wasScrollMode = isScrollModeActive
            isPinching = false
            isScrollModeActive = false

            // Quick pinch tap triggers a click ONLY if user didn't enter Scroll hold mode
            if (!wasScrollMode && settings.clickMode == ClickMode.QUICK_PINCH) {
                val maxTapMs = (240L + ((1f - settings.clickSensitivity) * 200f).toLong()).coerceIn(180L, 480L)
                if (pinchDurationMs in 35L..maxTapMs) {
                    registerClickCandidate(nowMs, settings, events)
                }
            }
        }

        if (isPinching && !isScrollModeActive && (nowMs - pinchStartTimeMs) >= pinchHoldToScrollMs) {
            // Lock into Scroll Mode strictly when pinch is sustained -> never fires during normal movement
            isScrollModeActive = true
            lastScrollFingerRelY = relFingerYToThumb
            lastScrollEmitTimeMs = nowMs
        }

        // 2. Mutual Exclusion: SCROLL MODE vs CURSOR MOVEMENT MODE
        if (isScrollModeActive) {
            val deltaRelY = relFingerYToThumb - lastScrollFingerRelY
            val scrollThreshold = (0.016f / settings.scrollSensitivity.coerceIn(0.5f, 3.5f)).coerceIn(0.004f, 0.025f)

            if (abs(deltaRelY) >= scrollThreshold && (nowMs - lastScrollEmitTimeMs) >= minScrollBurstIntervalMs) {
                // Moving finger down relative to thumb -> scroll content down (swipe up)
                val direction = if (deltaRelY > 0f) 1f else -1f
                val scaledDistance = (abs(deltaRelY) * 9000f * settings.scrollSensitivity)
                    .coerceIn(settings.scrollSpeedPx * 0.45f, settings.scrollSpeedPx * 1.8f)

                events.add(
                    GestureEvent.Scroll(
                        screenX = cursorX,
                        screenY = cursorY,
                        deltaY = direction * deltaRelY,
                        distancePx = direction * scaledDistance,
                        timestampMs = nowMs
                    )
                )
                lastScrollFingerRelY = relFingerYToThumb
                lastScrollEmitTimeMs = nowMs
            }

            prevTipY = filteredY
            prevTipTimeMs = nowMs
            lastFilteredX = filteredX
            lastFilteredY = filteredY

            return GestureProcessingOutput(
                trackingState = TrackingState.PINCH_SCROLL,
                events = events,
                cursorX = cursorX,
                cursorY = cursorY,
                pinchDistance = normalizedPinchDist,
                normalizedIndexX = filteredX,
                normalizedIndexY = filteredY
            )
        }

        // 3. Relative Micro-Movement Cursor Mapping (never triggers scroll!)
        val prevX = lastFilteredX
        val prevY = lastFilteredY
        if (prevX != null && prevY != null && !isPinching) {
            val dx = filteredX - prevX
            val dy = filteredY - prevY
            val mag = hypot(dx, dy)

            if (mag > settings.deadZoneRadius * 0.35f) {
                // Nonlinear micro-acceleration: tiny finger movements stay precise, wider moves cross screen fast
                val gainBoost = 1f + (mag * 7.5f).coerceAtMost(1.8f)
                val effectiveGain = settings.mouseSensitivity * gainBoost * 1.85f
                val nextX = (cursorX + dx * screenWidth * effectiveGain).coerceIn(0f, screenWidth.toFloat())
                val nextY = (cursorY + dy * screenHeight * effectiveGain).coerceIn(0f, screenHeight.toFloat())

                val pixelMove = hypot(nextX - cursorX, nextY - cursorY)
                if (pixelMove >= 1.2f) {
                    cursorX = nextX
                    cursorY = nextY
                    events.add(GestureEvent.MoveCursor(cursorX, cursorY, filteredX, filteredY))
                }
            }
        }
        lastFilteredX = filteredX
        lastFilteredY = filteredY

        // 4. Optional Index Dip Tap click detection (when selected in Gesture Settings)
        if (settings.clickMode == ClickMode.INDEX_DIP && !isPinching) {
            detectIndexDipClick(filteredY, nowMs, settings, events)
        }

        prevTipY = filteredY
        prevTipTimeMs = nowMs

        val state = if (frame.luminance in 1f..38f) {
            TrackingState.LOW_LIGHT
        } else {
            TrackingState.TRACKING
        }

        return GestureProcessingOutput(
            trackingState = state,
            events = events,
            cursorX = cursorX,
            cursorY = cursorY,
            pinchDistance = normalizedPinchDist,
            normalizedIndexX = filteredX,
            normalizedIndexY = filteredY
        )
    }

    private fun detectIndexDipClick(
        currentY: Float,
        nowMs: Long,
        settings: AirFingerSettings,
        events: MutableList<GestureEvent>
    ) {
        val lastY = prevTipY ?: return
        val dtMs = (nowMs - prevTipTimeMs).coerceIn(8L, 120L)
        val velocityY = (currentY - lastY) / (dtMs / 1000f)

        // Higher clickSensitivity -> lower velocity threshold required
        val triggerVelocity = 0.72f - (settings.clickSensitivity.coerceIn(0.2f, 0.95f) * 0.45f)

        if (!dipInProgress && velocityY > triggerVelocity) {
            dipInProgress = true
            dipPeakTimeMs = nowMs
            dipBaselineY = lastY
        } else if (dipInProgress) {
            val elapsed = nowMs - dipPeakTimeMs
            val returnedNearBaseline = currentY <= dipBaselineY + 0.025f
            if (elapsed > 260L) {
                dipInProgress = false
            } else if (elapsed >= 30L && (returnedNearBaseline || velocityY < -triggerVelocity * 0.45f)) {
                dipInProgress = false
                registerClickCandidate(nowMs, settings, events)
            }
        }
    }

    private fun registerClickCandidate(
        nowMs: Long,
        settings: AirFingerSettings,
        events: MutableList<GestureEvent>
    ) {
        // Debounce guard against unintended repeated clicks
        if (nowMs - lastEmittedClickTimeMs < settings.clickCooldownMs) {
            return
        }

        val pendingAt = pendingSingleClickTimeMs
        if (pendingAt != null && (nowMs - pendingAt) <= settings.doubleClickWindowMs) {
            pendingSingleClickTimeMs = null
            lastEmittedClickTimeMs = nowMs
            events.add(GestureEvent.DoubleClick(pendingClickX, pendingClickY, nowMs))
        } else {
            pendingSingleClickTimeMs = nowMs
            pendingClickX = cursorX
            pendingClickY = cursorY
        }
    }

    private fun flushPendingSingleClickIfDue(
        nowMs: Long,
        doubleClickWindowMs: Long,
        events: MutableList<GestureEvent>
    ) {
        val pendingAt = pendingSingleClickTimeMs ?: return
        if (nowMs - pendingAt >= doubleClickWindowMs) {
            pendingSingleClickTimeMs = null
            lastEmittedClickTimeMs = nowMs
            events.add(GestureEvent.SingleClick(pendingClickX, pendingClickY, nowMs))
        }
    }

    private fun applyHorizontalMapping(
        rawX: Float,
        handedness: Handedness,
        isFrontCameraMirrored: Boolean
    ): Float {
        // CameraX front images often arrive un-mirrored; mirror once so moving finger right moves cursor right
        val mirrored = if (isFrontCameraMirrored) 1f - rawX else rawX
        // Left-hand natural ergonomics: keep right-is-right screen direction while adjusting neutral comfort offset
        val adjusted = if (handedness == Handedness.LEFT) mirrored else mirrored
        return adjusted.coerceIn(0f, 1f)
    }
}
