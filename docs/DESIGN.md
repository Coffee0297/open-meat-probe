# Design

How Open Meat Probe is put together. `reference/` (the original web app and its tests) is the
behavioural specification; this file says where each part of it lives in the Android app.

Package root: `io.github.coffee0297.openmeatprobe` (`.core` in the `:core` module).

## Modules

| Module | Kind | Holds |
|---|---|---|
| `:core` | Kotlin/JVM, no Android | protocol, estimates, carry-over, rest tracking, cook state machine, presets, food safety, units |
| `:app` | Android application | Bluetooth, simulated thermometer, foreground service, Room, DataStore, Compose UI |

## `:core`

| File | Ported from `reference/core.js` | Notes |
|---|---|---|
| `protocol/Frames.kt` | `parseFrame`, `build*Frame`, `xor`, `withChecksum`, `hex`, `battLevel` | `sealed interface InFrame { Probe, Base, Version, Unknown }`; `buildVersionRequest()` = `CC AA 0A FF 00 00 00 00 00 93`. No builder for type `FD`. |
| `estimate/HeatTables.kt` | `TPL` | the three tables verbatim |
| `estimate/Eta.kt` | `theta`, `thetaInv`, `regress`, `fitModel`, `modelTemp`, `predictEta`, `forecast` | `Sample(t: Double /* s */, c: Double)`, `Shape { FLAT("flad"), OBLONG("aflang"), ROUND("rund") }`, `EtaState { NEED_DATA, TOO_EARLY, REACHED, OVEN_TOO_COLD, NOT_RISING, NO_GOAL, OK }`, `EtaMethod { MODEL, LINE, BLEND }` |
| `estimate/CarryOver.kt` | `radiusCm`, `carryOverK`, `pullTemp`, `updateCalib`, `restPeak` | `RestMethod { UNCOVERED, FOIL, WRAPPED }` |
| `cook/CookEngine.kt` | the web app's `onProbe`, `recompute`, `checkAlerts`, `markPulled`, `undoPull`, `finishRest`, `tick` | pure state machine, time passed in; see below |
| `cook/SetpointTracker.kt` | `sendTarget`, `pending` | SENT → CONFIRMED when a probe frame echoes the value, SILENT after 6 s |
| `presets/Presets.kt` | new | own table, cited sources |
| `foodsafety/Pasteurization.kt` | new | cited official table, tests against it |
| `Units.kt` | new | °C/°F conversion and rounding |

Constants, table values and thresholds are copied exactly. Danish state ids from the JS
(`mangler-data`, `naaet`, …) become the English enum names above.

### Cook state machine (`CookEngine`)

Input events: `onProbe(frame, nowMs)`, `onBase(frame, nowMs)`, `tick(nowMs, lastHeardMs, linkState)`,
`setPlan(plan)`, `markPulled(nowMs)`, `undoPull()`. Output: an immutable `CookState` (phase, samples,
plan result `k/pullC/riseC`, ETA prediction and the time it was made, rest peak, result) plus a list
of `AlertEvent`s raised by that call.

- Phases: `COOKING` → `RESTING` (user says the meat is out) → `DONE` (peak detected and at least
  300 s since the pull). `undoPull` returns to `COOKING` and keeps the pull alert fired.
- Sampling: append a sample when 15 s have passed or the temperature changed; same `t` overwrites.
- Alerts (each fires once, re-arms as in the web app): `PULL` (core ≥ rounded pull temp; re-arms
  below pull − 1), `FIVE_MINUTES` (remaining ≤ 300 s; re-arms above 480 s), `SIGNAL_LOST`
  (probe `noSignal`), `CONNECTION_LOST` (link lost, or nothing heard for 90 s), `LOW_BATTERY`
  (probe or base level 0 / low-battery bit), `DEVICE_ALARM` (base alarm bit), `REST_PEAK`,
  `CUSTOM` (milestone 6). `PULL`, `SIGNAL_LOST`, `CONNECTION_LOST`, `DEVICE_ALARM` loop until
  stopped; the rest are single notes.
- On `DONE` the calibration factor for the shape is updated with `updateCalib` and returned so the
  app can store it; undo restores the previous factor.

## `:app`

```
ble/      ThermometerLink (interface), GattThermometerLink, SimulatedThermometerLink,
          GattQueue, Scanner, Uuids
cook/     CookController (owns the link + CookEngine, sync loop, writes, persistence)
service/  CookService (foreground, type connectedDevice), Notifications, AlarmPlayer
data/     Room: CookEntity, ReadingEntity, NoteEntity, CalibrationEntity, CustomAlertEntity;
          SettingsRepository (DataStore)
ui/       MainActivity (single), Navigation, screens: Start, Scan, Live, Plan, Chart,
          History, CookDetail, Diagnostics, Settings, BaseControls, Alerts; AlarmActivity is the
          same activity shown over the lock screen for the pull alarm
```

### Bluetooth

- `ThermometerLink`: `state: StateFlow<LinkState>`, `incoming: SharedFlow<ByteArray>`,
  `suspend fun write(frame: ByteArray): Boolean`, `connect(address)`, `disconnect()`.
- `GattThermometerLink`: `connectGatt(ctx, false, cb, TRANSPORT_LE)`; one `GattQueue` (a channel /
  mutex that waits for each callback) for discover, notify-enable (CCCD `0x2902` = `01 00`) and
  writes (`WRITE_TYPE_NO_RESPONSE`). Writes go only to the command characteristic of service
  `01020304-0506-1000-8000-00805f9b34fb`; the link refuses anything else, and never touches
  `f000ffc0-…` (firmware update), `0xFEE0`, Device Information or Battery.
