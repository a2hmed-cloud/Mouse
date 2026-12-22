package com.example.airfinger.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.airfinger.model.AirFingerSettings
import com.example.airfinger.model.DeviceCapabilities
import com.example.airfinger.model.TrackingState
import com.example.airfinger.model.TrackingTelemetry
import com.example.airfinger.ui.components.HudCard
import com.example.airfinger.ui.components.StatusPill
import com.example.airfinger.ui.components.trackingStateColor
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.CarbonSurface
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
fun DashboardScreen(
    settings: AirFingerSettings,
    telemetry: TrackingTelemetry,
    capabilities: DeviceCapabilities,
    onStartStopClick: () -> Unit,
    onPauseResumeClick: () -> Unit,
    onRecalibrateClick: () -> Unit,
    onNavigateToCamera: () -> Unit,
    onNavigateToTuning: () -> Unit,
    onNavigateToPermissions: () -> Unit
) {
    val isRunning = telemetry.isServiceRunning
    val (stateDot, stateBg) = trackingStateColor(telemetry.trackingState)
    val heroAccent by animateColorAsState(
        targetValue = when {
            telemetry.trackingState == TrackingState.PINCH_SCROLL -> SignalAmber
            telemetry.isPaused -> CoolSlate
            isRunning -> ElectricCyan
            else -> ElectricCyan
        },
        label = "heroAccent"
    )

    val infinite = rememberInfiniteTransition(label = "radar")
    val pulse by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Reverse),
        label = "radarPulse"
    )

    val allReady = capabilities.hasCameraPermission &&
        capabilities.hasOverlayPermission &&
        capabilities.hasAccessibilityEnabled &&
        capabilities.hasModelAsset

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_airfinger_logo_1797974409376),
                        contentDescription = "AIRFINGER emblem",
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "AIRFINGER",
                            style = MaterialTheme.typography.headlineSmall,
                            color = IceWhite
                        )
                        Text(
                            text = "On-Device Air Mouse · Local CV",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoolSlate
                        )
                    }
                }
                StatusPill(
                    label = telemetry.trackingState.label,
                    dotColor = stateDot,
                    backgroundColor = stateBg
                )
            }
        }

        // Hero Start / Stop Air Mouse Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = CarbonSurface,
                border = BorderStroke(
                    1.dp,
                    if (isRunning) heroAccent.copy(alpha = 0.5f) else HairlineBorder
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    heroAccent.copy(alpha = if (isRunning) 0.16f else 0.08f),
                                    Color.Transparent
                                ),
                                center = Offset(520f, 120f),
                                radius = 620f
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isRunning) {
                                        if (telemetry.isPaused) "Tracking Paused" else "Air Mouse Active"
                                    } else {
                                        "Ready to Track"
                                    },
                                    style = MaterialTheme.typography.displaySmall,
                                    color = IceWhite
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isRunning) {
                                        "Dynamic Island floating preview is live. Move index finger gently to steer."
                                    } else {
                                        "Index finger controls pointer · Pinch & slide scrolls · Local MediaPipe 21-point engine."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = CoolSlate
                                )
                            }
                            Box(
                                modifier = Modifier.size(64.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val r = (size.minDimension / 2f) * (if (isRunning && !telemetry.isPaused) pulse * 0.85f else 0.78f)
                                    drawCircle(
                                        color = heroAccent.copy(alpha = if (isRunning) 0.38f else 0.18f),
                                        radius = r,
                                        style = Stroke(width = 3f)
                                    )
                                    drawCircle(
                                        color = heroAccent.copy(alpha = 0.14f),
                                        radius = r * 0.68f
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.CenterFocusStrong,
                                    contentDescription = null,
                                    tint = heroAccent,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onStartStopClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("start_stop_air_mouse_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isRunning) CoralAlert else ElectricCyan,
                                    contentColor = if (isRunning) IceWhite else ObsidianBg
                                )
                            ) {
                                Icon(
                                    imageVector = if (isRunning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isRunning) "Stop Air Mouse" else "Start Air Mouse",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            if (isRunning) {
                                OutlinedButton(
                                    onClick = onPauseResumeClick,
                                    modifier = Modifier
                                        .height(52.dp)
                                        .testTag("dashboard_pause_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, HairlineBorder)
                                ) {
                                    Icon(
                                        imageVector = if (telemetry.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                        contentDescription = if (telemetry.isPaused) "Resume" else "Pause",
                                        tint = ElectricCyan
                                    )
                                }
                            }
                        }

                        if (isRunning) {
                            OutlinedButton(
                                onClick = onRecalibrateClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dashboard_recalibrate_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Reset / Recalibrate Anchor",
                                    color = ElectricCyan,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Telemetry Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TelemetryMetricCard(
                    label = "FPS",
                    value = if (telemetry.isServiceRunning) "${telemetry.fps.roundToInt()}" else "—",
                    accent = ElectricCyan,
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricCard(
                    label = "LATENCY",
                    value = if (telemetry.isServiceRunning) "${telemetry.inferenceLatencyMs}ms" else "—",
                    accent = EmeraldPulse,
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricCard(
                    label = "LUMA",
                    value = if (telemetry.luminance > 0f) "${telemetry.luminance.roundToInt()}" else "—",
                    accent = if (telemetry.luminance in 1f..38f) CoralAlert else SignalAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Permission readiness banner if anything missing
        if (!allReady) {
            item {
                HudCard(
                    containerColor = AmberMuted.copy(alpha = 0.55f),
                    borderColor = SignalAmber.copy(alpha = 0.45f),
                    modifier = Modifier.clickable(onClick = onNavigateToPermissions)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = SignalAmber
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Setup Needed",
                                style = MaterialTheme.typography.titleSmall,
                                color = IceWhite
                            )
                            val missing = buildList {
                                if (!capabilities.hasCameraPermission) add("Camera")
                                if (!capabilities.hasOverlayPermission) add("Overlay")
                                if (!capabilities.hasAccessibilityEnabled) add("Accessibility")
                                if (!capabilities.hasModelAsset) add("Hand Model")
                            }.joinToString(" · ")
                            Text(
                                text = "Grant remaining: $missing",
                                style = MaterialTheme.typography.bodySmall,
                                color = SignalAmber
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open Permissions Manager",
                            tint = SignalAmber
                        )
                    }
                }
            }
        }

        // Active Profile Snapshot
        item {
            HudCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Active Control Profile",
                        style = MaterialTheme.typography.titleMedium,
                        color = IceWhite
                    )
                    Text(
                        text = settings.handedness.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ProfileReadout("SENSITIVITY", String.format("%.1fx", settings.mouseSensitivity))
                    ProfileReadout("SMOOTHING", "${(settings.smoothingLevel * 100).roundToInt()}%")
                    ProfileReadout("CLICK", if (settings.clickMode.name == "QUICK_PINCH") "Pinch" else "Index Dip")
                    ProfileReadout("SCROLL", String.format("%.1fx", settings.scrollSensitivity))
                }
            }
        }

        // Quick Module Navigation Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickNavRow(
                    icon = Icons.Filled.Videocam,
                    iconTint = ElectricCyan,
                    title = "Camera Preview & Calibration",
                    subtitle = "Live 21-landmark tracker, lighting check & practice targets",
                    testTag = "quick_nav_camera",
                    onClick = onNavigateToCamera
                )
                QuickNavRow(
                    icon = Icons.Filled.Tune,
                    iconTint = SignalAmber,
                    title = "Sensitivity & Gesture Settings",
                    subtitle = "One-Euro smoothing, double-click window, scroll hysteresis & overlay",
                    testTag = "quick_nav_tuning",
                    onClick = onNavigateToTuning
                )
                QuickNavRow(
                    icon = Icons.Filled.Security,
                    iconTint = EmeraldPulse,
                    title = "Permissions & Android Capabilities",
                    subtitle = "Honest 3-tier pointer matrix, Accessibility & AIRKEYBOARD spec",
                    testTag = "quick_nav_permissions",
                    onClick = onNavigateToPermissions
                )
            }
        }

        // Truthful OS Capability Note
        item {
            HudCard(containerColor = SteelSurface.copy(alpha = 0.7f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Filled.Layers,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "How AIRFINGER Controls Android",
                            style = MaterialTheme.typography.titleSmall,
                            color = IceWhite
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Android blocks normal apps from moving the native OS hardware cursor. AIRFINGER renders a precision overlay cursor and dispatches real taps/scrolls via AccessibilityService — all processed 100% locally on your device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CoolSlate
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryMetricCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = CarbonSurface,
        border = BorderStroke(1.dp, HairlineBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = CoolSlate
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}

@Composable
private fun ProfileReadout(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = CoolSlate
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = IceWhite
        )
    }
}

@Composable
private fun QuickNavRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        color = CarbonSurface,
        border = BorderStroke(1.dp, HairlineBorder)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CyanMuted.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = iconTint)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = IceWhite
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = CoolSlate
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = CoolSlate
            )
        }
    }
}
