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
  when the reading falls below pull − 1, or when the pull temperature rises above the reading, e.g. the goal is raised; a plan change
  that leaves the pull at or below the reading never sounds an alarm the user already stopped; removing the goal clears a sounding
  `PULL`; undoing the pull arms it again only if the reading is below the pull temperature), `FIVE_MINUTES` (remaining ≤ 300 s; re-arms above 480 s), `SIGNAL_LOST`
  (probe `noSignal`, or no probe 1 frame for 90 s while other frames arrive; the real gap between probe frames is up to about 20 s), `CONNECTION_LOST` (link lost, or nothing heard for 90 s), `LOW_BATTERY`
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
ui/       MainActivity (single), AppRoot (navigation), theme/ (colour roles, type scale, shapes, hero palette),
          components/ (SubScreen, Panel, buttons, CutImage, tab icons), chart/, screens: Start, Scan, Live (three tabs:
          StegTab, PlanTab, ThermometerTab), History, CookDetail, Diagnostics (shown as Fejlsøgning), Settings;
          the take-out alarm is the red AlarmHero at the top of the Cook tab, also shown over the lock screen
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

- **Presets** (`presets/Presets.kt`, `FoodCatalog.kt`, `FoodSources.kt`): the catalogue is group -> cut -> doneness levels
  (or one target, or none). 50 cuts in 8 groups; ids (`pork_flaeskesteg`, level `medium_rare`) are stable and independent
  of language; each cut has Danish and English names plus search aliases, shape, rest method, food-safety category,
  an `illustration` key (`<group>_<name>`; veal tenderloin and lamb culotte reuse the nearest picture), `supportsEstimate`
  and a `Safety` rule. Every level names its sources (`FoodSources`, details in `docs/CORE_TEMPERATURES_DK.md`). A cut with
  no reputable core-temperature source has no levels: choosing it clears the goal and the user types the temperature
  (beef cheeks, cod, tuna, whole fish). Sous-vide bath temperatures are never used as core temperatures.
  `Presets.apply(plan, cut, level)` fills goal, shape, rest, category and `CookPlan.foodId`.
- **Safety per cut** (`Safety`): `WARN` marks a goal below the limit (the stricter of Fødevarestyrelsen and USDA: minced
  products, sausage, pâté, reheating and poultry 75; fish and whole pork 62.8, pork with 3 minutes' rest; wild boar 71 with
  3 minutes), `NOTE` shows a neutral note naming the USDA figure for whole cuts of beef, veal, lamb and other game (the Danish
  authority accepts a red or pink centre), `NONE` for bread, cake and potatoes. The check uses `plan.goalC`, not the picked
  level, so a typed temperature and a cut without levels get it too. Nothing is blocked. Pink and medium duck breast are
  below the poultry limit and warn. The pasteurisation card category is set from the cut (meat and poultry only).
- **Foods without an estimate** (`supportsEstimate = false`: rye and wheat bread, cheesecake, potatoes, reheating): the
  plan card shows only the target; `CookPlan.estimates` (derived from `foodId`) makes the engine give `PlanResult(null,
  goal, 0)` (pull temperature = target, no carry-over, so the alarm is at the target) and no time prediction (no ETA, no
  "5 minutes" alert); `PlanHint.TargetOnly`. Picking an ordinary food turns estimates back on. This is the only change to
  `CookEngine.kt` (a `foodId` field, two lines).
- **Persistence**: `foodId` is a DataStore key (`plan_food_id`, absent = old behaviour) and a Room column (version 4,
  `MIGRATION_3_4`, nullable), so "cook this again" and a resumed cook keep the food. Recently used cuts: DataStore
  `recent_foods` (5 ids, newest first).
- **Picker** (`PresetPicker.kt`): a button on the plan card opens a full-screen dialog (the plan screen is a scrolling
  column, so the long list needs its own window): search field (Danish and English names and aliases; æ ø å as ae oe aa
  or a o a, accents ignored, every word must match), "no food" row, recently used, group headings, 56 dp rows with a
  40 dp picture placeholder, then a doneness step for cuts with several levels. The goal field stays for any temperature.
  Plain Material; a redesign and the illustrations follow.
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
- Tests: `PresetsTest` (integrity, sources, safety limits on both sides, no-estimate foods), `FoodSearchTest`, `NoEstimateTest`, `PasteurizationTest` (every table row), `CustomAlertTest` (also base tracker) in `:core`;
  `Milestone6ControllerTest` (JVM, fake link); androidTest `Milestone6FlowTest` (picker: flæskesteg by search, duck breast warning, beef note, bread target only), `MigrationTest` 2 to 3 and 3 to 4, `CookDaoTest`.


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
- **Food-safety figures**: USDA chart read 2026-12-21; the catalogue's limits and sources are described in the Milestone 6 notes and `docs/CORE_TEMPERATURES_DK.md` (0.1.3).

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

