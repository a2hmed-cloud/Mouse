package com.example.airfinger.data

import android.graphics.Bitmap
import com.example.airfinger.model.AirFingerSettings
import com.example.airfinger.model.DiagnosticLogEntry
import com.example.airfinger.model.GestureEvent
import com.example.airfinger.model.TrackingTelemetry
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight process-wide reactive state bus bridging ForegroundService,
 * AccessibilityService, Floating Overlays, and Compose UI cleanly without leaks.
 */
object AirFingerRuntimeState {

    private val _telemetry = MutableStateFlow(TrackingTelemetry())
    val telemetry: StateFlow<TrackingTelemetry> = _telemetry.asStateFlow()

    private val _settings = MutableStateFlow(AirFingerSettings())
    val settings: StateFlow<AirFingerSettings> = _settings.asStateFlow()

    private val _gestureEvents = MutableSharedFlow<GestureEvent>(extraBufferCapacity = 32)
    val gestureEvents: SharedFlow<GestureEvent> = _gestureEvents.asSharedFlow()

    private val _miniPreviewFrame = MutableStateFlow<Bitmap?>(null)
    val miniPreviewFrame: StateFlow<Bitmap?> = _miniPreviewFrame.asStateFlow()

    private val _logs = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val logs: StateFlow<List<DiagnosticLogEntry>> = _logs.asStateFlow()

    private val _accessibilityConnected = MutableStateFlow(false)
    val accessibilityConnected: StateFlow<Boolean> = _accessibilityConnected.asStateFlow()

    private val recalibrateRequested = AtomicBoolean(false)

    fun updateSettings(newSettings: AirFingerSettings) {
        _settings.value = newSettings
    }

    fun updateTelemetry(transform: (TrackingTelemetry) -> TrackingTelemetry) {
        _telemetry.update(transform)
    }

    fun emitGestureEvent(event: GestureEvent) {
        _gestureEvents.tryEmit(event)
    }

    fun publishPreviewBitmap(bitmap: Bitmap?) {
        _miniPreviewFrame.value = bitmap
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _accessibilityConnected.value = connected
        log("Accessibility", if (connected) "Gesture dispatcher connected" else "Gesture dispatcher disconnected")
    }

    fun requestRecalibrate() {
        recalibrateRequested.set(true)
        log("Calibration", "Anchor recalibration requested")
    }

    fun consumeRecalibrateRequest(): Boolean = recalibrateRequested.getAndSet(false)

    fun log(tag: String, message: String, isError: Boolean = false) {
        val entry = DiagnosticLogEntry(
            timestampMs = System.currentTimeMillis(),
            tag = tag,
            message = message,
            isError = isError
        )
        _logs.update { current ->
            (listOf(entry) + current).take(60)
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}
