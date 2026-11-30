package com.shekharhandigol.firevolume

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VolumeController.init(applicationContext)
        VolumeController.ensureAccessibilityServiceEnabled(applicationContext)

        setContent {
            val state by VolumeController.state.collectAsState()
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF38BDF8),
                    background = Color(0xFF090E1A),
                    surface = Color(0xFF111827)
                )
            ) {
                FireVolumeScreen(
                    state = state,
                    onOpenAccessibilitySettings = ::openAccessibilitySettings,
                    onOpenEquipmentControlHint = ::openDeviceSettings
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        VolumeController.ensureAccessibilityServiceEnabled(applicationContext)
        VolumeController.refreshDiagnostics()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val state = VolumeController.state.value
        // If AccessibilityService is not yet connected, capture keys in-app so key learning & diagnostics still work.
        if (!state.serviceConnected && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            if (state.learningTarget != null) {
                val captured = VolumeController.captureLearnedKey(event.keyCode)
                VolumeController.recordObservedKey(
                    event = event,
                    sourceLabel = "AppWindow",
                    handledAs = if (captured) "Learned custom key" else "Cancelled learning"
                )
                return true
            }
            if (VolumeController.isActiveForKeyInterception()) {
                val target = VolumeController.resolveTargetForKeyCode(event.keyCode)
                if (target != null) {
                    when (target) {
                        KeyActionTarget.VOLUME_UP -> VolumeController.stepUp()
                        KeyActionTarget.VOLUME_DOWN -> VolumeController.stepDown()
                        KeyActionTarget.MUTE -> VolumeController.toggleMute()
                    }
                    VolumeController.recordObservedKey(event, "AppWindow", target.name)
                    return true
                }
            }
            VolumeController.recordObservedKey(event, "AppWindow", null)
        }
        return super.dispatchKeyEvent(event)
    }

    private fun openAccessibilitySettings() {
        val opened = runCatching {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }.isSuccess
        if (!opened) {
            openDeviceSettings()
        }
    }

    private fun openDeviceSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }.onFailure {
            Toast.makeText(this, "Could not open System Settings", Toast.LENGTH_SHORT).show()
        }
    }
}

private val BgGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF070B14), Color(0xFF0F172A), Color(0xFF082F49))
)
private val CardBg = Color(0xCC111827)
private val CardBorder = Color(0x3394A3B8)
private val AccentCyan = Color(0xFF38BDF8)
private val AccentGreen = Color(0xFF34D399)
private val AccentAmber = Color(0xFFFBBF24)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextSecondary = Color(0xFF94A3B8)

