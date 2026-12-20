package io.github.coffee0297.openmeatprobe.core

/*
 * Frames for the JOYBIBIQ thermometer protocol (see docs/PROTOCOL.md).
 *
 * UNVERIFIED ON HARDWARE: reading (frames from the thermometer) is confirmed on one device. Every
 * write command built here (setpoint, base settings, silence, sync, version request) was taken from
 * reading the original app and has not been tested on real hardware. The timer unit is probably
 * seconds. Probe 2 and any probe count other than 1 are unverified. The meaning of the "taste
 * level" and "probe mode" fields is unknown.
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
    const val OFFSET = 50
    const val VOLT_OFFSET = 122

    fun xor(bytes: ByteArray, n: Int): Int = TODO()
    fun withChecksum(nine: ByteArray): ByteArray = TODO()
    fun hex(bytes: ByteArray): String = TODO()
    fun parseFrame(f: ByteArray?): InFrame? = TODO()

    fun buildProbeFrame(probe: Int, tempRaw: Int, battRaw: Int, food: Int, targetC: Double, taste: Int = 0): ByteArray = TODO()
    fun buildBaseFrame(timerSec: Int, unitF: Boolean, sound: Boolean, timerOn: Boolean, alarm: Boolean): ByteArray = TODO()
    fun buildSyncFrame(): ByteArray = TODO()
    fun buildVersionRequest(): ByteArray = TODO()
    fun battLevel(kind: BattKind, raw: Int): Int = TODO()
}