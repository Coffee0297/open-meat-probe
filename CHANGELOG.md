# Changelog

## 0.1.2

- Removed: the base timer control. On real hardware, starting the timer from the app makes the base beep at once (also with 60 s), so
  the alarm bit (status bit6) really means "sounding". The base has no timer buttons and the original app has no timer, so correct use
  is unknown. Use a custom alert on elapsed time. Timer fields are still shown in Diagnostics, and Silence still stops a running timer.
- The first writes are confirmed on a real thermometer: alarm temperature of probe 1, sound, display unit and timer (value, start, stop;
  seconds). Silencing a sounding alarm, sync/version requests and probe 2 are still untested.

## 0.1.1

- Fixed: turning Bluetooth off (or a Bluetooth restart) during a cook no longer ends monitoring. The app keeps the cook and the
  foreground service, raises the connection-lost alarm, shows "Bluetooth is off" and reconnects when Bluetooth is back.
- Fixed: a connection attempt that the system refuses or that hangs is retried with back-off (20 s connect timeout).
- Fixed: a late answer from the thermometer after a timed-out Bluetooth operation can no longer be taken for the next one;
  after a timeout the connection is reset.
- Food safety: the pasteurisation card is more conservative. Every whole-degree reading counts 0.5 °C lower, and the instant
  row (no hold time) only counts after 30 seconds at or above it with readings at both ends.
- On Android 14 and later the app says when the pull alarm can only be a heads-up notification (full-screen notifications not
  allowed) and links to the setting.
- CI builds the minified release variant on every push.

## 0.1.0

First release: live cook monitoring with the JOYBIBIQ thermometer over Bluetooth LE, ETA and pull-temperature estimate with
carry-over, alerts and alarm, foreground service, chart, notes with photos, history and CSV export, presets, pasteurisation
guidance, custom alerts, base-unit controls, second probe, simulated thermometer, Danish translation, signed release APK.
