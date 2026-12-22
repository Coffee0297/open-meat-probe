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

## Milestone 5 notes (how it was built)

- **Chart**: `ui/chart/CookChart.kt`, a Compose Canvas port of `drawChart` (no chart library). The y scale is `Rail.scale`
  (same as the rail), the time axis `ChartMath.tMax` / `stepMinutes` in `:core` (at least 10 minutes, last reading + 5 %,
  forecast end + 8 %, at most 5 labels). Measured curve solid, forecast (`Eta.forecast`, 18 points, only while more than
  30 s remain and the estimate is OK) dotted, goal line solid, pull temperature dashed (only when carry-over exceeds
  0.5 degrees), pull time as a vertical dotted line, dot at the latest reading, notes as dots on the time axis (tap one to
  open it). The `contentDescription` reads "Cook chart. Core temperature now ..., goal ..., about ... left, notes: n".
  The legend sentences follow what is drawn. History rows use `MiniChart` (line and goal only).
- **Database version 2** (`MIGRATION_1_2`, schemas 1.json and 2.json in `app/schemas`, also used as androidTest assets):
  `cook` (id, startMs, simulated, title, plan fields ovenC/goalC/shape/weightKg/thicknessCm/rest, phase, pullT/pullC/pullRise,
  peakC/riseC, ended), `reading` (cookId, t, c, probe; unique on cookId+t, replace on conflict, cascade delete), `note`
  (cookId, t, text, photoPath nullable, cascade delete). Times are seconds since `cook.startMs` (epoch ms).
- **Writing**: `CookController` queues every write on one channel (ordered): the cook row when the first reading arrives
  and when phase, pull, result or plan change; new readings in batches (the last stored reading is rewritten if the same
  second was overwritten); notes. A cook is real unless it was started with `startSimulated`; simulated cooks and their
  notes live in memory only and their photo files are not kept in history. Starting another cook (`newCook`, or the
  simulator) marks the stored cook `ended`; it stays in history. Disconnecting a real cook does not end it.
- **Resume**: `CookController.resume()` (called by `AppContainer` after the calibrations load) restores the latest real,
  not-ended cook through `CookEngine.restore` when its last reading is less than 8 hours old (`now - (start + lastT)`).
  A restored cook does not re-raise the pull alert and never re-updates the calibration. The start screen then says the
  cook is saved; connecting carries on with the same cook and appends readings.
- **Notes**: `addNote(text, photoPath)` pins a note at the cook's current second (never before the last reading). Quick
  chips fill the text field. Photos: Photo Picker (`PickVisualMedia`, copied to `files/photos/`) or `TakePicture` into a
  `FileProvider` uri in the same folder; no CAMERA permission is declared. Photos are shown upright using EXIF.
  Notes appear on the chart, in a list under it (live and detail) and open in a dialog with the photo.
- **CSV** (`CookCsv` in `:core`, share sheet via `Export`, FileProvider `cache/exports/`, `ACTION_SEND` `text/csv`):
  UTF-8, `;` separator, CRLF. File name `open-meat-probe-YYYY-MM-DD-HH-mm.csv` from the start time (UTC).
  Block 1: header `seconds;iso_time;core_c;phase;probe`, one row per reading, `iso_time` UTC with milliseconds,
  `phase` is `cooking` or `resting` (from the pull time on), `probe` is 1. If there are notes, an empty line follows and
  block 2: header `seconds;iso_time;note;photo`, one row per note (text quoted when it holds `;`, `"` or a line break; the
  photo column is the file name). Available from the live screen (also for a simulated cook, from memory) and cook detail.
- **History** (start screen button): list with date, duration, goal, peak, thumbnail; detail has the full chart, plan,
  pull and result, notes with photos, CSV export, delete (confirm dialog, also deletes the photo files) and
  "Cook this again", which copies the stored plan into the current plan (the calibration stays per shape) and returns
  to the start screen, or to the live screen when a thermometer is connected.
- Tests: `ChartAndCsvTest` (core), `CookPersistenceTest` (JVM, fake DAO), androidTest `CookDaoTest` (in-memory Room),
  `MigrationTest` (`MigrationTestHelper`, 1 to 2), `NotesAndHistoryTest` (simulated cook, note, history empty state).

## Milestone 6 notes (how it was built)

- **Presets** (`presets/Presets.kt`): meat, cut and doneness give the finished temperature, shape and rest method;
  choosing one fills the plan (`Presets.apply`) and sets the food-safety category. `Preset.belowSafeMinimum` is computed
  from the USDA minimum (`goalC < safeMinC`), so a level below it stays selectable but is marked "below USDA minimum"
  in the chip and with a warning line. The culinary doneness numbers are this project's own, rounded to whole degrees.
  Food-safety minimums (published degrees F, converted in code, compared exactly): beef, pork, veal and lamb cuts, ham
  and fish 145 F (62.8 C); ground meats 160 F (71.1 C); all poultry 165 F (73.9 C). Source: USDA FSIS "Safe Minimum
  Internal Temperature Chart" (https://www.fsis.usda.gov/food-safety/safe-food-handling-and-preparation/food-safety-basics/safe-temperature-chart),
  fetched and read in a browser on 2026-12-21 (an earlier automated fetch got HTTP 403). Because 71 C is below 71.1 C,
  the ground-meat presets finish at 72 C.