@Composable
private fun FireVolumeScreen(
    state: VolumeUiState,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenEquipmentControlHint: () -> Unit
) {
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { initialFocus.requestFocus() }
    }

    val settings = state.settings
    val effectivePercent = if (settings.muted) 0 else settings.volumePercent

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgGradient)
            .padding(horizontal = 36.dp, vertical = 24.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = AccentCyan,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Fire Volume",
                        color = TextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Intercept remote volume keys & control internal media audio over HDMI",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                }
                StatusPill(
                    active = state.serviceConnected && state.bypassReason == null,
                    label = when {
                        !state.serviceConnected -> "Service Inactive"
                        state.bypassReason != null -> "Standby"
                        else -> "Service Active"
                    }
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Main two-column layout
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                // Left column: Service status + Volume control
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                ) {
                    GlassCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = if (state.serviceConnected) {
                                    Icons.Rounded.CheckCircle
                                } else {
                                    Icons.Rounded.Warning
                                },
                                contentDescription = null,
                                tint = if (state.serviceConnected) AccentGreen else AccentAmber,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (state.serviceConnected) {
                                        "Accessibility Key Interceptor Active"
                                    } else {
                                        "Enable Accessibility Service"
                                    },
                                    color = TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (state.serviceConnected) {
                                        "Intercepting remote keys across all apps."
                                    } else {
                                        "Required to intercept volume buttons outside this app."
                                    },
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvButton(
                                label = "Accessibility Settings",
                                icon = Icons.Rounded.Settings,
                                highlighted = !state.serviceConnected,
                                onClick = onOpenAccessibilitySettings,
                                modifier = Modifier.weight(1f)
                            )
                            TvButton(
                                label = "Fire TV Settings",
                                icon = null,
                                highlighted = false,
                                onClick = onOpenEquipmentControlHint,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (!state.serviceConnected || !state.readLogsGranted || !state.writeSecureSettingsGranted) {
                            Spacer(modifier = Modifier.height(10.dp))
                            val adbMsg = buildString {
                                if (!state.serviceConnected) {
                                    append("Enable service via ADB:\nadb shell settings put secure enabled_accessibility_services com.shekharhandigol.firevolume/.VolumeAccessibilityService\nadb shell settings put secure accessibility_enabled 1\n")
                                }
                                if (!state.readLogsGranted) {
                                    append("Grant Fire OS volume key listener:\nadb shell pm grant com.shekharhandigol.firevolume android.permission.READ_LOGS\n")
                                }
                                if (!state.writeSecureSettingsGranted) {
                                    append("Allow reboot auto-restore:\nadb shell pm grant com.shekharhandigol.firevolume android.permission.WRITE_SECURE_SETTINGS")
                                }
                            }.trim()
                            Text(
                                text = adbMsg,
                                color = AccentAmber,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 15.sp
                            )
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Fire OS key listener & reboot auto-restore: Active",
                                color = AccentGreen,
                                fontSize = 11.sp
                            )
                        }
                    }

                    GlassCard {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "INTERNAL MEDIA VOLUME",
                                    color = AccentCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = state.activeBackend,
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                text = if (settings.muted) "MUTED" else "${effectivePercent}%",
                                color = if (settings.muted) AccentAmber else TextPrimary,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        LinearProgressIndicator(
                            progress = { effectivePercent / 100f },
                            color = if (settings.muted) AccentAmber else AccentCyan,
                            trackColor = Color(0x33FFFFFF),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvButton(
                                label = "Vol -",
                                icon = Icons.AutoMirrored.Rounded.VolumeDown,
                                highlighted = false,
                                onClick = { VolumeController.stepDown() },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(initialFocus)
                            )
                            TvButton(
                                label = if (settings.muted) "Unmute" else "Mute",
                                icon = Icons.AutoMirrored.Rounded.VolumeOff,
                                highlighted = settings.muted,
                                onClick = { VolumeController.toggleMute() },
                                modifier = Modifier.weight(1f)
                            )
                            TvButton(
                                label = "Vol +",
                                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                highlighted = false,
                                onClick = { VolumeController.stepUp() },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Output: ${state.outputDeviceSummary}  •  System stream: ${state.systemStreamVolume}/${state.systemStreamMax}" +
                                if (state.isVolumeFixed) " (fixed)" else "",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                        Text(
                            text = "DSP status: ${state.dspStatus}",
                            color = if (state.dspAttached) AccentGreen else TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                // Right column: Engine settings + Key mapping & diagnostics
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                ) {
                    GlassCard {
                        Text(
                            text = "AUDIO ENGINE & HUD",
                            color = AccentCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvButton(
                                label = if (settings.appEnabled) "Fire Volume: On" else "Fire Volume: Off",
                                icon = null,
                                highlighted = settings.appEnabled,
                                onClick = { VolumeController.setAppEnabled(!settings.appEnabled) },
                                modifier = Modifier.weight(1f)
                            )
                            TvButton(
                                label = if (settings.autoBypassExternalVolume) {
                                    "Auto-Off BT/TV: On"
                                } else {
                                    "Auto-Off BT/TV: Off"
                                },
                                icon = null,
                                highlighted = settings.autoBypassExternalVolume,
                                onClick = {
                                    VolumeController.setAutoBypassExternalVolume(!settings.autoBypassExternalVolume)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        SettingActionRow(
                            title = "Volume Backend",
                            subtitle = "${settings.engineMode.label} — ${settings.engineMode.description}",
                            value = settings.engineMode.name,
                            onClick = {
                                val modes = EngineMode.entries
                                val next = modes[(modes.indexOf(settings.engineMode) + 1) % modes.size]
                                VolumeController.setEngineMode(next)
                            }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvButton(
                                label = "Step: ${settings.stepPercent}%",
                                icon = null,
                                highlighted = false,
                                onClick = { VolumeController.cycleStepPercent() },
                                modifier = Modifier.weight(1f)
                            )
                            TvButton(
                                label = if (settings.showHud) "TV HUD: On" else "TV HUD: Off",
                                icon = null,
                                highlighted = settings.showHud,
                                onClick = { VolumeController.setShowHud(!settings.showHud) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    GlassCard {
                        Text(
                            text = "REMOTE BUTTON MAPPING",
                            color = AccentCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvButton(
                                label = if (settings.interceptVolumeKeys) "Vol Keys: Mapped" else "Vol Keys: Off",
                                icon = null,
                                highlighted = settings.interceptVolumeKeys,
                                onClick = {
                                    VolumeController.setInterceptVolumeKeys(!settings.interceptVolumeKeys)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            TvButton(
                                label = if (settings.alsoMapChannelKeys) "Ch +/-: Mapped" else "Ch +/-: Off",
                                icon = null,
                                highlighted = settings.alsoMapChannelKeys,
                                onClick = {
                                    VolumeController.setAlsoMapChannelKeys(!settings.alsoMapChannelKeys)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val learning = state.learningTarget
                        Text(
                            text = if (learning != null) {
                                "Press any remote button now for ${learning.name} (Back cancels)..."
                            } else {
                                "Optional custom keys — Up: ${keyLabel(settings.customUpKeyCode)}  •  Down: ${keyLabel(settings.customDownKeyCode)}  •  Mute: ${keyLabel(settings.customMuteKeyCode)}"
                            },
                            color = if (learning != null) AccentAmber else TextSecondary,
                            fontSize = 12.sp
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TvButton(
                                label = "Set Up Key",
                                icon = null,
                                highlighted = learning == KeyActionTarget.VOLUME_UP,
                                onClick = { VolumeController.startKeyLearning(KeyActionTarget.VOLUME_UP) },
                                modifier = Modifier.weight(1f)
                            )
                            TvButton(
                                label = "Set Down Key",
                                icon = null,
                                highlighted = learning == KeyActionTarget.VOLUME_DOWN,
                                onClick = { VolumeController.startKeyLearning(KeyActionTarget.VOLUME_DOWN) },
                                modifier = Modifier.weight(1f)
                            )
                            TvButton(
                                label = "Set Mute",
                                icon = null,
                                highlighted = learning == KeyActionTarget.MUTE,
                                onClick = { VolumeController.startKeyLearning(KeyActionTarget.MUTE) },
                                modifier = Modifier.weight(1f)
                            )
                            TvButton(
                                label = "Clear",
                                icon = null,
                                highlighted = false,
                                onClick = {
                                    VolumeController.startKeyLearning(null)
                                    VolumeController.clearCustomKeys()
                                },
                                modifier = Modifier.weight(0.8f)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x55000000))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Keyboard,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            val lastKey = state.lastObservedKey
                            Text(
                                text = if (lastKey == null) {
                                    "Live Key Monitor: Press Volume +/- on your remote. If nothing appears, disable Equipment Control IR in Fire TV Settings or map Ch +/- / custom keys."
                                } else {
                                    "Last key: ${lastKey.keyName} (${lastKey.keyCode}) via ${lastKey.sourceLabel}" +
                                        (lastKey.handledAs?.let { " -> $it" } ?: " (not mapped)")
                                },
                                color = if (lastKey?.handledAs != null) AccentGreen else TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun keyLabel(keyCode: Int): String =
    if (keyCode == 0) "None" else KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")

@Composable
private fun GlassCard(content: @Composable () -> Unit) {
    Surface(
        color = CardBg,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun StatusPill(active: Boolean, label: String) {
    val color = if (active) AccentGreen else AccentAmber
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun TvButton(
    label: String,
    icon: ImageVector?,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val bgColor = when {
        focused -> AccentCyan
        highlighted -> AccentCyan.copy(alpha = 0.22f)
        else -> Color(0xFF1E293B)
    }
    val contentColor = if (focused) Color(0xFF082F49) else TextPrimary
    val borderColor = when {
        focused -> Color.White
        highlighted -> AccentCyan.copy(alpha = 0.7f)
        else -> Color(0x33FFFFFF)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(if (focused) 2.dp else 1.dp, borderColor, RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingActionRow(
    title: String,
    subtitle: String,
    value: String,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) AccentCyan.copy(alpha = 0.22f) else Color(0xFF1E293B))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) AccentCyan else Color(0x22FFFFFF),
                shape = RoundedCornerShape(10.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            color = AccentCyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
