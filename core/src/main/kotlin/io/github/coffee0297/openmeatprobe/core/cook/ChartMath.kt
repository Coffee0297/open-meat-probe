package io.github.coffee0297.openmeatprobe.core

import kotlin.math.max

/** The time axis of the cook chart (port of the constants in the web app's drawChart). */
object ChartMath {
    /** Width of the time axis in seconds: at least 10 minutes, the last reading plus 5 %, the forecast end plus 8 %. */
    fun tMax(lastT: Double, remainingSec: Double?): Double =
        max(max(600.0, lastT * 1.05), if (remainingSec != null && remainingSec > 0) lastT + remainingSec * 1.08 else 0.0)

    /** Minutes between time labels: the first of 5, 10, 15, 30, 60, 120, 240 that gives at most 5 labels, else 480. */
    fun stepMinutes(tMaxSec: Double): Int = listOf(5, 10, 15, 30, 60, 120, 240).firstOrNull { tMaxSec / 60 / it <= 5 } ?: 480

    /** The forecast is drawn only while more than 30 s remain. */
    fun showForecast(remainingSec: Double?): Boolean = remainingSec != null && remainingSec > 30
}
