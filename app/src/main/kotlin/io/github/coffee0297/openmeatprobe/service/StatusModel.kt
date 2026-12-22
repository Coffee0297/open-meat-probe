package io.github.coffee0297.openmeatprobe.service

import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.cook.ControllerState

/** What the ongoing notification says, decided without Android so it can be unit tested. */
sealed interface StatusModel {
    /** Before the first connection (or nothing known yet). */
    data class Waiting(val bluetoothOff: Boolean = false) : StatusModel

    /** A live reading; [remainingSec] is null without an estimate. */
    data class Live(val coreC: Int, val remainingSec: Double?) : StatusModel

    /** The reading is stale: never shown as current, no time left. [lastC] and [atMs] are null when there was no reading. */
    data class Lost(val lastC: Int?, val atMs: Long?, val bluetoothOff: Boolean) : StatusModel

    companion object {
        fun of(s: ControllerState): StatusModel {
            val bt = s.link == LinkState.WAITING_FOR_BLUETOOTH
            val probe = s.cook.probe?.takeIf { !it.noSignal }
            if (s.stale) return Lost(probe?.tempC, s.lastReadingMs.takeIf { probe != null }, bt)
            if (bt) return Waiting(bluetoothOff = true)
            if (!s.live) return Waiting() // connecting, or no reading yet on this connection: an old value is never shown as current
            return if (probe == null) Waiting() else Live(probe.tempC, s.remainingSec)
        }
    }
}
