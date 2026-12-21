package io.github.coffee0297.openmeatprobe.ui

import android.content.Context
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.InFrame
import io.github.coffee0297.openmeatprobe.cook.LogDirection
import io.github.coffee0297.openmeatprobe.cook.LogEntry

/**
 * Localised description of a log entry for the Diagnostics screen. The log itself and the shared diagnostics file
 * stay in English (see FrameDescriber); this re-decodes the stored hex with string resources.
 */
object FrameText {
    fun describe(c: Context, e: LogEntry): String = when (e.direction) {
        LogDirection.NOTE -> note(c, e.text)
        LogDirection.IN -> incoming(c, parseHex(e.hex))
        LogDirection.OUT -> outgoing(c, parseHex(e.hex) ?: return e.text)
    }

    private fun parseHex(hex: String): ByteArray? = try {
        hex.trim().split(' ').filter { it.isNotEmpty() }.map { it.toInt(16).toByte() }.toByteArray()
    } catch (_: NumberFormatException) { null }

    private fun note(c: Context, text: String): String = when {
        text == "disconnected" -> c.getString(R.string.note_disconnected)
        text == "write was refused or failed" -> c.getString(R.string.note_write_failed)
        text.startsWith("link ") -> c.getString(R.string.note_link_state, text.removePrefix("link "))
        else -> text
    }

    private fun incoming(c: Context, bytes: ByteArray?): String {
        fun s(id: Int, vararg a: Any) = c.getString(id, *a)
        return when (val m = Frames.parseFrame(bytes)) {
            null -> s(R.string.frame_invalid)
            is InFrame.Probe -> buildString {
                append(s(R.string.frame_probe, m.probe, m.tempC, m.targetC, m.battRaw + Frames.VOLT_OFFSET))
                if (m.noSignal) append(", ").append(s(R.string.frame_no_signal))
                if (m.targetReached) append(", ").append(s(R.string.frame_target_reached))
                if (m.lowBatt) append(", ").append(s(R.string.frame_low_battery))
            }
            is InFrame.Base -> buildString {
                append(s(R.string.frame_base, m.battRaw + Frames.VOLT_OFFSET, m.timerSec))
                if (m.timerOn) append(" (").append(s(R.string.frame_timer_running)).append(")")
                if (m.alarm) append(", ").append(s(R.string.frame_alarm_active))
                append(", ").append(s(if (m.sound) R.string.frame_sound_on else R.string.frame_sound_off))
                append(", ").append(s(if (m.unitF) R.string.frame_unit_f else R.string.frame_unit_c))
                append(", ").append(s(R.string.frame_probes, m.probeCount))
            }
            is InFrame.Version -> s(R.string.frame_version, m.data.joinToString("."))
            is InFrame.Unknown -> s(R.string.frame_unknown, "%02X".format(m.code))
        }
    }

    private fun outgoing(c: Context, frame: ByteArray): String {
        fun s(id: Int, vararg a: Any) = c.getString(id, *a)
        if (frame.size != 10) return s(R.string.frame_out_bad_length, frame.size)
        val d = (4 until 9).map { frame[it].toInt() and 0xff }
        return when (val type = frame[3].toInt() and 0xff) {
            0x01, 0x02 -> s(R.string.frame_out_set_probe, type, d[3] - Frames.OFFSET)
            0x0f -> s(
                R.string.frame_out_set_base, (d[0] shl 8) or d[1],
                s(if (d[3] and 0x40 != 0) R.string.frame_alarm_on else R.string.frame_alarm_off) + ", " +
                    s(if (d[3] and 0x08 != 0) R.string.frame_timer_on else R.string.frame_timer_off),
            )
            0xbb -> s(R.string.frame_out_ask_all)
            0xff -> s(R.string.frame_out_ask_version)
            else -> s(R.string.frame_out_type, "%02X".format(type))
        }
    }
}
