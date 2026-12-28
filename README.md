# LanGlow

LanGlow is an unofficial local LAN controller for RGBCW smart bulbs that use Tuya Protocol 3.5. Control a bulb over home Wi-Fi from the Windows tray, a browser, the native Android app, or its 2×2 widget. **Android Direct mode works with the PC switched off.**

**Tested hardware** — Wipro RGBCW 12.5 W smart bulb. Other bulbs need the same [Type B data points](#architecture). Protocol version alone does not guarantee compatibility.

LanGlow is an independent project and is not affiliated with Wipro or Tuya.

[Download an APK](#get-the-android-app) · [Set up Direct](#connect-directly) · [Windows](#windows-desktop-and-tray) · [Family sharing](#share-with-family) · [Build and test](#build-and-test)

| Control surface | How it reaches the bulb | What needs to stay on |
| --- | --- | --- |
| Android Direct, the default | Kotlin client → Tuya 3.5 over TCP | Bulb and Wi-Fi |
| Android PC Bridge | Native app → FastAPI → TinyTuya | Bulb, Wi-Fi and Windows host |
| Android widget | Uses the app’s selected connection | Same as selected mode |
| Windows desktop and tray | Local FastAPI → TinyTuya | Windows host and bulb |
| Mobile browser or HTTP shortcut | PC’s LAN URL → FastAPI | Windows host, Wi-Fi and bulb |

## Get the Android app

Requires Android 8.0 or newer. The Kotlin app uses Material 3 and Jetpack Compose. The package is `com.langlow.app`.

1. Sign in to GitHub. Open **Actions → Build LanGlow APK** in this repository.
2. Pick a successful run for a trusted commit on `main`. A maintainer can start one with **Run workflow**.
3. Under **Artifacts**, download **LanGlow**. Extract the ZIP and open **LanGlow.apk** on the phone.
4. If Android asks, allow the file manager to install this app. Turn that permission back off afterwards.

The workflow builds a debug-signed APK. A new runner may use a different signing certificate. If Android refuses an update, export the setup privately before uninstalling the old build. Uninstalling clears the local configuration.

**Moving from an earlier package?** Android installs LanGlow as a separate app. Use **Export Setup JSON** in the previous app, [import it privately](#share-with-family) in LanGlow, then add the LanGlow widget again. The previous app’s encrypted settings and theme stay with that app.

## Connect directly

### Get the bulb details

1. Pair the bulb in Smart Life and keep it on the same local network.
2. If you already have a current TinyTuya `devices.json`, skip the wizard. Otherwise link your Smart Life account to a Tuya developer project and use its region and IoT credentials with `python -m tinytuya wizard` on the PC.
3. Let the wizard collect device details and discover the bulb. Keep the generated files private. The [placeholder template](devices.example.json) shows the fields used locally.

The cloud credentials are only for acquiring device details. The Android app never needs your Tuya cloud secret or Wi-Fi password.

### On the phone

Select **Direct**. Fill in a name, the device ID (`id`), local key (`key`), and bulb IP (`ip`). Use the 16-byte local key exactly as provided. This client supports **protocol 3.5**.

If the IP has changed, enter the ID and tap **Find bulb IP on Wi-Fi**. The phone listens for matching broadcasts for about ten seconds. If your router blocks broadcasts, enter the address from its client list. Tap **Save and connect**.

### Everyday controls

- Tap the ring for power and the status pill to reconnect. Adjust brightness, tune white from 2700 K to 6500 K, or drag across the color wheel.
- Pick **Warm Chill**, **Daylight Focus**, **Reading**, **Sunset**, **Cyberpunk** (gaming purple), or **Nightlight**.
- Start a hardware timer for 15, 30 or 60 minutes, set 1–1440 custom minutes, or cancel. The bulb keeps counting after the app closes.
- The split-circle button cycles through Midnight Glass, AMOLED Black and Frosted Light.
- Long-press the launcher, choose **Widgets → LanGlow**, and place the 2×2 widget. Tap the title to open the app, the status to refresh, or use the power, Warm and White controls.

### Share with family

Open the settings sliders, select the desired connection, then **Export Setup JSON → Copy JSON**. Send it privately to a trusted family member. On their phone, choose **Import Setup JSON**, paste, tap **Review setup**, then **Save and connect**. Alternatively, show the offline QR and use a trusted scanner on the other phone to copy its text.

**Direct exports and QR codes contain the local key in plain text.** Clear clipboard history and avoid posting them in issues, screenshots, public links or commits. Bridge exports contain only the device name, mode and host URL. Android encrypts saved connection details with an Android Keystore key before writing to DataStore. The theme stays local.

## Windows desktop and tray

Use Windows, Python 3.10+, Edge WebView2 and the packages in [requirements.txt](requirements.txt). In a prepared environment, keep `devices.json` next to the Python files and run the following from the project root.

```powershell
python desktop.py
```

Double-click `run.bat` for a silent launch. Closing the window hides it in the tray. The tray menu offers **Open**, **Toggle Light**, **Presets** and **Quit**. To run only the web service, use `python server.py` instead. Run one server at a time.

For a Windows executable, run `build_exe.bat` in an environment with PyInstaller. Put your private `devices.json` next to `dist\LanGlow.exe` in a writable directory. Optionally copy `presets.json` to retain custom moods.

### PC Bridge and browser shortcuts

Open **Phone & Widgets** in the desktop app. In Android settings, select **PC Bridge** and paste the displayed URL, such as `http://192.168.0.xxx:8765`, replacing the placeholder with the PC’s private IPv4 address. Keep the PC awake. Use **Rescan Bulb IP** in the Windows interface if the bulb moves.

**The bridge is unauthenticated HTTP.** Anyone who can reach it can operate the light. Use a trusted home network, restrict inbound TCP 8765 to your private network, and avoid port forwarding. Android validates the numeric private address and fixed port before sending requests and refuses redirects.

For browser access, open the same URL in Chrome and choose **Add to Home screen**. LAN HTTP may create a shortcut. For HTTP Request Shortcuts, copy the GET links from **Phone & Widgets**, save them as regular HTTP shortcuts, and add their widgets to your launcher. GET actions take effect immediately, including when a link preview fetches them.

## Architecture

| Component | Responsibility |
| --- | --- |
| [Android source](android/app/src/main/java/com/langlow/app/) | Compose controls, lifecycle-aware polling, encrypted setup, passive discovery and WorkManager widget actions |
| [Tuya35.kt](android/app/src/main/java/com/langlow/app/Tuya35.kt) | 6699 frames, authenticated nonce exchange, session key derivation and AES-GCM |
| [Transport.kt](android/app/src/main/java/com/langlow/app/Transport.kt) | One mutex for the activity and widget, short-lived TCP 6668 connections and one quiet 350 ms retry on IO failure |
| [bulb_controller.py](bulb_controller.py) | Serialized TinyTuya commands, socket cleanup and IP recovery |
| [server.py](server.py) · [web/](web/) · [desktop.py](desktop.py) | FastAPI on port 8765, vanilla browser controls and the Windows shell |

The Type B mapping uses DPS 20 for power, 21 for mode, 22 for white brightness (10–1000), 23 for warmth-to-coolness (0–1000), 24 for 12-digit HSV hex, and 26 for the hardware timer (0–86400 seconds). Color brightness comes from HSV value. A timer value of zero cancels it.

## Build and test

[GitHub Actions](.github/workflows/build-android-apk.yml) runs on pushes to `main`, pull requests and manual dispatch. It uses JDK 17, Gradle 8.7 and Android SDK 34. For an equivalent local build with those tools already available, run the following.

```sh
cd android
gradle testDebugUnitTest
gradle assembleDebug
```

The local debug APK is `android/app/build/outputs/apk/debug/app-debug.apk`. CI copies it to `LanGlow.apk` for the artifact.

The [JVM tests](android/app/src/test/) use synthetic packets, memory streams and a mock socket. From the repository root, check the committed vectors against TinyTuya 1.22 and audit Git-visible content before publishing.

```sh
python tools/check_vectors.py
python tools/audit_secrets.py
```

The audit uses local private JSON files as references and inspects both the working tree and Git index. It reports counts only. It cannot certify a fresh clone without private reference data. Never copy private files into CI or attach them to a bug report.
