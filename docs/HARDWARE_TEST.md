# Hardware test checklist

Run these on a real thermometer, in this order: each step proves more than the one after it.
Keep the Diagnostics screen's **Share diagnostics** file from any step that fails and attach it to
an issue. Tick a box only when you saw it with your own eyes.

Setup: charge the base and the probe, install the APK, allow Bluetooth and notifications.

1. [ ] **Connect.** Start screen → *Connect thermometer* → pick the `JOYBIBIQ…` device. Status
   shows *Connected* within 10 s. Diagnostics shows incoming `CC DD 0A FF`, `0F` and `01` frames.
2. [ ] **Temperature matches the display.** Probe in water or air: the phone and the base show the
   same core temperature (±1 °C) for 5 minutes. The setpoint shown on the phone matches the base.
3. [ ] **Battery.** Base and probe battery levels are shown and plausible.
4. [ ] **Change the setpoint from the phone** (first write ever tested). Live screen →
   *Alarm on the thermometer* → + / −. The base display follows and the app says
   *confirmed*. If the app says *not confirmed*, note what the base shows.
5. [ ] **Setpoint from the base.** Change it with the base's buttons; the phone follows within a
   few seconds.
6. [ ] **Silence an alarm.** Set the thermometer alarm below the current temperature so the base
   beeps. Tap *Stop alarm* on the phone: the base goes quiet.
7. [ ] **Timer.** Base controls → set and start the timer. Note whether the value counts in
   seconds and whether the base display follows.
8. [ ] **Unit.** Base controls → switch °C/°F. The base display changes; the phone keeps showing
   correct temperatures.
9. [ ] **Sound.** Base controls → sound off / on; the base's beeps follow.
10. [ ] **Reconnect.** Walk out of range until the app raises *Connection lost*; walk back. The app
    reconnects by itself within about a minute and the log continues without a gap of more than the
    time you were away.
11. [ ] **Two-hour run with the screen off.** Start a real or water-bath cook, plan it, lock the
    phone and leave it for two hours. The ongoing notification keeps updating; the log has no gaps
    over 1 minute; the 5-minute and pull alarms sound and the pull alarm shows full screen over
    the lock screen.
12. [ ] **Probe 2** (only if you have a two-probe model): both probes show and can be set.

Report results in the "hardware test" discussion or an issue, with the diagnostics file.
