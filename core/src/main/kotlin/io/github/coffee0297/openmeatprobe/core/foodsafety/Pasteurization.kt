package io.github.coffee0297.openmeatprobe.core

/*
 * Pasteurisation (lethality) guidance from the USDA FSIS cooking guideline tables.
 *
 * Source: USDA FSIS, "FSIS Cooking Guideline for Meat and Poultry Products (Revised Appendix A)",
 * document FSIS-GD-2021-14, December 2021, https://www.fsis.usda.gov/guidelines/2021-0014 .
 * Tables 2 (meat, p.35), 3 (chicken, p.37) and 4 (turkey, p.38). The values below were transcribed from a copy of the
 * PDF (https://fsistraining.fsis.usda.gov/pluginfile.php/17041/mod_resource/content/2/Appendix-A%20.pdf); see
 * docs/FOOD_SAFETY_SOURCE.md for how they were checked.
 *
 * The guideline is written for industrial establishments. Using it for a home cook is an extrapolation: it assumes
 * the stated humidity and come-up conditions, and a probe cannot measure those. The UI says so.
 */

/** One row: the minimum internal temperature in °C (converted from the published °F) and the dwell time. 0 = instant. */
data class PasteurRow(val tempF: Int, val seconds: Double) {
    val tempC: Double get() = Units.fToC(tempF.toDouble())
    val instant: Boolean get() = seconds <= 0.0
}

object PasteurTables {
    /** Table 2, 7-log column, FSIS-GD-2021-14 p.35: published °F and seconds (minutes x 60). 158 F and up: 0 = instant. */
    val MEAT_7LOG: List<PasteurRow> = listOf(
        130 to 7260, 131 to 5820, 132 to 4620, 133 to 3720, 134 to 2820, 135 to 2220, 136 to 1920, 137 to 1440,
        138 to 1140, 139 to 900, 140 to 720, 141 to 600, 142 to 480, 143 to 360, 144 to 300, 145 to 240,
        146 to 182, 147 to 144, 148 to 115, 149 to 91, 150 to 72, 151 to 58, 152 to 46, 153 to 37,
        154 to 29, 155 to 23, 156 to 19, 157 to 15, 158 to 0, 159 to 0, 160 to 0,
    ).map { PasteurRow(it.first, it.second.toDouble()) }

    /**
     * Poultry: the longer of the chicken (Table 3, p.37) and turkey (Table 4, p.38) times at 7-log, 12 % fat column
     * (FSIS p.36: for other or mixed species use the longest time; p.39: 12 % fat values may be used for higher or
     * unknown fat). The max is derived by this project, not published. 165 F is instant in both tables.
     */
    val POULTRY_MAX: List<PasteurRow> = listOf(
        136 to 4884.0, 137 to 3930.0, 138 to 3174.0, 139 to 2580.0, 140 to 2100.0, 141 to 1722.0, 142 to 1422.0,
        143 to 1188.0, 144 to 996.0, 145 to 828.0, 146 to 690.0, 147 to 564.0, 148 to 462.0, 149 to 372.0,
        150 to 294.0, 151 to 228.0, 152 to 168.0, 153 to 126.0, 154 to 96.0, 155 to 78.0, 156 to 60.0,
        157 to 50.4, 158 to 40.9, 159 to 33.2, 160 to 26.9, 161 to 21.9, 162 to 17.7, 163 to 14.4,
        164 to 11.7, 165 to 0.0,
    ).map { PasteurRow(it.first, it.second) }

    fun rows(category: PasteurCategory): List<PasteurRow> = when (category) {
        PasteurCategory.OTHER_MEAT -> MEAT_7LOG
        PasteurCategory.POULTRY -> POULTRY_MAX
        PasteurCategory.OFF -> emptyList()
    }
}