## Release 0.1.3: language and graph range

- **Language** (`Language.kt`): `AppLanguage { DANISH, ENGLISH, SYSTEM }`; no stored choice means Danish (so existing installs
  become Danish). Own switch instead of AppCompat per-app locales or `LocaleManager` because the app uses `ComponentActivity` and
  minSdk is 26: `LanguageStore.wrap(context)` returns a context with the chosen locale and sets the JVM default locale. It is
  applied in `attachBaseContext` of `OpenMeatProbeApp`, `MainActivity` and `CookService`. The choice is in SharedPreferences
  (file `language`), not DataStore, because it must be read synchronously before the first frame (no flash of the wrong
  language). Settings calls `AppContainer.setLanguage` and recreates the activity; the service listens to
  `AppContainer.language`, re-creates the notification channels (new names) and re-posts the status notification. The pull alarm
  notification keeps its text until the next alarm. `Diagnostics` log entries and the shared file stay English. Not done: the
  Android 13 system per-app language screen (no `localeConfig`).
- **Chart range**: the arithmetic is `core/cook/ChartWindow.kt` (`ChartRange`, `ChartViewport`, `ChartWindows`, `YScale`), pure and
  tested in `ChartWindowTest`. A range follows the newest reading with 30 % of the width to the right; the left edge is limited to
  0 and the right edge to the end of the forecast (or the following position when there is none); pinch zoom is 5 minutes to the
  whole cook. The y axis is fitted to readings, forecast and edge values inside the window plus the goal and pull lines (these
  are horizontal, so always in range), at least 15 degrees, ticks every 5, 10, 20 or 50. `CookChart` clips the plot area; notes, pull
  marker and the latest-reading dot outside the window are not drawn or tappable. Horizontal drag and pinch are consumed only once
  recognised, so the page still scrolls vertically. `AppContainer.chartRange` keeps the selected range for the session; the
  pan/zoom position resets when the screen is left. `Rail.scale` is still used by the live rail; the chart uses `ChartWindows.yScale`.
- **Service test**: `CookServiceNotificationTest` (androidTest) grants the Bluetooth and notification permissions with
  `UiAutomation`, replaces the Bluetooth link with `ScriptedLink` through `AppContainer.linkOverride`, and calls `onTaskRemoved` on
  `CookService.instance` (a test hook; a real swipe cannot be done from the test).

## Release 0.1.3: reliability

- **Wake lock**: `CookService.updateWakeLock` holds a partial lock (`openmeatprobe:cook`, safety limit 12 h, re-taken on every render) while
  `WakeLockPolicy.shouldHold` (active and not simulated); released when the session ends, in `shutDown` and in `onDestroy`.
  `CookController.onLinkState` calls `evaluateContact` at once, so a lost link does not wait for the tick.
- **Time**: `Clock.System` is a `SteadyClock`: wall time at process start advanced by `SystemClock.elapsedRealtime`. Everything the
  controller and engine compare uses it; stored `startMs` and displayed times are therefore wall-like but immune to clock changes.
  `CookEngine` clamps reading times to never go backwards and `restore` moves the start back when the clock is behind the stored cook.
- **Alarms**: `AlarmStack` (app, pure) keeps the active alarms; `top` = highest priority (PULL 3, other looping 2, notices 1), newest
  among equals. `AlarmInfo.id` is unique per raise. `ControllerState.alarm` is the top. `stopAlarm` removes the top (and silences the
  base for PULL / DEVICE_ALARM); `dismissAlarm(id)` is the notification's delete intent (`ACTION_ALARM_DISMISSED`, stale ids ignored).
  The engine also emits cleared events for PULL (goal raised / reading fell below pull - 1) and DEVICE_ALARM (base stopped), and has
  `acknowledgeDeviceAlarm`.
