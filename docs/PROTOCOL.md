# JOYBIBIQ thermometer Bluetooth protocol

Reverse-engineered from one device (board marked `HKW-BQJ-N-BT 20230831_V1.1`, one wireless probe)
and from reading the original app. **Confirmed on that device: reading, and
(2026-12-22) setting the probe 1 alarm temperature, sound, display unit and timer (value, start, stop; seconds).** The commands come
from reading the original app; the ones still untested are listed under "Not verified".

## Link

Bluetooth LE, no pairing, no bonding, no encryption. The device advertises a name containing
`JOYBIBIQ`. Connect with `autoConnect = false` and `TRANSPORT_LE`.

| Item | UUID | Notes |
|---|---|---|
| Service | `01020304-0506-1000-8000-00805f9b34fb` | |
| Command characteristic | `000084cf-f7e3-55b4-6c4c-9fd140100a16` | write without response |
| Data characteristic | `000084cf-f7e3-55b4-6c4c-9fd140100a17` | notify, enable via CCCD `0x2902` |

> **Never write to service `f000ffc0-0451-4000-b000-000000000000`.** It is a firmware update
> service and a stray write can brick the device. The app also ignores service `0xFEE0`, the Device
> Information service (it holds SDK placeholder values) and the standard Battery service (always
> reports 0). The app's Bluetooth layer refuses any write that is not to the command
> characteristic above.

Every frame is 10 bytes. The last byte is the XOR of the first nine.

## Thermometer to phone: `CC DD 0A <type> <d0..d4> <xor>`

Types `01` and `02` are probe 1 and probe 2:

| Byte | Meaning |
|---|---|
| d0 | core temperature, °C + 50 |
| d1 | probe battery, stored value + 122; levels at 260 (full), 242, 212, below is low |
| d2 | food type chosen in the original app (0 when unused) |
| d3 | alarm temperature (setpoint), °C + 50 |
| d4 | status: bit0 low battery, bit1 alarm temperature reached, bit2 probe data received, bit3 no signal from probe; high nibble is a "taste level" |

Type `0F` is the base unit:

| Byte | Meaning |
|---|---|
| d0, d1 | timer value in seconds, big endian; counts down while running, with a frame every second (300 observed with the timer off) |
| d2 | base battery, stored value + 122; levels at 275 (full), 258, 220, below is low |
| d3 | status: bit0 unit (1 = Fahrenheit on the display), bit1 sound on, bit2 probe pairing mode, bit3 timer running, bits 4-5 probe mode, bit6 alarm sounding (the base beeps while it is set; confirmed on hardware 2026-12-22) |
| d4 | number of probes (1 on the confirmed unit) |

Type `FF` is version information. The original app only keeps d4.

Temperatures are always sent in Celsius, whatever unit the display shows. Resolution is 1 degree.
The device sends a base frame and a probe frame roughly every 20 seconds, usually twice each, and
immediately when a button on the device changes something. On subscribe it sends `FF`, `0F`, `01`.

Real frames captured from the confirmed device (used as unit tests in `:core`):

```
CC DD 0A 01 4A 90 00 66 04 A2   probe 1: 24 C, alarm 52 C
CC DD 0A 01 56 8C 00 78 04 BC   probe 1: 36 C, alarm 70 C
CC DD 0A 01 59 8B 00 7D 04 B1   probe 1: 39 C, alarm 75 C
CC DD 0A 0F 01 2C BB 00 01 83   base: timer 300, battery 187+122, no flags, 1 probe
CC DD 0A FF 10 15 0F 02 00 EC   version
CC DD 0A 0F 00 0A A9 0A 01 BC   base: timer 10 s, just started, sound on
CC DD 0A 0F 00 09 A9 4A 01 FF   base: timer 9 s, running, bit6 set: the base is beeping
```

The temperature and setpoint decoding is confirmed against the device's own display.

The base has no timer buttons and the original JOYBIBIQ app has no timer. Starting the timer with a `0F` write from
this app made the base beep right away (also with 60 s) and set bit6, so bit6 really means "alarm sounding". The
correct way to use the timer is unknown, so the app offers no base timer (use a custom alert on elapsed time). It
still parses and shows the timer fields (Diagnostics), and Silence clears the alarm and timer bits, so it can stop a
timer that is already running.

## Phone to thermometer: `CC AA 0A <type> <d0..d4> <xor>`

Note the different header (`CC AA`).

| Type | Purpose | d0..d4 |
|---|---|---|
| `01` / `02` | set probe 1 / 2 | last temp byte, (last battery byte + 122) & 0xFF, food type, alarm °C + 50, taste << 4 |
| `0F` | set base | timer high, timer low, 0, flags, 0 where flags = unit + 2·sound + 8·timerOn + 64·alarm |
| `BB` | ask for everything | `01 00 00 00 00` (full frame `CC AA 0A BB 01 00 00 00 00 D6`) |
| `FF` | ask for version | all zero (full frame `CC AA 0A FF 00 00 00 00 00 93`) |

Examples: `CC AA 0A 01 59 05 00 6E 00 5F` sets the probe 1 alarm to 60 °C.
`CC AA 0A 0F 01 2C 00 00 00 4E` silences an active alarm (alarm and timer bits cleared).

How the original app uses them, and how this app copies it:

- After connecting it sends `BB` every 3 seconds until it has received `FF`, `0F` and `01`.
- To change a setpoint it echoes the probe's last frame back with a new alarm byte.
- To stop an alarm it sends `0F` with the alarm and timer bits cleared, repeating up to 6 times a
  few hundred milliseconds apart.
- There is also a type `FD` command with unknown purpose. This app never sends it. `WriteGuard` lets only the types the app sends through (`01`/`02` probe, `0F` base, `BB` sync) and refuses every other type, `FD` and `FF` included.

The app confirms every write by watching for the echoed value in
the next frames and says plainly when the thermometer did not confirm.

## Not verified

- The silence command on a sounding alarm, and the sync and version requests.
- What the base sends when the timer reaches zero.
- Probe 2, and any model reporting a probe count other than 1. The original app switches to a
  different screen when the probe count is 17, so other variants exist.
- The meaning of the "taste level" and "probe mode" fields.

If your thermometer behaves differently, open the app's Diagnostics screen, tap **Share
diagnostics**, and attach the file to a "different variant" issue.