- Reconnect after an unexpected loss with back-off `min(30 s, 2 s · 2^n)`; remembered address in
  DataStore; scanning filters advertised names containing `JOYBIBIQ`.
- Sync: after connecting send `BB` every 3 s until `FF`, `0F` and `01` have been received
  (at most 10 tries).
- Setpoint: echo the probe's last frame with a new alarm byte; confirm by the echo, else report
  "not confirmed". Silence: send `0F` with alarm and timer bits cleared, up to 6 times 300 ms apart,
  stopping when a base frame shows the alarm bit cleared.
- `SimulatedThermometerLink`: the web app's demo (`startDemo`) — base + probe frame every 500 ms
  real time, clock 40× faster, answers setpoint and silence writes. The cook clock is injected so
  the engine sees simulated time.

### Persistence

Room: a cook row per cook (plan, phase, pull, result, simulated flag), readings (cook, t, °C,
probe), notes (cook, t, text, optional photo file in app storage), calibration per shape, custom
alerts. DataStore: unit, theme, per-alert switches, last device, auto-send setpoint, plan defaults.
Simulated cooks are kept out of history.

No INTERNET permission, no analytics, no accounts.

## Milestone 3 notes (how it was built)

- All `:core` code uses the single package `io.github.coffee0297.openmeatprobe.core` (the `cook/` folder is only a
  folder). `LinkState { DISCONNECTED, CONNECTING, CONNECTED, RECONNECTING, SIMULATED }` lives in `:core` because
  the engine's `tick` needs it. `CookEngine.tick(nowMs, lastHeardMs, link)`; `onBase(frame, nowMs, otherLoopingAlarm)`.
- Engine events are `AlertEvent(kind, cleared, tempC, riseC)`: raised, or cleared (signal back, connection back).
  Per-alert switches are `AlertSettings(enabled)` passed to the engine; a disabled kind still updates its re-arm
  state but raises nothing. The calibration change is `CookState.calibration` (previous and updated factor); undo
  restores the previous factor in the engine's plan.
- `CookController` is plain Kotlin (no Android classes) and takes a `LinkFactory`, a `DeviceStore` and a `Clock`, so
  it is unit-tested on the JVM with a fake link and virtual time (no Robolectric). The cook runs on the active
  link's clock, so the simulated thermometer's 40x clock reaches the engine.
- `ThermometerLink` also has `clock` and `simulated`. The foreground service is only started when the Bluetooth
  permission is granted (the connectedDevice type needs it), so a pure simulation without permissions runs in the
  app only.
- Decoded frame text in Diagnostics and in the shared file is plain English in code (technical output), not in
  string resources.

## Milestone 4 notes (how it was built)

- Pure logic stays in `:core`: `PlanHints.of` (the plan card's hint cases), `Heroes.of` (lead / time to pull / range /
  rest / done lines as `HeroMsg(key, numbers)`), `Rail` (scale, pull-mark rule) and `NumberInput.parse` (comma or dot).
  The app maps the keys to strings in `ui/HeroText.kt`; all temperatures reach the UI in °C and are converted by
  `Format` (`deg`, `degUnit`, `delta`) with the DataStore unit. Differences (carry-over, rise) use the 9/5 factor only.
- The plan lives on the live screen (as in the web app) and on a separate Plan screen reachable from the start
  screen. Edits go to `AppContainer.updatePlan`, which updates the running engine (`CookController.setPlan`) and
  stores the plan fields in DataStore. The calibration factor is never part of the stored plan: `CookController`
  overwrites `plan.calib` from its per-shape map, which is loaded from Room (`CalibrationEntity` / `CalibrationDao`,
  database version 1, schema exported to `app/schemas`, KSP). The controller stores the engine's updated factor
  when a rest finishes and writes the previous one back on undo.
- `CookController` gained `setAlerts`, `nudgeSetpoint` (-/+ with a 700 ms debounce, exposed as
  `ControllerState.draftTargetC`), `usePullAsSetpoint`, public `silenceBase` with `ControllerState.silenceFailed`
  (the base still alarmed after the 6 attempts), and `nowMs` in the state (for the clock time of the estimate).
  Auto-send runs after each probe frame and after a plan change; `autoSendValue` now allows a resend at exactly
  5 s (`>=`).
- Deviations: the -/+ buttons step one whole °C also when the display is °F (the thermometer takes whole °C, so a
  step is 1.8 °F). The plan's weight and thickness stay in kg and cm. "New cook" asks in a dialog instead of
  changing the button text. The rail is drawn with a Compose Canvas (ticks every 10 degrees of the displayed unit's
  value of the °C scale, goal mark, "out" mark only when carry-over matters and the pull is 2 or more degrees under
  the goal). The chart, history, notes and custom alerts are later milestones.
- `AppContainer.simulatedSpeed` is a test hook: the instrumented test runs the simulated clock at 120x so the pull
  alarm appears after about 40 s instead of two minutes (above about 180x frames are more than 90 simulated seconds
  apart and the engine reports a lost connection).
- CI has a second job, `UI tests (emulator)`, that runs `:app:connectedDebugAndroidTest` on an API 34 x86_64
  emulator (reactivecircus/android-emulator-runner, KVM enabled first).
