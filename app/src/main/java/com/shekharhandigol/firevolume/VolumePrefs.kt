package com.shekharhandigol.firevolume

import android.content.Context
import androidx.core.content.edit

enum class EngineMode(val label: String, val description: String) {
    AUTO(
        label = "Auto (HDMI DSP + System)",
        description = "Uses software DSP gain on fixed-volume HDMI and native volume on Bluetooth"
    ),
    DSP_ONLY(
        label = "Software DSP Only",
        description = "Always attenuates global audio output (session 0) via DynamicsProcessing"
    ),
    SYSTEM_ONLY(
        label = "System Stream Only",
        description = "Adjusts Android STREAM_MUSIC directly via AudioManager"
    )
}

data class VolumeSettings(
    val appEnabled: Boolean = true,
    val autoBypassExternalVolume: Boolean = true,
    val volumePercent: Int = 80,
    val muted: Boolean = false,
    val engineMode: EngineMode = EngineMode.AUTO,
    val interceptVolumeKeys: Boolean = true,
    val alsoMapChannelKeys: Boolean = false,
    val customUpKeyCode: Int = 0,
    val customDownKeyCode: Int = 0,
    val customMuteKeyCode: Int = 0,
    val stepPercent: Int = 5,
    val showHud: Boolean = true
)

class VolumePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("fire_volume_prefs", Context.MODE_PRIVATE)

    fun load(): VolumeSettings {
        val modeName = prefs.getString(KEY_ENGINE_MODE, EngineMode.AUTO.name)
        val engineMode = EngineMode.entries.firstOrNull { it.name == modeName } ?: EngineMode.AUTO
        return VolumeSettings(
            appEnabled = prefs.getBoolean(KEY_APP_ENABLED, true),
            autoBypassExternalVolume = prefs.getBoolean(KEY_AUTO_BYPASS_EXTERNAL, true),
            volumePercent = prefs.getInt(KEY_VOLUME_PERCENT, 80).coerceIn(0, 100),
            muted = prefs.getBoolean(KEY_MUTED, false),
            engineMode = engineMode,
            interceptVolumeKeys = prefs.getBoolean(KEY_INTERCEPT_VOLUME, true),
            alsoMapChannelKeys = prefs.getBoolean(KEY_MAP_CHANNEL, false),
            customUpKeyCode = prefs.getInt(KEY_CUSTOM_UP, 0),
            customDownKeyCode = prefs.getInt(KEY_CUSTOM_DOWN, 0),
            customMuteKeyCode = prefs.getInt(KEY_CUSTOM_MUTE, 0),
            stepPercent = prefs.getInt(KEY_STEP_PERCENT, 5).coerceIn(1, 20),
            showHud = prefs.getBoolean(KEY_SHOW_HUD, true)
        )
    }

    fun save(settings: VolumeSettings) {
        prefs.edit {
            putBoolean(KEY_APP_ENABLED, settings.appEnabled)
            putBoolean(KEY_AUTO_BYPASS_EXTERNAL, settings.autoBypassExternalVolume)
            putInt(KEY_VOLUME_PERCENT, settings.volumePercent.coerceIn(0, 100))
            putBoolean(KEY_MUTED, settings.muted)
            putString(KEY_ENGINE_MODE, settings.engineMode.name)
            putBoolean(KEY_INTERCEPT_VOLUME, settings.interceptVolumeKeys)
            putBoolean(KEY_MAP_CHANNEL, settings.alsoMapChannelKeys)
            putInt(KEY_CUSTOM_UP, settings.customUpKeyCode)
            putInt(KEY_CUSTOM_DOWN, settings.customDownKeyCode)
            putInt(KEY_CUSTOM_MUTE, settings.customMuteKeyCode)
            putInt(KEY_STEP_PERCENT, settings.stepPercent.coerceIn(1, 20))
            putBoolean(KEY_SHOW_HUD, settings.showHud)
        }
    }

    companion object {
        private const val KEY_APP_ENABLED = "app_enabled"
        private const val KEY_AUTO_BYPASS_EXTERNAL = "auto_bypass_external"
        private const val KEY_VOLUME_PERCENT = "volume_percent"
        private const val KEY_MUTED = "muted"
        private const val KEY_ENGINE_MODE = "engine_mode"
        private const val KEY_INTERCEPT_VOLUME = "intercept_volume"
        private const val KEY_MAP_CHANNEL = "map_channel"
        private const val KEY_CUSTOM_UP = "custom_up"
        private const val KEY_CUSTOM_DOWN = "custom_down"
        private const val KEY_CUSTOM_MUTE = "custom_mute"
        private const val KEY_STEP_PERCENT = "step_percent"
        private const val KEY_SHOW_HUD = "show_hud"
    }
}