- **In progress** (`ContactPolicy.cookInProgress`): RESTING, or COOKING with a 3 degree rise above the first reading, or the latest
  reading under 15 degrees. The engine raises CONNECTION_LOST and SIGNAL_LOST only for a cook in progress. `ContactPolicy.unreachable`
  (CONNECTING for 60 s with a cook in progress) is passed to `CookEngine.tick(unreachable = ...)`; `giveUpReference` counts silence from
  the session start for automatic sessions only (`CookController.start(address, auto)`).
- **First frame**: `ProbeGate` (core, pure) per probe in the controller; reset on every (re)connect; not used for the simulator. A frame is
  live (`ControllerState.live`, remaining time) only after an accepted probe frame of the current connection.
- **Restore before reconnect**: `resume()` is idempotent behind a mutex and `autoReconnect()` calls it first; `AppContainer.autoReconnect`
  also waits for the start-up restore and runs again after a recreation only when the activity was really started (`savedInstanceState == null`).
- **Old / finished cook on connect**: DONE gives `newCook()`. A saved cook whose last reading is older than `OLD_COOK_MS` (30 min) and that was
  RESTING is over: it stays in history as it is (no peak message, no learning from it), a new cook starts, nothing is asked and it does not count as in
  progress. One that was still COOKING starts a normal NEW cook at once with the same plan (`startNewCookBesideOld`): stored, every alarm works, nothing
  is held back. The saved cook is kept in memory as `OldCook` (id, start, readings of both probes, notes, last reading time) and
  `ControllerState.oldCookChoice` offers to join the two. It stays open in the database until the new cook's first reading is stored (so an empty
  temporary cook never appears, and with no reading at all Disconnect puts the saved cook back).
  - "Continue" (`continueCook`) = `CookEngine.join` + `CookDao.joinCook`, one transaction: the new readings (both probes) and notes move to the old cook
    shifted by a whole number of seconds onto its clock, the old row is written (open again, with the current plan), the temporary cook is deleted.
    Nothing is replayed: the engine keeps its "already raised" flags and judges the alarms once against the latest reading, so an alarm the user
    stopped stays stopped. A take-out pressed meanwhile keeps its own time and temperature; the rest, `RestLearning.canLearn` included, sees every
    reading since that take-out, so a gap over 180 s refuses learning.
  - If the database write fails (or the temporary cook never reached the database) the persisted counters are reset: everything is written again to
    the old cook (replace makes that safe) and the move is retried with the next publish (`pendingJoin`; `moveReadings` is `UPDATE OR REPLACE`);
    `wrote()` only after success, so memory and database agree and nothing is lost or doubled.
  - "New cook" (`keepAsNewCook`) only closes the question (before any reading it also ends the saved cook in the database, so it is not offered
    again); the old cook stays in history as it was. Never answered: the new cook is its own cook (nothing is lost on Disconnect, give-up, swipe or process
    death). After process death the question is gone (it is in memory only).
  - While the question is open `CookEngine.alsoInProgress` makes the cook count as in progress if EITHER cook is (else a cook resumed at 45 degrees
    would end silently after 1 minute). The pasteurisation card and the live screen use the new cook's own readings. Deleting the old cook from
    history drops the offer (`cookDeleted`).
  A finished cook's row is not rewritten (`persist` skips while the stored and current phase are DONE). `CookEngine.restore` never finishes a rest by
  itself: a restored RESTING cook turns DONE only with the next reading, which announces it.
- **Learning**: `RestLearning.canLearn` (gap <= 180 s, rest >= 300 s, no drop over 5 degrees within 60 s). The previous factor is stored in
  `cook.calibPrev` (database version 4, `MIGRATION_3_4`) and given back to `CookEngine.restore`, so Undo works after a restart.
- **Plan fields**: `PlanField` / `FieldInput` (core) validate typed values; `PlanCard.NumberField` applies on Done, focus loss or 1.5 s idle.
- **Storage**: write failures set `ControllerState.storageError` (cleared by the next successful write; a failed cook row or readings batch is
  sent again with the next publish). `flushWrites()` is a barrier used by `AppContainer.deleteCook`, which first ends the running cook.
