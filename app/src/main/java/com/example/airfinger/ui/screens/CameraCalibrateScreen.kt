package com.example.airfinger.ui.screens

import android.graphics.Bitmap
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.airfinger.core.AirMouseEngine
import com.example.airfinger.data.AirFingerRuntimeState
import com.example.airfinger.model.AirFingerSettings
import com.example.airfinger.model.DeviceCapabilities
import com.example.airfinger.model.GestureEvent
import com.example.airfinger.model.Handedness
import com.example.airfinger.model.LandmarkPoint
import com.example.airfinger.model.TrackingState
import com.example.airfinger.model.TrackingTelemetry
import com.example.airfinger.ui.PracticeBoardState
import com.example.airfinger.ui.components.HandSkeletonOverlay
import com.example.airfinger.ui.components.HudCard
import com.example.airfinger.ui.components.StatusPill
import com.example.airfinger.ui.components.trackingStateColor
import com.example.airfinger.vision.CameraXAnalyzer
import com.example.airfinger.vision.HandTrackerEngine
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
import java.util.concurrent.Executors
import kotlin.math.roundToInt

@Composable
fun CameraCalibrateScreen(
    settings: AirFingerSettings,
    telemetry: TrackingTelemetry,
    servicePreviewBitmap: Bitmap?,
    capabilities: DeviceCapabilities,
    practiceState: PracticeBoardState,
    onRequestCameraPermission: () -> Unit,
    onHandednessChange: (Handedness) -> Unit,
    onRecalibrateClick: () -> Unit,
    onManualSingleTap: () -> Unit,
    onManualDoubleTap: () -> Unit,
    onResetPractice: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Local preview state when Foreground Service is NOT holding the camera
    var localBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var localLandmarks by remember { mutableStateOf<List<LandmarkPoint>>(emptyList()) }
    var localState by remember { mutableStateOf(TrackingState.IDLE) }
    var localLuminance by remember { mutableFloatStateOf(0f) }
    var localPinch by remember { mutableFloatStateOf(1f) }
    var localAnchor by remember { mutableStateOf(0.5f to 0.5f) }
    val localEngine = remember { AirMouseEngine() }

    val shouldRunLocalCamera = capabilities.hasCameraPermission && !telemetry.isServiceRunning

    DisposableEffect(shouldRunLocalCamera, lifecycleOwner) {
        if (!shouldRunLocalCamera) {
            return@DisposableEffect onDispose {}
        }

        val executor = Executors.newSingleThreadExecutor()
        var cameraProvider: ProcessCameraProvider? = null
        var analyzer: CameraXAnalyzer? = null

        val tracker = HandTrackerEngine(
            context = context.applicationContext,
            onResult = { frame ->
                if (AirFingerRuntimeState.consumeRecalibrateRequest()) {
                    localEngine.recalibrate(frame?.indexTip)
                }
                val events = localEngine.onFrame(frame, AirFingerRuntimeState.settings.value)
                val out = localEngine.lastOutput
                localLandmarks = frame?.landmarks ?: emptyList()
                localState = out?.trackingState ?: TrackingState.SEARCHING
                localLuminance = frame?.luminance ?: localLuminance
                localPinch = out?.pinchDistance ?: 1f
                localAnchor = localEngine.stateMachine.getAnchor()

                for (ev in events) {
                    if (ev !is GestureEvent.MoveCursor) {
                        AirFingerRuntimeState.emitGestureEvent(ev)
                    }
                }
            },
            onError = { _ ->
                localState = TrackingState.ERROR
            }
        )

        executor.execute {
            val initialized = tracker.initialize()
            if (!initialized) return@execute

            ContextCompat.getMainExecutor(context).execute {
                val future = ProcessCameraProvider.getInstance(context)
                future.addListener({
                    runCatching {
                        val provider = future.get()
                        cameraProvider = provider

                        val resSelector = ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    Size(480, 360),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                )
                            )
                            .build()

                        val a = CameraXAnalyzer(
                            isPausedProvider = { false },
                            isBatterySaverProvider = { false },
                            isHandCurrentlyDetectedProvider = { localLandmarks.isNotEmpty() },
                            emitThumbnail = true
                        ) { analysisBmp, thumbBmp, lum ->
                            localBitmap = thumbBmp ?: analysisBmp
                            localLuminance = lum
                            tracker.detectAsync(analysisBmp, lum, isFrontMirrored = false)
                        }
                        analyzer = a

                        val useCase = ImageAnalysis.Builder()
                            .setResolutionSelector(resSelector)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                            .build()
                            .also { it.setAnalyzer(executor, a) }

                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.Builder()
                                .requireLensFacing(CameraSelector.LENS_FACING_FRONT)
                                .build(),
                            useCase
                        )
                        localState = TrackingState.SEARCHING
                    }.onFailure {
                        localState = TrackingState.ERROR
                    }
                }, ContextCompat.getMainExecutor(context))
            }
        }

        onDispose {
            runCatching { cameraProvider?.unbindAll() }
            analyzer?.release()
            tracker.close()
            executor.shutdown()
        }
    }

    LaunchedEffect(Unit) {
        if (telemetry.isServiceRunning) {
            localBitmap = null
        }
    }

    val activeBitmap = if (telemetry.isServiceRunning) servicePreviewBitmap else localBitmap
    val activeLandmarks = if (telemetry.isServiceRunning) telemetry.latestLandmarks else localLandmarks
    val activeState = if (telemetry.isServiceRunning) telemetry.trackingState else localState
    val activeLuminance = if (telemetry.isServiceRunning) telemetry.luminance else localLuminance
    val activePinch = if (telemetry.isServiceRunning) telemetry.pinchDistance else localPinch
    val activeAnchorX = if (telemetry.isServiceRunning) telemetry.anchorX else localAnchor.first
    val activeAnchorY = if (telemetry.isServiceRunning) telemetry.anchorY else localAnchor.second

    val (dotColor, bgColor) = trackingStateColor(activeState)
    val lightingRatio = (activeLuminance / 200f).coerceIn(0f, 1f)
    val lightingLabel = when {
        activeLuminance <= 0f -> "Measuring…"
        activeLuminance < 38f -> "Too Dim — Add Light"
        activeLuminance < 85f -> "Fair Lighting"
        else -> "Optimal Lighting"
    }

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
                Column {
                    Text(
                        text = "Camera & Calibration",
                        style = MaterialTheme.typography.headlineMedium,
                        color = IceWhite
                    )
                    Text(
                        text = if (telemetry.isServiceRunning) {
                            "Streaming from active Air Mouse service"
                        } else {
                            "On-device MediaPipe 21-landmark preview"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = CoolSlate
                    )
                }
                StatusPill(label = activeState.label, dotColor = dotColor, backgroundColor = bgColor)
            }
        }

        // Live Front Camera Preview + Skeleton HUD
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f),
                shape = RoundedCornerShape(24.dp),
                color = CarbonSurface,
                border = BorderStroke(1.dp, if (activeLandmarks.isNotEmpty()) ElectricCyan.copy(alpha = 0.55f) else HairlineBorder)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!capabilities.hasCameraPermission) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VideocamOff,
                                contentDescription = null,
                                tint = CoralAlert,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Front camera access required",
                                style = MaterialTheme.typography.titleMedium,
                                color = IceWhite
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Frames stay 100% on-device. Nothing is recorded or uploaded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CoolSlate
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = onRequestCameraPermission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = ObsidianBg
                                ),
                                modifier = Modifier.testTag("camera_preview_grant_button")
                            ) {
                                Text("Grant Camera Permission")
                            }
                        }
                    } else {
                        if (activeBitmap != null && !activeBitmap.isRecycled) {
                            Image(
                                bitmap = activeBitmap.asImageBitmap(),
                                contentDescription = "Live front camera hand tracking preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(ObsidianBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Initializing local front camera…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CoolSlate
                                )
                            }
                        }

                        HandSkeletonOverlay(
                            landmarks = activeLandmarks,
                            anchorX = activeAnchorX,
                            anchorY = activeAnchorY,
                            trackingState = activeState
                        )

                        // Bottom legend pill inside preview
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianBg.copy(alpha = 0.78f))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "INDEX TIP #8",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                            Text(
                                text = "PINCH: ${String.format("%.2f", activePinch)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalAmber
                            )
                        }
                    }
                }
            }
        }

        // Calibration Controls: Anchor Reset + Handedness + Lighting Meter
        item {
            HudCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Hand & Anchor Calibration",
                        style = MaterialTheme.typography.titleMedium,
                        color = IceWhite
                    )
                    Icon(
                        imageVector = Icons.Filled.PanTool,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Handedness.entries.forEach { hand ->
                        FilterChip(
                            selected = settings.handedness == hand,
                            onClick = { onHandednessChange(hand) },
                            label = { Text(hand.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanMuted,
                                selectedLabelColor = ElectricCyan,
                                containerColor = SteelSurface,
                                labelColor = CoolSlate
                            ),
                            modifier = Modifier.testTag("handedness_${hand.name.lowercase()}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onRecalibrateClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("calibrate_anchor_reset_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianBg
                    )
                ) {
                    Icon(imageVector = Icons.Filled.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reset / Set Neutral Anchor", style = MaterialTheme.typography.labelLarge)
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Lighting quality indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.LightMode,
                            contentDescription = null,
                            tint = if (activeLuminance in 1f..38f) CoralAlert else SignalAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = lightingLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = IceWhite
                        )
                    }
                    Text(
                        text = "${activeLuminance.roundToInt()} / 255",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoolSlate
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { lightingRatio },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = when {
                        activeLuminance in 1f..38f -> CoralAlert
                        activeLuminance < 85f -> SignalAmber
                        else -> EmeraldPulse
                    },
                    trackColor = SteelSurface
                )
            }
        }

        // Interactive Practice Board (test Single Click, Double Click, Scroll safely)
        item {
            HudCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.TouchApp,
                            contentDescription = null,
                            tint = EmeraldPulse,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Gesture Practice Board",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite
                        )
                    }
                    OutlinedButton(
                        onClick = onResetPractice,
                        border = BorderStroke(1.dp, HairlineBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Clear", style = MaterialTheme.typography.labelSmall, color = CoolSlate)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = practiceState.lastPracticeEvent,
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PracticeTargetBox(
                        title = "SINGLE CLICK",
                        count = practiceState.singleClickCount,
                        accent = EmeraldPulse,
                        modifier = Modifier
                            .weight(1f)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { onManualSingleTap() },
                                    onDoubleTap = { onManualDoubleTap() }
                                )
                            }
                            .testTag("practice_single_target")
                    )
                    PracticeTargetBox(
                        title = "DOUBLE CLICK",
                        count = practiceState.doubleClickCount,
                        accent = ElectricCyan,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onManualDoubleTap)
                            .testTag("practice_double_target")
                    )
                    PracticeTargetBox(
                        title = "SCROLLS",
                        count = practiceState.scrollEventCount,
                        accent = SignalAmber,
                        subtitle = practiceState.lastScrollDirection,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("practice_scroll_counter")
                    )
                }
            }
        }
    }
}

@Composable
private fun PracticeTargetBox(
    title: String,
    count: Int,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(SteelSurface)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = CoolSlate
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "$count",
            style = MaterialTheme.typography.headlineMedium,
            color = accent
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = IceWhite
            )
        }
    }
}
