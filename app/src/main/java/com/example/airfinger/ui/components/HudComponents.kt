package com.example.airfinger.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.airfinger.model.LandmarkPoint
import com.example.airfinger.model.TrackingState
import com.example.ui.theme.AmberMuted
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CoolSlate
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.CoralMuted
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.DimSlate
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMuted
import com.example.ui.theme.EmeraldPulse
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IceWhite
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SteelSurface

@Composable
fun HudCard(
    modifier: Modifier = Modifier,
    containerColor: Color = CarbonSurface,
    borderColor: Color = HairlineBorder,
    contentPadding: Int = 16,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding.dp),
            content = content
        )
    }
}

@Composable
fun StatusPill(
    label: String,
    dotColor: Color,
    backgroundColor: Color = SteelSurface,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(backgroundColor)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = IceWhite
        )
    }
}

@Composable
fun trackingStateColor(state: TrackingState): Pair<Color, Color> = when (state) {
    TrackingState.TRACKING -> ElectricCyan to CyanMuted
    TrackingState.PINCH_SCROLL -> SignalAmber to AmberMuted
    TrackingState.LOW_LIGHT -> CoralAlert to CoralMuted
    TrackingState.ERROR -> CoralAlert to CoralMuted
    TrackingState.PAUSED -> CoolSlate to SteelSurface
    TrackingState.SEARCHING -> EmeraldPulse to EmeraldMuted
    TrackingState.IDLE -> DimSlate to SteelSurface
}

@Composable
fun HudSliderRow(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accentColor: Color = ElectricCyan,
    testTag: String? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = IceWhite
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = CoolSlate
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(SteelSurface)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = SteelSurface
            )
        )
    }
}

@Composable
fun HudSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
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
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = ElectricCyan,
                uncheckedThumbColor = CoolSlate,
                uncheckedTrackColor = SteelSurface,
                uncheckedBorderColor = HairlineBorder
            )
        )
    }
}

/**
 * Full 21-landmark hand skeleton Canvas highlighting the Index finger (5-6-7-8),
 * Thumb tip (#4), pinch tether vector, and calibrated neutral anchor crosshair.
 */
@Composable
fun HandSkeletonOverlay(
    landmarks: List<LandmarkPoint>,
    anchorX: Float,
    anchorY: Float,
    trackingState: TrackingState,
    modifier: Modifier = Modifier
) {
    val activeColor = when (trackingState) {
        TrackingState.PINCH_SCROLL -> SignalAmber
        TrackingState.LOW_LIGHT -> CoralAlert
        TrackingState.TRACKING -> ElectricCyan
        else -> CoolSlate
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = "Live hand landmark skeleton overlay" }
    ) {
        val w = size.width
        val h = size.height

        // Draw subtle neutral anchor crosshair
        val ax = anchorX * w
        val ay = anchorY * h
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
        drawLine(
            color = Color.White.copy(alpha = 0.22f),
            start = Offset(ax - 24f, ay),
            end = Offset(ax + 24f, ay),
            strokeWidth = 2f,
            pathEffect = dash
        )
        drawLine(
            color = Color.White.copy(alpha = 0.22f),
            start = Offset(ax, ay - 24f),
            end = Offset(ax, ay + 24f),
            strokeWidth = 2f,
            pathEffect = dash
        )

        if (landmarks.size < 21) return@Canvas

        // Secondary hand connections
        val mutedConnections = listOf(
            0 to 1, 1 to 2, 2 to 3, 3 to 4,
            0 to 5, 5 to 9, 9 to 13, 13 to 17, 0 to 17,
            9 to 10, 10 to 11, 11 to 12,
            13 to 14, 14 to 15, 15 to 16,
            17 to 18, 18 to 19, 19 to 20
        )
        for ((a, b) in mutedConnections) {
            val p1 = landmarks[a]
            val p2 = landmarks[b]
            drawLine(
                color = IceWhite.copy(alpha = 0.35f),
                start = Offset(p1.x * w, p1.y * h),
                end = Offset(p2.x * w, p2.y * h),
                strokeWidth = 3f,
                cap = StrokeCap.Round
            )
        }

        // Secondary joint dots
        landmarks.forEachIndexed { idx, lm ->
            if (idx !in listOf(4, 5, 6, 7, 8)) {
                drawCircle(
                    color = IceWhite.copy(alpha = 0.45f),
                    radius = 4f,
                    center = Offset(lm.x * w, lm.y * h)
                )
            }
        }

        // Emphasized Index Finger bones (5 -> 6 -> 7 -> 8)
        val indexChain = listOf(5, 6, 7, 8)
        for (i in 0 until indexChain.lastIndex) {
            val p1 = landmarks[indexChain[i]]
            val p2 = landmarks[indexChain[i + 1]]
            drawLine(
                color = activeColor,
                start = Offset(p1.x * w, p1.y * h),
                end = Offset(p2.x * w, p2.y * h),
                strokeWidth = 7f,
                cap = StrokeCap.Round
            )
        }

        // Thumb-to-Index pinch vector
        val thumb = landmarks[4]
        val indexTip = landmarks[8]
        drawLine(
            color = SignalAmber.copy(alpha = 0.85f),
            start = Offset(thumb.x * w, thumb.y * h),
            end = Offset(indexTip.x * w, indexTip.y * h),
            strokeWidth = 4f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 6f), 0f)
        )

        // Thumb tip anchor dot
        drawCircle(
            color = SignalAmber.copy(alpha = 0.30f),
            radius = 18f,
            center = Offset(thumb.x * w, thumb.y * h)
        )
        drawCircle(
            color = SignalAmber,
            radius = 8f,
            center = Offset(thumb.x * w, thumb.y * h)
        )

        // Glowing index fingertip tracking reticle
        val tipCenter = Offset(indexTip.x * w, indexTip.y * h)
        drawCircle(
            color = activeColor.copy(alpha = 0.25f),
            radius = 28f,
            center = tipCenter
        )
        drawCircle(
            color = activeColor,
            radius = 12f,
            center = tipCenter
        )
        drawCircle(
            color = Color.White,
            radius = 5.5f,
            center = tipCenter
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = IceWhite
        )
        if (subtitle != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = CoolSlate
            )
        }
    }
}

@Composable
fun AccessibilityDisclosureDialog(
    onConfirmOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        icon = {
            Icon(
                imageVector = Icons.Filled.Security,
                contentDescription = null,
                tint = ElectricCyan
            )
        },
        title = {
            Text(
                text = "Accessibility Gesture Access",
                style = MaterialTheme.typography.titleLarge,
                color = IceWhite
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "AIRFINGER uses Android's AccessibilityService strictly to simulate touch taps, double taps, and vertical scroll swipes based on your finger gestures.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = IceWhite
                )
                Text(
                    text = "• Zero screen content reading (canRetrieveWindowContent = false)\n• Zero camera images leave your device\n• Does NOT claim to create a hardware OS mouse pointer",
                    style = MaterialTheme.typography.bodySmall,
                    color = CoolSlate
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmOpenSettings,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = ObsidianBg
                ),
                modifier = Modifier.testTag("accessibility_disclosure_confirm")
            ) {
                Text("Open Settings")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("accessibility_disclosure_cancel")
            ) {
                Text("Cancel", color = CoolSlate)
            }
        }
    )
}
