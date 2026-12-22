# Open Meat Probe

An open-source Android app for wireless meat thermometers. It works with JOYBIBIQ thermometers (a descriptive statement only: this is an unofficial project, not affiliated with or endorsed by the maker, and it uses none of the maker's code, images, sounds or text). It talks to the thermometer over Bluetooth Low Energy, estimates when the meat is done, tells you when to take it out, follows the rest, and keeps a log of every cook.

## Supported hardware

Only one unit is confirmed: the base marked `HKW-BQJ-N-BT 20230831_V1.1` with one wireless probe. Other boards or revisions may behave differently; see "Report another variant" below.

## Install

1. Open the [latest release](https://github.com/Coffee0297/open-meat-probe/releases/latest) on your phone and download `open-meat-probe-<version>.apk`.
2. Allow installing from the browser (Android asks the first time).
3. Open the downloaded file and install, then open the app.

Updates install over the old version only when they are signed with the same key; every release is signed with the one key of this project. The SHA-256 of each APK is attached to the release.

## Features

- Three tabs while a thermometer is connected: **Cook** (a coloured block that follows the cook - blue cooking, amber nearly there, red take it out now, green resting, navy done, grey when there is no live reading - with the core temperature, the take-out temperature and the graph; time left; one main button), **Plan** (the picture of the chosen cut, doneness, oven, weight or thickness, shape, resting) and **Thermometer** (the thermometer's own alarm, sound, unit, batteries, second probe, own reminders). History, Settings and Troubleshooting are in the menu and on the Thermometer tab. Automatic reconnect.
- Time-to-pull estimate with a range, carry-over (rise while resting) and a pull temperature; it learns from your measured rests.
- Alerts with banner, sound and vibration: time to take the meat out, 5 minutes before, signal lost, connection lost, low battery, rest peaked, plus your own reminders (temperature or time). The take-out alarm fills the screen in red with two large buttons.
- Cook plan with 50 food presets, each with its own drawing, (beef, pork, veal and lamb, poultry, game, fish, minced meat, bread and more; Danish and English names, searchable) and food-safety guidance (see below). Bread, cake, potatoes and reheating show only the target and an alarm at it.
- Chart with a selectable time range (15 min, 30 min, 1 hour, whole cook; drag to look back, pinch to zoom), notes with photos, history, CSV export, "cook this again".
- Controls for the base (sound and unit; no timer, see docs/PROTOCOL.md) and a second probe, where the hardware supports it.
- A simulated thermometer to try everything without hardware.
- Danish by default, English or follow the phone (Settings), font scaling, screen-reader labels.

## What is verified, and what is not

Verified on the confirmed unit: **reading** frames (temperatures, battery, the alarm setting, base status), and **setting** the alarm temperature of probe 1, the sound and the display unit (each was echoed back by the thermometer, 2026-12-22).

**Not verified on real hardware:**

- Silencing a sounding alarm from the phone, and the base timer: starting it from the app makes the base beep at once, the base has no timer buttons and the original app has no timer, so this app offers none (use a custom alert on elapsed time). The commands are built from reading the original protocol; the app shows plainly whether the thermometer confirmed a change.
- A second probe, and any base that reports a probe count other than 1.
- The meaning of the "taste level" and "probe mode" fields.

Everything else (estimates, alerts, chart, history) is tested in software against simulated cooks. [docs/HARDWARE_TEST.md](docs/HARDWARE_TEST.md) is the checklist for testing on a real thermometer; [docs/PROTOCOL.md](docs/PROTOCOL.md) documents the protocol and what is unknown.

### Limits of the time estimate

The time estimate has only been checked against simulated cooks: typically within 5 % from halfway, at most 15 %. It cannot foresee a barbecue stall. The carry-over level is a starting value from common kitchen experience and only becomes accurate after the app has measured a few rests.

## Food safety

The app gives guidance, not a guarantee, and is not a food-safety device.

- Limits follow the stricter of Fødevarestyrelsen and the USDA (FSIS "Safe Minimum Internal Temperature Chart", read 2026-12-21: https://www.fsis.usda.gov/food-safety/safe-food-handling-and-preparation/food-safety-basics/safe-temperature-chart): minced meat, sausage, pâté, poultry and reheating 75 °C; fish and whole pork cuts 62.8 °C (pork with 3 minutes' rest); wild boar 71 °C. A goal below the limit is marked with a warning, never blocked. For whole cuts of beef, veal, lamb and other game the Danish authority gives no number and accepts a red or pink centre, so the app only shows a note with the USDA figure (62.8 °C, 3 minutes' rest). Every preset temperature names its sources in [docs/CORE_TEMPERATURES_DK.md](docs/CORE_TEMPERATURES_DK.md); cuts with no reputable core-temperature source (beef cheeks, cod, tuna, whole fish) have no preset target: type the temperature.
- The optional pasteurisation card follows FSIS-GD-2021-14 (Revised Appendix A, December 2021), Tables 2-4: time at temperature for a 7-log reduction of Salmonella in meat and poultry. Readings are whole degrees, so each is counted 0.5 °C lower before it is rounded down to a table row (no interpolation); the instant row (no hold time) only counts once the core has stayed at or above it for 30 seconds, and a gap of more than 90 seconds in the readings counts for nothing. The guideline is written for industrial plants; probe placement and thermometer accuracy matter. Sources and how the tables were read: [docs/FOOD_SAFETY_SOURCE.md](docs/FOOD_SAFETY_SOURCE.md).

## Privacy

The app has no internet permission, no analytics and no accounts. Cook data stays on your phone. Diagnostics, CSV files and photos leave the phone only when you choose to share them.

## Report another variant

If your thermometer behaves differently: in the app open **Thermometer tab -> Troubleshooting (Fejlsøgning) -> Share** and attach the file to a new issue using the template **"My thermometer is a different variant"**: https://github.com/Coffee0297/open-meat-probe/issues/new/choose. The file holds the recent frames only, no thermometer address or phone model.

## Build from source

Needs JDK 17 and the Android SDK (platform 36 and 37.2, build-tools 37.0.0).

```
./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug
```

`:core` is pure Kotlin (protocol, estimates, presets, food safety) with the unit tests; `:app` is the Android app. Instrumented UI tests: `./gradlew :app:connectedDebugAndroidTest` (device or emulator). Release builds read the signing key from the environment (`RELEASE_KEYSTORE_FILE`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`) and are unsigned without it. Design notes: [docs/DESIGN.md](docs/DESIGN.md).

## Licence

[MIT](LICENSE).

## Disclaimer

Provided as is, without warranty of any kind. This is not a food-safety device: you are responsible for cooking food safely, and for checking the temperature with a thermometer you trust. Writing to the device is only partly verified and done at your own risk; the app never writes to the thermometer's firmware-update service.