- **Pasteurisation** (`foodsafety/Pasteurization.kt`): tables are kept in published degrees F and converted to C in
  code: Table 2 (meat, 7-log column, FSIS-GD-2021-14 p.35) and the derived poultry maximum of Tables 3 and 4 (12 % fat,
  p.37-38, the derivation follows p.36 and p.39). Each reading is evaluated as (reading - 0.5 C), because the thermometer
  reports whole degrees with unknown rounding. For each interval the temperature is the lower of the two,
  the row is the last table row at or below it (never interpolated up; below the lowest row counts nothing), and
  `fraction += dt / required`. The "instant" row (70 C meat, 74 C poultry, as published) counts only for an interval whose
  both endpoints are at or above it, and finishes the cook once such intervals have followed each other for 30 s.
  Intervals longer than 90 s count for nothing and break that run (lost connection, resumed cook). The "held X of Y min at
  or above T" line uses the row of the latest reading (for the instant row: the run so far out of 30 s). The card is guidance only: the guideline is written for industrial plants and
  assumes humidity and come-up conditions a probe cannot measure.
- **Custom alerts**: `CustomAlert` / `CustomAlertEvaluator` in `:core`, stored in Room (`custom_alert`), evaluated by
  `CookEngine` on every probe 1 frame and every tick (so a time alert fires without a new reading) and raised as
  `AlertKind.CUSTOM` with the label through the normal alarm path. CUSTOM has a switch in Settings. A condition that
  already holds when an alert is added or a cook is restored does not fire. "Falls to" only arms after the
  temperature has been above the value. Only probe 1 is evaluated.
- **Base controls**: `Frames.buildBaseFrame` is called with the base's CURRENT status (alarm bit included) and one field
  changed; nothing is sent before a base frame has arrived. `BaseControlTracker` confirms from the next base frames
  (sound, unit); SENT, CONFIRMED, SILENT after 6 s like the setpoint. There is no timer control: starting the base
  timer makes the base beep at once and its correct use is unknown (docs/PROTOCOL.md); the card points to custom alerts.
- **Probe 2**: frames of type 02 are kept out of the engine (ETA and plan stay on probe 1): the controller holds the
  latest frame, a sample list and its own setpoint tracker; readings are stored with `probe = 2` and drawn as a
  thinner second curve. Room version 3 (`MIGRATION_2_3`): `cook.category`, `custom_alert`, and the reading index is now
  unique on (cookId, probe, t); every query for probe 1 filters `probe = 1`. The live screen and Diagnostics show the
  base's probe count and, when it is not 1, a hint to share diagnostics. CSV export still holds probe 1 only.
- **Simulator**: `SimulatedThermometerLink(probe2 = true)` also emits probe 2 frames and a probe count of 2; the base
  frame now carries real sound, unit, timer and timer flags and honours `0F` writes. `AppContainer.simulatedProbe2` is
  the test hook.
- Tests: `PresetsTest`, `PasteurizationTest` (every table row), `CustomAlertTest` (also base tracker) in `:core`;
  `Milestone6ControllerTest` (JVM, fake link); androidTest `Milestone6FlowTest`, `MigrationTest` 2 to 3, `CookDaoTest`.


## Milestone 7 notes (how it was built)

- **Danish**: `values-da/strings.xml` has every key of `values/strings.xml` (default English, the system language
  picks Danish). Wording that exists in the web app (`reference/stegetermometer.html`) is reused word for word. Counts use
  plurals (`chart_desc_notes`, `probe_variant_hint`). Decoded frames in Diagnostics are re-decoded from the stored hex
  with string resources (`ui/FrameText`); the log entries and the shared diagnostics file stay English on purpose.
  Checks: `TranslationParityTest` (keys and placeholders), lint `MissingTranslation` is an error, androidTest
  `DanishLocaleTest` (start screen in `da-DK` and `en-US`).
- **Accessibility**: section titles and app bars are semantic headings; core temperature is a polite live region, the
  alarm banner an assertive one; icons have descriptions (decorative ones `null`); buttons are at least 48 dp; the hero
  text is 56 sp and stacks the rail below the text when the font scale is above 1.3; all screens scroll; colours come
  from the Material scheme (light and dark). Not measured with a screen reader or at 200 % on a device.
