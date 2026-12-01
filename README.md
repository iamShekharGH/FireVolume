# Fire Volume

**Make the Volume +/- and Mute buttons on your Fire TV remote actually control the sound when plugged into a PC monitor or speakers.**

[![Download Latest APK](https://img.shields.io/badge/Download-Latest%20APK-38BDF8?style=for-the-badge)](https://github.com/iamShekharGH/FireVolume/releases/latest)
[![Setup Guide Website](https://img.shields.io/badge/Website-Step--by--Step%20Guide-34D399?style=for-the-badge)](https://shekharhandigol.in/FireVolume/)

If you plug a Fire TV into a **computer monitor**, **projector**, or **speakers without a remote**, Fire TV locks the sound at 100% and the volume buttons on your remote do nothing.

**Fire Volume** fixes that. Once set up:
- Pressing **Volume + / - / Mute** on your Fire TV remote smoothly changes the loudness (`0%` to `100%`) in every app (YouTube, Netflix, Prime Video, etc.).
- A clean volume bar pops up in the top-right corner without pausing your video.
- **Smart Auto-Pause for Bluetooth & TVs:** When you connect **Bluetooth headphones/speakers** or use a **TV/soundbar with its own volume**, Fire Volume automatically steps out of the way so you never see **two volume bars**. When you disconnect Bluetooth, Fire Volume turns itself right back on.
- **Keeps working after restarts:** Automatically turns itself back on whenever your Fire TV reboots.

---

## Screenshots

### App Screen on Fire TV
![Fire Volume main TV screen](docs/images/app-main.png)

- **Fire Volume: On / Off** — Turn the app on or off anytime.
- **Auto-Off BT/TV: On / Off** — Automatically pauses Fire Volume when Bluetooth audio or TV/HDMI-CEC volume is in use.
- **Step Size** — Choose `2%`, `5%`, or `10%` per button press.
- **TV HUD: On / Off** — Show or hide the floating volume bar.
- **Button Mapping** — Use Volume +/-, Channel +/-, or teach Fire Volume any spare button on your remote.

### Floating Volume Bar Over Any App
![Floating Volume HUD over Fire TV Home screen](docs/images/hud-overlay.png)

---

## Step 1: Unlock Developer Options & Turn On ADB on Your Fire TV

> **Note:** By default, **Developer Options is hidden** on Fire TV. You need to unlock it once using your remote (takes ~30 seconds).

1. On your Fire TV Home screen, open **Settings** (the gear icon on the far right) and select **My Fire TV**.
   ![Settings screen highlighting My Fire TV](docs/images/firetv-settings.png)

2. In **My Fire TV**, select **About** first. *(You will NOT see Developer Options in this menu yet until you finish step 3.)*
   ![My Fire TV screen highlighting About and Developer Options](docs/images/firetv-my-fire-tv.png)

3. In **About**, highlight the **very first item at the top** (your Fire TV's name, such as *Fire TV Stick 4K Max*) and press the center **Select** button on your remote **7 times** quickly.
   - At the bottom of the screen, you will see a countdown and then *"You are now a developer!"* (or *"No need, you are already a developer."*).
   ![About screen highlighting top device name and Network](docs/images/firetv-about.png)

4. While you are in **About**, scroll down to **Network** and write down your Fire TV's **IP Address** (for example, `192.168.1.17`).
   ![About -> Network screen highlighting IP Address](docs/images/firetv-network.png)

5. Press the **Back** button on your remote once to return to **My Fire TV**. Now **Developer Options** is visible—open it and turn **ADB Debugging** to **ON**.
   *(Only if you want to install without a computer using the Downloader app: also open **Install unknown apps** and turn **Downloader** to **ON**.)*
   ![Developer Options screen highlighting ADB Debugging ON](docs/images/firetv-developer-options.png)

---

## Step 2: Install Fire Volume

Pick whichever method is easiest for you:
- **Option 1 (Easiest): Let a computer AI assistant install it for you**
- **Option 2: Install it yourself from a Mac or Windows PC**
- **Option 3: Install without a computer (Fire TV + Android phone)**

---

### Option 1: Let an AI Install It For You (Copy-Paste Prompt)

> **Important — Use the right AI app, NOT Chrome!**
> Do **not** paste this into ChatGPT, Claude, or Gemini inside **Chrome / Safari / Edge**. A web browser cannot access your computer's terminal or talk to your Fire TV.
>
> Use an AI app that runs on your computer with terminal access, such as:
> - **Claude Code** (terminal)
> - **OpenAI Codex CLI** (terminal)
> - **Cursor** or **Windsurf** (Agent mode)
> - **Antigravity / Gemini CLI**
> - **VS Code** (GitHub Copilot Agent mode)

Make sure your computer and Fire TV are on the **same Wi-Fi** and **ADB Debugging is ON** (Step 1), then paste this prompt:

```text
Please install and set up Fire Volume on my Fire TV over Wi-Fi using your terminal tools.

Follow these exact steps:
1. Check if `adb` is installed (`which adb`). If it is missing, tell me and install Android Platform Tools (`brew install android-platform-tools` on macOS, or guide me to unzip platform-tools on Windows).
2. Download the latest release APK and its `.sha256` file from:
   https://github.com/iamShekharGH/FireVolume/releases/latest
   (Use `gh release download` or `curl -L` from GitHub API `https://api.github.com/repos/iamShekharGH/FireVolume/releases/latest` into `/tmp`.)
3. Verify the APK's SHA-256 checksum matches the `.sha256` file before installing.
4. Ask me for my Fire TV's IP address (found under Settings -> My Fire TV -> About -> Network), or scan my local subnet for port 5555 if I don't know it.
5. Run `adb connect <FIRE_TV_IP>:5555`. Tell me to look at my TV screen and accept the "Allow USB debugging?" popup (checking "Always allow from this computer"), then verify `adb -s <FIRE_TV_IP>:5555 get-state` returns `device`.
6. Install the APK with:
   `adb -s <FIRE_TV_IP>:5555 install -r <downloaded-apk-path>`
7. Run these 4 one-time setup commands:
   `adb -s <FIRE_TV_IP>:5555 shell pm grant com.shekharhandigol.firevolume android.permission.READ_LOGS`
   `adb -s <FIRE_TV_IP>:5555 shell pm grant com.shekharhandigol.firevolume android.permission.WRITE_SECURE_SETTINGS`
   `adb -s <FIRE_TV_IP>:5555 shell settings put secure enabled_accessibility_services com.shekharhandigol.firevolume/.VolumeAccessibilityService`
   `adb -s <FIRE_TV_IP>:5555 shell settings put secure accessibility_enabled 1`
8. Launch the app (`adb -s <FIRE_TV_IP>:5555 shell am start -n com.shekharhandigol.firevolume/.MainActivity`), delete the temporary APK from `/tmp`, and confirm that `VolumeAccessibilityService` is running.
```

---

### Option 2: Install Manually from Windows or Mac

1. Download **`FireVolume-v1.0.0.apk`** (or the newest version) from the [**Releases page**](https://github.com/iamShekharGH/FireVolume/releases/latest).
2. Make sure `adb` is on your computer:
   - **Mac:** Open Terminal and run `brew install android-platform-tools`
   - **Windows:** Download [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools), unzip it, and open Command Prompt / PowerShell inside that folder.
3. Connect to your Fire TV (replace `192.168.1.17` with your TV's IP from Step 1):
   ```bash
   adb connect 192.168.1.17:5555
   ```
   > **Check your TV screen:** Click **OK** on *"Allow USB debugging?"* (and check *"Always allow from this computer"*).
4. Install the app (update the file path if needed):
   ```bash
   adb install -r ~/Downloads/FireVolume-v1.0.0.apk
   ```
5. Run these 4 commands once:
   ```bash
   adb shell pm grant com.shekharhandigol.firevolume android.permission.READ_LOGS
   adb shell pm grant com.shekharhandigol.firevolume android.permission.WRITE_SECURE_SETTINGS
   adb shell settings put secure enabled_accessibility_services com.shekharhandigol.firevolume/.VolumeAccessibilityService
   adb shell settings put secure accessibility_enabled 1
   ```
6. Open **Fire Volume** on your TV—the top-right badge should say **Service Active** (green).

---

### Option 3: No Computer (Fire TV + Android Phone)

1. On your Fire TV, install the free **Downloader** app from the Amazon Appstore (and make sure **Install unknown apps → Downloader** is **ON** in Developer Options).
2. Open **Downloader**, go to:
   ```text
   https://github.com/iamShekharGH/FireVolume/releases/latest
   ```
   Scroll down to **Assets**, tap **`FireVolume-v1.0.0.apk`**, and choose **Install**.
3. On your Android phone (on the same Wi-Fi), install **atvTools** or **Remote ADB Shell** from Google Play, connect to `<YOUR_FIRE_TV_IP>:5555`, accept the popup on your TV, and run these 4 lines:
   ```bash
   pm grant com.shekharhandigol.firevolume android.permission.READ_LOGS
   pm grant com.shekharhandigol.firevolume android.permission.WRITE_SECURE_SETTINGS
   settings put secure enabled_accessibility_services com.shekharhandigol.firevolume/.VolumeAccessibilityService
   settings put secure accessibility_enabled 1
   ```

---

## Why Are Those 4 Setup Commands Needed?

| Setup Step | Simple Explanation |
| :--- | :--- |
| `READ_LOGS` | Fire TV catches the remote's Volume buttons before normal apps see them. This lets Fire Volume detect when you press Volume + / - / Mute. |
| `WRITE_SECURE_SETTINGS` | Fire TV resets Accessibility settings whenever it restarts. This lets Fire Volume turn itself back on automatically after a reboot. |
| `enabled_accessibility_services` | Turns on Fire Volume in the background (Amazon hides this switch in Fire TV Settings). |
| `accessibility_enabled 1` | Makes sure the background Accessibility system is switched on. |

---

## Common Questions & Troubleshooting

- **Volume buttons still don't change the volume:**
  Open **Fire Volume** and press Volume +/- on your remote while watching **Live Key Monitor** at the bottom right.
  - If nothing shows up, your remote may still be trying to send TV infrared (IR) signals. In Fire TV **Settings → Equipment Control**, turn off or remove TV volume control—or inside **Fire Volume**, turn on **Ch +/-: Mapped** or teach it any spare button with **Set Up Key / Set Down Key**.
- **It says "Standby" even when plugged into a monitor:**
  Turn **Auto-Off BT/TV: Off** inside the Fire Volume app, or disable **Equipment Control** in Fire TV Settings.
- **How to update later:**
  Download the new APK and install it right over the old one (`adb install -r FireVolume-vX.Y.Z.apk` or via Downloader). All your settings and permissions stay saved.
- **How to verify the official APK (optional):**
  Release certificate SHA-256:
  `9A:83:01:41:D5:ED:DA:00:9B:70:98:8E:90:46:BB:90:D5:78:52:AA:32:3B:23:FA:7C:37:1F:9E:37:C3:B8:BA`

---

## For Developers (Building from Source)

```bash
./gradlew :app:assembleDebug
```
