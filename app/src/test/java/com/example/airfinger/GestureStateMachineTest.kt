package com.example.airfinger

import com.example.airfinger.core.GestureStateMachine
import com.example.airfinger.core.OneEuroFilter
import com.example.airfinger.model.AirFingerSettings
import com.example.airfinger.model.ClickMode
import com.example.airfinger.model.GestureEvent
import com.example.airfinger.model.HandLandmarksFrame
import com.example.airfinger.model.LandmarkPoint
import com.example.airfinger.model.TrackingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GestureStateMachineTest {

    private fun makeFrame(
        indexX: Float,
        indexY: Float,
        thumbX: Float = indexX + 0.14f,
        thumbY: Float = indexY + 0.08f,
        timestampMs: Long,
        luminance: Float = 120f
    ): HandLandmarksFrame {
        val points = MutableList(21) { LandmarkPoint(0.5f, 0.5f, 0f) }
        points[0] = LandmarkPoint(0.5f, 0.85f)   // Wrist
        points[4] = LandmarkPoint(thumbX, thumbY) // Thumb Tip
        points[5] = LandmarkPoint(0.5f, 0.63f)   // Index MCP (hand scale = 0.22)
        points[6] = LandmarkPoint(indexX, indexY + 0.08f)
        points[7] = LandmarkPoint(indexX, indexY + 0.04f)
        points[8] = LandmarkPoint(indexX, indexY) // Index Tip
        return HandLandmarksFrame(
            landmarks = points,
            timestampMs = timestampMs,
            luminance = luminance,
            isFrontCameraMirrored = false
        )
    }

    @Test
    fun oneEuroFilter_suppressesStationaryJitter() {
        val filter = OneEuroFilter(minCutoff = 0.8, beta = 0.02)
        var t = 0L
        val outputs = mutableListOf<Double>()
        repeat(20) { i ->
            val noisy = 0.5 + if (i % 2 == 0) 0.01 else -0.01
            outputs.add(filter.filter(noisy, t))
            t += 33L
        }
        val maxDeviation = outputs.drop(5).maxOf { abs(it - 0.5) }
        assertTrue("Expected jitter < 0.005, got $maxDeviation", maxDeviation < 0.005)
    }

    @Test
    fun normalCursorMovement_movesPointerWithoutTriggeringScroll() {
        val sm = GestureStateMachine(screenWidth = 1000, screenHeight = 2000)
        val settings = AirFingerSettings(mouseSensitivity = 2.5f, smoothingLevel = 0.2f)

        var t = 100L
        sm.process(makeFrame(0.50f, 0.50f, timestampMs = t), settings)
        val startX = sm.process(makeFrame(0.50f, 0.50f, timestampMs = t + 33), settings).cursorX

        val scrollEvents = mutableListOf<GestureEvent.Scroll>()
        var lastX = startX
        repeat(6) { i ->
            t += 66L
            val out = sm.process(makeFrame(0.50f + (i + 1) * 0.015f, 0.50f, timestampMs = t), settings)
            lastX = out.cursorX
            scrollEvents.addAll(out.events.filterIsInstance<GestureEvent.Scroll>())
            assertEquals(TrackingState.TRACKING, out.trackingState)
        }

        assertTrue("Expected pointer to move right, start=$startX end=$lastX", lastX > startX + 20f)
        assertTrue("Normal movement must NEVER emit scroll events", scrollEvents.isEmpty())
    }

    @Test
    fun quickPinch_singleAndDoubleClick_withDebounce() {
        val sm = GestureStateMachine(1000, 2000)
        val settings = AirFingerSettings(
            clickMode = ClickMode.QUICK_PINCH,
            clickSensitivity = 0.6f,
            doubleClickWindowMs = 380L,
            clickCooldownMs = 240L,
            pinchEnterThreshold = 0.055f,
            pinchExitThreshold = 0.085f
        )

        var t = 0L
        sm.process(makeFrame(0.5f, 0.5f, thumbX = 0.66f, thumbY = 0.5f, timestampMs = t), settings)

        // First quick pinch (duration 100ms)
        t += 40L
        sm.process(makeFrame(0.5f, 0.5f, thumbX = 0.52f, thumbY = 0.5f, timestampMs = t), settings)
        t += 100L
        sm.process(makeFrame(0.5f, 0.5f, thumbX = 0.66f, thumbY = 0.5f, timestampMs = t), settings)

        // Wait past double-click window -> expect SingleClick
        t += 420L
        val singleOut = sm.process(makeFrame(0.5f, 0.5f, thumbX = 0.66f, thumbY = 0.5f, timestampMs = t), settings)
        assertTrue("Expected SingleClick event", singleOut.events.any { it is GestureEvent.SingleClick })

        // Wait past cooldown, then perform TWO rapid pinches -> expect DoubleClick
        t += 300L
        sm.process(makeFrame(0.5f, 0.5f, thumbX = 0.52f, thumbY = 0.5f, timestampMs = t), settings)
        t += 80L
        sm.process(makeFrame(0.5f, 0.5f, thumbX = 0.66f, thumbY = 0.5f, timestampMs = t), settings)

        t += 120L
        sm.process(makeFrame(0.5f, 0.5f, thumbX = 0.52f, thumbY = 0.5f, timestampMs = t), settings)
        t += 80L
        val dblOut = sm.process(makeFrame(0.5f, 0.5f, thumbX = 0.66f, thumbY = 0.5f, timestampMs = t), settings)
        assertTrue("Expected DoubleClick event", dblOut.events.any { it is GestureEvent.DoubleClick })
    }

    @Test
    fun sustainedPinch_locksCursorAndEmitsDirectionalScroll() {
        val sm = GestureStateMachine(1000, 2000)
        val settings = AirFingerSettings(
            clickMode = ClickMode.QUICK_PINCH,
            scrollSensitivity = 2.0f,
            pinchEnterThreshold = 0.055f,
            pinchExitThreshold = 0.085f
        )

        var t = 0L
        // Initial neutral open hand
        val init = sm.process(makeFrame(0.5f, 0.5f, thumbX = 0.66f, thumbY = 0.5f, timestampMs = t), settings)
        val lockedX = init.cursorX

        // Engage pinch and hold past 260ms threshold
        t += 50L
        sm.process(makeFrame(0.5f, 0.5f, thumbX = 0.52f, thumbY = 0.5f, timestampMs = t), settings)
        t += 320L
        val engaged = sm.process(makeFrame(0.5f, 0.5f, thumbX = 0.52f, thumbY = 0.5f, timestampMs = t), settings)
        assertEquals(TrackingState.PINCH_SCROLL, engaged.trackingState)

        // Slide index finger downward relative to thumb -> expect Scroll Down event (positive distancePx)
        t += 110L
        val scrolled = sm.process(makeFrame(0.5f, 0.55f, thumbX = 0.52f, thumbY = 0.5f, timestampMs = t), settings)
        val scrollEvent = scrolled.events.filterIsInstance<GestureEvent.Scroll>().firstOrNull()
        assertTrue("Expected Scroll event while pinch held", scrollEvent != null)
        assertTrue("Expected positive downward scroll distance", scrollEvent!!.distancePx > 0f)
        assertEquals("Cursor X should stay locked during scroll", lockedX, scrolled.cursorX, 0.5f)

        // Release pinch cleanly past exit threshold
        t += 80L
        val released = sm.process(makeFrame(0.5f, 0.5f, thumbX = 0.66f, thumbY = 0.5f, timestampMs = t), settings)
        assertFalse(released.trackingState == TrackingState.PINCH_SCROLL)
        assertTrue("Releasing scroll pinch must NOT fire accidental click", released.events.none { it is GestureEvent.SingleClick })
    }

    @Test
    fun indexDipClick_detectsSharpDownwardFlickAndReturn() {
        val sm = GestureStateMachine(1000, 2000)
        val settings = AirFingerSettings(
            clickMode = ClickMode.INDEX_DIP,
            clickSensitivity = 0.7f,
            smoothingLevel = 0.1f,
            doubleClickWindowMs = 250L
        )

        var t = 0L
        sm.process(makeFrame(0.5f, 0.45f, timestampMs = t), settings)
        t += 33L
        sm.process(makeFrame(0.5f, 0.45f, timestampMs = t), settings)
        t += 33L
        // Sharp downward dip
        sm.process(makeFrame(0.5f, 0.54f, timestampMs = t), settings)
        t += 55L
        // Return back up
        sm.process(makeFrame(0.5f, 0.45f, timestampMs = t), settings)
        t += 300L
        val out = sm.process(makeFrame(0.5f, 0.45f, timestampMs = t), settings)
        assertTrue("Expected SingleClick from Index Dip tap", out.events.any { it is GestureEvent.SingleClick })
    }

    @Test
    fun lowLuminance_reportsLowLightState() {
        val sm = GestureStateMachine()
        val settings = AirFingerSettings()
        val out = sm.process(makeFrame(0.5f, 0.5f, timestampMs = 100L, luminance = 20f), settings)
        assertEquals(TrackingState.LOW_LIGHT, out.trackingState)
    }

    @Test
    fun recalibrateAnchor_centersCursor() {
        val sm = GestureStateMachine(1080, 2400)
        val settings = AirFingerSettings()
        sm.process(makeFrame(0.5f, 0.5f, timestampMs = 0L), settings)
        sm.calibrateAnchor(0.32f, 0.61f)
        val (ax, ay) = sm.getAnchor()
        assertEquals(0.32f, ax, 0.001f)
        assertEquals(0.61f, ay, 0.001f)
    }
}
