# Changelog

## 0.1.3

- Food presets: a searchable picker replaces the meat, cut and doneness chips. 50 cuts in 8 groups (beef, pork, veal and lamb,
  poultry, game, fish, minced meat, bread and other) with Danish and English names; search finds both languages and works
  without æøå ("flaeskesteg", "kaeber"); recently used cuts are on top; then the doneness. Every target has sources
  (docs/CORE_TEMPERATURES_DK.md); where no reputable core temperature was found (beef cheeks, cod, tuna, whole fish) you type it.
  The old levels without a source were replaced.
- Food safety per cut: a warning below the stricter of Fødevarestyrelsen and the USDA (minced meat, sausage, pâté, poultry and
  reheating 75 °C; fish and whole pork 62.8 °C with 3 minutes' rest for pork; wild boar 71 °C), also for a temperature you type.
  Pink duck breast warns. Beef, veal, lamb and other game whole cuts get only a note with the USDA figure. The pasteurisation card
  is set from the food and is off for fish, bread and the rest.
- Bread, cake, potatoes and reheating show only the target and sound the alarm when the core reaches it: no oven temperature,
  carry-over, pull temperature or time estimate. The food is kept with the plan and in "cook this again" (database version 4).
- Language: the app now starts in Danish whatever the phone's language, also for installs that never chose one. Settings has Dansk,
  English and Follow phone; the choice covers screens, notifications, notification channel names, alarm texts and number and time
  formats, and applies at once. The shared diagnostics file stays English.
- Graph time range: 15 min, 30 min, 1 hour or the whole cook (default) under the graph, on the live screen and in cook details. A
  range follows the newest reading with about 30 % of the width left for the forecast; drag sideways to look back (it stops
  following, never past the start or the forecast's end), "Now" returns; pinch zooms between 5 minutes and the whole cook. The
  temperature axis fits what is visible (at least 15 degrees). The chosen range is kept until the app is closed.
- Tests: an instrumented test of the service's notification rules (present while active, Disconnect action, swipe-away with a lost
  link, "Connection lost" text) with a scripted thermometer.
- Removed: the base timer control. On real hardware, starting the timer from the app makes the base beep at once (also with 60 s), so
  the alarm bit (status bit6) really means "sounding". The base has no timer buttons and the original app has no timer, so correct use
  is unknown. Use a custom alert on elapsed time. Timer fields are still shown in Diagnostics, and Silence still stops a running timer.
- The first writes are confirmed on a real thermometer: alarm temperature of probe 1, sound, display unit and timer (value, start, stop;
  seconds). Silencing a sounding alarm, sync/version requests and probe 2 are still untested.
- Fixed: when the base is switched off the ongoing notification no longer shows an old temperature as live. It says "Connection lost"
  with the last reading and its time, has a Disconnect action, and the live screen marks the big temperature as the last reading.
- The app stops looking for a silent thermometer by itself: after 1 minute with no cook in progress (everything removed, nothing
  posted), after 10 minutes during a cook (one dismissible message; the cook is saved). A cook in progress is resting, or cooking with
  the core risen 3 degrees.
- Swiping the app away keeps monitoring (and the notification) while the thermometer is connected; with the base off, reconnecting,
  Bluetooth off or the simulator it closes everything. Reopening continues the cook and reconnects.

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
