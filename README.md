# Edge-AI ECG Monitor – Android companion app

Capstone project by **Shoumik Zaman Rongon** (ID 2201180, Dept. of EEE, RUET).

An STM32 NUCLEO-F446RE samples ECG at 250 Hz and runs three int8 neural networks on the microcontroller (signal quality, beat type N/S/V, 10 s rhythm Normal/AF/Other). An ESP32 forwards the results over Bluetooth LE to this Android app.

> **Research/educational prototype. Not a medical device. Not for diagnosis or treatment decisions.**

| Folder | Content |
|---|---|
| [`android/`](android/README.md) | Kotlin + Jetpack Compose app (Live, History, Device, Settings, Demo mode) |
| [`desktop/`](desktop/README.md) | Windows app (`.exe`) with the same screens; reuses the Android code |
| [`esp32_bridge/`](esp32_bridge/esp32_ble_bridge.ino) | ESP32 sketch: UART → BLE (Nordic UART Service), with a fake-data mode |
| [`docs/ESP32_CONTRACT.md`](docs/ESP32_CONTRACT.md) | BLE UUIDs, framing, JSON schema, wiring |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Layers, data flow diagram, key decisions, tests |

**Download the APK:** Actions → latest *Android CI* run → Artifacts → `ecg-edge-monitor-debug-apk`.

## Model performance (unseen patients)

| Model | Result |
|---|---|
| Signal quality | 98.2 % accuracy |
| Beat type | 88.6 % accuracy (S-beat F1 0.12, V-beat recall 0.96) |
| Rhythm (10 s) | 79.3 % accuracy (AF F1 0.76) |

Because of these limits the app shows results as **screening hints**, puts signal trust first, and never raises rhythm alerts from noisy or lead-off readings.
