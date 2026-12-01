# Fire Volume

**Control Fire TV audio volume on a PC monitor or dumb HDMI speakers—right from your Fire TV remote.**

[![Download Latest APK](https://img.shields.io/badge/Download-Latest%20APK-38BDF8?style=for-the-badge)](https://github.com/iamShekharGH/FireVolume/releases/latest)
[![Project Website](https://img.shields.io/badge/Guide-GitHub%20Pages-34D399?style=for-the-badge)](https://iamshekhargh.github.io/FireVolume/)

If you plug a Fire TV Stick into a **PC monitor**, **projector**, or **speakers with no remote**, Fire TV locks Android's HDMI media volume at 100% (`15/15`) and pressing Volume +/- on your remote does nothing.

**Fire Volume** fixes that by adjusting the audio inside Android before it leaves the HDMI port (`0 dB` down to `-60 dB` and Mute), showing a clean floating volume bar over every app (YouTube, Netflix, Prime Video, etc.), and **automatically stepping aside** whenever you connect Bluetooth headphones or a TV/soundbar with its own volume control.

---

## Screenshots & Features

### 1. TV Control & Diagnostics Screen
![Fire Volume main TV screen](docs/images/app-main.png)

- **Software HDMI Volume (`DynamicsProcessing`):** Smoothly controls internal media volume (`0%`–`100%` + Mute) even when Fire OS locks `STREAM_MUSIC` at `15/15`.
- **Auto-Off for Bluetooth & TV / HDMI-CEC (`Auto-Off BT/TV: On`):** Automatically switches into **Standby** (and turns off DSP attenuation) when you connect Bluetooth headphones, HDMI ARC/eARC, or a TV/soundbar using Fire TV Equipment Control—so you **never get two volume bars** or double volume changes. Disconnecting switches Fire Volume right back on.
- **Manual On / Off Switch (`Fire Volume: On/Off`):** Turn the whole interceptor on or off anytime directly from the app.
- **Survives Fire TV Restarts:** Automatically re-enables its Accessibility service after a Fire TV reboot (once granted `WRITE_SECURE_SETTINGS`).
- **Custom Button Mapping & Live Key Monitor:** Map standard Volume +/-, Channel +/-, or teach Fire Volume **any spare button** on your remote.

### 2. Floating TV Volume Overlay
![Floating Volume HUD over Fire TV Home screen](docs/images/hud-overlay.png)

- Appears cleanly in the top-right corner across all apps whenever you press Volume +/- or Mute.
- Completely non-focusable (`TYPE_ACCESSIBILITY_OVERLAY`), so it never steals D-pad focus or pauses your video.

---

## Complete Installation Guide (Step-by-Step)

Because Amazon hides third-party Accessibility toggles on Fire TV and blocks normal apps from reading remote volume keys, Fire Volume requires a **one-time 2-minute setup using ADB**. Once done, you don't need to redo it—even after restarting your Fire TV.

### Step 1: Turn on Developer Options & ADB Debugging on your Fire TV
1. On your Fire TV Home screen, open **Settings** (gear icon on the right).
2. Select **My Fire TV**.
3. Select **About**.
4. Highlight your Fire TV's name at the top (for example, *Fire TV Stick 4K Max*) and press the center **Select** button **7 times** quickly until the bottom says *"No need, you are already a developer."*
5. Press **Back** once. You will now see **Developer Options** in the menu—open it.
6. Turn **ADB Debugging** to **ON**.
7. *(Only if installing directly on the TV with Downloader)*: Open **Install unknown apps** and turn **Downloader** to **ON**.
8. Go back to **Settings → My Fire TV → About → Network** and write down your **IP Address** (e.g., `192.168.1.17`).

---

### Step 2: Install & Activate Fire Volume

Choose **Method A (Computer)** or **Method B (No Computer — TV + Android Phone)**.

#### Method A: Using a Windows or Mac Computer (Fastest)
1. **Download the APK:** Go to the [**Releases page**](https://github.com/iamShekharGH/FireVolume/releases/latest) and download **`FireVolume-v1.0.0.apk`** (or the latest `.apk`).
2. **Install ADB on your computer** (if you don't already have it):
   - **Mac (with Homebrew):**
     ```bash
     brew install android-platform-tools
     ```
   - **Windows / Mac (no Homebrew):** Download Google's official [SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools), unzip the folder, and open **Terminal** (Mac) or **Command Prompt / PowerShell** (Windows) inside that unzipped `platform-tools` folder.
3. **Connect to your Fire TV** (replace `192.168.1.17` with your Fire TV's IP address):
   ```bash
   adb connect 192.168.1.17:5555
   ```
   > **Look at your TV screen:** A popup titled *"Allow USB debugging?"* will appear. Check **"Always allow from this computer"** and click **OK**.
   *(If `adb devices` says `unauthorized`, run `adb disconnect` and `adb connect 192.168.1.17:5555` again after clicking OK.)*
4. **Install the APK** (replace the path with where you downloaded the file, e.g. `~/Downloads/FireVolume-v1.0.0.apk`):
   ```bash
   adb install -r ~/Downloads/FireVolume-v1.0.0.apk
   ```
5. **Run the 4 one-time permission & service commands:**
   ```bash
   adb shell pm grant com.shekharhandigol.firevolume android.permission.READ_LOGS
   adb shell pm grant com.shekharhandigol.firevolume android.permission.WRITE_SECURE_SETTINGS
   adb shell settings put secure enabled_accessibility_services com.shekharhandigol.firevolume/.VolumeAccessibilityService
   adb shell settings put secure accessibility_enabled 1
   ```
6. Open **Fire Volume** on your Fire TV. You should see **Service Active** (green) at the top right and **"Fire OS key listener & reboot auto-restore: Active"**.

---

#### Method B: No Computer (Using Fire TV + Android Phone)
1. **Install the APK on your Fire TV:**
   - Open the Amazon Appstore on your Fire TV and install the free **Downloader** app.
   - Open **Downloader**, type:
     ```text
     https://github.com/iamShekharGH/FireVolume/releases/latest
     ```
   - Scroll to **Assets**, click **`FireVolume-v1.0.0.apk`**, and click **Install** when prompted.
2. **Grant the one-time permissions from your Android phone:**
   - Install **atvTools** or **Remote ADB Shell** from Google Play on your Android phone (on the same Wi-Fi as your Fire TV).
   - Connect to your Fire TV's IP address on port `5555`, and accept *"Allow USB debugging?"* on the TV screen.
   - Run these 4 commands one by one (without `adb shell` in front if you're already in the device shell):
     ```bash
     pm grant com.shekharhandigol.firevolume android.permission.READ_LOGS
     pm grant com.shekharhandigol.firevolume android.permission.WRITE_SECURE_SETTINGS
     settings put secure enabled_accessibility_services com.shekharhandigol.firevolume/.VolumeAccessibilityService
     settings put secure accessibility_enabled 1
     ```

---

### What Do Those 4 Commands Do?
| Command | Plain-English Reason |
| :--- | :--- |
| `pm grant ... READ_LOGS` | Fire OS grabs the remote's Volume +/- buttons before normal apps see them. This lets Fire Volume detect those button presses in real time. |
| `pm grant ... WRITE_SECURE_SETTINGS` | Fire OS disables third-party Accessibility services whenever the TV reboots. This lets Fire Volume automatically turn itself back on after a restart. |
| `settings put secure enabled_accessibility_services ...` | Turns on Fire Volume's background service (since Fire TV hides the Accessibility toggle in Settings). |
| `settings put secure accessibility_enabled 1` | Enables the Android Accessibility framework on Fire OS. |

---

## Troubleshooting

- **Pressing Volume +/- on the remote does nothing:**
  1. Open **Fire Volume** and press Volume +/- while looking at **Live Key Monitor** at the bottom right.
  2. If nothing appears, check Fire TV **Settings → Equipment Control → Manage Equipment**—if your remote is set to send IR to an old TV, remove or disable Equipment Control IR, or tap **Ch +/-: Mapped** / **Set Up Key / Set Down Key** in Fire Volume to map any spare remote buttons.
  3. Make sure **Service Active** (not *Standby* or *Service Inactive*) is shown at the top right.
- **It says "Standby" when my monitor is connected:**
  - Check **Settings → Equipment Control** on your Fire TV (`dc_volume_control_enabled`). If Equipment Control is enabled even though you're on a monitor, either turn off Equipment Control or toggle **Auto-Off BT/TV: Off** inside Fire Volume.
- **I want to update to a newer version:**
  - Just download the new APK and run `adb install -r FireVolume-vX.Y.Z.apk` (or install over the existing app via Downloader). All your settings and permissions are kept.
- **How to completely uninstall:**
  - Uninstall **Fire Volume** from Fire TV **Settings → Applications → Manage Installed Applications**, or run:
    ```bash
    adb uninstall com.shekharhandigol.firevolume
    ```

---

## Signing Verification & Building from Source

All official GitHub Releases are signed with the same release key so updates install cleanly without losing settings:
- **Release Certificate SHA-256:**
  `9A:83:01:41:D5:ED:DA:00:9B:70:98:8E:90:46:BB:90:D5:78:52:AA:32:3B:23:FA:7C:37:1F:9E:37:C3:B8:BA`

To build a debug APK yourself from source:
```bash
./gradlew :app:assembleDebug
```
