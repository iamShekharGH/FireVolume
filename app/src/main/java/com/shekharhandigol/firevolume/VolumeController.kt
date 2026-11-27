package com.shekharhandigol.firevolume

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.DynamicsProcessing
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.log10
import kotlin.math.roundToInt

enum class KeyActionTarget {
    VOLUME_UP,
    VOLUME_DOWN,
    MUTE
}

data class ObservedKeyEvent(
    val keyCode: Int,
    val keyName: String,
    val sourceLabel: String,
    val handledAs: String?,
    val timestampMs: Long
)

data class VolumeUiState(
    val settings: VolumeSettings = VolumeSettings(),
    val serviceConnected: Boolean = false,
    val serviceEnabledInSettings: Boolean = false,
    val readLogsGranted: Boolean = false,
    val writeSecureSettingsGranted: Boolean = false,
    val bypassReason: String? = null,
    val dspAttached: Boolean = false,
    val dspStatus: String = "Not initialized",
    val activeGainDb: Float = 0f,
    val activeBackend: String = "Pending",
    val outputDeviceSummary: String = "Unknown",
    val systemStreamVolume: Int = 0,
    val systemStreamMax: Int = 15,
    val isVolumeFixed: Boolean = false,
    val learningTarget: KeyActionTarget? = null,
    val lastObservedKey: ObservedKeyEvent? = null
) {
    val isEffectivelyActive: Boolean
        get() = settings.appEnabled && bypassReason == null
}

object VolumeController {
    private const val TAG = "FireVolumeController"
    private const val SETTING_DC_VOLUME_CONTROL = "dc_volume_control_enabled"
    private const val SETTING_HDMI_CEC_VOLUME = "hdmi_control_volume_control_enabled"

