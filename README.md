# Fire Volume

Standalone Android TV / Fire TV utility (`com.shekharhandigol.firevolume`) that controls internal media volume on fixed-volume HDMI outputs (such as PC monitors connected to a Fire TV Stick) and maps remote buttons to software DSP gain (`DynamicsProcessing` on session `0`) or `AudioManager`.

## Features
- **HDMI Software Volume (`DynamicsProcessing`)**: Attenuates the global output mix (`0 dB` to `-60 dB`, mute `-96 dB`) even when Fire OS locks `STREAM_MUSIC` over HDMI at `15/15`.
- **Hybrid Auto Mode**: Uses `DynamicsProcessing` over HDMI and native `AudioManager` stream volume on Bluetooth/non-fixed devices.
- **Remote Key Interception**:
  - Standard `AccessibilityService.onKeyEvent` mapping for Volume, Channel +/-, and custom-learned remote buttons.
  - Real-time Fire OS volume button listener (`READ_LOGS`) for remotes where Fire OS handles `VOLUME_UP`/`VOLUME_DOWN`/`VOLUME_MUTE` in `com.amazon.tv.devicecontrol` before AccessibilityService.
- **Floating Volume HUD**: Non-focusable `TYPE_ACCESSIBILITY_OVERLAY` OSD across all apps.

## ADB Setup (for Fire TV Sticks)
If Fire OS hides Accessibility toggles or blocks `VOLUME_UP`/`VOLUME_DOWN` from `AccessibilityService`:

```bash
adb shell pm grant com.shekharhandigol.firevolume android.permission.READ_LOGS
adb shell pm grant com.shekharhandigol.firevolume android.permission.WRITE_SECURE_SETTINGS
adb shell settings put secure enabled_accessibility_services com.shekharhandigol.firevolume/.VolumeAccessibilityService
adb shell settings put secure accessibility_enabled 1
```

## Build
```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```
