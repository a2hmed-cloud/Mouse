package com.example.airfinger.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.airfinger.data.AirFingerRuntimeState
import com.example.airfinger.data.CapabilityInspector
import com.example.airfinger.data.SettingsRepository
import com.example.airfinger.model.AirFingerSettings
import com.example.airfinger.model.ClickMode
import com.example.airfinger.model.DeviceCapabilities
import com.example.airfinger.model.DiagnosticLogEntry
import com.example.airfinger.model.GestureEvent
import com.example.airfinger.model.Handedness
import com.example.airfinger.model.TrackingTelemetry
import com.example.airfinger.service.AirFingerForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PracticeBoardState(
    val singleClickCount: Int = 0,
    val doubleClickCount: Int = 0,
    val scrollEventCount: Int = 0,
    val lastPracticeEvent: String = "Point your finger or tap targets below",
    val lastScrollDirection: String = "—"
)

class AirFingerViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application.applicationContext)

    val settings: StateFlow<AirFingerSettings> = settingsRepo.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AirFingerSettings()
        )

    val telemetry: StateFlow<TrackingTelemetry> = AirFingerRuntimeState.telemetry
    val miniPreviewFrame: StateFlow<Bitmap?> = AirFingerRuntimeState.miniPreviewFrame
    val logs: StateFlow<List<DiagnosticLogEntry>> = AirFingerRuntimeState.logs
    val accessibilityConnected: StateFlow<Boolean> = AirFingerRuntimeState.accessibilityConnected

    private val _capabilities = MutableStateFlow(CapabilityInspector.inspect(application.applicationContext))
    val capabilities: StateFlow<DeviceCapabilities> = _capabilities.asStateFlow()

    private val _practiceState = MutableStateFlow(PracticeBoardState())
    val practiceState: StateFlow<PracticeBoardState> = _practiceState.asStateFlow()

    private val _showAccessibilityDisclosure = MutableStateFlow(false)
    val showAccessibilityDisclosure: StateFlow<Boolean> = _showAccessibilityDisclosure.asStateFlow()

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow.collectLatest { s ->
                AirFingerRuntimeState.updateSettings(s)
            }
        }
        viewModelScope.launch {
            AirFingerRuntimeState.gestureEvents.collectLatest { event ->
                when (event) {
                    is GestureEvent.SingleClick -> _practiceState.update {
                        it.copy(
                            singleClickCount = it.singleClickCount + 1,
                            lastPracticeEvent = "Single Click detected"
                        )
                    }
                    is GestureEvent.DoubleClick -> _practiceState.update {
                        it.copy(
                            doubleClickCount = it.doubleClickCount + 1,
                            lastPracticeEvent = "Double Click detected"
                        )
                    }
                    is GestureEvent.Scroll -> _practiceState.update {
                        val dir = if (event.distancePx < 0f) "UP" else "DOWN"
                        it.copy(
                            scrollEventCount = it.scrollEventCount + 1,
                            lastScrollDirection = dir,
                            lastPracticeEvent = "Pinch Scroll $dir"
                        )
                    }
                    is GestureEvent.AnchorCalibrated -> _practiceState.update {
                        it.copy(lastPracticeEvent = "Anchor calibrated cleanly")
                    }
                    is GestureEvent.MoveCursor -> Unit
                }
            }
        }
    }

    fun refreshCapabilities() {
        _capabilities.value = CapabilityInspector.inspect(getApplication())
    }

    fun toggleService(): String? {
        refreshCapabilities()
        val caps = _capabilities.value
        val running = telemetry.value.isServiceRunning
        if (running) {
            AirFingerForegroundService.stop(getApplication())
            return null
        }
        if (!caps.hasCameraPermission) {
            return "Camera permission is required to track your finger."
        }
        if (!caps.hasOverlayPermission) {
            return "Overlay permission is required for the Dynamic Island floating window."
        }
        AirFingerForegroundService.start(getApplication())
        return if (!caps.hasAccessibilityEnabled) {
            "Air Mouse preview started. Enable Accessibility to send taps/scrolls to other apps."
        } else {
            null
        }
    }

    fun togglePause() {
        if (telemetry.value.isServiceRunning) {
            AirFingerForegroundService.togglePause(getApplication())
        }
    }

    fun requestRecalibrate() {
        AirFingerRuntimeState.requestRecalibrate()
        _practiceState.update { it.copy(lastPracticeEvent = "Anchor recalibration queued") }
    }

    fun registerManualPracticeSingleClick() {
        _practiceState.update {
            it.copy(
                singleClickCount = it.singleClickCount + 1,
                lastPracticeEvent = "Practice Single Tap registered"
            )
        }
    }

    fun registerManualPracticeDoubleClick() {
        _practiceState.update {
            it.copy(
                doubleClickCount = it.doubleClickCount + 1,
                lastPracticeEvent = "Practice Double Tap registered"
            )
        }
    }

    fun resetPracticeCounters() {
        _practiceState.value = PracticeBoardState()
    }

    fun setShowAccessibilityDisclosure(show: Boolean) {
        _showAccessibilityDisclosure.value = show
    }

    fun clearLogs() {
        AirFingerRuntimeState.clearLogs()
    }

    // Settings mutations persisted to DataStore
    fun updateMouseSensitivity(v: Float) = save { it.copy(mouseSensitivity = v.coerceIn(1.0f, 5.0f)) }
    fun updateSmoothingLevel(v: Float) = save { it.copy(smoothingLevel = v.coerceIn(0.1f, 0.95f)) }
    fun updateDeadZone(v: Float) = save { it.copy(deadZoneRadius = v.coerceIn(0.002f, 0.03f)) }
    fun updateClickMode(mode: ClickMode) = save { it.copy(clickMode = mode) }
    fun updateClickSensitivity(v: Float) = save { it.copy(clickSensitivity = v.coerceIn(0.2f, 0.95f)) }
    fun updateDoubleClickWindow(ms: Long) = save { it.copy(doubleClickWindowMs = ms.coerceIn(220L, 650L)) }
    fun updateClickCooldown(ms: Long) = save { it.copy(clickCooldownMs = ms.coerceIn(150L, 600L)) }
    fun updateScrollSensitivity(v: Float) = save { it.copy(scrollSensitivity = v.coerceIn(0.5f, 3.5f)) }
    fun updateScrollSpeed(px: Float) = save { it.copy(scrollSpeedPx = px.coerceIn(180f, 850f)) }
    fun updatePinchEnter(v: Float) = save {
        val enter = v.coerceIn(0.03f, 0.11f)
        it.copy(
            pinchEnterThreshold = enter,
            pinchExitThreshold = it.pinchExitThreshold.coerceAtLeast(enter + 0.02f)
        )
    }
    fun updatePinchExit(v: Float) = save {
        val exit = v.coerceIn(it.pinchEnterThreshold + 0.015f, 0.16f)
        it.copy(pinchExitThreshold = exit)
    }
    fun updateHandedness(h: Handedness) = save { it.copy(handedness = h) }
    fun updateIslandScale(v: Float) = save { it.copy(islandScale = v.coerceIn(0.8f, 1.35f)) }
    fun updateIslandOpacity(v: Float) = save { it.copy(islandOpacity = v.coerceIn(0.55f, 1.0f)) }
    fun updateShowSkeletonInIsland(enabled: Boolean) = save { it.copy(showSkeletonInIsland = enabled) }
    fun updateBatterySaver(enabled: Boolean) = save { it.copy(batterySaverThrottling = enabled) }
    fun updateHaptics(enabled: Boolean) = save { it.copy(hapticFeedbackEnabled = enabled) }
    fun updateShowTrail(enabled: Boolean) = save { it.copy(showCursorTrail = enabled) }

    fun resetSettingsToDefaults() {
        viewModelScope.launch {
            settingsRepo.resetDefaults()
            AirFingerRuntimeState.log("Settings", "Reset to factory calibration defaults")
        }
    }

    private fun save(transform: (AirFingerSettings) -> AirFingerSettings) {
        viewModelScope.launch {
            settingsRepo.update(transform)
        }
    }
}
