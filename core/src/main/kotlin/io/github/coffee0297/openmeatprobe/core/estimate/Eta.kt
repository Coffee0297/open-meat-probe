package io.github.coffee0297.openmeatprobe.core

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** One reading: [t] seconds, [c] degrees Celsius. */
data class Sample(val t: Double, val c: Double)

enum class EtaState { NEED_DATA, TOO_EARLY, REACHED, OVEN_TOO_COLD, NOT_RISING, NO_GOAL, OK }
enum class EtaMethod { MODEL, LINE, BLEND }

/** Fitted heating model: time scale [ts], start time [t0], start temperature [startC]. */
class Fit(val sse: Double, val ts: Double, val t0: Double, val startC: Double, val ovenC: Double, val shape: Shape)

/** Fields other than [state] are meaningful only when state == OK. */
data class EtaPrediction(
    val state: EtaState,
    val method: EtaMethod? = null,
    val etaSec: Double = 0.0,
    val lowSec: Double = 0.0,
    val highSec: Double = 0.0,
    val progress: Double = 0.0,
    val fit: Fit? = null,
)

/**
 * Time to goal. Early on the heating model carries the estimate; near the goal a straight line
 * through the last 10 minutes takes over. Range widths come from how the method did on simulated
 * cooks. Faithful port of reference/core.js.
 */
object Eta {
    const val MIN_SPAN = 240
    const val MIN_POINTS = 8
    const val MIN_RISE = 3
    const val FLAT_AFTER = 900
    const val LIN_WINDOW = 600

    private fun clamp01(x: Double) = max(0.0, min(1.0, x))

    fun theta(tp: HeatTable, fo: Double): Double {
        if (fo <= 0) return 1.0
        val f = tp.fo; val h = tp.th; val n = f.size
        if (fo >= f[n - 1]) return h[n - 1] * exp(-(fo - f[n - 1]) * tp.kt)
        var lo = 0; var hi = n - 1
        while (hi - lo > 1) { val m = (lo + hi) shr 1; if (f[m] <= fo) lo = m else hi = m }
        return h[lo] + ((h[hi] - h[lo]) * (fo - f[lo])) / (f[hi] - f[lo])
    }

    fun thetaInv(tp: HeatTable, th: Double): Double {
        if (th >= 1) return 0.0
        var lo = 0.0; var hi = tp.fo[tp.fo.size - 1] * 8
        for (i in 0 until 50) { val m = (lo + hi) / 2; if (theta(tp, m) > th) lo = m else hi = m }
        return (lo + hi) / 2
    }

    /** Least-squares line; returns (slope, intercept) or null when x has no spread. */
    fun regress(xs: DoubleArray, ys: DoubleArray): Pair<Double, Double>? {
        val n = xs.size; var sx = 0.0; var sy = 0.0
        for (i in 0 until n) { sx += xs[i]; sy += ys[i] }
        val mx = sx / n; val my = sy / n; var sxx = 0.0; var sxy = 0.0
        for (i in 0 until n) { val dx = xs[i] - mx; sxx += dx * dx; sxy += (xs[i] - mx) * (ys[i] - my) }
        if (sxx == 0.0) return null
        val slope = sxy / sxx
        return Pair(slope, my - slope * mx)
    }

    fun geom(a: Double, b: Double, n: Int): DoubleArray = DoubleArray(n) { i -> a * (b / a).pow(i.toDouble() / (n - 1)) }
    fun lin(a: Double, b: Double, n: Int): DoubleArray = DoubleArray(n) { i -> a + ((b - a) * i) / (n - 1) }

    private val TS_GRID = geom(300.0, 300000.0, 60)

    fun modelTemp(fit: Fit, t: Double): Double =
        fit.ovenC - (fit.ovenC - fit.startC) * theta(HeatTables.TPL.getValue(fit.shape), (t - fit.t0) / fit.ts)

    private class Cand(val startC: Double, val t0s: DoubleArray)

    /** Fit time scale and start time of the heating model to the log (grid search, least squares). */
    fun fitModel(samples: List<Sample>, ovenC: Double, shape: Shape): Fit? {
        val tpl = HeatTables.TPL.getValue(shape)
        val first = samples[0]
        val step = max(1, ceil(samples.size / 120.0).toInt())
        val pts = ArrayList<Sample>()
        var i = samples.size - 1
        while (i >= 0) { if (samples[i].c < ovenC - 0.5) pts.add(samples[i]); i -= step }
        if (pts.size < 6) return null
        // Start temperature: the first reading, or a colder start further back if logging began mid-cook.
        val cands = ArrayList<Cand>()
        cands.add(Cand(first.c, lin(first.t - 1800, first.t + 900, 19)))
        for (t0c in doubleArrayOf(5.0, 20.0)) if (t0c < first.c - 2) cands.add(Cand(t0c, lin(first.t - 10800, first.t, 37)))
        var best: Fit? = null
        for (cand in cands) for (t0 in cand.t0s) for (ts in TS_GRID) {
            var e = 0.0; val gap = ovenC - cand.startC
            for (p in pts) { val d = ovenC - gap * theta(tpl, (p.t - t0) / ts) - p.c; e += d * d }
            if (best == null || e < best.sse) best = Fit(e, ts, t0, cand.startC, ovenC, shape)
        }
        return best
    }

