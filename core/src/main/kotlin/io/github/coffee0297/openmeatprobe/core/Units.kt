package io.github.coffee0297.openmeatprobe.core

enum class TempUnit { C, F }

object Units {
    fun cToF(c: Double): Double = TODO()
    fun fToC(f: Double): Double = TODO()
    /** JavaScript Math.round semantics: floor(x + 0.5). */
    fun jsRound(x: Double): Long = TODO()
    fun fromCelsius(c: Double, unit: TempUnit): Double = TODO()
    fun toCelsius(v: Double, unit: TempUnit): Double = TODO()
}