- **Audibility**: `AlarmAudibility.problems` (volume, total silence, notifications / alarm channel) drives `AlarmAudibilityCard`, re-read on resume.
- **Waiting for the thermometer**: `CookEngine.newConnection()` (called on every attach and every link change to or from CONNECTED, where `liveProbe` is
  cleared) forgets the last valid reading (`validProbe`) and sets `heard = false`, so a re-armed PULL or FIVE_MINUTES, a plan edit, or a first
  "no signal" frame cannot sound from an old reading; "signal lost" is judged only after a probe frame of the connection (or a quiet probe), and
  until then its flag is left as it is, so a stopped one does not sound again just because of a reconnect. Raising the goal above the reading, or
  removing it, still stops a sounding take-out alarm without a current reading. A probe silent for 90 s is counted from the later of its last frame and the moment of the
  CONNECTED state (so a probe that never returns after a reconnect still gives SIGNAL_LOST). Probe 2's readings stay for the cook; only its current
  frame, draft and pending write are cleared on a new session. `AlarmPlayer` vibrates first (own try), assigns the `AudioTrack` right after it is built (so `stop()` always releases it) and, if the tone cannot be played, logs it, keeps vibrating and falls back to the default alarm ringtone (alarm usage, looping where the API allows); `AlarmPlayerTest` makes the tone throw.
- **Swipe and notice**: swiping the app away is not an acknowledgement (`onTaskRemoved` no longer calls `stopAlarm`; the alarm is re-armed by the
  disconnect). A start that arrives while the "stopped looking" notice is waiting cancels the notice, its sound and its message, and an active
  session clears `postedStopped`, so a later loss is announced again. `CookServiceRulesTest` (Robolectric, `ServiceTestApp`) covers both.
- **Tests**: `ReliabilityControllerTest` (fake link, virtual time), `ReliabilityHelpersTest`, `ProbeGateTest`, `ContactPolicyTest`, `CookEngineTest`,
  `UnitsTest`. Not covered by automated tests (needs a phone): wake lock under Doze, notification delete intent, lock-screen flags, permission and
  settings pages, rotation behaviour, the real placeholder frame from the hardware.

## Redesign 0.1.3

- **Theme** (`ui/theme/Theme.kt`): `LightScheme` / `DarkScheme` fill every Material colour role (page white or navy `#0d1526`, tint `#eef2fb`, main
  button navy, selection tint `#e6edfd` with `#143a9e`), `OmpTypography` is the one type scale (body 16 sp, core temperature 104 sp medium with tight
  letter spacing and tabular digits), `OmpShapes` has 14 dp on controls. `HeroPalette.of(Stage)` gives the hero colours; `HeroColors.onMuted` is a solid colour
  so its contrast can be computed. `ThemeContrastTest` checks 4.5:1 for every hero stage and colour role in both themes (3:1 for outlines). Screens never
  name a colour: they read `MaterialTheme.colorScheme`, `OmpTheme.extras.hero` or the chart styles.
- **Stage** (`core/cook/Stage.kt`, `StageTest`): `Stages.of(phase, live, lastC, pullC, remainingSec, pullAlarm)` is `COOKING`, `NEARLY` (5 minutes or less, or within
  2 degrees), `TAKE_OUT`, `RESTING`, `DONE` or `NO_LIVE`. `NO_LIVE` (connection lost, probe signal lost, Bluetooth off, a reading from before the connection dropped)
  wins over everything, so a live colour is never shown without a live reading. `stegModel` in `StegTab.kt` feeds it from the controller state.
- **Structure**: while a thermometer is connected `LiveScreen` has a bottom navigation with Steg / Plan / Termometer. The Cook tab is `StegTab` (hero with the graph
  inside it, range row, time left, one main button, note and reminder buttons, the chosen cut, notes, pasteurisation card). Plan is `PlanTab` (also reachable from
  the start screen with a back arrow); Thermometer is `ThermometerTab` (alarm temperature with - and +, Follow the plan, sound and unit, batteries,
  probe 2, own reminders, History, Settings, Troubleshooting, Disconnect). The menu on the hero holds History, Settings, Troubleshooting, CSV export and New cook.
- **Alarm**: `AlarmHero` (take-out, only while the stage is `TAKE_OUT`) is red, 72 % of the visible height, with two buttons; every other alarm is an `AlarmStrip` (calm
  tint for notices, error tint for the looping ones). Test tags `alarm_banner`, `alarm_text`, `alarm_meat_out`, `alarm_stop` are kept. The notification title is
  `AlertText.title`, e.g. "Tag kødet ud nu, 48°".
- **Graph**: `CookChart` takes a `ChartStyle` (page or hero), draws a gradient fill, labels the take-out and goal lines on the lines and writes clock times on the time
  axis (`ChartData.startMs`). `ChartState` shares the selected window between the chart in the hero and the range row under it. Horizontal drag and pinch are consumed
  only once recognised, so the page still scrolls.