- **Release**: `app/build.gradle.kts` reads `RELEASE_KEYSTORE_FILE`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`,
  `RELEASE_KEY_PASSWORD`; without them the release APK is unsigned. R8 minify and resource shrinking are on
  (`proguard-rules.pro` only keeps line numbers). The key (RSA 4096, 10950 days, alias `openmeatprobe`) lives in the
  GitHub secrets and in a backup folder outside the repo; `*.jks` is git-ignored. `.github/workflows/release.yml` runs on
  tags `v*`: tests, decode key, `assembleRelease`, `apksigner verify`, release with the APK and a `.sha256`.
- **Food-safety figures**: USDA chart read 2026-12-21 (see Milestone 6 notes); ground-meat presets finish at 72 C.

## Release 0.1.1 fixes

- **Bluetooth off or restarted mid-cook**: `LinkState.WAITING_FOR_BLUETOOTH` (core). `GattThermometerLink` no longer gives up when
  the adapter is disabled; it enters that state, keeps the session (`ControllerState.active` stays true, so `CookService` keeps
  running and the engine keeps the CONNECTION_LOST alarm: the engine treats RECONNECTING and WAITING_FOR_BLUETOOTH as lost) and
  a `BluetoothAdapter.ACTION_STATE_CHANGED` receiver (registered in `connect`, removed in `disconnect`) reconnects when the
  adapter turns on. Only `disconnect()` (the user) ends a session; an invalid address or a device without a Bluetooth adapter
  still gives up. `SecurityException` is a failed attempt (back-off retry). The live screen says "Bluetooth is off. Turn it on
  to reconnect." and the foreground notification "Bluetooth is off". The decision lives in `OpenPlan` (tested on the JVM).
- **Failed or hung connect**: `connectGatt` returning null is a failed attempt (back-off). `ConnectWatchdog` (20 s from
  `connectGatt` until notifications are enabled) closes the gatt and retries.
- **GattQueue**: each pending operation is tagged with `Op(kind, uuid)`; `complete` ignores callbacks that do not match the
  operation in flight, and the link ignores callbacks from a gatt that is no longer current. A timeout (5 s) calls
  `onTimeout`, which resets the link (disconnect, close, back-off reconnect) instead of carrying on.
- **Full-screen alarm (Android 14+)**: `FullScreenHint` checks `NotificationManager.canUseFullScreenIntent()`. When it is false a
  one-line card (button to `ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`) is shown in Settings and, until dismissed, once on the
  live screen (`fullScreenHintSeen` in DataStore).
- **Release build in CI**: the push/PR job also runs `:app:assembleRelease` (minified, shrunk, unsigned without the key). The
  instrumented tests still run on the debug build: running them against a minified build would need keep rules for the app's
  own classes and a separate test build type; not done.

## Screenshots

Every screen can be rendered to a PNG without a device or emulator: Robolectric native graphics draws the real composables
on the JVM (SDK 35, so JDK 17 is enough; SDK 36 and up need JDK 21).

```
./gradlew :app:screenshots
```

Output: `shots-out/<nn>_<scene>_<variant>.png` (git-ignored), the full scrolled height of long screens as `..._full.png`, and contact
sheets `sheet_<n>.png` (8 screens each) and `sheet_full_<n>.png` (4 full-height screens each) with the file name under each
screen. The normal `test` run skips the screenshot class. It takes about 5 minutes; to redo only some scenes set OMP_ONLY=id1,id2 in the environment (sheets are then not rebuilt).

Where it lives (`app/src/test/kotlin/.../shots/`):

| File | What |
|---|---|
| `ScreenshotsTest.kt` | `SCENES`, the table of scenes, and the one test that renders them all (a failing scene is listed at the end, the others are still written) |
| `ShotScript.kt` | `script { ... }`: drives the real `CookController` with `FakeLink` and a virtual clock (`cookFor`, `cookToAlarm`, `rest`, link state changes), so live scenes are states the app computed |
| `ContactSheets.kt` | builds the sheets |

Add a scene: append a `Shot(id, variants, ...)` to `SCENES`. `state` produces the controller state (`script { cookFor(40) }`),
`prepare` fills the database (`seedHistory`), `interact` taps through the UI first (`tap(it, "add_note")`, `pickPreset(...)`), the
trailing lambda is the real composable. Set `dialog = true` for scenes that end in a dialog (captured with all windows) and
`scroll = false` for screens that never scroll. `variants = ALL_VARIANTS` adds English, dark, font scale 2.0 and a 320 dp width;
the default is Danish, light, 411 x 914 dp at 420 dpi.

Seams in the app code for this: `AppContainer(app, controllerOverride)` (a scripted controller instead of a thermometer),
`OpenMeatProbeApp.container` has an `internal` setter, `ScanContent` is the stateless part of `ScanScreen`, and `StartScreen`
takes `permissionDenied`. Not covered: the status bar and navigation bar, photos in notes, and the real notification layout (the
notification scenes show the title, text and buttons of the notification the app builds).
