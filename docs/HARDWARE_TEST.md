# Hardware test checklist

Run these on a real thermometer, in this order: each step proves more than the one after it.
Keep the **Share troubleshooting report** file (English *Troubleshooting*, Danish *Fejlsøgning*: Thermometer tab or Settings) from any step that fails and attach it to
an issue. Tick a box only when you saw it with your own eyes.

Setup: charge the base and the probe, install the APK, allow Bluetooth and notifications.

1. [ ] **Connect.** Start screen → *Connect thermometer* → pick the `JOYBIBIQ…` device. The top of the Cook tab
   shows *Connected* within 10 s. Troubleshooting shows incoming `CC DD 0A FF`, `0F` and `01` frames.
2. [ ] **Temperature matches the display.** Probe in water or air: the phone and the base show the
   same core temperature (±1 °C) for 5 minutes. The setpoint shown on the phone matches the base.
3. [ ] **Battery.** Base and probe battery levels are shown and plausible.
4. [ ] **Change the setpoint from the phone** (first write ever tested). Thermometer tab →
   *Alarm temperature on the thermometer* → + / −. The base display follows and the app says
   *confirmed*. If the app says *not confirmed*, note what the base shows.
5. [ ] **Setpoint from the base.** Change it with the base's buttons; the phone follows within a
   few seconds.
6. [ ] **Silence an alarm.** Set the thermometer alarm below the current temperature so the base
   beeps. Tap *Switch off the thermometer's alarm* (Thermometer tab; Danish *Sluk termometerets alarm*) on the phone: the base goes quiet.
7. [ ] **Unit.** Base controls → switch °C/°F. The base display changes; the phone keeps showing
   correct temperatures.
8. [ ] **Sound.** Base controls → sound off / on; the base's beeps follow.
9. [ ] **Reconnect.** Walk out of range until the app raises *Connection lost*; walk back. The app
    reconnects by itself within about a minute and the log continues without a gap of more than the
    time you were away.
10. [ ] **Two-hour run with the screen off.** Start a real or water-bath cook, plan it, lock the
    phone and leave it for two hours. The ongoing notification keeps updating; the log has no gaps
    over 1 minute; the 5-minute and pull alarms sound and the take-out alarm shows full screen (a red page with two large buttons) over
    the lock screen.
11. [ ] **Base off, nothing cooking.** With no temperature set in the plan (or with the cook finished), switch the base off: the notification
    says *Connection lost* and is gone after about a minute, with no other message.
12. [ ] **Base off during a cook.** With a cook running (core risen 3 °C or more), switch the base off:
    the notification says *Connection lost* with the last reading and time, never a live-looking
    temperature; the Cook tab turns grey and says *Last reading at …* with no take-out temperature or time estimate. After
    10 minutes the notification is replaced by one dismissible message that the cook is saved.
    *Disconnect* on the notification removes it at once.
13. [ ] **Swipe the app away while connected.** The notification stays and keeps updating; reopening
    shows the live cook. **Swipe it away with the base off:** the notification disappears;
    reopening continues the cook and reconnects.
14. [ ] **Probe 2** (only if you have a two-probe model): both probes show and can be set.

15. [ ] **Screen off for 15 minutes during a cook.** Start a cook with the real thermometer, turn the screen off and do not touch the
    phone. Then switch the base off: *Connection lost* sounds within 90 s even though the screen is off. Switch it on again, wait for
    the alarm to clear, and let the pull alarm come with the screen off. Check Battery use afterwards: the app is listed, but only for
    the time a session was active; with nothing connected it must not hold the phone awake.
16. [ ] **Second piece of meat.** Finish a cook (peak detected), take the probe out, put it in new, cold meat and connect again: a new
    cook starts by itself and the old one is in History. Then do the same with a cook that was left *unfinished* for over 30 minutes:
    the Cook tab offers *Fortsæt stegningen* / *Ny stegning*. Check that the first reading of a connection is never 0 degrees
    (watch the graph and the exported CSV).
17. [ ] **Alarm overlap.** Let the pull alarm sound and, without stopping it, switch the base off: the pull alarm keeps sounding;
    *Stop* then reveals *Connection lost*; switching the base on clears that one. Swipe the alarm notification away: the sound stops.
    Set a repeating custom alert and leave it unstopped: it sounds again next time. Press *The meat is out* (Danish *Kødet er taget ud*) while the base beeps: both stop
    and the phone does not start again.
18. [ ] **Cannot hear it.** Set the alarm volume to 0, then turn on total silence, then switch off notifications for the app: the Cook
    tab shows a warning each time with a button to the right settings page.

19. [ ] **Choose meat, the base changes.** Connect, set the alarm on the base to something else, then pick a food and doneness on the Plan tab.
    Within a second or two the base shows the take-out temperature and the plan page says *Termometeret bipper ved …°*. Change the doneness and
    press - / + on the oven temperature several times: the base follows. Also pick the food with the base off, then connect: it gets the value.
    Switch the base off and on (another value set): the plan's value comes back.
20. [ ] **Use this plan.** Type a temperature and, without closing the keyboard, tap *Brug planen*: the button is visible above the keyboard,
    the typed number is used, the base changes and the Cook tab opens. From the start screen the button goes back. An impossible number (999)
    shows the error and stays.
21. [ ] **Base buttons win.** After the base has taken the plan's value, change the alarm with the base's own buttons: the base keeps your value,
    *Følg planen* (Thermometer tab) is off and the plan page says *Termometeret står på …°*. The same for - / + on the Thermometer tab. Turn
    *Følg planen* on again: the plan's value is back. Note any case where the switch turns off without you pressing anything. The plan page then says *Temperaturen blev ændret på
    termometeret*. Also: pull the probe plug (no signal), change the alarm on the base, plug it in again: your value stays.
22. [ ] **Base lost early.** Set a temperature, put the probe in meat at room temperature, and within a minute or two switch the base off
    (screen off). After about a minute one sound and vibration with *Termometeret er væk*; the ongoing notification is gone. Connect again: the
    message disappears. Repeat with *Disconnect* and with the app swiped away while the base is off: no message.

23. [ ] **Sound off, resting, finished.** With the base sound off the plan page says the temperature is set but the sound is off. After
    *Kødet er taget ud* it says the food is resting; when the cook is finished the button reads *Start ny stegning*, and pressing it starts a new
    cook whose temperature reaches the base.

Report results in the "hardware test" discussion or an issue, with the troubleshooting file.
