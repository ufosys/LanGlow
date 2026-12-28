# LanGlow

**Fast, 100% local LAN controller for Wipro Next Smart Home lights and Tuya Protocol 3.5 RGBCW smart bulbs on Windows and Android.**

Control your Wipro smart lights directly over home Wi-Fi with zero cloud lag, no accounts, and no Wipro Next Smart Home or Smart Life app required after one-time key setup.

---

## Download (Windows & Android)

Grab the latest ready-to-use builds directly from the **[GitHub Releases](https://github.com/ufosys/LanGlow/releases/latest)** page:

* **Windows:** Download **`LanGlow.exe`** (standalone desktop & system tray app—no Python installation required)
* **Android:** Download **`LanGlow.apk`** (native Android app with home screen widget)

---

## Why Use LanGlow Instead of Wipro Next Smart Home?

Wipro smart lights use a white-label Tuya platform (**Wipro Next Smart Home**), which routes every command through cloud servers and has no native Windows PC app. LanGlow talks **Tuya Protocol 3.5** directly to your light over local Wi-Fi:

* **Zero cloud lag:** Instant on/off, brightness, warm-to-cool white (CCT), and RGB color changes—even if your internet goes down.
* **Native Windows PC control:** Lives quietly in your Windows system tray so you can control your Wipro smart light from your desktop.
* **Standalone Android app + Widget:** Talks straight to the bulb over Wi-Fi (your PC does not need to be on).
* **Easy family sharing:** Scan a setup QR offline or copy the setup JSON between family phones.

---

## Supported Hardware

* **Tested on:** Wipro 12.5W RGBCW Smart Bulb (Wipro Next Smart Home / Tuya Protocol 3.5, Type B DPS 20–24 + countdown DPS 26).
* **Compatible with:** Most Wipro Next Smart Home Wi-Fi lights (RGBCW bulbs, smart battens) and other Tuya / Smart Life RGBCW bulbs using **Protocol 3.5** on 2.4 GHz Wi-Fi.

---

## Step-by-Step Setup

### Step 1: Get Your Bulb's Local Key & Device ID (One-Time)

Tuya/Wipro bulbs encrypt local LAN commands with a unique 16-character **Local Key**. You only need to fetch this once:

1. Pair your Wipro smart light in the **Smart Life** app on 2.4 GHz Wi-Fi.  
   > **Important:** Use **Smart Life** (not the **Wipro Next Smart Home** app) for this one-time pairing—Wipro Next accounts cannot be linked to a Tuya IoT developer project to read the local key. Once you have the key, you don't need either app running.
2. Assign a **static IP** (DHCP reservation) to the bulb in your router settings so its IP never changes (e.g., `192.168.0.xxx`).
3. Use **[TinyTuya](https://github.com/jasonacox/tinytuya)** (`python -m tinytuya wizard`) on your PC to pull your bulb's `id`, `key`, and `version` (`3.5`). This generates a `devices.json` file.

---

### Step 2: Windows Setup (`LanGlow.exe`)

1. Download **`LanGlow.exe`** from **[Releases](https://github.com/ufosys/LanGlow/releases/latest)** and place it in a folder (e.g., `C:\LanGlow`).
2. Copy your `devices.json` into the same folder (or copy `devices.example.json`, rename it to `devices.json`, and fill in your bulb's `id`, `key`, `ip`, and `version: "3.5"`).
3. Run **`LanGlow.exe`**. When Windows Defender Firewall prompts you, allow access on **Private networks**.
4. *(Optional)* To auto-start with Windows, press `Win + R`, type `shell:startup`, and drop a shortcut to `LanGlow.exe` inside.

---

### Step 3: Android Setup (`LanGlow.apk`)

1. Download and install **`LanGlow.apk`** from **[Releases](https://github.com/ufosys/LanGlow/releases/latest)** (allow *Install unknown apps* if prompted).
2. Close **Wipro Next Smart Home** / **Smart Life** on your phone and exit **`LanGlow.exe`** on your PC so the bulb's local connection slot is free.
3. Open **LanGlow → Device setup** and enter:
   * **Device ID:** Your bulb's `id`
   * **Local key:** Your 16-character `key`
   * **Bulb IP:** Your bulb's static IP (e.g., `192.168.0.xxx`)
4. Tap **Save and connect**. Once it shows **Online • Direct**, you can add the **LanGlow** home screen widget from your phone's widget picker.

---

### Step 4: Share with Family Phones

1. Open **Device setup → Family setup → Show Setup QR** on the configured phone.
2. Connect the family phone to the same Wi-Fi. In LanGlow, choose **Scan Setup QR**, allow camera access, and point the camera at the code. A valid setup saves and connects immediately.
3. Without a camera, use **Export Setup JSON → Copy JSON** on the first phone and **Import Setup JSON → Review setup → Save and connect** on the second.

**Keep Direct QR codes and JSON private.** They contain the bulb’s local key. Share only with trusted family, avoid screenshots and clear clipboard history after copying. Bridge exports omit the bulb credentials.

---

## Troubleshooting & FAQ

### Bulb shows "Offline" even though it is powered on
Wipro / Tuya Wi-Fi lights only accept **one active local TCP connection at a time**. Fully swipe **Wipro Next Smart Home** or **Smart Life** closed on your phone and quit `LanGlow.exe` from the Windows tray if you are testing from Android (or vice versa), then retry.

### Can I keep using the Wipro Next Smart Home app with LanGlow?
No—you only get the local key by pairing the light with **Smart Life**, and running two apps at the same time causes local connection conflicts. After setup, LanGlow completely replaces the mobile app on your home Wi-Fi.

### Bulb stops responding after a router restart
Your router assigned the bulb a new dynamic IP. Set a **DHCP Address Reservation (Static IP)** for the bulb's MAC address in your router admin panel and update the IP once in LanGlow.

### Windows app can't reach the bulb
Make sure your Windows Wi-Fi/Ethernet network profile is set to **Private** (not Public) and that `LanGlow.exe` is allowed through Windows Defender Firewall on Private networks.

### Bulb keeps disconnecting on dual-band routers
Lock your 2.4 GHz IoT Wi-Fi band to **WPA2-PSK (AES)** with a **20 MHz channel width** and disable Smart Connect / Band Steering for the bulb.

---

## Building from Source (Developers)

* **Windows executable:** Install Python dependencies (`pip install -r requirements.txt`) and run `build_exe.bat`.
* **Android APK:** Open the `android/` directory in Android Studio or build via Gradle (`gradle assembleDebug` / `gradle assembleRelease`).

### Android signing

To sign successive releases with the same key, configure the following GitHub Actions repository secrets. Keep a private backup of the keystore and passwords.

| Secret | Value |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded release keystore |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Signing key alias |
| `KEY_PASSWORD` | Signing key password |

The workflow uploads `LanGlow.apk`. Pushes to main and manual runs use release signing when the keystore is present. Pull requests and runs without a keystore use a debug build. An incomplete signing configuration fails the release build.

For a signed local build, set `LANGLOW_KEYSTORE_PATH` to the absolute keystore path and set `LANGLOW_KEYSTORE_PASSWORD`, `LANGLOW_KEY_ALIAS`, and `LANGLOW_KEY_PASSWORD` in the environment. Without these, local release builds are unsigned.

Android requires matching signing certificates for updates. Before replacing a debug installation with a differently signed release, export your setup privately so you can restore it if you need to uninstall.

---

## Disclaimer

LanGlow is an independent, unofficial open-source project and is not affiliated with, endorsed by, or connected to Wipro, Wipro Next Smart Home, or Tuya.
