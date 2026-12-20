package io.github.coffee0297.openmeatprobe.core

import kotlin.math.floor

enum class TempUnit { C, F }

object Units {
    fun cToF(c: Double): Double = c * 9 / 5 + 32
    fun fToC(f: Double): Double = (f - 32) * 5 / 9

    /** JavaScript Math.round semantics: floor(x + 0.5). */
    fun jsRound(x: Double): Long = floor(x + 0.5).toLong()

    fun fromCelsius(c: Double, unit: TempUnit): Double = if (unit == TempUnit.F) cToF(c) else c
    fun toCelsius(v: Double, unit: TempUnit): Double = if (unit == TempUnit.F) fToC(v) else v
}

object NumberInput {
    /** Parses a number typed with a comma or a dot as decimal mark; null when blank or not a finite number. */
    fun parse(text: String): Double? {
        val t = text.trim().replace(',', '.')
        if (t.isEmpty()) return null
        return t.toDoubleOrNull()?.takeIf { it.isFinite() }
    }
}

/** A temperature difference (not a point) in [unit]: no 32 offset. */
fun Units.deltaFromCelsius(dc: Double, unit: TempUnit): Double = if (unit == TempUnit.F) dc * 9 / 5 else dc
