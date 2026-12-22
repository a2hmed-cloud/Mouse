package com.example.airfinger.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.airfinger.model.AirFingerSettings
import com.example.airfinger.model.ClickMode
import com.example.airfinger.model.Handedness
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.airFingerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "airfinger_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val MOUSE_SENSITIVITY = floatPreferencesKey("mouse_sensitivity")
        val SMOOTHING_LEVEL = floatPreferencesKey("smoothing_level")
        val DEAD_ZONE_RADIUS = floatPreferencesKey("dead_zone_radius")
        val CLICK_MODE = stringPreferencesKey("click_mode")
        val CLICK_SENSITIVITY = floatPreferencesKey("click_sensitivity")
        val DOUBLE_CLICK_WINDOW_MS = longPreferencesKey("double_click_window_ms")
        val CLICK_COOLDOWN_MS = longPreferencesKey("click_cooldown_ms")
        val SCROLL_SENSITIVITY = floatPreferencesKey("scroll_sensitivity")
        val SCROLL_SPEED_PX = floatPreferencesKey("scroll_speed_px")
        val PINCH_ENTER_THRESHOLD = floatPreferencesKey("pinch_enter_threshold")
        val PINCH_EXIT_THRESHOLD = floatPreferencesKey("pinch_exit_threshold")
        val HANDEDNESS = stringPreferencesKey("handedness")
        val ISLAND_SCALE = floatPreferencesKey("island_scale")
        val ISLAND_OPACITY = floatPreferencesKey("island_opacity")
        val SHOW_SKELETON_ISLAND = booleanPreferencesKey("show_skeleton_island")
        val BATTERY_SAVER_THROTTLE = booleanPreferencesKey("battery_saver_throttle")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val SHOW_CURSOR_TRAIL = booleanPreferencesKey("show_cursor_trail")
        val ANCHOR_X = floatPreferencesKey("anchor_x")
        val ANCHOR_Y = floatPreferencesKey("anchor_y")
        val LAST_ISLAND_X = intPreferencesKey("last_island_x")
        val LAST_ISLAND_Y = intPreferencesKey("last_island_y")
    }

    val settingsFlow: Flow<AirFingerSettings> = context.airFingerDataStore.data.map { prefs ->
        val default = AirFingerSettings()
        val clickMode = runCatching {
            ClickMode.valueOf(prefs[Keys.CLICK_MODE] ?: default.clickMode.name)
        }.getOrDefault(default.clickMode)
        val handedness = runCatching {
            Handedness.valueOf(prefs[Keys.HANDEDNESS] ?: default.handedness.name)
        }.getOrDefault(default.handedness)

        AirFingerSettings(
            mouseSensitivity = prefs[Keys.MOUSE_SENSITIVITY] ?: default.mouseSensitivity,
            smoothingLevel = prefs[Keys.SMOOTHING_LEVEL] ?: default.smoothingLevel,
            deadZoneRadius = prefs[Keys.DEAD_ZONE_RADIUS] ?: default.deadZoneRadius,
            clickMode = clickMode,
            clickSensitivity = prefs[Keys.CLICK_SENSITIVITY] ?: default.clickSensitivity,
            doubleClickWindowMs = prefs[Keys.DOUBLE_CLICK_WINDOW_MS] ?: default.doubleClickWindowMs,
            clickCooldownMs = prefs[Keys.CLICK_COOLDOWN_MS] ?: default.clickCooldownMs,
            scrollSensitivity = prefs[Keys.SCROLL_SENSITIVITY] ?: default.scrollSensitivity,
            scrollSpeedPx = prefs[Keys.SCROLL_SPEED_PX] ?: default.scrollSpeedPx,
            pinchEnterThreshold = prefs[Keys.PINCH_ENTER_THRESHOLD] ?: default.pinchEnterThreshold,
            pinchExitThreshold = prefs[Keys.PINCH_EXIT_THRESHOLD] ?: default.pinchExitThreshold,
            handedness = handedness,
            islandScale = prefs[Keys.ISLAND_SCALE] ?: default.islandScale,
            islandOpacity = prefs[Keys.ISLAND_OPACITY] ?: default.islandOpacity,
            showSkeletonInIsland = prefs[Keys.SHOW_SKELETON_ISLAND] ?: default.showSkeletonInIsland,
            batterySaverThrottling = prefs[Keys.BATTERY_SAVER_THROTTLE] ?: default.batterySaverThrottling,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: default.hapticFeedbackEnabled,
            showCursorTrail = prefs[Keys.SHOW_CURSOR_TRAIL] ?: default.showCursorTrail,
            anchorX = prefs[Keys.ANCHOR_X] ?: default.anchorX,
            anchorY = prefs[Keys.ANCHOR_Y] ?: default.anchorY,
            lastIslandX = prefs[Keys.LAST_ISLAND_X] ?: default.lastIslandX,
            lastIslandY = prefs[Keys.LAST_ISLAND_Y] ?: default.lastIslandY
        )
    }

    suspend fun update(transform: (AirFingerSettings) -> AirFingerSettings) {
        context.airFingerDataStore.edit { prefs ->
            val current = AirFingerSettings(
                mouseSensitivity = prefs[Keys.MOUSE_SENSITIVITY] ?: AirFingerSettings().mouseSensitivity,
                smoothingLevel = prefs[Keys.SMOOTHING_LEVEL] ?: AirFingerSettings().smoothingLevel,
                deadZoneRadius = prefs[Keys.DEAD_ZONE_RADIUS] ?: AirFingerSettings().deadZoneRadius,
                clickMode = runCatching {
                    ClickMode.valueOf(prefs[Keys.CLICK_MODE] ?: ClickMode.QUICK_PINCH.name)
                }.getOrDefault(ClickMode.QUICK_PINCH),
                clickSensitivity = prefs[Keys.CLICK_SENSITIVITY] ?: AirFingerSettings().clickSensitivity,
                doubleClickWindowMs = prefs[Keys.DOUBLE_CLICK_WINDOW_MS] ?: AirFingerSettings().doubleClickWindowMs,
                clickCooldownMs = prefs[Keys.CLICK_COOLDOWN_MS] ?: AirFingerSettings().clickCooldownMs,
                scrollSensitivity = prefs[Keys.SCROLL_SENSITIVITY] ?: AirFingerSettings().scrollSensitivity,
                scrollSpeedPx = prefs[Keys.SCROLL_SPEED_PX] ?: AirFingerSettings().scrollSpeedPx,
                pinchEnterThreshold = prefs[Keys.PINCH_ENTER_THRESHOLD] ?: AirFingerSettings().pinchEnterThreshold,
                pinchExitThreshold = prefs[Keys.PINCH_EXIT_THRESHOLD] ?: AirFingerSettings().pinchExitThreshold,
                handedness = runCatching {
                    Handedness.valueOf(prefs[Keys.HANDEDNESS] ?: Handedness.RIGHT.name)
                }.getOrDefault(Handedness.RIGHT),
                islandScale = prefs[Keys.ISLAND_SCALE] ?: AirFingerSettings().islandScale,
                islandOpacity = prefs[Keys.ISLAND_OPACITY] ?: AirFingerSettings().islandOpacity,
                showSkeletonInIsland = prefs[Keys.SHOW_SKELETON_ISLAND] ?: true,
                batterySaverThrottling = prefs[Keys.BATTERY_SAVER_THROTTLE] ?: true,
                hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
                showCursorTrail = prefs[Keys.SHOW_CURSOR_TRAIL] ?: true,
                anchorX = prefs[Keys.ANCHOR_X] ?: 0.5f,
                anchorY = prefs[Keys.ANCHOR_Y] ?: 0.5f,
                lastIslandX = prefs[Keys.LAST_ISLAND_X] ?: 24,
                lastIslandY = prefs[Keys.LAST_ISLAND_Y] ?: 180
            )
            val next = transform(current)
            prefs[Keys.MOUSE_SENSITIVITY] = next.mouseSensitivity
            prefs[Keys.SMOOTHING_LEVEL] = next.smoothingLevel
            prefs[Keys.DEAD_ZONE_RADIUS] = next.deadZoneRadius
            prefs[Keys.CLICK_MODE] = next.clickMode.name
            prefs[Keys.CLICK_SENSITIVITY] = next.clickSensitivity
            prefs[Keys.DOUBLE_CLICK_WINDOW_MS] = next.doubleClickWindowMs
            prefs[Keys.CLICK_COOLDOWN_MS] = next.clickCooldownMs
            prefs[Keys.SCROLL_SENSITIVITY] = next.scrollSensitivity
            prefs[Keys.SCROLL_SPEED_PX] = next.scrollSpeedPx
            prefs[Keys.PINCH_ENTER_THRESHOLD] = next.pinchEnterThreshold
            prefs[Keys.PINCH_EXIT_THRESHOLD] = next.pinchExitThreshold
            prefs[Keys.HANDEDNESS] = next.handedness.name
            prefs[Keys.ISLAND_SCALE] = next.islandScale
            prefs[Keys.ISLAND_OPACITY] = next.islandOpacity
            prefs[Keys.SHOW_SKELETON_ISLAND] = next.showSkeletonInIsland
            prefs[Keys.BATTERY_SAVER_THROTTLE] = next.batterySaverThrottling
            prefs[Keys.HAPTIC_FEEDBACK] = next.hapticFeedbackEnabled
            prefs[Keys.SHOW_CURSOR_TRAIL] = next.showCursorTrail
            prefs[Keys.ANCHOR_X] = next.anchorX
            prefs[Keys.ANCHOR_Y] = next.anchorY
            prefs[Keys.LAST_ISLAND_X] = next.lastIslandX
            prefs[Keys.LAST_ISLAND_Y] = next.lastIslandY
        }
    }

    suspend fun saveIslandPosition(x: Int, y: Int) {
        context.airFingerDataStore.edit { prefs ->
            prefs[Keys.LAST_ISLAND_X] = x
            prefs[Keys.LAST_ISLAND_Y] = y
        }
    }

    suspend fun resetDefaults() {
        context.airFingerDataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
