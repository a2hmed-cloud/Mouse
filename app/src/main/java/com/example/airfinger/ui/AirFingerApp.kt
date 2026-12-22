package com.example.airfinger.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.airfinger.ui.components.AccessibilityDisclosureDialog
import com.example.airfinger.ui.screens.CameraCalibrateScreen
import com.example.airfinger.ui.screens.DashboardScreen
import com.example.airfinger.ui.screens.PermissionsSystemScreen
import com.example.airfinger.ui.screens.TuningScreen
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.CoolSlate
import com.example.ui.theme.CyanMuted
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import kotlinx.coroutines.launch

enum class AirFingerTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    DASHBOARD("Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    CAMERA("Camera", Icons.Filled.Videocam, Icons.Outlined.Videocam, "nav_camera"),
    TUNING("Tuning", Icons.Filled.Tune, Icons.Outlined.Tune, "nav_tuning"),
    SYSTEM("System", Icons.Filled.Security, Icons.Outlined.Security, "nav_system")
}

@Composable
fun AirFingerApp(
    vm: AirFingerViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by vm.settings.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val capabilities by vm.capabilities.collectAsStateWithLifecycle()
    val miniPreview by vm.miniPreviewFrame.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val accessibilityConnected by vm.accessibilityConnected.collectAsStateWithLifecycle()
    val practiceState by vm.practiceState.collectAsStateWithLifecycle()
    val showDisclosure by vm.showAccessibilityDisclosure.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AirFingerTab.DASHBOARD) }

    // Refresh permissions automatically every time user returns from system settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshCapabilities()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        vm.refreshCapabilities()
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Camera permission granted" else "Camera permission denied"
            )
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        vm.refreshCapabilities()
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Notifications enabled" else "Notifications denied"
            )
        }
    }

    val openOverlaySettings: () -> Unit = {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            context.startActivity(intent)
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("Unable to open Overlay settings") }
        }
    }

    val openAccessibilitySettings: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }.onFailure {
            scope.launch { snackbarHostState.showSnackbar("Unable to open Accessibility settings") }
        }
    }

    val requestNotifications = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.refreshCapabilities()
        }
    }

    if (showDisclosure) {
        AccessibilityDisclosureDialog(
            onConfirmOpenSettings = {
                vm.setShowAccessibilityDisclosure(false)
                openAccessibilitySettings()
            },
            onDismiss = { vm.setShowAccessibilityDisclosure(false) }
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        val useRail = maxWidth >= 600.dp

        val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
            Box(modifier = contentModifier) {
                when (currentTab) {
                    AirFingerTab.DASHBOARD -> DashboardScreen(
                        settings = settings,
                        telemetry = telemetry,
                        capabilities = capabilities,
                        onStartStopClick = {
                            val warning = vm.toggleService()
                            if (warning != null) {
                                scope.launch { snackbarHostState.showSnackbar(warning) }
                                if (!capabilities.hasCameraPermission) {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                } else if (!capabilities.hasOverlayPermission) {
                                    openOverlaySettings()
                                }
                            }
                        },
                        onPauseResumeClick = { vm.togglePause() },
                        onRecalibrateClick = { vm.requestRecalibrate() },
                        onNavigateToCamera = { currentTab = AirFingerTab.CAMERA },
                        onNavigateToTuning = { currentTab = AirFingerTab.TUNING },
                        onNavigateToPermissions = { currentTab = AirFingerTab.SYSTEM }
                    )

                    AirFingerTab.CAMERA -> CameraCalibrateScreen(
                        settings = settings,
                        telemetry = telemetry,
                        servicePreviewBitmap = miniPreview,
                        capabilities = capabilities,
                        practiceState = practiceState,
                        onRequestCameraPermission = {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        onHandednessChange = vm::updateHandedness,
                        onRecalibrateClick = {
                            vm.requestRecalibrate()
                            scope.launch { snackbarHostState.showSnackbar("Anchor calibrated") }
                        },
                        onManualSingleTap = vm::registerManualPracticeSingleClick,
                        onManualDoubleTap = vm::registerManualPracticeDoubleClick,
                        onResetPractice = vm::resetPracticeCounters
                    )

                    AirFingerTab.TUNING -> TuningScreen(
                        settings = settings,
                        onMouseSensitivityChange = vm::updateMouseSensitivity,
                        onSmoothingChange = vm::updateSmoothingLevel,
                        onDeadZoneChange = vm::updateDeadZone,
                        onClickModeChange = vm::updateClickMode,
                        onClickSensitivityChange = vm::updateClickSensitivity,
                        onDoubleClickWindowChange = vm::updateDoubleClickWindow,
                        onClickCooldownChange = vm::updateClickCooldown,
                        onScrollSensitivityChange = vm::updateScrollSensitivity,
                        onScrollSpeedChange = vm::updateScrollSpeed,
                        onPinchEnterChange = vm::updatePinchEnter,
                        onPinchExitChange = vm::updatePinchExit,
                        onIslandScaleChange = vm::updateIslandScale,
                        onIslandOpacityChange = vm::updateIslandOpacity,
                        onShowSkeletonChange = vm::updateShowSkeletonInIsland,
                        onBatterySaverChange = vm::updateBatterySaver,
                        onHapticsChange = vm::updateHaptics,
                        onTrailChange = vm::updateShowTrail,
                        onResetDefaults = {
                            vm.resetSettingsToDefaults()
                            scope.launch { snackbarHostState.showSnackbar("Calibration reset to defaults") }
                        }
                    )

                    AirFingerTab.SYSTEM -> PermissionsSystemScreen(
                        capabilities = capabilities,
                        accessibilityConnected = accessibilityConnected,
                        logs = logs,
                        onRequestCameraPermission = {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        onRequestNotificationPermission = requestNotifications,
                        onOpenOverlaySettings = openOverlaySettings,
                        onOpenAccessibilityDisclosure = { vm.setShowAccessibilityDisclosure(true) },
                        onRefreshStatus = { vm.refreshCapabilities() },
                        onClearLogs = vm::clearLogs
                    )
                }
            }
        }

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = CarbonSurface,
                        tonalElevation = 2.dp
                    ) {
                        AirFingerTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CyanMuted,
                                    unselectedIconColor = CoolSlate,
                                    unselectedTextColor = CoolSlate
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (useRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = CarbonSurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        AirFingerTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CyanMuted,
                                    unselectedIconColor = CoolSlate,
                                    unselectedTextColor = CoolSlate
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                    mainContent(Modifier.weight(1f).fillMaxSize())
                }
            } else {
                mainContent(Modifier.fillMaxSize().padding(innerPadding))
            }
        }
    }
}
