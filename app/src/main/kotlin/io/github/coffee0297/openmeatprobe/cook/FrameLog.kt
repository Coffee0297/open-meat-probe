package io.github.coffee0297.openmeatprobe.cook

import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.InFrame

enum class LogDirection { IN, OUT, NOTE }

/** One line of the raw frame log. [hex] is empty for notes. Times are on the cook clock. */
data class LogEntry(val id: Long, val atMs: Long, val direction: LogDirection, val hex: String, val text: String)

/** Plain English description of a frame for the Diagnostics screen and the shared diagnostics file. */
object FrameDescriber {
    fun describe(m: InFrame?): String = when (m) {
        null -> "invalid frame"
        is InFrame.Probe -> "probe ${m.probe}: ${m.tempC} C, alarm ${m.targetC} C, battery ${m.battRaw + Frames.VOLT_OFFSET}" +
            (if (m.noSignal) ", no signal" else "") + (if (m.targetReached) ", target reached" else "") +
            (if (m.lowBatt) ", low battery" else "")
        is InFrame.Base -> "base: battery ${m.battRaw + Frames.VOLT_OFFSET}, timer ${m.timerSec} s" +
            (if (m.timerOn) " (running)" else "") + (if (m.alarm) ", alarm active" else "") +
            (if (m.sound) ", sound on" else ", sound off") + (if (m.unitF) ", F" else ", C") + ", probes ${m.probeCount}"
        is InFrame.Version -> "version " + m.data.joinToString(".")
        is InFrame.Unknown -> "unknown type %02X".format(m.code)
    }

    /** Describes an outgoing (phone to thermometer) frame by its type byte and data. */
    fun describeOut(frame: ByteArray): String {
        if (frame.size != 10) return "unexpected length ${frame.size}"
        val d = (4 until 9).map { frame[it].toInt() and 0xff }
        return when (val type = frame[3].toInt() and 0xff) {
            0x01, 0x02 -> "set probe $type alarm to ${d[3] - Frames.OFFSET} C"
            0x0f -> "set base: timer ${(d[0] shl 8) or d[1]} s" + (if (d[3] and 0x40 != 0) ", alarm on" else ", alarm off") +
                (if (d[3] and 0x08 != 0) ", timer on" else ", timer off")
            0xbb -> "ask for everything"
            0xff -> "ask for version"
            else -> "type %02X".format(type)
        }
    }
}