    private var appContext: Context? = null
    private var prefs: VolumePrefs? = null
    private var audioManager: AudioManager? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var monitorsRegistered = false

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(VolumeUiState())
    val state: StateFlow<VolumeUiState> = _state.asStateFlow()

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            applyCurrentVolume(showUiIfSystemOnly = false)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            applyCurrentVolume(showUiIfSystemOnly = false)
        }
    }

    private val settingsObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            applyCurrentVolume(showUiIfSystemOnly = false)
        }
    }

    @Synchronized
    fun init(context: Context) {
        val ctx = context.applicationContext
        if (appContext == null) {
            appContext = ctx
            prefs = VolumePrefs(ctx)
            audioManager = ctx.getSystemService(AudioManager::class.java)
            val loaded = prefs!!.load()
            _state.update { it.copy(settings = loaded) }
        }
        registerMonitorsIfNeeded(ctx)
        refreshDiagnostics()
        applyCurrentVolume(showUiIfSystemOnly = false)
    }

    private fun registerMonitorsIfNeeded(ctx: Context) {
        if (monitorsRegistered) return
        val am = audioManager ?: return
        runCatching {
            am.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        }.onFailure { err ->
            Log.w(TAG, "Failed to register AudioDeviceCallback", err)
        }
        runCatching {
            ctx.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(SETTING_DC_VOLUME_CONTROL),
                false,
                settingsObserver
            )
            ctx.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(SETTING_HDMI_CEC_VOLUME),
                false,
                settingsObserver
            )
        }.onFailure { err ->
            Log.w(TAG, "Failed to register settings ContentObserver", err)
        }
        monitorsRegistered = true
    }

    @Synchronized
    fun setServiceConnected(connected: Boolean) {
        _state.update { it.copy(serviceConnected = connected) }
        if (connected) {
            applyCurrentVolume(showUiIfSystemOnly = false)
        }
    }

    @Synchronized
    fun releaseDsp() {
        runCatching {
            dynamicsProcessing?.enabled = false
            dynamicsProcessing?.release()
        }
        dynamicsProcessing = null
        _state.update {
            it.copy(
                dspAttached = false,
                dspStatus = "Released"
            )
        }
    }

    @Synchronized
    fun ensureAccessibilityServiceEnabled(context: Context): Boolean {
        val ctx = context.applicationContext
        val hasWriteSecure = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasWriteSecure) return false

        return runCatching {
            val resolver = ctx.contentResolver
            val component = ComponentName(ctx, VolumeAccessibilityService::class.java)
            val fullName = component.flattenToString()
            val shortName = component.flattenToShortString()

            val currentRaw = Settings.Secure.getString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()
            val entries = currentRaw
                .split(':')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toMutableList()

            val alreadyListed = entries.any {
                it.equals(fullName, ignoreCase = true) || it.equals(shortName, ignoreCase = true)
            }
            if (!alreadyListed) {
                entries.add(shortName)
                Settings.Secure.putString(
                    resolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                    entries.joinToString(":")
                )
            }

            val enabledFlag = Settings.Secure.getInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0)
            if (enabledFlag != 1) {
                Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            }
            refreshDiagnostics()
            true
        }.onFailure { err ->
            Log.w(TAG, "Failed to auto-enable AccessibilityService", err)
        }.getOrDefault(false)
    }

    fun refreshDiagnostics() {
        val ctx = appContext ?: return
        val am = audioManager ?: return

        val enabledInSettings = isAccessibilityServiceEnabled(ctx)
        val readLogs = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.READ_LOGS
        ) == PackageManager.PERMISSION_GRANTED
        val writeSecure = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
        val streamVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val streamMax = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val fixed = am.isVolumeFixed
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val outputSummary = if (outputs.isEmpty()) {
            "None"
        } else {
            outputs.map { deviceTypeLabel(it.type) }.distinct().joinToString(", ")
        }

        _state.update {
            it.copy(
                serviceEnabledInSettings = enabledInSettings,
                readLogsGranted = readLogs,
                writeSecureSettingsGranted = writeSecure,
                systemStreamVolume = streamVol,
                systemStreamMax = streamMax,
                isVolumeFixed = fixed,
                outputDeviceSummary = outputSummary
            )
        }
    }

    @Synchronized
    fun isActiveForKeyInterception(): Boolean {
        val ctx = appContext
        val am = audioManager
        if (ctx != null && am != null) {
            val currentReason = computeBypassReason(ctx, am, _state.value.settings)
            if (currentReason != _state.value.bypassReason) {
                applyCurrentVolume(showUiIfSystemOnly = false)
            }
        }
        return _state.value.isEffectivelyActive
    }

    @Synchronized
    fun stepUp(): VolumeSettings = adjustBy(_state.value.settings.stepPercent)

    @Synchronized
    fun stepDown(): VolumeSettings = adjustBy(-_state.value.settings.stepPercent)

    @Synchronized
    fun adjustBy(delta: Int): VolumeSettings {
        val current = _state.value.settings
        val base = if (current.muted && delta > 0) 0 else current.volumePercent
        val nextPercent = (base + delta).coerceIn(0, 100)
        val nextMuted = nextPercent == 0
        val updated = current.copy(volumePercent = nextPercent, muted = nextMuted)
        return updateSettings(updated, applyAudio = true)
    }

    @Synchronized
    fun setVolumePercent(percent: Int): VolumeSettings {
        val nextPercent = percent.coerceIn(0, 100)
        val updated = _state.value.settings.copy(
            volumePercent = nextPercent,
            muted = nextPercent == 0
        )
        return updateSettings(updated, applyAudio = true)
    }

    @Synchronized
    fun toggleMute(): VolumeSettings {
        val current = _state.value.settings
        val updated = if (!current.muted) {
            current.copy(muted = true)
        } else {
            val restored = if (current.volumePercent == 0) 30 else current.volumePercent
            current.copy(muted = false, volumePercent = restored)
        }
        return updateSettings(updated, applyAudio = true)
    }

    @Synchronized
    fun setAppEnabled(enabled: Boolean): VolumeSettings {
        val updated = _state.value.settings.copy(appEnabled = enabled)
        return updateSettings(updated, applyAudio = true)
    }

    @Synchronized
    fun setAutoBypassExternalVolume(enabled: Boolean): VolumeSettings {
        val updated = _state.value.settings.copy(autoBypassExternalVolume = enabled)
        return updateSettings(updated, applyAudio = true)
    }

    @Synchronized
    fun setEngineMode(mode: EngineMode): VolumeSettings {
        val updated = _state.value.settings.copy(engineMode = mode)
        return updateSettings(updated, applyAudio = true)
    }

    @Synchronized
    fun setInterceptVolumeKeys(enabled: Boolean): VolumeSettings {
        val updated = _state.value.settings.copy(interceptVolumeKeys = enabled)
        return updateSettings(updated, applyAudio = false)
    }

    @Synchronized
    fun setAlsoMapChannelKeys(enabled: Boolean): VolumeSettings {
        val updated = _state.value.settings.copy(alsoMapChannelKeys = enabled)
        return updateSettings(updated, applyAudio = false)
    }

    @Synchronized
    fun setShowHud(enabled: Boolean): VolumeSettings {
        val updated = _state.value.settings.copy(showHud = enabled)
        return updateSettings(updated, applyAudio = false)
    }

    @Synchronized
    fun cycleStepPercent(): VolumeSettings {
        val steps = listOf(2, 5, 10)
        val current = _state.value.settings.stepPercent
        val next = steps[(steps.indexOf(current) + 1) % steps.size]
        val updated = _state.value.settings.copy(stepPercent = next)
        return updateSettings(updated, applyAudio = false)
    }

    @Synchronized
    fun clearCustomKeys(): VolumeSettings {
        val updated = _state.value.settings.copy(
            customUpKeyCode = 0,
            customDownKeyCode = 0,
            customMuteKeyCode = 0
        )
        return updateSettings(updated, applyAudio = false)
    }

    fun startKeyLearning(target: KeyActionTarget?) {
        _state.update { it.copy(learningTarget = target) }
    }

    @Volatile
    private var lastHandledKeyCode: Int = 0
    @Volatile
    private var lastHandledTimeMs: Long = 0L

    @Synchronized
    fun handleRemoteVolumeAction(
        keyCode: Int,
        target: KeyActionTarget,
        sourceLabel: String,
        allowDedup: Boolean = true
    ): VolumeUiState? {
        if (!isActiveForKeyInterception()) {
            return null
        }
        val now = System.currentTimeMillis()
        if (allowDedup && keyCode == lastHandledKeyCode && (now - lastHandledTimeMs) < 45L) {
            return null
        }
        lastHandledKeyCode = keyCode
        lastHandledTimeMs = now

        when (target) {
            KeyActionTarget.VOLUME_UP -> stepUp()
            KeyActionTarget.VOLUME_DOWN -> stepDown()
            KeyActionTarget.MUTE -> toggleMute()
        }
        recordObservedKeyCode(keyCode, sourceLabel, target.name)
        return _state.value
    }

    @Synchronized
    fun recordObservedKey(event: KeyEvent, sourceLabel: String, handledAs: String?) {
        recordObservedKeyCode(event.keyCode, sourceLabel, handledAs)
    }

    @Synchronized
    fun recordObservedKeyCode(keyCode: Int, sourceLabel: String, handledAs: String?) {
        _state.update {
            it.copy(
                lastObservedKey = ObservedKeyEvent(
                    keyCode = keyCode,
                    keyName = KeyEvent.keyCodeToString(keyCode),
                    sourceLabel = sourceLabel,
                    handledAs = handledAs,
                    timestampMs = System.currentTimeMillis()
                )
            )
        }
    }

    @Synchronized
    fun captureLearnedKey(keyCode: Int): Boolean {
        val target = _state.value.learningTarget ?: return false
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_HOME) {
            _state.update { it.copy(learningTarget = null) }
            return false
        }
        val current = _state.value.settings
        val updated = when (target) {
            KeyActionTarget.VOLUME_UP -> current.copy(customUpKeyCode = keyCode)
            KeyActionTarget.VOLUME_DOWN -> current.copy(customDownKeyCode = keyCode)
            KeyActionTarget.MUTE -> current.copy(customMuteKeyCode = keyCode)
        }
        updateSettings(updated, applyAudio = false)
        _state.update { it.copy(learningTarget = null) }
        return true
    }

    fun resolveTargetForKeyCode(keyCode: Int): KeyActionTarget? {
        val s = _state.value.settings
        return when {
            s.customUpKeyCode != 0 && keyCode == s.customUpKeyCode -> KeyActionTarget.VOLUME_UP
            s.customDownKeyCode != 0 && keyCode == s.customDownKeyCode -> KeyActionTarget.VOLUME_DOWN
            s.customMuteKeyCode != 0 && keyCode == s.customMuteKeyCode -> KeyActionTarget.MUTE
            s.interceptVolumeKeys && keyCode == KeyEvent.KEYCODE_VOLUME_UP -> KeyActionTarget.VOLUME_UP
            s.interceptVolumeKeys && keyCode == KeyEvent.KEYCODE_VOLUME_DOWN -> KeyActionTarget.VOLUME_DOWN
            s.interceptVolumeKeys && keyCode == KeyEvent.KEYCODE_VOLUME_MUTE -> KeyActionTarget.MUTE
            s.alsoMapChannelKeys && (keyCode == KeyEvent.KEYCODE_CHANNEL_UP || keyCode == KeyEvent.KEYCODE_PAGE_UP) ->
                KeyActionTarget.VOLUME_UP
            s.alsoMapChannelKeys && (keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN || keyCode == KeyEvent.KEYCODE_PAGE_DOWN) ->
                KeyActionTarget.VOLUME_DOWN
            else -> null
        }
    }

    @Synchronized
    private fun updateSettings(updated: VolumeSettings, applyAudio: Boolean): VolumeSettings {
        prefs?.save(updated)
        _state.update { it.copy(settings = updated) }
        if (applyAudio) {
            applyCurrentVolume(showUiIfSystemOnly = false)
        }
        return updated
    }

    @Synchronized
    private fun applyCurrentVolume(showUiIfSystemOnly: Boolean) {
        val ctx = appContext ?: return
        val am = audioManager ?: return
        val s = _state.value.settings
        val maxIdx = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val bypassReason = computeBypassReason(ctx, am, s)

        if (bypassReason != null) {
            disableDspGain(statusLabel = "Bypassed ($bypassReason)")
            _state.update {
                it.copy(
                    bypassReason = bypassReason,
                    activeGainDb = 0f,
                    activeBackend = "Standby: $bypassReason"
                )
            }
            refreshDiagnostics()
            return
        }

        _state.update { it.copy(bypassReason = null) }
        val effectivePercent = if (s.muted) 0 else s.volumePercent

        when (s.engineMode) {
            EngineMode.SYSTEM_ONLY -> {
                disableDspGain(statusLabel = "Bypassed (System mode)")
                val targetIndex = ((effectivePercent / 100f) * maxIdx).roundToInt().coerceIn(0, maxIdx)
                val flags = if (showUiIfSystemOnly) AudioManager.FLAG_SHOW_UI else 0
                runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, flags) }
                val actual = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                _state.update {
                    it.copy(
                        activeGainDb = 0f,
                        activeBackend = if (actual == targetIndex) {
                            "System STREAM_MUSIC ($actual/$maxIdx)"
                        } else {
                            "System STREAM_MUSIC locked at $actual/$maxIdx"
                        },
                        systemStreamVolume = actual,
                        systemStreamMax = maxIdx
                    )
                }
            }

            EngineMode.DSP_ONLY -> {
                val gainDb = percentToGainDb(effectivePercent)
                val attached = applyDspGain(gainDb)
                _state.update {
                    it.copy(
                        activeGainDb = gainDb,
                        activeBackend = if (attached) {
                            "Software DSP (${formatDb(gainDb)})"
                        } else {
                            "Software DSP unavailable"
                        }
                    )
                }
            }

            EngineMode.AUTO -> {
                val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                val hasHdmi = outputs.any {
                    it.type == AudioDeviceInfo.TYPE_HDMI || it.type == AudioDeviceInfo.TYPE_HDMI_ARC
                }
                val hasNonHdmiControllable = outputs.any {
                    isBluetoothOutput(it.type) ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                }

                if (hasNonHdmiControllable && !am.isVolumeFixed) {
                    val targetIndex = ((effectivePercent / 100f) * maxIdx).roundToInt().coerceIn(0, maxIdx)
                    runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0) }
                    val actual = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                    if (actual == targetIndex) {
                        disableDspGain(statusLabel = "Bypassed (System stream)")
                        _state.update {
                            it.copy(
                                activeGainDb = 0f,
                                activeBackend = "System Stream ($actual/$maxIdx)",
                                systemStreamVolume = actual,
                                systemStreamMax = maxIdx
                            )
                        }
                        refreshDiagnostics()
                        return
                    }
                }

                // HDMI on Fire TV is fixed-volume (stays at 15/15); attenuate global mix via DynamicsProcessing
                val gainDb = percentToGainDb(effectivePercent)
                val attached = applyDspGain(gainDb)
                val backendLabel = when {
                    attached && hasHdmi -> "HDMI Software DSP (${formatDb(gainDb)})"
                    attached -> "Software DSP (${formatDb(gainDb)})"
                    else -> {
                        val targetIndex = ((effectivePercent / 100f) * maxIdx).roundToInt().coerceIn(0, maxIdx)
                        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0) }
                        "Fallback System (${am.getStreamVolume(AudioManager.STREAM_MUSIC)}/$maxIdx)"
                    }
                }
                _state.update {
                    it.copy(
                        activeGainDb = gainDb,
                        activeBackend = backendLabel,
                        systemStreamVolume = am.getStreamVolume(AudioManager.STREAM_MUSIC),
                        systemStreamMax = maxIdx
                    )
                }
            }
        }
        refreshDiagnostics()
    }

    private fun computeBypassReason(
        ctx: Context,
        am: AudioManager,
        settings: VolumeSettings
    ): String? {
        if (!settings.appEnabled) {
            return "Turned off manually"
        }
        if (!settings.autoBypassExternalVolume) {
            return null
        }
        return detectExternalVolumeReason(ctx, am)
    }

    private fun detectExternalVolumeReason(ctx: Context, am: AudioManager): String? {
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        if (outputs.any { isBluetoothOutput(it.type) }) {
            return "Bluetooth Audio connected"
        }
        if (outputs.any { isHdmiArcOutput(it.type) }) {
            return "HDMI ARC / AVR audio active"
        }
        val dcVolumeEnabled = runCatching {
            Settings.Secure.getInt(ctx.contentResolver, SETTING_DC_VOLUME_CONTROL, 0)
        }.getOrDefault(0)
        if (dcVolumeEnabled == 1) {
            return "TV / Equipment Control active"
        }
        val cecVolumeEnabled = runCatching {
            Settings.Global.getInt(ctx.contentResolver, SETTING_HDMI_CEC_VOLUME, 0)
        }.getOrDefault(0)
        if (cecVolumeEnabled == 1) {
            return "HDMI-CEC volume active"
        }
        val hasWiredOrUsb = outputs.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        if (hasWiredOrUsb && !am.isVolumeFixed) {
            return "External audio device connected"
        }
        return null
    }

    private fun isBluetoothOutput(type: Int): Boolean {
        if (type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            type == AudioDeviceInfo.TYPE_HEARING_AID
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        ) {
            return true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            type == AudioDeviceInfo.TYPE_BLE_BROADCAST
        ) {
            return true
        }
        return false
    }

    private fun isHdmiArcOutput(type: Int): Boolean {
        if (type == AudioDeviceInfo.TYPE_HDMI_ARC) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_HDMI_EARC) {
            return true
        }
        return false
    }

    private fun ensureDsp(): DynamicsProcessing? {
        dynamicsProcessing?.let { return it }
        return try {
            val dp = try {
                DynamicsProcessing(0)
            } catch (_: Throwable) {
                val cfg = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    false, 0,
                    false, 0,
                    false, 0,
                    false
                ).build()
                DynamicsProcessing(100, 0, cfg)
            }
            dp.enabled = true
            dynamicsProcessing = dp
            _state.update {
                it.copy(
                    dspAttached = true,
                    dspStatus = "Attached to global output mix (session 0)"
                )
            }
            dp
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to attach DynamicsProcessing", t)
            _state.update {
                it.copy(
                    dspAttached = false,
                    dspStatus = "Attach failed: ${t.javaClass.simpleName}: ${t.message}"
                )
            }
            null
        }
    }

    private fun applyDspGain(gainDb: Float): Boolean {
        val dp = ensureDsp() ?: return false
        return try {
            dp.enabled = true
            dp.setInputGainAllChannelsTo(gainDb)
            _state.update {
                it.copy(
                    dspAttached = true,
                    dspStatus = "Active (${formatDb(gainDb)})"
                )
            }
            true
        } catch (t: Throwable) {
            Log.w(TAG, "setInputGainAllChannelsTo failed, recreating DSP", t)
            runCatching { dp.release() }
            dynamicsProcessing = null
            val retried = ensureDsp() ?: return false
            return try {
                retried.enabled = true
                retried.setInputGainAllChannelsTo(gainDb)
                _state.update {
                    it.copy(
                        dspAttached = true,
                        dspStatus = "Active (${formatDb(gainDb)})"
                    )
                }
                true
            } catch (retryErr: Throwable) {
                Log.e(TAG, "Retry DSP gain failed", retryErr)
                _state.update {
                    it.copy(
                        dspAttached = false,
                        dspStatus = "Error: ${retryErr.message}"
                    )
                }
                false
            }
        }
    }

    private fun disableDspGain(statusLabel: String) {
        dynamicsProcessing?.let { dp ->
            runCatching {
                dp.setInputGainAllChannelsTo(0f)
                dp.enabled = false
            }
        }
        _state.update {
            it.copy(dspStatus = statusLabel)
        }
    }

    private fun percentToGainDb(percent: Int): Float {
        if (percent <= 0) return -96f
        if (percent >= 100) return 0f
        return (42f * log10(percent / 100f)).coerceIn(-60f, 0f)
    }

    private fun formatDb(db: Float): String =
        if (db <= -90f) "Mute" else String.format("%.1f dB", db)

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val enabledFlag = Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            0
        )
        if (enabledFlag != 1) return false

        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val expected = ComponentName(context, VolumeAccessibilityService::class.java).flattenToString()
        val shortExpected = ComponentName(context, VolumeAccessibilityService::class.java).flattenToShortString()
        return enabled.split(':').any { entry ->
            entry.equals(expected, ignoreCase = true) || entry.equals(shortExpected, ignoreCase = true)
        }
    }

    private fun deviceTypeLabel(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI ARC"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth Audio"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Audio"
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Audio"
        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        ) {
            "Bluetooth LE Audio"
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            type == AudioDeviceInfo.TYPE_HDMI_EARC
        ) {
            "HDMI eARC"
        } else {
            "Device($type)"
        }
    }
}
