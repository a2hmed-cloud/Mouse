package com.example.airfinger.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.DisplayMetrics
import android.util.Size
import android.view.WindowManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.example.MainActivity
import com.example.R
import com.example.airfinger.core.AirMouseEngine
import com.example.airfinger.data.AirFingerRuntimeState
import com.example.airfinger.data.SettingsRepository
import com.example.airfinger.model.GestureEvent
import com.example.airfinger.model.HandLandmarksFrame
import com.example.airfinger.model.TrackingState
import com.example.airfinger.vision.CameraXAnalyzer
import com.example.airfinger.vision.HandTrackerEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Foreground Service (`foregroundServiceType="camera"`) running:
 * - On-device CameraX front camera analysis
 * - Google MediaPipe Hand Landmarker (21 landmarks, zero cloud uploads)
 * - AirMouseEngine (One-Euro filtering, dual click, double click, pinch scroll)
 * - Dynamic Island FloatingIslandOverlay + Touch-passthrough FloatingCursorOverlay
 * - Gesture routing to AirFingerAccessibilityService when enabled
 */
class AirFingerForegroundService : Service(), LifecycleOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var settingsRepository: SettingsRepository

    private var cameraProvider: ProcessCameraProvider? = null
    private var handTracker: HandTrackerEngine? = null
    private var analyzer: CameraXAnalyzer? = null
    private val airMouseEngine = AirMouseEngine()

    private var islandOverlay: FloatingIslandOverlay? = null
    private var cursorOverlay: FloatingCursorOverlay? = null

    private var isPaused = false
    private var isHandDetected = false
    private var lastFrameTimestampMs = 0L
    private var smoothedFps = 0f
    private var latestMiniBitmap: Bitmap? = null

    private var screenWidth = 1080
    private var screenHeight = 2400

    override fun onCreate() {
        super.onCreate()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        cameraExecutor = Executors.newSingleThreadExecutor()
        settingsRepository = SettingsRepository(applicationContext)
        readScreenBounds()
        createNotificationChannel()

        serviceScope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                AirFingerRuntimeState.updateSettings(settings)
                islandOverlay?.applyAppearance(
                    scale = settings.islandScale,
                    opacity = settings.islandOpacity,
                    showSkeletonInIsland = settings.showSkeletonInIsland
                )
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTrackingAndSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                togglePause()
                return START_STICKY
            }
            ACTION_RECALIBRATE -> {
                AirFingerRuntimeState.requestRecalibrate()
                return START_STICKY
            }
            else -> startTracking()
        }
        return START_STICKY
    }

    private fun startTracking() {
        isPaused = false
        val notification = buildNotification(isPaused = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        airMouseEngine.stateMachine.updateScreenSize(screenWidth, screenHeight)
        airMouseEngine.reset()

        AirFingerRuntimeState.updateTelemetry {
            it.copy(
                isServiceRunning = true,
                isPaused = false,
                trackingState = TrackingState.SEARCHING,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                errorMessage = null
            )
        }
        AirFingerRuntimeState.log("Service", "AIRFINGER tracking started (on-device)")

        setupOverlays()
        setupHandTrackerAndCamera()
    }

    private fun setupOverlays() {
        val currentSettings = AirFingerRuntimeState.settings.value

        if (cursorOverlay == null) {
            cursorOverlay = FloatingCursorOverlay(this)
        }
        cursorOverlay?.show()

        if (islandOverlay == null) {
            islandOverlay = FloatingIslandOverlay(
                context = this,
                onPauseToggle = { togglePause() },
                onCloseClicked = { stopTrackingAndSelf() },
                onPositionChanged = { x, y ->
                    serviceScope.launch(Dispatchers.IO) {
                        settingsRepository.saveIslandPosition(x, y)
                    }
                }
            )
        }
        islandOverlay?.show(
            initialX = currentSettings.lastIslandX,
            initialY = currentSettings.lastIslandY,
            scale = currentSettings.islandScale,
            opacity = currentSettings.islandOpacity,
            showSkeletonInIsland = currentSettings.showSkeletonInIsland
        )
    }

    private fun setupHandTrackerAndCamera() {
        if (handTracker == null) {
            handTracker = HandTrackerEngine(
                context = applicationContext,
                onResult = { frame -> handleLandmarksFrame(frame) },
                onError = { err ->
                    AirFingerRuntimeState.updateTelemetry {
                        it.copy(trackingState = TrackingState.ERROR, errorMessage = err, modelReady = false)
                    }
                }
            )
        }

        cameraExecutor.execute {
            val ok = handTracker?.initialize() == true
            if (ok) {
                ContextCompat.getMainExecutor(this).execute { bindCameraX() }
            }
        }
    }

    private fun bindCameraX() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider

                val resolutionSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(480, 360),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val imageAnalyzer = CameraXAnalyzer(
                    isPausedProvider = { isPaused },
                    isBatterySaverProvider = { AirFingerRuntimeState.settings.value.batterySaverThrottling },
                    isHandCurrentlyDetectedProvider = { isHandDetected },
                    emitThumbnail = true
                ) { analysisBitmap, thumbnail, luminance ->
                    latestMiniBitmap = thumbnail
                    AirFingerRuntimeState.publishPreviewBitmap(thumbnail)
                    handTracker?.detectAsync(
                        bitmap = analysisBitmap,
                        luminance = luminance,
                        isFrontMirrored = false // Already mirrored by CameraXAnalyzer Matrix
                    )
                }
                analyzer = imageAnalyzer

                val analysisUseCase = ImageAnalysis.Builder()
                    .setResolutionSelector(resolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                    .also { it.setAnalyzer(cameraExecutor, imageAnalyzer) }

                val cameraSelector = CameraSelector.Builder()
                    .requireLensFacing(CameraSelector.LENS_FACING_FRONT)
                    .build()

                provider.unbindAll()
                provider.bindToLifecycle(this, cameraSelector, analysisUseCase)
                AirFingerRuntimeState.log("CameraX", "Front camera bound (RGBA_8888, KEEP_ONLY_LATEST)")
            } catch (e: Exception) {
                val msg = "Front camera error: ${e.message}"
                AirFingerRuntimeState.log("CameraX", msg, isError = true)
                AirFingerRuntimeState.updateTelemetry {
                    it.copy(trackingState = TrackingState.ERROR, errorMessage = msg)
                }
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun handleLandmarksFrame(frame: HandLandmarksFrame?) {
        if (isPaused) return

        val now = SystemClock.uptimeMillis()
        if (lastFrameTimestampMs > 0L) {
            val dt = (now - lastFrameTimestampMs).coerceAtLeast(1L)
            val instFps = 1000f / dt
            smoothedFps = if (smoothedFps == 0f) instFps else (smoothedFps * 0.8f + instFps * 0.2f)
        }
        lastFrameTimestampMs = now

        isHandDetected = frame != null

        if (AirFingerRuntimeState.consumeRecalibrateRequest()) {
            airMouseEngine.recalibrate(frame?.indexTip)
            if (AirFingerRuntimeState.settings.value.hapticFeedbackEnabled) {
                triggerLightHaptic()
            }
        }

        val currentSettings = AirFingerRuntimeState.settings.value
        val events = airMouseEngine.onFrame(frame, currentSettings)
        val output = airMouseEngine.lastOutput ?: return
        val accessibility = AirFingerAccessibilityService.getInstance()

        var gestureLabel = AirFingerRuntimeState.telemetry.value.lastGestureLabel
        var gestureTs = AirFingerRuntimeState.telemetry.value.lastGestureTimestampMs

        for (event in events) {
            AirFingerRuntimeState.emitGestureEvent(event)
            when (event) {
                is GestureEvent.MoveCursor -> {
                    // Handled via cursorOverlay update below
                }
                is GestureEvent.SingleClick -> {
                    gestureLabel = "Single Click"
                    gestureTs = System.currentTimeMillis()
                    accessibility?.dispatchSingleClick(event.screenX, event.screenY)
                    serviceScope.launch { cursorOverlay?.triggerClickFx(isDouble = false) }
                    if (currentSettings.hapticFeedbackEnabled) triggerLightHaptic()
                    AirFingerRuntimeState.log("Gesture", "Single Click @ (${event.screenX.toInt()}, ${event.screenY.toInt()})")
                }
                is GestureEvent.DoubleClick -> {
                    gestureLabel = "Double Click"
                    gestureTs = System.currentTimeMillis()
                    accessibility?.dispatchDoubleClick(event.screenX, event.screenY)
                    serviceScope.launch { cursorOverlay?.triggerClickFx(isDouble = true) }
                    if (currentSettings.hapticFeedbackEnabled) triggerLightHaptic()
                    AirFingerRuntimeState.log("Gesture", "Double Click @ (${event.screenX.toInt()}, ${event.screenY.toInt()})")
                }
                is GestureEvent.Scroll -> {
                    val dirUp = event.distancePx < 0f
                    gestureLabel = if (dirUp) "Scroll Up" else "Scroll Down"
                    gestureTs = System.currentTimeMillis()
                    accessibility?.dispatchScroll(
                        x = event.screenX,
                        y = event.screenY,
                        distancePx = event.distancePx,
                        screenHeight = screenHeight
                    )
                    serviceScope.launch { cursorOverlay?.triggerScrollFx(directionUp = dirUp) }
                }
                is GestureEvent.AnchorCalibrated -> {
                    gestureLabel = "Anchor Calibrated"
                    gestureTs = System.currentTimeMillis()
                }
            }
        }

        val (anchorX, anchorY) = airMouseEngine.stateMachine.getAnchor()
        val landmarks = frame?.landmarks ?: emptyList()

        AirFingerRuntimeState.updateTelemetry {
            it.copy(
                trackingState = output.trackingState,
                cursorX = output.cursorX,
                cursorY = output.cursorY,
                normalizedIndexX = output.normalizedIndexX,
                normalizedIndexY = output.normalizedIndexY,
                pinchDistance = output.pinchDistance,
                fps = smoothedFps,
                inferenceLatencyMs = frame?.inferenceLatencyMs ?: it.inferenceLatencyMs,
                luminance = frame?.luminance ?: it.luminance,
                lastGestureLabel = gestureLabel,
                lastGestureTimestampMs = gestureTs,
                latestLandmarks = landmarks,
                anchorX = anchorX,
                anchorY = anchorY
            )
        }

        serviceScope.launch {
            cursorOverlay?.updateCursor(
                x = output.cursorX,
                y = output.cursorY,
                state = output.trackingState,
                showTrail = currentSettings.showCursorTrail
            )
            islandOverlay?.updateFrame(
                bitmap = latestMiniBitmap,
                landmarks = landmarks,
                state = output.trackingState,
                isPaused = isPaused
            )
        }
    }

    private fun togglePause() {
        isPaused = !isPaused
        val state = if (isPaused) TrackingState.PAUSED else TrackingState.SEARCHING
        AirFingerRuntimeState.updateTelemetry {
            it.copy(isPaused = isPaused, trackingState = state)
        }
        islandOverlay?.updateFrame(
            bitmap = latestMiniBitmap,
            landmarks = emptyList(),
            state = state,
            isPaused = isPaused
        )
        cursorOverlay?.updateCursor(
            x = AirFingerRuntimeState.telemetry.value.cursorX,
            y = AirFingerRuntimeState.telemetry.value.cursorY,
            state = state,
            showTrail = false
        )
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification(isPaused))
        AirFingerRuntimeState.log("Service", if (isPaused) "Tracking paused" else "Tracking resumed")
    }

    private fun stopTrackingAndSelf() {
        runCatching { cameraProvider?.unbindAll() }
        analyzer?.release()
        handTracker?.close()
        islandOverlay?.hide()
        cursorOverlay?.hide()
        AirFingerRuntimeState.publishPreviewBitmap(null)
        AirFingerRuntimeState.updateTelemetry {
            it.copy(
                isServiceRunning = false,
                isPaused = false,
                trackingState = TrackingState.IDLE,
                fps = 0f,
                latestLandmarks = emptyList()
            )
        }
        AirFingerRuntimeState.log("Service", "AIRFINGER stopped cleanly")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun readScreenBounds() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            screenWidth = bounds.width().coerceAtLeast(320)
            screenHeight = bounds.height().coerceAtLeast(480)
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            screenWidth = dm.widthPixels.coerceAtLeast(320)
            screenHeight = dm.heightPixels.coerceAtLeast(480)
        }
    }

    private fun triggerLightHaptic() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(22L, 90))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(22L)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(isPaused: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AirFingerForegroundService::class.java).setAction(ACTION_TOGGLE_PAUSE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, AirFingerForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(
                getString(if (isPaused) R.string.notification_title_paused else R.string.notification_title_active)
            )
            .setContentText(
                getString(if (isPaused) R.string.notification_text_paused else R.string.notification_text_active)
            )
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(
                if (isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                getString(if (isPaused) R.string.action_resume else R.string.action_pause),
                toggleIntent
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.action_stop),
                stopIntent
            )
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        runCatching { cameraProvider?.unbindAll() }
        analyzer?.release()
        handTracker?.close()
        islandOverlay?.hide()
        cursorOverlay?.hide()
        cameraExecutor.shutdown()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "airfinger_tracking_channel"
        const val NOTIFICATION_ID = 4107
        const val ACTION_START = "com.example.airfinger.ACTION_START"
        const val ACTION_STOP = "com.example.airfinger.ACTION_STOP"
        const val ACTION_TOGGLE_PAUSE = "com.example.airfinger.ACTION_TOGGLE_PAUSE"
        const val ACTION_RECALIBRATE = "com.example.airfinger.ACTION_RECALIBRATE"

        fun start(context: Context) {
            val intent = Intent(context, AirFingerForegroundService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, AirFingerForegroundService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }

        fun togglePause(context: Context) {
            val intent = Intent(context, AirFingerForegroundService::class.java).setAction(ACTION_TOGGLE_PAUSE)
            context.startService(intent)
        }
    }
}
