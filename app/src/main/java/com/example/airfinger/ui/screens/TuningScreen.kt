package com.example.airfinger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.airfinger.model.AirFingerSettings
import com.example.airfinger.model.ClickMode
import com.example.airfinger.ui.components.HudCard
import com.example.airfinger.ui.components.HudSliderRow
import com.example.airfinger.ui.components.HudSwitchRow
import com.example.airfinger.ui.components.SectionHeader
import com.example.ui.theme.CoolSlate
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldPulse
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IceWhite
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SteelSurface
import kotlin.math.roundToInt

@Composable
fun TuningScreen(
    settings: AirFingerSettings,
    onMouseSensitivityChange: (Float) -> Unit,
    onSmoothingChange: (Float) -> Unit,
    onDeadZoneChange: (Float) -> Unit,
    onClickModeChange: (ClickMode) -> Unit,
    onClickSensitivityChange: (Float) -> Unit,
    onDoubleClickWindowChange: (Long) -> Unit,
    onClickCooldownChange: (Long) -> Unit,
    onScrollSensitivityChange: (Float) -> Unit,
    onScrollSpeedChange: (Float) -> Unit,
    onPinchEnterChange: (Float) -> Unit,
    onPinchExitChange: (Float) -> Unit,
    onIslandScaleChange: (Float) -> Unit,
    onIslandOpacityChange: (Float) -> Unit,
    onShowSkeletonChange: (Boolean) -> Unit,
    onBatterySaverChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onTrailChange: (Boolean) -> Unit,
    onResetDefaults: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Tuning & Gestures",
                    style = MaterialTheme.typography.headlineMedium,
                    color = IceWhite
                )
                Text(
                    text = "All calibration values persist locally via DataStore",
                    style = MaterialTheme.typography.bodySmall,
                    color = CoolSlate
                )
            }
        }

        // Mouse Sensitivity & One-Euro Temporal Filtering
        item {
            HudCard {
                SectionHeader(
                    title = "Mouse Movement",
                    subtitle = "Micro-finger motion gain & One-Euro adaptive jitter filter"
                )
                Spacer(modifier = Modifier.height(12.dp))
                HudSliderRow(
                    title = "Mouse Sensitivity",
                    subtitle = "Higher gain reaches full screen with smaller finger sweeps",
                    valueText = String.format("%.2fx", settings.mouseSensitivity),
                    value = settings.mouseSensitivity,
                    valueRange = 1.0f..5.0f,
                    onValueChange = onMouseSensitivityChange,
                    testTag = "slider_mouse_sensitivity"
                )
                Spacer(modifier = Modifier.height(8.dp))
                HudSliderRow(
                    title = "Temporal Smoothing",
                    subtitle = "Stabilizes cursor when index finger is held still",
                    valueText = "${(settings.smoothingLevel * 100).roundToInt()}%",
                    value = settings.smoothingLevel,
                    valueRange = 0.1f..0.95f,
                    onValueChange = onSmoothingChange,
                    testTag = "slider_smoothing"
                )
                Spacer(modifier = Modifier.height(8.dp))
                HudSliderRow(
                    title = "Dead-Zone Anchor",
                    subtitle = "Suppresses tiny involuntary tremor below threshold",
                    valueText = String.format("%.3f", settings.deadZoneRadius),
                    value = settings.deadZoneRadius,
                    valueRange = 0.002f..0.03f,
                    onValueChange = onDeadZoneChange,
                    testTag = "slider_dead_zone"
                )
            }
        }

        // Click Detection & Debouncing Calibration
        item {
            HudCard {
                SectionHeader(
                    title = "Click Detection & Calibration",
                    subtitle = "Select how single & double clicks trigger with anti-repeat debouncing"
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ClickMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.clickMode == mode,
                            onClick = { onClickModeChange(mode) },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanMuted,
                                selectedLabelColor = ElectricCyan,
                                containerColor = SteelSurface,
                                labelColor = CoolSlate
                            ),
                            modifier = Modifier.testTag("click_mode_${mode.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = settings.clickMode.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = CoolSlate,
                    modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
                )
                HudSliderRow(
                    title = "Click Sensitivity",
                    valueText = "${(settings.clickSensitivity * 100).roundToInt()}%",
                    value = settings.clickSensitivity,
                    valueRange = 0.2f..0.95f,
                    accentColor = EmeraldPulse,
                    onValueChange = onClickSensitivityChange,
                    testTag = "slider_click_sensitivity"
                )
                Spacer(modifier = Modifier.height(8.dp))
                HudSliderRow(
                    title = "Double-Click Window",
                    subtitle = "Max interval separating two clicks",
                    valueText = "${settings.doubleClickWindowMs} ms",
                    value = settings.doubleClickWindowMs.toFloat(),
                    valueRange = 220f..650f,
                    accentColor = EmeraldPulse,
                    onValueChange = { onDoubleClickWindowChange(it.roundToInt().toLong()) },
                    testTag = "slider_double_click_window"
                )
                Spacer(modifier = Modifier.height(8.dp))
                HudSliderRow(
                    title = "Debounce Cooldown",
                    subtitle = "Prevents accidental duplicate clicks",
                    valueText = "${settings.clickCooldownMs} ms",
                    value = settings.clickCooldownMs.toFloat(),
                    valueRange = 150f..600f,
                    accentColor = EmeraldPulse,
                    onValueChange = { onClickCooldownChange(it.roundToInt().toLong()) },
                    testTag = "slider_click_cooldown"
                )
            }
        }

        // Scroll Sensitivity & Pinch Hysteresis
        item {
            HudCard {
                SectionHeader(
                    title = "Pinch Scroll Engine",
                    subtitle = "Hold thumb + index together and slide vertically. Strictly excluded from normal pointer motion."
                )
                Spacer(modifier = Modifier.height(12.dp))
                HudSliderRow(
                    title = "Scroll Sensitivity",
                    valueText = String.format("%.2fx", settings.scrollSensitivity),
                    value = settings.scrollSensitivity,
                    valueRange = 0.5f..3.5f,
                    accentColor = SignalAmber,
                    onValueChange = onScrollSensitivityChange,
                    testTag = "slider_scroll_sensitivity"
                )
                Spacer(modifier = Modifier.height(8.dp))
                HudSliderRow(
                    title = "Scroll Speed",
                    subtitle = "Base swipe distance per gesture burst",
                    valueText = "${settings.scrollSpeedPx.roundToInt()} px",
                    value = settings.scrollSpeedPx,
                    valueRange = 180f..850f,
                    accentColor = SignalAmber,
                    onValueChange = onScrollSpeedChange,
                    testTag = "slider_scroll_speed"
                )
                Spacer(modifier = Modifier.height(8.dp))
                HudSliderRow(
                    title = "Pinch Enter Threshold",
                    subtitle = "Normalized distance to engage pinch",
                    valueText = String.format("%.3f", settings.pinchEnterThreshold),
                    value = settings.pinchEnterThreshold,
                    valueRange = 0.03f..0.11f,
                    accentColor = SignalAmber,
                    onValueChange = onPinchEnterChange
                )
                Spacer(modifier = Modifier.height(8.dp))
                HudSliderRow(
                    title = "Pinch Release Threshold",
                    subtitle = "Wider exit hysteresis stops flicker",
                    valueText = String.format("%.3f", settings.pinchExitThreshold),
                    value = settings.pinchExitThreshold,
                    valueRange = (settings.pinchEnterThreshold + 0.015f)..0.16f,
                    accentColor = SignalAmber,
                    onValueChange = onPinchExitChange
                )
            }
        }

        // Dynamic Island Overlay & Performance
        item {
            HudCard {
                SectionHeader(
                    title = "Floating Window (Dynamic Island)",
                    subtitle = "Customize appearance and battery-aware processing"
                )
                Spacer(modifier = Modifier.height(12.dp))
                HudSliderRow(
                    title = "Island Size Scale",
                    valueText = "${(settings.islandScale * 100).roundToInt()}%",
                    value = settings.islandScale,
                    valueRange = 0.8f..1.35f,
                    onValueChange = onIslandScaleChange,
                    testTag = "slider_island_scale"
                )
                Spacer(modifier = Modifier.height(8.dp))
                HudSliderRow(
                    title = "Island Opacity",
                    valueText = "${(settings.islandOpacity * 100).roundToInt()}%",
                    value = settings.islandOpacity,
                    valueRange = 0.55f..1.0f,
                    onValueChange = onIslandOpacityChange,
                    testTag = "slider_island_opacity"
                )
                Spacer(modifier = Modifier.height(8.dp))
                HudSwitchRow(
                    title = "Index Skeleton in Island",
                    subtitle = "Highlight index bone and glowing tip inside floating preview",
                    checked = settings.showSkeletonInIsland,
                    onCheckedChange = onShowSkeletonChange
                )
                HudSwitchRow(
                    title = "Cursor Motion Trail",
                    subtitle = "Show subtle luminous tail behind active pointer",
                    checked = settings.showCursorTrail,
                    onCheckedChange = onTrailChange
                )
                HudSwitchRow(
                    title = "Battery-Saver Frame Throttling",
                    subtitle = "Drops polling to ~10 FPS when no hand is in frame",
                    checked = settings.batterySaverThrottling,
                    onCheckedChange = onBatterySaverChange
                )
                HudSwitchRow(
                    title = "Haptic Click Feedback",
                    subtitle = "Brief vibration tick on confirmed click & calibration",
                    checked = settings.hapticFeedbackEnabled,
                    onCheckedChange = onHapticsChange
                )
            }
        }

        item {
            OutlinedButton(
                onClick = onResetDefaults,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("reset_defaults_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.5f))
            ) {
                Icon(
                    imageVector = Icons.Filled.RestartAlt,
                    contentDescription = null,
                    tint = CoralAlert
                )
                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                Text(
                    text = "Reset All Calibration Defaults",
                    color = CoralAlert,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
