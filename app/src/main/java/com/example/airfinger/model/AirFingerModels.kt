package com.example.airfinger.model

enum class Handedness(val label: String) {
    RIGHT("Right Hand"),
    LEFT("Left Hand")
}

enum class ClickMode(val label: String, val subtitle: String) {
    INDEX_DIP(
        label = "Index Dip Tap",
        subtitle = "Sharp downward flick of the index fingertip"
    ),
    QUICK_PINCH(
        label = "Quick Pinch Tap",
        subtitle = "Brief touch between thumb tip and index fingertip"
    )
}

enum class TrackingState(val label: String) {
    IDLE("Idle"),
    SEARCHING("Searching Hand"),
    TRACKING("Tracking"),
    PINCH_SCROLL("Pinch Scroll"),
    LOW_LIGHT("Low Light"),
    PAUSED("Paused"),
    ERROR("Tracker Error")
}

data class AirFingerSettings(
    val mouseSensitivity: Float = 2.6f,          // 1.0 .. 5.0
    val smoothingLevel: Float = 0.55f,           // 0.1 .. 0.95 (maps to One-Euro cutoff/beta)
    val deadZoneRadius: Float = 0.008f,          // 0.002 .. 0.03 normalized
    val clickMode: ClickMode = ClickMode.QUICK_PINCH,
    val clickSensitivity: Float = 0.55f,         // 0.2 .. 0.95
    val doubleClickWindowMs: Long = 380L,        // 220 .. 650 ms
    val clickCooldownMs: Long = 260L,            // 150 .. 600 ms
    val scrollSensitivity: Float = 1.6f,         // 0.5 .. 3.5
    val scrollSpeedPx: Float = 420f,             // 180 .. 850 px per burst
    val pinchEnterThreshold: Float = 0.055f,     // normalized tip-to-thumb distance
    val pinchExitThreshold: Float = 0.085f,      // hysteresis wider than enter
    val handedness: Handedness = Handedness.RIGHT,
    val islandScale: Float = 1.0f,               // 0.8 .. 1.35
    val islandOpacity: Float = 0.94f,            // 0.55 .. 1.0
    val showSkeletonInIsland: Boolean = true,
    val batterySaverThrottling: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val showCursorTrail: Boolean = true,
    val anchorX: Float = 0.5f,
    val anchorY: Float = 0.5f,
    val lastIslandX: Int = 24,
    val lastIslandY: Int = 180
)

data class LandmarkPoint(
    val x: Float,
    val y: Float,
    val z: Float = 0f
)

/**
 * Hand frame produced by MediaPipe Hand Landmarker (21 landmarks).
 * Key indices:
 * - 0: Wrist
 * - 4: Thumb Tip
 * - 5: Index MCP
 * - 6: Index PIP
 * - 7: Index DIP
 * - 8: Index Tip
 */
data class HandLandmarksFrame(
    val landmarks: List<LandmarkPoint>,
    val timestampMs: Long,
    val luminance: Float = 128f,
    val inferenceLatencyMs: Long = 0L,
    val isFrontCameraMirrored: Boolean = true
) {
    val thumbTip: LandmarkPoint? get() = landmarks.getOrNull(4)
    val indexMcp: LandmarkPoint? get() = landmarks.getOrNull(5)
    val indexPip: LandmarkPoint? get() = landmarks.getOrNull(6)
    val indexTip: LandmarkPoint? get() = landmarks.getOrNull(8)
    val wrist: LandmarkPoint? get() = landmarks.getOrNull(0)
}

sealed class GestureEvent {
    data class MoveCursor(val screenX: Float, val screenY: Float, val normalizedX: Float, val normalizedY: Float) : GestureEvent()
    data class SingleClick(val screenX: Float, val screenY: Float, val timestampMs: Long) : GestureEvent()
    data class DoubleClick(val screenX: Float, val screenY: Float, val timestampMs: Long) : GestureEvent()
    data class Scroll(val screenX: Float, val screenY: Float, val deltaY: Float, val distancePx: Float, val timestampMs: Long) : GestureEvent()
    data class AnchorCalibrated(val anchorX: Float, val anchorY: Float) : GestureEvent()
}

data class TrackingTelemetry(
    val isServiceRunning: Boolean = false,
    val isPaused: Boolean = false,
    val trackingState: TrackingState = TrackingState.IDLE,
    val cursorX: Float = 540f,
    val cursorY: Float = 960f,
    val screenWidth: Int = 1080,
    val screenHeight: Int = 2400,
    val normalizedIndexX: Float = 0.5f,
    val normalizedIndexY: Float = 0.5f,
    val pinchDistance: Float = 1.0f,
    val fps: Float = 0f,
    val inferenceLatencyMs: Long = 0L,
    val luminance: Float = 0f,
    val lastGestureLabel: String = "None",
    val lastGestureTimestampMs: Long = 0L,
    val modelReady: Boolean = true,
    val errorMessage: String? = null,
    val latestLandmarks: List<LandmarkPoint> = emptyList(),
    val anchorX: Float = 0.5f,
    val anchorY: Float = 0.5f
)

enum class SupportStatus {
    SUPPORTED,
    LIMITED,
    RESTRICTED,
    EXTERNAL_ONLY
}

data class CapabilityTier(
    val tierNumber: Int,
    val title: String,
    val subtitle: String,
    val status: SupportStatus,
    val normalPermissionsOk: Boolean,
    val technicalDetail: String
)

data class DeviceCapabilities(
    val sdkInt: Int = 0,
    val androidRelease: String = "",
    val deviceModel: String = "",
    val hasFrontCamera: Boolean = false,
    val hasBluetoothHidHardware: Boolean = false,
    val hasCameraPermission: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val hasAccessibilityEnabled: Boolean = false,
    val hasNotificationPermission: Boolean = false,
    val hasModelAsset: Boolean = false,
    val tiers: List<CapabilityTier> = emptyList()
)

data class DiagnosticLogEntry(
    val timestampMs: Long,
    val tag: String,
    val message: String,
    val isError: Boolean = false
)
