# Changelog

## 0.1.4

- The thermometer's own alarm now follows the plan. Choosing a food or a doneness (also "Cook this again") turns **Follow the plan** on
  (before: "Keep the alarm on the take-out temperature", off unless you found it on the Thermometer tab), so the base gets the take-out
  temperature, at once or as soon as it is connected. Later plan changes are sent too (quick - / + presses as one write). Changing the
  alarm with - / + in the app or with the thermometer's own buttons turns it off. After a reconnect the thermometer gets the plan's value again.
- A **Use this plan** button at the bottom of the plan page, with a line saying what the thermometer does (beeps at, sending, not confirmed,
  not connected).
- If the thermometer disappears just after a cook was started (before it counts as in progress), one message with sound says
  "The thermometer is gone". Before, the app gave up after a minute without a word. Not for a plan you never touched.
- Nothing is written from a probe frame without signal. A change on the thermometer's buttons counts only once it has confirmed our value; the
  app says so on the plan page. After three writes without confirmation the app stops until the value changes, you press the button or the
  thermometer reconnects.
- The plan page line also covers: sound off on the thermometer, waiting for it, resting, and a finished cook, where the button reads
  **Start new cook**. A wrong number out of view is scrolled to.
- A second tap on a back arrow (or on Use this plan) while a page is closing no longer leaves an empty screen.

## 0.1.3

- Review fixes. The big core temperature follows the chosen unit (degrees F showed the Celsius number). "Last reading" keeps the time of the last
  reading with signal instead of moving with every frame. The take-out alarm is armed again when the goal is raised (also by one degree), after
  Undo when the core is below the take-out temperature, and a removed goal silences it; a plan change never re-sounds an alarm already stopped.
  When the saved cook is old (last reading over 30 minutes ago) and was still cooking, a normal new cook now starts at once, saved, with all alarms;
  "Continue" joins it onto the old cook (readings of both probes, notes, take-out) in one go with no alarm replayed, "New cook" just closes the
  question; the question is not kept if the app is killed. An old cook that was resting is simply closed into history and nothing is asked. A finished cook whose core fell sharply no longer
  shows the pasteurisation "reached". Rest peak says only that the core stopped rising; "ready" only when the goal was reached, a warning under the
  food's safety limit. Alarms nobody acknowledged sound again after Disconnect and reconnect. A probe silent for 90 s while the base talks counts as
  signal lost. Probe 2 shows "last reading" when not live and is cleared with a new session. A hand-started connection that hears nothing ends
  10 minutes after the app went to the background. The 30-second pasteurisation sentence needs 30 seconds held now. A typed plan value is saved
  when you leave the tab within 1.5 s. Doneness step scrolls and Back returns to the grid. Reminder editor survives rotation. The write guard lets
  through only the frame types the app sends.
- Alarm fixes: a probe that never returns after a reconnect gives "signal lost" 90 s after the reconnect; a re-armed take-out alarm, "5 minutes" or
  "signal lost" waits for the thermometer to be heard again (a plan edit while disconnected no longer sounds an old reading); probe 2's curve is kept
  when a cook is resumed; swiping the app away no longer counts as stopping the alarm; reconnecting within 2 s of the "stopped looking" message
  cancels it and a later loss is announced again. The alarm sound and the vibration are independent: if the tone cannot be played the phone's alarm ringtone is used and vibration goes on.
- Visual fixes: stepper labels on narrow screens get their own line; the soft shadow of the drawings is no longer cropped; graph time labels that
  would be cut are left out; "The core has peaked" (not "the rest"); with Bluetooth off the card says to turn it on; "No contact with the probe"
  when the base is connected; non-meat foods (bread, cake, potatoes) get neutral wording ("Taget ud" / "It's out"); "Target temperature" on the plan
  when no carry-over is calculated; "Stegegrad" aligned; soft hyphens in "udtagningstemperaturen".
- Redesign. A real theme (colour roles, one type scale, shapes, light and dark; text contrast of at least 4.5:1 is computed in a unit test for
  every hero colour and colour role in both themes). Three tabs: **Steg / Plan / Termometer**. The Cook tab opens with a full-width coloured
  block whose colour follows the cook (blue, amber for five minutes or 2 degrees to go, red at take-out, green resting, navy done, grey blue
  when there is no live reading), with the core temperature, the take-out temperature and the graph inside it (thick curve, fill, dotted
  forecast, labelled take-out and goal lines, clock times). The status bar follows the colour. Time left, "ready about ..., plus or minus"
  and one main button. The stage of the cook is a pure, tested function in `:core` (`Stages.of`).
