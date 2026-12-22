package com.example.airfinger.core

import com.example.airfinger.model.AirFingerSettings
import com.example.airfinger.model.GestureEvent
import com.example.airfinger.model.HandLandmarksFrame
import com.example.airfinger.model.LandmarkPoint

/**
 * Pluggable input-mode abstraction decoupling MediaPipe hand tracking from input actions.
 * Allows future AIRKEYBOARD (Arabic/English printed sheet key recognition) to plug in
 * alongside AIRMOUSE without modifying CameraX, MediaPipe, or Foreground Service layers.
 */
interface AirInputEngine {
    val modeId: String
    val displayName: String
    fun onFrame(frame: HandLandmarksFrame?, settings: AirFingerSettings): List<GestureEvent>
    fun recalibrate(currentAnchor: LandmarkPoint?)
    fun reset()
}

/**
 * Active MVP implementation: AIRMOUSE pointer, click, double-click, and vertical scroll engine.
 */
class AirMouseEngine(
    val stateMachine: GestureStateMachine = GestureStateMachine()
) : AirInputEngine {
    override val modeId: String = "air_mouse"
    override val displayName: String = "AIRMOUSE Pointer & Gestures"

    @Volatile
    var lastOutput: GestureProcessingOutput? = null
        private set

    override fun onFrame(
        frame: HandLandmarksFrame?,
        settings: AirFingerSettings
    ): List<GestureEvent> {
        val output = stateMachine.process(frame, settings)
        lastOutput = output
        return output.events
    }

    override fun recalibrate(currentAnchor: LandmarkPoint?) {
        if (currentAnchor != null) {
            stateMachine.calibrateAnchor(currentAnchor.x, currentAnchor.y)
        } else {
            stateMachine.reset(centerCursor = true)
        }
    }

    override fun reset() {
        stateMachine.reset(centerCursor = true)
        lastOutput = null
    }
}

// ============================================================================
// FUTURE EXTENSION CONTRACTS — AIRKEYBOARD (Not implemented in MVP by design)
// ============================================================================

enum class KeyboardLanguage {
    ENGLISH,
    ARABIC,
    BILINGUAL_AR_EN
}

data class KeyBounds(
    val keyCode: String,
    val labelEn: String,
    val labelAr: String?,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class KeyboardLayoutSpec(
    val layoutId: String,
    val language: KeyboardLanguage,
    val sheetAspectRatio: Float,
    val keys: List<KeyBounds>
)

data class DetectedSheetCorners(
    val topLeft: LandmarkPoint,
    val topRight: LandmarkPoint,
    val bottomRight: LandmarkPoint,
    val bottomLeft: LandmarkPoint,
    val confidence: Float
)

/**
 * Future CV module contract for locating the printed Arabic/English keyboard paper sheet
 * and computing perspective homography into normalized sheet coordinates.
 */
interface PaperSheetDetector {
    fun detectCorners(frameWidth: Int, frameHeight: Int, lumaPlane: ByteArray): DetectedSheetCorners?
    fun mapToSheetCoordinates(point: LandmarkPoint, corners: DetectedSheetCorners): LandmarkPoint?
}

/**
 * Future resolver translating a fingertip positioned over the printed sheet into a key press.
 */
interface KeyHitResolver {
    fun resolveKey(sheetPoint: LandmarkPoint, layout: KeyboardLayoutSpec): KeyBounds?
}

/**
 * Abstract output sink for delivering resolved text characters to the active text field,
 * backed in the future by either a custom Android InputMethodService or AccessibilityNodeInfo
 * ACTION_SET_TEXT (subject to Android OS security & permission rules).
 */
interface TextOutputSink {
    val sinkName: String
    fun isAvailable(): Boolean
    fun commitCharacter(charText: String): Boolean
    fun sendBackspace(): Boolean
    fun sendEnter(): Boolean
}
