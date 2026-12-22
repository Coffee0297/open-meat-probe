package io.github.coffee0297.openmeatprobe.core

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** The time ranges offered under the chart. [seconds] is the width of the visible window; null means the whole cook. */
enum class ChartRange(val seconds: Double?) {
    MIN_15(15 * 60.0), MIN_30(30 * 60.0), HOUR_1(3600.0), WHOLE(null),
}

/** The visible part of the time axis, seconds since the start of the cook. */
data class TimeWindow(val start: Double, val end: Double) {
    val span: Double get() = end - start
    operator fun contains(t: Double) = t >= start && t <= end
}

/**
 * Where the chart looks. [spanSec] is the width of the window (null: the whole cook). While [following] the window tracks the
 * newest reading; otherwise [startSec] is its left edge. A zoomed span that matches none of the [ChartRange]s has no [range].
 */
data class ChartViewport(val spanSec: Double? = null, val startSec: Double = 0.0, val following: Boolean = true) {
    val range: ChartRange? get() = ChartRange.entries.firstOrNull { it.seconds == spanSec }

    /** The "Now" button is offered when the view was moved away from the newest reading. */
    val showNow: Boolean get() = !following
}

/** A y axis with ticks at multiples of [step]. */
data class YScale(val lo: Int, val hi: Int, val step: Int) {
    fun fraction(c: Double): Double = ((c - lo) / (hi - lo)).coerceIn(0.0, 1.0)
    val ticks: List<Int> get() = ((ceil(lo / step.toDouble()).toInt() * step)..hi step step).toList()
}

/** Pure arithmetic of the chart's visible window: ranges, following, panning, zooming and the y axis that fits the window. */
object ChartWindows {
    /** Share of the window's width kept free to the right of the newest reading for the forecast. */
    const val FORECAST_SHARE = 0.3

    /** The narrowest window pinch zoom allows. */
    const val MIN_SPAN_SEC = 300.0

    /** The y axis never spans less than this many degrees. */
    const val MIN_Y_SPAN_C = 15

    /** Where the forecast ends (only when one is drawn), else the newest reading. */
    fun forecastEnd(lastT: Double, remainingSec: Double?): Double =
        if (ChartMath.showForecast(remainingSec)) lastT + remainingSec!! * 1.08 else lastT

    /** Width of the whole-cook window. */
    fun wholeSpan(lastT: Double, remainingSec: Double?): Double = ChartMath.tMax(lastT, remainingSec)

    fun select(range: ChartRange) = ChartViewport(spanSec = range.seconds)

    /** The window that is visible now. */
    fun window(vp: ChartViewport, lastT: Double, remainingSec: Double?): TimeWindow {
        val span = vp.spanSec ?: return TimeWindow(0.0, wholeSpan(lastT, remainingSec))
        val start = if (vp.following) followStart(span, lastT) else clampStart(vp.startSec, span, lastT, remainingSec)
        return TimeWindow(start, start + span)
    }

    private fun followStart(span: Double, lastT: Double) = max(0.0, lastT - (1 - FORECAST_SHARE) * span)

    /** The left edge stays in [0, the position that puts the end of the forecast, or the following position, at the right edge]. */
    fun clampStart(start: Double, span: Double, lastT: Double, remainingSec: Double?): Double {
        val limit = max(forecastEnd(lastT, remainingSec), lastT + FORECAST_SHARE * span)
        return start.coerceIn(0.0, max(0.0, limit - span))
    }

    /** Drag by [dtSec] seconds (positive: later in time). Stops following; unchanged when there is nowhere to go. */
    fun pan(vp: ChartViewport, dtSec: Double, lastT: Double, remainingSec: Double?): ChartViewport {
        val span = vp.spanSec ?: return vp
        val w = window(vp, lastT, remainingSec)
        val start = clampStart(w.start + dtSec, span, lastT, remainingSec)
        if (abs(start - w.start) < 1e-9) return vp
        return ChartViewport(span, start, following = false)
    }

    /**
     * Pinch: [factor] above 1 zooms in, [focus] (0..1) is the point of the window that stays put. The span stays between
     * [MIN_SPAN_SEC] and the whole cook; reaching the whole cook gives the whole-cook view.
     */
    fun zoom(vp: ChartViewport, factor: Double, focus: Double, lastT: Double, remainingSec: Double?): ChartViewport {
        if (factor <= 0.0 || !factor.isFinite()) return vp
        val whole = wholeSpan(lastT, remainingSec)
        val w = window(vp, lastT, remainingSec)
        val span = (w.span / factor).coerceIn(min(MIN_SPAN_SEC, whole), whole)
        if (span >= whole - 1e-6) return ChartViewport()
        if (vp.following) return ChartViewport(span)
        val f = focus.coerceIn(0.0, 1.0)
        val start = clampStart(w.start + f * w.span - f * span, span, lastT, remainingSec)
        return ChartViewport(span, start, following = false)
    }

    /** The y axis for [w]: readings (and the forecast) inside it, the edge values of the curve, goal and pull lines. */
    fun yScale(
        samples: List<Sample>, forecast: List<Sample>, w: TimeWindow, goalC: Double?, pullC: Double?, lastC: Double,
        samples2: List<Sample> = emptyList(),
    ): YScale {
        var lo = Double.POSITIVE_INFINITY; var hi = Double.NEGATIVE_INFINITY
        fun take(c: Double) { if (c < lo) lo = c; if (c > hi) hi = c }
        for (list in listOf(samples, forecast, samples2)) {
            for (s in list) if (s.t in w) take(s.c)
            valueAt(list, w.start)?.let(::take)
            valueAt(list, w.end)?.let(::take)
        }
        goalC?.let(::take)
        pullC?.let(::take)
        if (lo.isInfinite()) take(lastC)
        var l = floor((lo - 2) / 5).toInt() * 5
        var h = ceil((hi + 2) / 5).toInt() * 5
        if (h - l < MIN_Y_SPAN_C) {
            val center = (l + h) / 2.0
            l = floor((center - MIN_Y_SPAN_C / 2.0) / 5).toInt() * 5
            h = l + MIN_Y_SPAN_C
        }
        val span = h - l
        val step = listOf(5, 10, 20, 50).firstOrNull { span / it <= 6 } ?: 100
        return YScale(l, h, step)
    }

    /** The curve's value at [t] when [t] lies between its first and last point (linear), else null. */
    fun valueAt(pts: List<Sample>, t: Double): Double? {
        if (pts.size < 2 || t < pts.first().t || t > pts.last().t) return null
        val i = pts.indexOfFirst { it.t >= t }
        if (i <= 0) return pts[0].c
        val a = pts[i - 1]; val b = pts[i]
        return if (b.t == a.t) b.c else a.c + (b.c - a.c) * (t - a.t) / (b.t - a.t)
    }
}
