# Android app architecture

Kotlin, Jetpack Compose (Material 3), MVVM with unidirectional data flow, Coroutines/Flow, Hilt, Room, DataStore.

## Layers and packages (`com.rongon.ecgmonitor`)

| Package | Role | Android-free? |
|---|---|---|
| `domain.model` | `EcgReading`, labels, connection state, alert types, settings models | yes |
| `domain.alert` | `AlertEngine` – all alert rules, injectable clock | yes |
| `domain.stats` | `SessionStatsCalculator` – % time per rhythm, AF episodes | yes |
| `data.parser` | `EcgJsonParser` (tolerant NDJSON parser), `LineAssembler` (byte → line) | yes |
| `data.export` | `CsvExporter` | yes |
| `transport` | `EcgTransport` interface, `LineBasedTransport` base, `ble/`, `demo/` | base: yes |
| `data.db` | Room entities, DAOs, mappers | no |
| `data.settings` | DataStore-backed `SettingsRepository` | no |
| `data.repo` | `MonitorRepository` (live pipeline), `HistoryRepository` | no |
| `service` | `MonitoringService` (foreground, `connectedDevice`), `AlertNotifier` | no |
| `ui` | Compose screens + ViewModels (`live`, `history`, `device`, `settings`, `about`) | no |

The pure-Kotlin parts hold the important logic and are covered by JVM unit tests.

## Data flow

```mermaid
flowchart LR
    STM32["STM32<br/>3 int8 models"] -- "UART NDJSON" --> ESP32
    ESP32 -- "BLE notify (NUS)" --> BLE[BleTransport]
    DEMO[DemoTransport<br/>scripted scenarios] --> LBT
    BLE --> LBT["LineBasedTransport<br/>LineAssembler + EcgJsonParser"]
    LBT -- "Flow&lt;EcgReading&gt;" --> REPO[MonitorRepository]
    REPO --> ROOM[(Room<br/>sessions, readings, alerts)]
    REPO --> ENGINE[AlertEngine]
    ENGINE -- AlertEvent --> NOTIF[AlertNotifier<br/>notifications]
    REPO -- StateFlow --> VM[ViewModels]
    ROOM --> HIST[HistoryRepository] --> VM
    VM --> UI[Compose screens]
    SVC[MonitoringService<br/>foreground] -- start/stop --> REPO
    UI -- start/stop intent --> SVC
```

## Key decisions

- **One transport interface.** BLE and Demo both produce raw NDJSON bytes and share the same re-assembly and parser code, so Demo mode tests the real pipeline. Wi-Fi (WebSocket) can be added as a third `LineBasedTransport` later without touching the UI.
- **Service owns the lifetime, repository owns the state.** `MonitoringService` keeps the process alive with a foreground notification and calls `MonitorRepository.start/stop`. Screens observe the repository's `StateFlow`s, never the service.
- **Trust first.** `EcgReading.isValid` (lead on and quality Good/Usable) gates everything rhythm-related: the Live screen hides the rhythm, statistics skip it, and `AlertEngine` resets the AF streak.
- **Alert engine is pure Kotlin** with an injectable clock: streaks, sliding windows, time-based rules, per-type cooldown, de-duplication and `Cleared` events are unit-tested.
- **Native `BluetoothGatt`** (no extra library): MTU 247, CCCD write, exponential backoff reconnect 1 s → 30 s, RSSI polling every 10 s.
- **Charts are drawn with Compose `Canvas`** (timeline strip, donut, stacked beat bars) – no chart library dependency, small APK, full control of accessible descriptions.
- **Privacy:** no `INTERNET` permission, `allowBackup=false`, backup/transfer rules exclude all data, verbose logs stripped by R8 in release.
- **Process death:** settings (including "monitoring was on" and the last device) live in DataStore; the service is `START_STICKY` and resumes monitoring; sessions left open by a crash are closed on the next start.
- **Room schema** is exported to `android/app/schemas/` (version 1) so future versions can add migrations.

## Testing

| Test | Where |
|---|---|
| Parser: valid, missing optional, unknown label, malformed, clamping | `EcgJsonParserTest` |
| Framing: split packets, two lines in a chunk, CRLF, garbage, UTF-8 split | `LineAssemblerTest` |
| Alert engine: streak, reset on Bad/lead-off, cooldown, de-dup, time rules | `AlertEngineTest` |
| Fake transport + Turbine: counters, gaps, connection states | `LineBasedTransportTest` |
| Demo scenarios produce every state and valid JSON | `DemoScriptTest` |
| Session statistics and CSV | `SessionStatsCalculatorTest` |
| Compose UI: lead-off/bad banners, AF wording, Start button | `androidTest/.../LiveContentTest` |
