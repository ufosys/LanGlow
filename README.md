# LanGlow

**Fast, local Wi-Fi LAN controller for Wipro Next Smart Home LED bulbs and Tuya Protocol 3.5 RGBCW smart lights on Windows and Android.**

Control your smart bulb directly over home Wi-Fi with minimal latency, no mandatory accounts, and no Wipro Next Smart Home or Smart Life app needed after a one-time key setup.

<p align="left">
  <a href="https://github.com/ufosys/LanGlow/releases/latest">
    <img alt="Latest Release" src="https://img.shields.io/github/v/release/ufosys/LanGlow?style=flat-square&color=f59e0b" />
  </a>
  <img alt="Platform Windows and Android" src="https://img.shields.io/badge/Platform-Windows%20%7C%20Android-3b82f6?style=flat-square" />
  <img alt="Protocol Tuya 3.5" src="https://img.shields.io/badge/Protocol-Tuya%203.5%20Local%20LAN-8b5cf6?style=flat-square" />
  <img alt="Cloud Required No" src="https://img.shields.io/badge/Daily%20Cloud-Not%20Required-10b981?style=flat-square" />
</p>

[Download Latest Release](https://github.com/ufosys/LanGlow/releases/latest) · [Supported Bulbs](#compatible-models--hardware) · [How It Works](#how-langlow-works) · [Setup Guide](#step-by-step-setup) · [FAQ & Troubleshooting](#troubleshooting--faq) · [Changelog](#changelog)

---

## Download (Windows & Android)

Grab the ready-to-use builds directly from the **[GitHub Releases](https://github.com/ufosys/LanGlow/releases/latest)** page (no GitHub account or coding tools required):

| Platform | File | Notes |
| :--- | :--- | :--- |
| **Windows** | **`LanGlow.exe`** | Standalone desktop & system tray app — no Python install needed |
| **Android** | **`LanGlow.apk`** | Native Kotlin / Jetpack Compose app with home screen widget & offline QR sharing |

> Signed releases from `v1.0.1` onward share a persistent keystore signature, so future Android updates install smoothly in place without wiping your saved bulb setup.

---

## Why Use LanGlow Instead of Wipro Next Smart Home or Smart Life?

Wipro Wi-Fi lights run on a white-label Tuya platform (**Wipro Next Smart Home**). Normally, tapping a button sends your command through remote cloud servers before reaching your room — and there is no official Windows PC app. LanGlow talks directly to your bulb over local Wi-Fi:

| Feature | Wipro Next Smart Home / Smart Life | LanGlow |
| :--- | :--- | :--- |
| **Command path** | Phone → Internet → Cloud server → Bulb | Phone / PC → Home Wi-Fi → Bulb |
| **Response speed** | Depends on cloud & internet latency | Near-instant over local LAN |
| **Works if internet drops?** | Generally no | Yes (as long as your home router Wi-Fi stays on) |
| **Windows PC tray app** | No official app | Yes (`LanGlow.exe`) |
| **Android home screen widget** | Heavy app dependency | Lightweight 4-button frosted Material You widget |
| **Family sharing** | Requires accounts & app logins | One-scan offline QR code or JSON export |
| **Ads / forced sign-in prompts** | Account required | None |

---

## Compatible Models & Hardware

### Smart Lights

| Status | Devices | Details |
| :--- | :--- | :--- |
| **Tested & Verified** | **Wipro 12.5W RGBCW Smart Bulb** | Wipro Next Smart Home / Tuya **Protocol 3.5**, Type B DPS (`20–24`) + countdown timer (`DPS 26`) |
| **Generally Compatible** | Wipro Next Smart Home Wi-Fi RGBCW bulbs & smart battens; Tuya / Smart Life RGBCW Wi-Fi bulbs | Must operate on **2.4 GHz Wi-Fi**, support **Tuya Local Protocol 3.5**, and use standard Type B DPS (`20–24`) |
| **Likely Incompatible / Untested** | Older Tuya Protocol `3.1 / 3.3 / 3.4` bulbs, Bluetooth-only / Matter-only / Zigbee bulbs, white-only dimmable bulbs, non-Type-B DPS smart lights | May require protocol version or DPS mapping changes in source |

> **Not sure which protocol your bulb uses?** Running TinyTuya's wizard (Step 1 below) prints the exact `version` field in `devices.json`. If it says `"3.5"`, it matches LanGlow's protocol.

### Devices & Operating Systems

* **Windows:** Windows 10 / 11 (64-bit) running **`LanGlow.exe`** on the same local network as the bulb.
* **Android:** Modern Android phones including custom AOSP ROMs (such as Lunaris OS), Samsung One UI, iQOO/Vivo Funtouch OS, Xiaomi HyperOS, and OxygenOS.
  * **Android 12+ (API 31+):** Dynamic Material You light/dark widget colors adapted to your wallpaper.
  * **Android 13+ (API 33+):** Monochrome themed launcher icon support.
  * **Android 16+:** Broadcast-safe widget execution (`goAsync()`) to prevent OEM task killers from cutting off LAN packets mid-toggle.
  * **Target/Compile SDK:** `34` with offline Jetpack Compose UI and no Google Play Services dependency.

---

## How LanGlow Works

Understanding the flow helps if you run into router or app conflicts:

1. **One-time key pairing:** Tuya smart bulbs encrypt local Wi-Fi commands using a unique 16-character **Local Key**. Pairing once with Smart Life and running TinyTuya extracts your bulb's `id`, `key`, and protocol `version` (`3.5`).
2. **Direct encrypted LAN commands:** Once configured, LanGlow opens a local TCP connection straight to your bulb's IP address on your **2.4 GHz Wi-Fi network** using **Tuya Protocol 3.5 (AES-GCM)**.
3. **Standard bulb controls (DPS mapping):**
   * **DPS `20`–`24` (Type B RGBCW):** On/off power, white/color mode, brightness, warm-to-cool white color temperature (CCT), and RGB color values.
   * **DPS `26`:** Hardware countdown timer (runs directly on the bulb, so it still turns off even if your phone or PC disconnects).
4. **Standalone devices:** The Android app talks directly to the bulb over Wi-Fi — your Windows PC does **not** need to stay powered on.
5. **Lightweight widget design:** The Android home screen widget uses pure static XML `RemoteViews` (translucent frosted tint + dynamic Material You tokens) with no real-time blur shaders, no background polling service, and `goAsync()` socket completion safety.

---

## Key Features

### Android App (`LanGlow.apk`)
* **Clean 3-Tab Interface (`Control`, `Presets`, `Timer`):**
  * **Control:** Status pill (`Online • Direct`), power ring, `White / Color` toggle, brightness slider, and temperature/color controls.
  * **Presets:** Full 2-column mood preset grid plus a **Widget quick colors** selector.
  * **Timer:** Dedicated countdown timer page (`15m`, `30m`, `60m`, `2h`, Custom, Cancel) powered by hardware DPS `26`.
* **Sleek 4-Button Frosted Home Screen Widget:** One-tap **Power**, **White**, and **two customizable color buttons** (defaults: **Blue** and **Deep Purple**; swappable to **Red**, **Warm**, **Cyan**, **Amber**, **Pink**, or **Green**), plus a compact header refresh button. Adapts to light/dark Material You wallpapers with minimal battery impact.
* **Offline QR Family Setup:** Generate a high-contrast setup QR code on one phone and scan it offline on family phones (uses bundled ZXing in portrait mode — no internet or Google Play Services needed). JSON export/import is also available.
* **Edge-to-Edge Modern Icon:** Full-bleed adaptive icon with monochrome themed-icon silhouette for Android 13+ launchers.
* **Dedicated About Page:** Version badge, quick highlights, creator links, and a playful 5-tap light Easter egg with tap-to-cycle vibes.

### Windows App (`LanGlow.exe`)
* **System Tray Controller:** Lives quietly in your Windows taskbar tray for quick access while gaming or working.
* **Standalone Executable:** Runs directly with your `devices.json` file alongside it — no Python environment required for regular use.
* **Optional Auto-Start:** Launch automatically on login via `shell:startup`.

---

## Step-by-Step Setup

### Step 1: Extract Your Bulb's Local Key & Device ID (One-Time)

You only need to do this once per bulb (unless you factory-reset or re-pair the bulb):

1. Pair your Wipro smart LED bulb in the **Smart Life** app (or **Tuya Smart** app) on a **2.4 GHz Wi-Fi** network.
   > **Important for Wipro bulb owners:** Use **Smart Life** — not the **Wipro Next Smart Home** app — for this pairing step. Wipro Next accounts typically cannot be linked to a Tuya IoT developer project to retrieve the local key. After you have the key, neither mobile app needs to stay running.
2. Open your router admin page and set a **DHCP Address Reservation (Static IP)** for the bulb's MAC address so its local IP (e.g., `192.168.x.x`) stays consistent after router reboots.
3. On your PC, use **[TinyTuya](https://github.com/jasonacox/tinytuya)** (`python -m tinytuya wizard`) following its official setup guide to pull your bulb's `id`, `key`, and `version` (`3.5`). This creates `devices.json`.

*(After extracting the key, swipe Smart Life closed on your phone so it releases the bulb's local TCP slot.)*

---

### Step 2: Windows Setup (`LanGlow.exe`)

1. Download **`LanGlow.exe`** from **[Releases](https://github.com/ufosys/LanGlow/releases/latest)** and place it in its own folder (e.g., `C:\LanGlow`).
2. Copy your `devices.json` into the same folder (or copy `devices.example.json`, rename it to `devices.json`, and fill in your `id`, `key`, `ip`, and `"version": "3.5"`).
3. Launch **`LanGlow.exe`**. When Windows Defender Firewall prompts, allow access on **Private networks**.
4. *(Optional)* To start with Windows, press `Win + R`, type `shell:startup`, and drop a shortcut to `LanGlow.exe` inside that folder.

---

### Step 3: Android Setup (`LanGlow.apk`)

1. Download and install **`LanGlow.apk`** from **[Releases](https://github.com/ufosys/LanGlow/releases/latest)** (allow *Install unknown apps* if prompted).
   * *Samsung One UI note:* If **Auto Blocker** (`Settings → Security and privacy → Auto Blocker`) pauses sideloading, toggle it off briefly to install, then turn it back on.
2. Close **Wipro Next Smart Home** / **Smart Life** on your phone and quit **`LanGlow.exe`** from the Windows tray so the bulb's local connection slot is free.
3. Open **LanGlow → Device setup** and enter:
   * **Device name:** Any friendly label (e.g., `Bedroom Bulb`)
   * **Device ID:** Your `id` from `devices.json`
   * **Local key:** Your 16-character `key` from `devices.json`
   * **Bulb IP:** Your bulb's reserved static IP (e.g., `192.168.x.x`)
4. Tap **Save and connect**. Once the status pill shows **Online • Direct**, long-press your home screen → **Widgets → LanGlow** to add the 4-button widget.
5. Open **Presets → Widget quick colors** anytime to customize **Slot A** and **Slot B** (defaults: **Blue** and **Deep Purple**).

---

### Step 4: Share With Family Phones (QR Code or JSON)

1. On the already-configured phone, open **LanGlow → Setup → Family setup**.
2. Tap **Show Setup QR** to display a high-contrast offline QR code (or tap **Export Setup JSON** to save a file).
3. On the family phone (with `LanGlow.apk` installed), tap **Scan Setup QR** (or **Import Setup JSON**) — credentials auto-fill and connect without manual typing.

> Your QR code and exported JSON contain your bulb's private **Local Key**. Share them only with trusted household members, and avoid posting screenshots or JSON files publicly.

---

### Step 5: Keep the Android Widget Responsive (Recommended Battery Tweaks)

Some Android skins aggressively sleep background apps, which can delay or drop home screen widget taps:

* **Stock / AOSP / Lunaris OS:** `Settings → Apps → LanGlow → App battery usage → Unrestricted`.
* **iQOO / Vivo (Funtouch OS):** Set **LanGlow** to **High background power consumption** / **Unrestricted**, and enable **Autostart** in `iManager → App manager → Autostart` (if shown).
* **Samsung (One UI):** Set `Settings → Apps → LanGlow → Battery → Unrestricted`, and add **LanGlow** under `Settings → Battery → Background usage limits → Never sleeping apps`.
* **Xiaomi / Redmi / Poco (HyperOS / MIUI):** Set Battery saver to **No restrictions** and enable **Autostart**.

---

## Troubleshooting & FAQ

### Bulb shows "Offline" even though it is powered on and on Wi-Fi
Most Tuya Wi-Fi bulbs accept **only one active local TCP connection at a time**. Fully swipe **Smart Life** or **Wipro Next Smart Home** closed from Recents, and quit `LanGlow.exe` from the Windows system tray if testing on Android (or vice versa), then tap refresh and retry. Also verify your phone is on home Wi-Fi rather than mobile data.

### Can I keep using the Wipro Next Smart Home app alongside LanGlow?
Generally no. Extracting the local key requires pairing through **Smart Life** instead of Wipro Next Smart Home, and keeping official apps open in the background can hold the bulb's single local TCP slot and cause offline timeouts.

### How can I control my bulb remotely when I'm away from home Wi-Fi?
LanGlow is designed for fast local LAN control right now. If you need remote control on mobile data, you have three practical options:

| Option | Works With PC Off? | Trade-Off |
| :--- | :--- | :--- |
| **Tailscale VPN (Subnet Router)** | Only if another always-on device (PC, Pi, spare phone) runs Tailscale at home | Free and private; lets LanGlow reach your home LAN IP remotely with no app changes |
| **Smart Life on mobile data** | Yes | Zero setup — just swipe Smart Life closed when back on home Wi-Fi |
| **Tuya Cloud API fallback** | Yes | Not currently built in; Tuya IoT Core free trials also periodically expire and require renewal |

### Bulb stops working after a power cut or router reboot
Your router likely assigned the bulb a new dynamic IP via DHCP. Log into your router admin page, create a **DHCP Address Reservation (Static IP)** for the bulb's MAC address, and update the IP once in LanGlow (or re-scan an updated QR code).

### Bulb randomly drops off Wi-Fi on dual-band routers
Many 2.4 GHz smart bulbs struggle with combined SSIDs (band steering). Try:
* Locking the **2.4 GHz** band to **WPA2-PSK (AES)** (not WPA3-only) and **20 MHz channel width**.
* Separating the 2.4 GHz and 5 GHz SSIDs or disabling Smart Connect for IoT devices.

### Windows `LanGlow.exe` can't reach the bulb
* Confirm your Windows network profile is set to **Private** (not **Public**).
* Verify `LanGlow.exe` is allowed through **Windows Defender Firewall** for Private networks.
* Check that your PC and bulb are on the same LAN subnet (not separated by a Guest Wi-Fi network or AP isolation).

### Android phone fails to connect even on home Wi-Fi
* Active **VPNs**, ad-blockers, or firewall apps without **LAN bypass** enabled can block local `192.168.x.x` traffic.
* Disable "Switch to mobile data when Wi-Fi looks offline" / Wi-Fi Assistant temporarily if your phone routes around local-only requests.

### Widget still shows the old 3-button layout after updating to `v1.0.2`
Some launchers cache widget metadata across in-place upgrades. Remove the LanGlow widget from your home screen and add it back once from the widget picker.

### Will updating `LanGlow.apk` wipe my bulb settings?
No — starting with **`v1.0.1`**, releases are signed with a persistent release keystore so future versions install directly over older signed releases while preserving your bulb config and widget preferences. *(If you are coming from an older `v1.0.0` debug build, do a one-time **Export Setup JSON → uninstall → install latest signed APK → Import Setup JSON**.)*

### What happens if I deny camera permission for QR scanning?
The rest of LanGlow continues working normally — you can still type credentials manually or use **Import Setup JSON** anytime.

### Does LanGlow send my data to any cloud server?
No. During daily operation, LanGlow communicates only between your device and your smart bulb over your home Wi-Fi network. There are no analytics SDKs, ads, accounts, or telemetry services.

---

## Security & Privacy

* **Local credentials stay local:** Do not commit `devices.json`, `snapshot.json`, `tinytuya.json`, `tuya-raw.json`, or signing keystores (`.jks` / `.keystore`) to any public repository. All of these are excluded via `.gitignore`.
* **Local key caution:** Anyone on your Wi-Fi with your bulb's Device ID and 16-character Local Key can control that bulb locally. Only share Setup QR codes and exported JSON files with household members.
* **Persistent APK signing:** Official GitHub Releases are built in GitHub Actions using encrypted repository secrets for consistent release signing.

---

## Building from Source (Developers)

### Windows Executable (`LanGlow.exe`)
```powershell
pip install -r requirements.txt
.\build_exe.bat
```

### Android APK (`LanGlow.apk`)
Open the `android/` folder in Android Studio or build via Gradle (`JDK 17`, `Gradle 8.7`, `Android SDK 34`):

```bash
cd android
gradle testDebugUnitTest
gradle assembleDebug
```

For signed release builds, set the following environment variables (matching the CI workflow in `.github/workflows/build-android-apk.yml`):
* `LANGLOW_KEYSTORE_PATH`
* `LANGLOW_KEYSTORE_PASSWORD`
* `LANGLOW_KEY_ALIAS`
* `LANGLOW_KEY_PASSWORD`

When all four variables are present, `gradle assembleRelease` produces the release-signed APK; otherwise CI safely falls back to `assembleDebug`.

---

## Changelog

### `v1.0.2` — Widget Redesign, 3-Tab Layout, New Logo & About Upgrade
* **4-Button Frosted Home Screen Widget:** Replaced the 3-button layout with **Power**, **White**, and two customizable quick-color buttons (**Blue** and **Deep Purple** by default; swappable to **Red**, **Warm**, **Cyan**, **Amber**, **Pink**, or **Green**). Slimmed the header into a single compact row with icon-only refresh and pure XML translucent frosted styling (no blur shaders or background polling).
* **Clean 3-Tab App Organization:** Split the main dashboard into **Control**, **Presets** (full 2-column mood grid + Widget quick colors picker), and **Timer** (dedicated hardware DPS `26` countdown page) using a Material 3 bottom navigation bar.
* **Dedicated Full-Screen About Page:** Redesigned About experience with a crisp 5-tap light Easter egg (compose glow ring pulse + soft sparkles + haptic tick), 5 tap-to-cycle fun motivation & local-vs-cloud messages, highlights strip, and `ufosys` GitHub / Star links.
* **New Edge-to-Edge App Logo:** Fresh full-bleed adaptive launcher icon, refined monochrome themed-icon silhouette with crisp cutouts, updated in-app bulb mark, and refreshed `web/icon.svg`.

### `v1.0.1` — Offline QR Setup, Material You Themes & Persistent Release Signing
* **Offline QR Family Setup:** Added **Show Setup QR** and portrait-locked **Scan Setup QR** powered by bundled ZXing (no Play Services or internet required), plus unit tests for payload validation.
* **Lunaris OS / Material You Theming:** Added dynamic `drawable-v31` and `drawable-night-v31` widget styles so light and dark modes maintain clean contrast across wallpaper palettes, plus Android 13+ monochrome launcher icon support.
* **Android 16+ Widget Broadcast Safety:** Wrapped widget LAN toggle execution in `goAsync()` with `finally { pendingResult.finish() }` to avoid mid-packet termination on stricter OEM skins (Funtouch OS, One UI).
* **Playful About Section:** Added the first About dialog with a 5-tap bulb Easter egg and GitHub link.
* **Persistent Release Signing:** Configured `release` signingConfig + GitHub Actions secret decoding with automatic cleanup so updates install in place without wiping bulb configuration.
* **Privacy Cleanup:** Replaced personal LAN IP examples in documentation with generic placeholders.

### `v1.0.0` — Initial Release
* **Direct Local Tuya 3.5 Control:** Native local LAN control for Wipro 12.5W RGBCW Smart Bulb (Type B DPS `20–24` + countdown DPS `26`) with no cloud lag.
* **Windows Desktop App (`LanGlow.exe`):** Standalone Windows system tray controller built with Python + TinyTuya.
* **Native Android App (`LanGlow.apk`):** Jetpack Compose app featuring Direct Mode dashboard (on/off, brightness, CCT, RGB color, timer, mood presets), dark/light theme toggle, JSON family setup export/import, and initial 3-button home screen widget.

---

## Contributing & Support

Found a bulb model that works (or needs a slightly different DPS mapping)? Open an **[Issue](https://github.com/ufosys/LanGlow/issues)** or submit a pull request with your bulb's name, TinyTuya `version`, and DPS summary.

If LanGlow made your smart lights faster, consider leaving a **star** on **[github.com/ufosys/LanGlow](https://github.com/ufosys/LanGlow)** — it helps other Wipro and Tuya smart-bulb owners discover local control.

---

## Disclaimer

LanGlow is an independent, unofficial open-source project and is not affiliated with, endorsed by, or connected to Wipro, Wipro Next Smart Home, Smart Life, or Tuya.
