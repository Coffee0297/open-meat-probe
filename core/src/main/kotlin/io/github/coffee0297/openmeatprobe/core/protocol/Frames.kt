package io.github.coffee0297.openmeatprobe.core

/*
 * Frames for the JOYBIBIQ thermometer protocol (see docs/PROTOCOL.md).
 *
 * CONFIRMED on one device (2026-12-22): reading, and the writes for the probe 1 setpoint, sound,
 * display unit and timer (value, start, stop; the timer counts in seconds). The base echoed each one.
 * Status bit6 ([InFrame.Base.alarm]) means the base is sounding: starting the timer made it beep at once.
 * The app offers no base timer because its intended use is unknown.
 * UNVERIFIED ON HARDWARE: silencing a sounding alarm, the sync and version requests, probe 2 and any
 * probe count other than 1. The meaning of the "taste level" and "probe mode" fields is unknown.
 *
 * Safety: never write to service f000ffc0-0451-4000-b000-000000000000 (firmware update). There is
 * deliberately no builder for the command type FD (unknown purpose).
 */

/** A decoded thermometer-to-phone frame. */
sealed interface InFrame {
    data class Probe(
        val probe: Int, val tempRaw: Int, val tempC: Int, val battRaw: Int, val food: Int,
        val targetC: Int, val status: Int, val lowBatt: Boolean, val targetReached: Boolean,
        val received: Boolean, val noSignal: Boolean, val taste: Int,
    ) : InFrame

    data class Base(
        val timerSec: Int, val battRaw: Int, val status: Int, val unitF: Boolean, val sound: Boolean,
        val pairing: Boolean, val timerOn: Boolean, val mode: Int, val alarm: Boolean, val probeCount: Int,
    ) : InFrame

    data class Version(val data: List<Int>) : InFrame
    data class Unknown(val code: Int, val data: List<Int>) : InFrame
}

enum class BattKind { BASE, PROBE }

object Frames {
    const val OFFSET = 50          // temperatures are sent as degrees C + 50
    const val VOLT_OFFSET = 122    // battery bytes are sent minus 122

    private fun u(b: Byte): Int = b.toInt() and 0xff
    private fun bit(v: Int, n: Int): Boolean = ((v shr n) and 1) == 1

    fun xor(bytes: ByteArray, n: Int): Int {
        var x = 0
        for (i in 0 until n) x = x xor u(bytes[i])
        return x and 0xff
    }

    /** First nine bytes of [nine] plus their XOR as byte ten. */
    fun withChecksum(nine: ByteArray): ByteArray {
        val f = ByteArray(10)
        for (i in 0 until minOf(9, nine.size)) f[i] = nine[i]
        f[9] = xor(f, 9).toByte()
        return f
    }

    fun hex(bytes: ByteArray): String = bytes.joinToString(" ") { "%02X".format(u(it)) }

    /** Thermometer to phone: `CC DD 0A <type> <5 data bytes> <xor>`. Null when not a valid frame. */
    fun parseFrame(f: ByteArray?): InFrame? {
        if (f == null || f.size != 10 || u(f[0]) != 0xcc || u(f[1]) != 0xdd || u(f[2]) != 0x0a) return null
        if (xor(f, 9) != u(f[9])) return null
        val type = u(f[3])
        val data = (4 until 9).map { u(f[it]) }
        if (type == 0x01 || type == 0x02) {
            return InFrame.Probe(
                probe = type, tempRaw = u(f[4]), tempC = u(f[4]) - OFFSET, battRaw = u(f[5]), food = u(f[6]),
                targetC = u(f[7]) - OFFSET, status = u(f[8]), lowBatt = bit(u(f[8]), 0),
                targetReached = bit(u(f[8]), 1), received = bit(u(f[8]), 2), noSignal = bit(u(f[8]), 3),
                taste = u(f[8]) shr 4,
            )
        }
        if (type == 0x0f) {
            return InFrame.Base(
                timerSec = (u(f[4]) shl 8) or u(f[5]), battRaw = u(f[6]), status = u(f[7]),
                unitF = bit(u(f[7]), 0), sound = bit(u(f[7]), 1), pairing = bit(u(f[7]), 2),
                timerOn = bit(u(f[7]), 3), mode = (u(f[7]) shr 4) % 3, alarm = bit(u(f[7]), 6),
                probeCount = u(f[8]),
            )
        }
        if (type == 0xff) return InFrame.Version(data)
        return InFrame.Unknown(type, data)
    }

    /** Phone to thermometer: `CC AA 0A <type> <5 data bytes> <xor>`. UNVERIFIED, mirrors the original app. */
    fun buildProbeFrame(probe: Int, tempRaw: Int, battRaw: Int, food: Int, targetC: Double, taste: Int = 0): ByteArray {
        val target = maxOf(0L, minOf(255L, Units.jsRound(targetC) + OFFSET)).toInt()
        return withChecksum(byteArrayOf(
            0xcc.toByte(), 0xaa.toByte(), 0x0a, probe.toByte(), (tempRaw and 0xff).toByte(),
            ((battRaw + VOLT_OFFSET) and 0xff).toByte(), (food and 0xff).toByte(), target.toByte(),
            (((taste) shl 4) and 0xff).toByte(),
        ))
    }

    fun buildBaseFrame(timerSec: Int, unitF: Boolean, sound: Boolean, timerOn: Boolean, alarm: Boolean): ByteArray {
        val flags = (if (unitF) 1 else 0) + (if (sound) 2 else 0) + (if (timerOn) 8 else 0) + (if (alarm) 64 else 0)
        return withChecksum(byteArrayOf(
            0xcc.toByte(), 0xaa.toByte(), 0x0a, 0x0f, ((timerSec shr 8) and 0xff).toByte(),
            (timerSec and 0xff).toByte(), 0, flags.toByte(), 0,
        ))
    }

    fun buildSyncFrame(): ByteArray =
        withChecksum(byteArrayOf(0xcc.toByte(), 0xaa.toByte(), 0x0a, 0xbb.toByte(), 1, 0, 0, 0, 0))

    /** `CC AA 0A FF 00 00 00 00 00 93`. */
    fun buildVersionRequest(): ByteArray =
        withChecksum(byteArrayOf(0xcc.toByte(), 0xaa.toByte(), 0x0a, 0xff.toByte(), 0, 0, 0, 0, 0))

    /** Battery level 0..3 from the raw byte, using the original app's thresholds. */
    fun battLevel(kind: BattKind, raw: Int): Int {
        val v = raw + VOLT_OFFSET
        val th = if (kind == BattKind.BASE) intArrayOf(275, 258, 220) else intArrayOf(260, 242, 212)
        return if (v >= th[0]) 3 else if (v >= th[1]) 2 else if (v >= th[2]) 1 else 0
    }
}