# ESP32 ↔ Android data contract

This is the contract between the ESP32 bridge (`esp32_bridge/esp32_ble_bridge.ino`) and the Android app (`android/`). If the firmware changes, update this file and the parser test (`EcgJsonParserTest`).

## 1. Hardware path

```
STM32 NUCLEO-F446RE --UART 115200 8N1, NDJSON--> ESP32 --BLE notify (NUS)--> Android
```

| STM32 | ESP32 | Note |
|---|---|---|
| PA9 (USART1 TX) | GPIO16 (RX) | result lines |
| PA10 (USART1 RX) | GPIO17 (TX) | reserved for commands |
| GND | GND | common ground required |

Both boards use 3.3 V logic. Pins are constants at the top of the sketch.

## 2. BLE layout (Nordic UART Service)

| Item | Value |
|---|---|
| Advertised name | `ECG-Monitor` (in the scan response) |
| Service | `6E400001-B5A3-F393-E0A9-E50E24DCCA9E` |
| TX characteristic (ESP32 → phone, **notify**) | `6E400003-B5A3-F393-E0A9-E50E24DCCA9E` |
| RX characteristic (phone → ESP32, write) | `6E400002-B5A3-F393-E0A9-E50E24DCCA9E` (reserved) |
| CCCD | `0x2902` (the app writes `01 00` to enable notifications) |

The app finds the device if it advertises the service UUID **or** its name starts with `ECG`.
The 128-bit UUID (18 bytes) and the name (13 bytes) do not both fit in the 31-byte advertisement, so the sketch puts the name in the scan response.

### MTU

The app requests MTU 247 after connecting. One notification carries at most `MTU − 3` bytes (244 at MTU 247, only 20 at the default MTU 23). The sketch splits each line into chunks of that size.

## 3. Framing

- **NDJSON**: one JSON object per line, UTF-8, ends with `\n` (`\r\n` is also accepted).
- A line may arrive split over several notifications, and one notification may contain several lines. The app buffers bytes and parses only complete lines.
- Lines longer than 4096 bytes without a newline are dropped as garbage.
- One line every 5 s (one rhythm window result).

## 4. JSON schema v1

```json
{"v":1,"seq":42,"t":210000,"lead_off":false,
 "quality":{"label":"Good","conf":0.97},
 "rhythm":{"label":"Normal","conf":0.91},
 "beats":{"N":6,"S":0,"V":1},
 "hr":72}
```

| Field | Type | Required | Notes |
|---|---|---|---|
| `v` | int | no | Schema version, default 1 |
| `seq` | int | no | Counter; gaps are counted on the Device screen |
| `t` | long | no | Device uptime in ms. The app also stores its own phone time |
| `lead_off` | bool (or 0/1) | **yes** | `true` = electrode off |
| `quality.label` | string | **yes** | `Good`, `Usable`, `Bad` (case-insensitive) |
| `quality.conf` | float 0..1 | no | clamped to 0..1 |
| `rhythm.label` | string | **yes** | `Normal`, `AF`, `Other` (case-insensitive) |
| `rhythm.conf` | float 0..1 | no | clamped to 0..1 |
| `beats.N/S/V` | int | no | beats in this window; negative values become 0 |
| `hr` | int | no | bpm; values outside 1..300 are ignored |

Tolerance rules: unknown fields are ignored; unknown labels become `Unknown` (shown as unknown, never as Normal); a flat form `"quality":"Good"` is also accepted. A line that is not a JSON object or misses a required field is counted as a **bad frame** and skipped. The app never crashes on bad input.

## 5. Meaning in the app

- A reading is **valid** only if `lead_off == false` and quality is `Good` or `Usable`.
- Invalid readings never count toward rhythm alerts and reset the AF streak.
- AF alert (default): 3 valid `AF` windows in a row (~15 s).

## 6. Example lines for testing

```
{"v":1,"seq":1,"t":5000,"lead_off":false,"quality":{"label":"Good","conf":0.97},"rhythm":{"label":"Normal","conf":0.91},"beats":{"N":6,"S":0,"V":0},"hr":72}
{"v":1,"seq":2,"t":10000,"lead_off":false,"quality":{"label":"Usable","conf":0.81},"rhythm":{"label":"AF","conf":0.77},"beats":{"N":8,"S":1,"V":0},"hr":104}
{"v":1,"seq":3,"t":15000,"lead_off":true,"quality":{"label":"Bad","conf":0.99},"rhythm":{"label":"Other","conf":0.40},"beats":{"N":0,"S":0,"V":0}}
```

## 7. STM32 side (what the firmware must print)

```c
// every 5 s, after the three models ran:
printf("{\"v\":1,\"seq\":%lu,\"t\":%lu,\"lead_off\":%s,"
       "\"quality\":{\"label\":\"%s\",\"conf\":%.2f},"
       "\"rhythm\":{\"label\":\"%s\",\"conf\":%.2f},"
       "\"beats\":{\"N\":%d,\"S\":%d,\"V\":%d},\"hr\":%d}\n", ...);
```

Make sure the line ends with `\n` and is sent on USART1 (PA9) at 115200 baud.

## 7. Live waveform lines (optional)

Interleaved with the JSON lines, on the same TX characteristic and `\n` framing:

```
W,<seq>,<s1>,<s2>,...,<sN>
```

- `seq`: batch counter 0..65535 (wraps). `s1..sN`: band-pass filtered int16 samples at **125 Hz** (STM32 250 Hz decimated by 2), normally N = 25 (one line per 200 ms, ~150 bytes, one notification at MTU 247).
- Lines starting with `W,` never count as frames or parse errors. Malformed ones are dropped silently. At most 64 samples per line.
- The Live screen plays the samples out at 125 Hz in a scrolling 5 s graph (auto-scaled, ~0.3 s jitter buffer).
