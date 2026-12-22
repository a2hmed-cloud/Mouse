package com.example.airfinger.data

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.airfinger.model.CapabilityTier
import com.example.airfinger.model.DeviceCapabilities
import com.example.airfinger.model.SupportStatus
import com.example.airfinger.service.AirFingerAccessibilityService

/**
 * Inspects actual target device capabilities honestly and differentiates between:
 * 1. True OS hardware mouse pointer (blocked on unprivileged devices)
 * 2. AccessibilityService.dispatchGesture() touch simulation (implemented practical solution)
 * 3. BluetoothHidDevice / privileged shell workarounds (external host only or special privileges)
 */
object CapabilityInspector {

    private const val MODEL_ASSET_PATH = "hand_landmarker.task"

    fun inspect(context: Context): DeviceCapabilities {
        val pm = context.packageManager
        val hasFrontCamera = pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT)
        val hasBluetoothLe = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) &&
            pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)

        val hasCameraPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        val hasNotificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val hasOverlayPermission = Settings.canDrawOverlays(context)
        val hasAccessibility = isAccessibilityServiceEnabled(context)
        val hasModelAsset = hasModelAsset(context)

        val tiers = listOf(
            CapabilityTier(
                tierNumber = 1,
                title = "True OS Hardware Mouse Pointer",
                subtitle = "Native system arrow & hover events (InputManager.injectInputEvent)",
                status = SupportStatus.RESTRICTED,
                normalPermissionsOk = false,
                technicalDetail = "Blocked for standard third-party Android apps. Moving the native system cursor programmatically requires system/signature INJECT_EVENTS permission, root, or privileged shell tokens. AIRFINGER does NOT claim or fake hardware cursor injection."
            ),
            CapabilityTier(
                tierNumber = 2,
                title = "Accessibility Touch Simulation",
                subtitle = "Floating cursor overlay + AccessibilityService.dispatchGesture()",
                status = SupportStatus.SUPPORTED,
                normalPermissionsOk = true,
                technicalDetail = "Practical Play-compliant approach implemented in AIRFINGER. Draws a non-touchable floating pointer overlay and injects serialized single tap, double tap, and vertical scroll swipes. Caveats: cannot interact with FLAG_SECURE screens, sensitive credential dialogs, or native mouse hover tooltips."
            ),
            CapabilityTier(
                tierNumber = 3,
                title = "Bluetooth HID / Privileged Solutions",
                subtitle = "BluetoothHidDevice profile (API 28+) or Shizuku / ADB uinput",
                status = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hasBluetoothLe) {
                    SupportStatus.EXTERNAL_ONLY
                } else {
                    SupportStatus.LIMITED
                },
                normalPermissionsOk = false,
                technicalDetail = "BluetoothHidDevice can ONLY transmit mouse/keyboard HID reports outward to a remote host (PC, Smart TV, or another phone). Android does not loop Bluetooth HID back into the local device's cursor. Local true pointer injection via Shizuku/ADB requires elevated non-standard setup."
            )
        )

        return DeviceCapabilities(
            sdkInt = Build.VERSION.SDK_INT,
            androidRelease = Build.VERSION.RELEASE ?: "Unknown",
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            hasFrontCamera = hasFrontCamera,
            hasBluetoothHidHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hasBluetoothLe,
            hasCameraPermission = hasCameraPermission,
            hasOverlayPermission = hasOverlayPermission,
            hasAccessibilityEnabled = hasAccessibility,
            hasNotificationPermission = hasNotificationPermission,
            hasModelAsset = hasModelAsset,
            tiers = tiers
        )
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expected = ComponentName(context, AirFingerAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        return enabledServices.split(':')
            .mapNotNull { ComponentName.unflattenFromString(it) }
            .any { it.packageName == expected.packageName && it.className == expected.className }
    }

    private fun hasModelAsset(context: Context): Boolean {
        return runCatching {
            context.assets.open(MODEL_ASSET_PATH).use { it.available() > 0 }
        }.getOrDefault(false)
    }
}
