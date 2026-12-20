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