# ECG Edge Monitor – Windows app

The Windows version of the Android app: same screens, same features, same Demo mode.

> **Research/educational prototype. Not a medical device. Not for diagnosis or treatment decisions.**

## Install

1. Run `ECG-Edge-Monitor-Setup.exe` (Windows 10 or 11, 64-bit). No admin password is needed.
2. If Windows shows "Windows protected your PC", click **More info → Run anyway**. The installer is not signed with a paid certificate.
3. Start **ECG Edge Monitor** from the desktop or the Start menu.

Remove it in **Windows Settings → Apps**. The history stays in `%LOCALAPPDATA%\ECG Edge Monitor Data`; delete that folder to remove it too.

## Connect to the real device

1. Turn on Bluetooth on the PC and power the ESP32 (see `docs/ESP32_CONTRACT.md`).
2. **Device** → turn **Demo mode** off → **Scan** → click **ECG-Monitor**. You do not need to pair it in Windows Settings.
3. **Live** → **Start**. The ESP32 accepts one connection, so disconnect the phone app first.

## How it is built

`build.gradle.kts` takes the shared Kotlin files (screens, view models, parsers, database, alert rules, Demo mode) and `strings.xml` straight from `../android` at build time. A change in the Android app is therefore also in the next Windows build. Only these parts are Windows-specific and live in `src/main`:

| Part | Android | Windows |
|---|---|---|
| Bluetooth LE | `BluetoothGatt` | [Kable](https://github.com/JuulLabs/kable) on the Windows Bluetooth API |
| Dependency injection | Hilt | `di/AppGraph.kt` |
| Keep running | Foreground service | System tray icon, and the PC stays awake while monitoring |
| Alerts | Notifications | Pop-up window at the bottom right, optional sound |
| CSV export | Share sheet | "Save as" dialog |
| Wording about phones | `strings.xml` | `src/main/strings/strings_windows.xml` |

A few small files under `androidx/` and `dagger/` give the shared screens the Android function names they expect (`stringResource`, `LocalContext`, `hiltViewModel`).

```bash
cd desktop
./gradlew run                 # start the app
./gradlew test                # shared Android tests + Windows tests
./gradlew packageReleaseExe   # installer, only on Windows -> build/compose/binaries/main-release/exe
```

JDK 17 or newer is required. GitHub Actions (**Windows CI**) runs the tests, builds the installer, installs it and checks that the window opens. Raise `appVersion` in `build.gradle.kts` for each new installer.
