package io.github.coffee0297.openmeatprobe.service

import io.github.coffee0297.openmeatprobe.cook.ControllerState

/** When the service holds its partial wake lock: only while a real (Bluetooth) link session is active, never for the simulator or an idle app. */
object WakeLockPolicy {
    fun shouldHold(s: ControllerState): Boolean = s.active && !s.simulated
}