- The take-out alarm is a red page filling most of the screen with the core temperature in large type and two large buttons; the five-minute
  notice, low battery and rest peak are calm strips. A stale or lost reading shows "Last reading at ..." with no estimate and never a live colour.
- Plan tab: blue block with the take-out and finished temperatures and a small curve, an amber "it rises about 6 degrees more", the picture of the
  chosen cut (tap to change), doneness chips with one note instead of three repeats, oven, weight or thickness with - and + and typing.
  The picker shows the drawings in a grid. Hand, ruler and size calculations were dropped: only the chosen cut is shown.
- Start screen with a picture, "Connect" as the main action, the latest cook and a simulated thermometer; search screen with progress and
  strong, medium or weak signal; history rows with the cut's picture and an empty state with a next step; cook details with facts in one block and
  notes with clock time; settings grouped; Fejlsøgning (Troubleshooting) moved to Settings and the Thermometer tab; CSV export moved to the menu
  and to the cook details; the pasteurisation card says one thing and keeps the detail behind "Read more".
- Danish wording read through: "Udtagningsalarmen" (not "Trækalarmen"), "påmindelser" for the alarms you make yourself, "sonde" for the probe,
  "Fejlsøgning", "°C" and decimal commas in fields, "Ny stegning" says what really happens (saved in Historik; simulated cooks are not).
  Notification titles lead with what matters ("Tag kødet ud nu, 48°"); the notification rules are unchanged.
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
- Reliability (review findings 1 to 20):
  - Alerts keep working with the screen off: a partial wake lock is held by the service only while a real Bluetooth session is
    active (released when it ends, on errors and in `onDestroy`; the simulator and an idle app never hold it). A lost link is judged at
    once on every link state change, not only at the next one-second tick. All durations use elapsed real time, so a clock change
    cannot end a cook, fake a silence or reorder readings (wall time is only displayed and stored).
  - Several alarms at once: PULL, then other looping alarms, then notices. The highest is shown and sounded; stopping or clearing one
    reveals the next; "Stop" acknowledges what is shown. PULL stays until Stop, "Meat is out" or it no longer applies (goal raised).
    Every raise has its own id, so a repeated custom alert sounds again. Swiping the alarm notification away stops that alarm.
    "Meat is out" also silences a sounding base, and a base alarm already dealt with does not start the phone alarm again.
  - Cold meat: a cook counts as in progress with a 3 degree rise, or when the latest valid core is under 15 degrees. A probe at room
    temperature that has not risen is idle (1 minute, quietly). Losing the base or probe with nothing cooking, or after a finished
    cook, shows status only and never sounds the looping alarm.
  - The first probe frame after each connect (a placeholder: 0 degrees, status 04) is held until a second frame agrees within
    2 degrees or 3 seconds pass; a clearly different second value drops it. It never reaches readings, estimate, alarms, rest
    detection, the database or the CSV. Meat that really is at 0 degrees still works.
  - New meat: connecting after a finished cook starts a new cook automatically (the old one stays in history). A kept cook that is
    in progress but whose last reading is over 30 minutes old continues, with a choice on the live screen: "Fortsæt stegningen" /
    "Ny stegning". Editing the plan no longer rewrites a finished cook.
  - After a restart the saved cook is restored before the app reconnects (the first frame could end it before). With the base out of
    range: a cook in progress alarms after 60 seconds and the app gives up after 10 minutes with one audible notice; with nothing
    cooking an automatic reconnect gives up quietly after 1 minute; a connection you started by hand keeps trying while the app is open.
  - The goal, oven, weight and thickness fields apply on Done, on losing focus or after 1.5 seconds without typing, only inside a
    plausible range; anything else is shown as an error ("65" no longer passes through 6 degrees and fires the pull alarm).
  - A rest teaches the carry-over only when there is no reading gap over 3 minutes, it lasted at least 5 minutes and it did not end in
    a sudden drop (over 5 degrees within a minute). Undo of the learned value now also works after a restart (database version 4).
  - Deleting the cook being recorded ends it first and starts a new one; database write failures show on the live screen; a failed
    write is retried with the next reading.
  - Rotation after Disconnect does not reconnect; the live screen is left whenever the session has ended. Dialog text, the camera
    target and the attached photo survive rotation, and orphaned photo files are removed at start-up.
  - The live screen warns when an alarm cannot be heard or seen (alarm volume 0, total silence, notifications off) with a button to the
    right system page. While connecting, or connected without a reading yet, no old temperature or time left is shown as current.
  - A no-signal frame's temperature never reaches the pull check or any calculation. The lock-screen flags of the alarm screen are
    reset when the alarm ends, and the alarm extra is consumed once.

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