/**
 * What the card shows. [fraction] is the lethality accumulated (1.0 = done), [referenceC] the table temperature the
 * "held X of Y" line is about (the row for the latest reading rounded down, or the lowest row when below the table),
 * [heldSec] the time spent at or above it and [requiredSec] its dwell time (0 = instant).
 */
data class PasteurResult(
    val category: PasteurCategory,
    val fraction: Double,
    val done: Boolean,
    val referenceC: Double,
    val heldSec: Double,
    val requiredSec: Double,
    /** The latest reading is below the lowest table row, so nothing is counted yet. */
    val belowTable: Boolean,
    val lowestC: Double,
    val instantC: Double,
)

object Pasteurization {
    /** Intervals longer than this (a lost connection, a resumed cook) count for nothing: nobody measured them. */
    const val MAX_GAP_S = 90.0

    /**
     * The thermometer reports whole degrees and its rounding is unknown (a shown 63 may be 62.5 to 63.5), so every
     * reading is evaluated as (reading - 0.5 C) before it is rounded down to a table row.
     */
    const val READING_MARGIN_C = 0.5

    /** The instant row only counts after the core stayed at or above it, with readings at both ends, this long in a row. */
    const val INSTANT_HOLD_S = 30.0

    private const val EPS = 1e-9

    /** The row for [c]: the last row at or below it ("round down toward safety"), or null below the table. */
    fun rowFor(rows: List<PasteurRow>, c: Double): PasteurRow? = rows.lastOrNull { it.tempC <= c + EPS }

    /** The temperature a reading is evaluated as. */
    fun effective(readingC: Double): Double = readingC - READING_MARGIN_C

    /**
     * Accumulates lethality over [samples] (time in seconds, core °C). Each reading counts as [effective]. For each
     * interval the temperature is the lower of its two readings, the required time is the table time at the row at or
     * below it (no interpolation), and `fraction += dt / required`. The instant row (no dwell time) counts only for an
     * interval whose both ends are at or above it, and finishes the cook once such intervals have followed each other
     * for [INSTANT_HOLD_S]. Intervals over [MAX_GAP_S] count for nothing and break that run. Null for
     * [PasteurCategory.OFF] or without readings.
     */
    fun evaluate(samples: List<Sample>, category: PasteurCategory): PasteurResult? {
        val rows = PasteurTables.rows(category)
        if (rows.isEmpty() || samples.isEmpty()) return null
        val instantC = rows.first { it.instant }.tempC
        var fraction = 0.0
        var instant = false
        var run = 0.0   // length of the current run of instant intervals
        for (i in 1 until samples.size) {
            val a = samples[i - 1]; val b = samples[i]
            val dt = b.t - a.t
            if (dt <= 0 || dt > MAX_GAP_S) { run = 0.0; continue }
            val row = rowFor(rows, effective(minOf(a.c, b.c)))
            if (row == null) { run = 0.0; continue }
            if (row.instant) {
                run += dt
                if (run + EPS >= INSTANT_HOLD_S) instant = true
            } else {
                run = 0.0
                fraction += dt / row.seconds
            }
        }
        val last = effective(samples.last().c)
        val ref = rowFor(rows, last) ?: rows.first()
        // seconds at or above the reference row (for an instant reference: the run in progress, towards INSTANT_HOLD_S)
        val held = if (ref.instant) run else {
            var h = 0.0
            for (i in 1 until samples.size) {
                val a = samples[i - 1]; val b = samples[i]
                val dt = b.t - a.t
                if (dt > 0 && dt <= MAX_GAP_S && effective(minOf(a.c, b.c)) + EPS >= ref.tempC) h += dt
            }
            h
        }
        val done = instant || fraction >= 1.0 - EPS
        return PasteurResult(
            category, if (done) maxOf(fraction, 1.0) else fraction, done, ref.tempC, held, ref.seconds,
            belowTable = rowFor(rows, last) == null, lowestC = rows.first().tempC, instantC = instantC,
        )
    }
}