- **Pictures** (`CutArt`, `CutImage`): the drawings have wide transparent margins, so only the painted part is shown; `CutArtBoundsTest` measures every drawing and
  fails with the table to paste when `CutArt.crop` is out of date. Only the chosen cut is shown (no hand, ruler or size calculation).
- **Motion and accessibility**: the hero colour animates over 350 ms, none when the system animation scale is 0 (`rememberReducedMotion`); no infinite animation
  anywhere. Status bar icons follow the hero (`StatusBarIcons`). Targets are at least 48 dp; the core temperature and the hero status are live regions; the 104 sp
  figure and the tab labels stop growing at font scale 1.3 (the rest scales), and the hero stacks its columns above 1.3 or under 380 dp.

## Release 0.1.4: the thermometer follows the plan

- **Follow the plan** is `CookPlan.autoSend` (stored in DataStore, off in a new install). On: choosing a food or doneness (`PresetPicker`),
  "Cook this again", the plan page's button, the Thermometer tab switch. Off: - / + on the Thermometer tab, the switch, or a change made with
  the thermometer's buttons. When the controller turns it off itself it calls `CookController.onPlanChanged`, which stores the plan.
- **What is written** (`CookEngine.autoSendValue`): the rounded take-out temperature (the goal where there is no carry-over estimate), only
  while `COOKING` and only after a probe 1 frame of the current connection, through the same write and `WriteGuard` path as before. A new value
  goes at once; an unconfirmed one is retried every 5 s, counts as not confirmed 6 s after its first write and is given up after 3 writes
  (`CookEngine.MAX_TRIES`) until the value changes, the button is pressed or the thermometer reconnects. A change of an already followed value
  waits 700 ms after the last change (`CookController.setPlan`); the button does not wait. No probe 1 write is made while the latest frame has
  no signal.
- **Thermometer buttons** (`CookEngine.noticeChangeOnBase`): once the thermometer held the plan's value on this connection (echo or already
  there), a probe frame with signal and another alarm temperature turns following off (`ControllerState.changedOnBase`, told on the plan page
  until following is on again). Only when our latest write was confirmed or there was none: before the echo a frame may be old (real echoes
  arrive within 0.2 s), and without one the value was not accepted. Values the app wrote in the last 6 s are ignored too. `newConnection`
  forgets all of this, so a thermometer that comes back with another value gets the plan's value again.
- **Plan page**: a fixed bar under the scrolling content (above the tabs and the keyboard, `adjustResize`) with a status line
  (`core/cook/BaseStatus.kt`: changed on the thermometer, finished, resting, sound off, waiting, not connected, sending, not confirmed; built
  from what the thermometer reported on this connection) and **Use this plan**: applies a number still being typed (invalid: scrolls to it and
  stays), turns following on, writes once (`CookController.applyPlan`), goes to the Cook tab (from the start screen: back). On a finished cook it
  reads **Start new cook** and starts one with this plan first (`CookEngine.adoptConnection`).
- **Back**: every back control pops its own route (`popBackStack(route, inclusive = true)`), so a double tap cannot empty the stack.
- **Notification rules when the thermometer is gone** (`CookService.render`, one message per session, channel of the status notification,
  one sound and vibration with a short wake lock, removed when you connect again): a cook in progress: "Connection lost" for 10 minutes, then
  "The app stopped looking". Not yet in progress: the ongoing notification goes after 1 minute; if the phase is cooking, a goal is set and a
  valid probe reading came in this session and the plan was touched (followed, or not the default), "The thermometer is gone" (`ControllerState.lostEarly`). No message after Disconnect, a swipe
  with the base off, a reconnect that heard nothing, the simulated thermometer, without a goal or when done.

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
the default is Danish, light, 411 x 914 dp at 420 dpi. Robolectric applies the qualifiers to the display but the activity's resources keep 1 px per dp, so `render` sets the real density and font scale on the activity's resources before `setContent` (Compose and its dialog windows read them from there; without it everything is drawn at tablet size and dialogs are tiny). The Cook, Thermometer and Plan tab scenes start with `initialTab`.

Seams in the app code for this: `AppContainer(app, controllerOverride)` (a scripted controller instead of a thermometer),
`OpenMeatProbeApp.container` has an `internal` setter, `ScanContent` is the stateless part of `ScanScreen`, and `StartScreen`
takes `permissionDenied`. Not covered: the status bar and navigation bar, photos in notes, and the real notification layout (the
notification scenes show the title, text and buttons of the notification the app builds).