    /**
     * [samples] oldest first. [ovenC] null (or not finite) means no oven temperature: straight line only.
     */
    fun predictEta(samples: List<Sample>?, goalC: Double, ovenC: Double?, shape: Shape): EtaPrediction {
        if (samples == null || samples.size < MIN_POINTS) return EtaPrediction(EtaState.NEED_DATA)
        val first = samples[0]; val last = samples[samples.size - 1]
        if (last.t - first.t < MIN_SPAN) return EtaPrediction(EtaState.NEED_DATA)
        if (last.c >= goalC) return EtaPrediction(EtaState.REACHED)
        val useModel = ovenC != null && ovenC.isFinite()
        if (useModel && ovenC!! <= goalC + 1) return EtaPrediction(EtaState.OVEN_TOO_COLD)
        if (last.c - first.c < MIN_RISE) {
            return EtaPrediction(if (last.t - first.t >= FLAT_AFTER) EtaState.NOT_RISING else EtaState.TOO_EARLY)
        }
        val progress = clamp01((last.c - first.c) / (goalC - first.c))

        var etaLin: Double? = null
        val recent = samples.filter { it.t >= last.t - LIN_WINDOW }
        if (recent.size >= 6) {
            val r = regress(DoubleArray(recent.size) { recent[it].t - last.t }, DoubleArray(recent.size) { recent[it].c })
            if (r != null && r.first > 0) {
                val e = (goalC - r.second) / r.first
                if (e > 0 && e.isFinite()) etaLin = e
            }
        }
        var etaModel: Double? = null; var fit: Fit? = null
        if (useModel) {
            val oven = ovenC!!
            fit = fitModel(samples, oven, shape)
            if (fit != null) {
                val fo = thetaInv(HeatTables.TPL.getValue(fit.shape), (oven - goalC) / (oven - fit.startC))
                val e = fit.t0 + fo * fit.ts - last.t
                if (e > 0 && e.isFinite()) etaModel = e
            }
        }
        if (etaLin == null && etaModel == null) return EtaPrediction(EtaState.NOT_RISING)
        val eta: Double; val method: EtaMethod; val band: Double
        if (etaModel != null && etaLin != null) {
            val w = clamp01((progress - 0.55) / 0.3)
            eta = w * etaLin + (1 - w) * etaModel
            method = if (w == 0.0) EtaMethod.MODEL else if (w == 1.0) EtaMethod.LINE else EtaMethod.BLEND
            band = if (progress < 0.2) 0.45 else if (progress < 0.55) 0.3 else if (progress < 0.8) 0.2 else 0.12
        } else if (etaModel != null) {
            eta = etaModel; method = EtaMethod.MODEL; band = if (progress < 0.2) 0.45 else 0.3
        } else {
            eta = etaLin!!; method = EtaMethod.LINE; band = if (progress < 0.6) 0.4 else 0.15
        }
        return EtaPrediction(EtaState.OK, method, eta, eta * (1 - band), eta * (1 + band), progress, fit)
    }

    /** [n] points from [now] to the predicted moment the goal is reached, for drawing the dashed forecast. */
    fun forecast(p: EtaPrediction, now: Sample, goalC: Double, n: Int): List<Sample> {
        val out = ArrayList<Sample>()
        val fit = p.fit
        var g: ((Double) -> Double)? = null
        if (fit != null) {
            val fo = thetaInv(HeatTables.TPL.getValue(fit.shape), (fit.ovenC - goalC) / (fit.ovenC - fit.startC))
            val tEnd = fit.t0 + fo * fit.ts
            val tStart = min(max(fit.t0, tEnd - p.etaSec), tEnd - 1)
            val c0 = modelTemp(fit, tStart); val c1 = modelTemp(fit, tEnd)
            if (c1 - c0 > 0.5) g = { s -> (modelTemp(fit, tStart + s * (tEnd - tStart)) - c0) / (c1 - c0) }
        }
        for (i in 0 until n) {
            val s = i.toDouble() / (n - 1)
            out.add(Sample(now.t + s * p.etaSec, now.c + (goalC - now.c) * (g?.invoke(s) ?: s)))
        }
        return out
    }
}