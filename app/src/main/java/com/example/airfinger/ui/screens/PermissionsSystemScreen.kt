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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.airfinger.model.CapabilityTier
import com.example.airfinger.model.DeviceCapabilities
import com.example.airfinger.model.DiagnosticLogEntry
import com.example.airfinger.model.SupportStatus
import com.example.airfinger.ui.components.HudCard
import com.example.airfinger.ui.components.SectionHeader
import com.example.airfinger.ui.components.StatusPill
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CoolSlate
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CoralMuted
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMuted
import com.example.ui.theme.EmeraldPulse
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IceWhite
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SteelSurface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PermissionsSystemScreen(
    capabilities: DeviceCapabilities,
    accessibilityConnected: Boolean,
    logs: List<DiagnosticLogEntry>,
    onRequestCameraPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenAccessibilityDisclosure: () -> Unit,
    onRefreshStatus: () -> Unit,
    onClearLogs: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Permissions & System",
                        style = MaterialTheme.typography.headlineMedium,
                        color = IceWhite
                    )
                    Text(
                        text = "${capabilities.deviceModel} · Android ${capabilities.androidRelease} (API ${capabilities.sdkInt})",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoolSlate
                    )
                }
                Button(
                    onClick = onRefreshStatus,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SteelSurface,
                        contentColor = ElectricCyan
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("refresh_capabilities_button")
                ) {
                    Text("Refresh", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // Permissions Manager
        item {
            HudCard {
                SectionHeader(
                    title = "Permissions Manager",
                    subtitle = "Grant least-privilege access for real on-device tracking"
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PermissionRow(
                        icon = Icons.Filled.Videocam,
                        title = "Front Camera",
                        description = "Required for local MediaPipe 21-point hand tracking",
                        granted = capabilities.hasCameraPermission,
                        buttonLabel = "Grant",
                        testTag = "perm_camera_button",
                        onAction = onRequestCameraPermission
                    )
                    PermissionRow(
                        icon = Icons.Filled.Layers,
                        title = "Display Over Other Apps",
                        description = "Renders the Dynamic Island preview & cursor overlay",
                        granted = capabilities.hasOverlayPermission,
                        buttonLabel = "Enable",
                        testTag = "perm_overlay_button",
                        onAction = onOpenOverlaySettings
                    )
                    PermissionRow(
                        icon = Icons.Filled.AccessibilityNew,
                        title = "Accessibility Gesture Service",
                        description = if (accessibilityConnected) {
                            "Active & connected (dispatchGesture only, no screen reading)"
                        } else {
                            "Injects taps, double taps & scrolls system-wide"
                        },
                        granted = capabilities.hasAccessibilityEnabled,
                        buttonLabel = "Open",
                        testTag = "perm_accessibility_button",
                        onAction = onOpenAccessibilityDisclosure
                    )
                    PermissionRow(
                        icon = Icons.Filled.Notifications,
                        title = "Foreground Notification",
                        description = "Shows Pause/Stop controls while tracking is running",
                        granted = capabilities.hasNotificationPermission,
                        buttonLabel = "Allow",
                        testTag = "perm_notification_button",
                        onAction = onRequestNotificationPermission
                    )
                }
            }
        }

        // Model & Hardware Verification Strip
        item {
            HudCard {
                SectionHeader(
                    title = "Device Hardware & Local Model",
                    subtitle = "Verified at runtime on this device"
                )
                Spacer(modifier = Modifier.height(10.dp))
                DeviceFactRow("Front Camera Hardware", if (capabilities.hasFrontCamera) "Detected" else "Missing", capabilities.hasFrontCamera)
                DeviceFactRow("MediaPipe hand_landmarker.task", if (capabilities.hasModelAsset) "Bundled (Local)" else "Missing Asset", capabilities.hasModelAsset)
                DeviceFactRow("Bluetooth HID Capability", if (capabilities.hasBluetoothHidHardware) "External Host Only" else "Unavailable", capabilities.hasBluetoothHidHardware)
            }
        }

        // Honest 3-Tier Android Capability Matrix
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "Android Pointer Capability Matrix",
                    subtitle = "Transparent distinction between hardware cursor, Accessibility simulation & HID"
                )
                capabilities.tiers.forEach { tier ->
                    CapabilityTierCard(tier)
                }
            }
        }

        // Future Extension Contract: AIRKEYBOARD
        item {
            HudCard(
                containerColor = CyanMuted.copy(alpha = 0.28f),
                borderColor = ElectricCyan.copy(alpha = 0.35f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Keyboard,
                        contentDescription = null,
                        tint = ElectricCyan
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "AIRKEYBOARD — Planned Architecture",
                        style = MaterialTheme.typography.titleMedium,
                        color = IceWhite
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    StatusPill(
                        label = "CONTRACT READY",
                        dotColor = ElectricCyan,
                        backgroundColor = CyanMuted
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "This MVP does NOT implement printed-sheet typing yet, but decouples hand tracking from input actions via clean Kotlin interfaces:",
                    style = MaterialTheme.typography.bodySmall,
                    color = IceWhite
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "• AirInputEngine (swaps AIRMOUSE ↔ future AIRKEYBOARD)\n" +
                        "• PaperSheetDetector (printed AR/EN sheet homography)\n" +
                        "• KeyboardLayoutSpec (ENGLISH / ARABIC / BILINGUAL_AR_EN)\n" +
                        "• KeyHitResolver & TextOutputSink (future IME / Accessibility text commit)",
                    style = MaterialTheme.typography.labelSmall,
                    color = CoolSlate
                )
            }
        }

        // Runtime Diagnostics Log
        item {
            HudCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Memory,
                            contentDescription = null,
                            tint = CoolSlate,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Diagnostics Log (${logs.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite
                        )
                    }
                    IconButton(
                        onClick = onClearLogs,
                        modifier = Modifier.testTag("clear_logs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = "Clear diagnostics log",
                            tint = CoolSlate
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (logs.isEmpty()) {
                    Text(
                        text = "No events recorded yet. Start tracking or open Camera preview to inspect live telemetry.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CoolSlate
                    )
                } else {
                    val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        logs.take(12).forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(SteelSurface, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${fmt.format(Date(entry.timestampMs))} [${entry.tag}] ${entry.message}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (entry.isError) CoralAlert else IceWhite
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    buttonLabel: String,
    testTag: String,
    onAction: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = SteelSurface,
        border = BorderStroke(1.dp, if (granted) EmeraldPulse.copy(alpha = 0.35f) else HairlineBorder)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (granted) EmeraldPulse else ElectricCyan,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = IceWhite
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = CoolSlate
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (granted) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Granted",
                    tint = EmeraldPulse,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianBg
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag(testTag)
                ) {
                    Text(buttonLabel, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun DeviceFactRow(label: String, value: String, positive: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = CoolSlate)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (positive) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = if (positive) EmeraldPulse else CoralAlert,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                color = if (positive) EmeraldPulse else CoralAlert
            )
        }
    }
}

@Composable
private fun CapabilityTierCard(tier: CapabilityTier) {
    val (label, color, bg) = when (tier.status) {
        SupportStatus.SUPPORTED -> Triple("IMPLEMENTED", EmeraldPulse, EmeraldMuted)
        SupportStatus.RESTRICTED -> Triple("OS RESTRICTED", CoralAlert, CoralMuted)
        SupportStatus.EXTERNAL_ONLY -> Triple("REMOTE HOST ONLY", SignalAmber, AmberMuted)
        SupportStatus.LIMITED -> Triple("LIMITED", CoolSlate, SteelSurface)
    }

    HudCard(
        containerColor = CarbonSurface,
        borderColor = color.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TIER ${tier.tierNumber}",
                style = MaterialTheme.typography.labelSmall,
                color = color
            )
            StatusPill(label = label, dotColor = color, backgroundColor = bg)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = tier.title,
            style = MaterialTheme.typography.titleMedium,
            color = IceWhite
        )
        Text(
            text = tier.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFB8C4D4)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = tier.technicalDetail,
            style = MaterialTheme.typography.bodySmall,
            color = CoolSlate
        )
    }
}
