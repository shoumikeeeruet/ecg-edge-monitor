# ECG Edge Monitor – Android app

Companion app for the Edge-AI ECG capstone. It receives the on-device AI results from the ESP32 over Bluetooth LE, shows them live, keeps a local history and raises alerts.

> **Research/educational prototype. Not a medical device. Not for diagnosis or treatment decisions.**

## Get the APK (no setup)

Every push builds a debug APK on GitHub Actions:

1. Open the repository → **Actions** → latest **Android CI** run.
2. Under **Artifacts**, download `ecg-edge-monitor-debug-apk` and unzip it.
3. Copy `app-debug.apk` to the phone and open it (allow "Install unknown apps" for your file manager).

## Build it yourself (about 10 minutes)

Requirements: Android Studio (Ladybug or newer) **or** JDK 17 + Android SDK 35.

```bash
cd android
./gradlew assembleDebug          # APK -> app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # JVM unit tests
./gradlew lintDebug              # Android lint
./gradlew installDebug           # install on a connected phone (USB debugging on)
./gradlew connectedDebugAndroidTest   # Compose UI tests on a phone/emulator
```

In Android Studio: **File → Open → `android/`**, wait for Gradle sync, press **Run**.

## Run without hardware (Demo mode)

1. Open the app and accept the disclaimer.
2. **Device** tab → turn on **Demo mode** (it is on by default) and pick a scenario:
   - **Full tour** – 4-minute loop through every state (good → usable → noisy → lead-off → AF → other → V beats)
   - **Normal**, **AF episode**, **Noisy signal**, **Lead-off**
3. **Live** tab → **Start**. A result arrives every 5 s, exactly like the real device.

Demo data goes through the same byte re-assembly, JSON parser, storage and alert engine as real data.

## Connect to the real device

1. Flash `esp32_bridge/esp32_ble_bridge.ino` to the ESP32 (set `FAKE_DATA_MODE 1` to test without the STM32).
2. Wire STM32 PA9 → ESP32 GPIO16, PA10 ← GPIO17, GND–GND (see `docs/ESP32_CONTRACT.md`).
3. App → **Device** → turn **Demo mode** off → allow Bluetooth → **Scan** → tap **ECG-Monitor**.
4. **Live** → **Start**. The app reconnects by itself if the ESP32 resets.

For alerts with the screen off, allow notifications and follow **Settings → Battery help** on phones that kill background apps.

## Screens

| Screen | What it shows |
|---|---|
| Live | Connection chip, **signal trust** card (Good/Usable/Bad/lead-off, colour + icon + text), rhythm (hidden when unreliable), heart rate, N/S/V beats (window and session), 5-minute trend |
| History | Range/AF-only/hide-bad filters, rhythm donut, quality/rhythm timeline, beat bars, sessions list, CSV export, delete all |
| Session details | Duration, % time per rhythm, AF episodes, longest AF, beats, % bad quality, alerts, export, delete |
| Device | Demo mode + scenario, scan/connect/forget, RSSI, MTU, last seen, frames, bad frames, sequence gaps |
| Settings | Transport, alert rules, sound/vibration, theme, retention (auto-purge), clear data, battery help, About |

## Screenshots

_Add screenshots here (Live – Good, Live – Lead-off, Live – AF, History, Device)._

## Release build

The release build type uses R8 shrinking. Signing keys are never committed; the build reads them from environment variables:

```bash
keytool -genkey -v -keystore ~/ecg-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias ecg
export ECG_KEYSTORE_PATH=~/ecg-release.jks ECG_KEYSTORE_PASSWORD=*** ECG_KEY_ALIAS=ecg ECG_KEY_PASSWORD=***
./gradlew assembleRelease
```

Without these variables `assembleRelease` produces an unsigned APK.

## Versions

AGP 8.10.1 · Gradle 8.14.3 · Kotlin 2.1.21 · Compose BOM 2025.05.01 · Hilt 2.56.2 · Room 2.7.1 · minSdk 26 · target/compile SDK 35. All versions are pinned in `gradle/libs.versions.toml`.

More details: `../docs/ARCHITECTURE.md`, `../docs/ESP32_CONTRACT.md`.
