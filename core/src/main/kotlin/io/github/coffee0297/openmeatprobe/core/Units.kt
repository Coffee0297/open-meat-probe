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

/** The plan fields typed by hand, with the plausible range in base units (degrees C, kg, cm). */
enum class PlanField(val min: Double, val max: Double) {
    OVEN(50.0, 400.0), GOAL(30.0, 120.0), WEIGHT(0.05, 30.0), THICKNESS(0.5, 20.0),
}

/** What typed text means for a plan field: cleared, a valid value in base units, or invalid (shown as an error, never applied). */
sealed interface FieldResult {
    data object Clear : FieldResult
    data class Valid(val value: Double) : FieldResult
    data object Invalid : FieldResult
}

object FieldInput {
    /** [fromDisplay] converts what was typed (for example degrees F) to base units before the range is checked. */
    fun resolve(text: String, field: PlanField, fromDisplay: (Double) -> Double): FieldResult {
        if (text.isBlank()) return FieldResult.Clear
        val v = NumberInput.parse(text)?.let(fromDisplay) ?: return FieldResult.Invalid
        return if (v in field.min..field.max) FieldResult.Valid(v) else FieldResult.Invalid
    }
}

/** A temperature difference (not a point) in [unit]: no 32 offset. */
fun Units.deltaFromCelsius(dc: Double, unit: TempUnit): Double = if (unit == TempUnit.F) dc * 9 / 5 else dc
