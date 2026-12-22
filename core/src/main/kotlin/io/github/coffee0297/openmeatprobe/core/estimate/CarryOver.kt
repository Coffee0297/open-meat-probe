package io.github.coffee0297.openmeatprobe.core

import kotlin.math.PI
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class RestMethod(val factor: Double) { UNCOVERED(1.0), FOIL(1.15), WRAPPED(1.3) }

/** Description of the meat for the carry-over model; [calib] is the user's per-shape correction. */
data class CarryInput(
    val shape: Shape,
    val weightKg: Double? = null,
    val thicknessCm: Double? = null,
    val rest: RestMethod? = null,
    val calib: Double? = null,
)

data class PullResult(val pullC: Double, val riseC: Double)
data class RestPeak(val peaked: Boolean, val peakC: Double, val riseC: Double, val tPeak: Double? = null)

/**
 * Rise after removal, as a fraction of (oven - core at removal). Size and shape scaling come from a
 * heat-conduction simulation; the overall level ([LEVEL]) is set to common kitchen experience and is
 * corrected per shape from the user's own measured rests ([CarryInput.calib]).
 */
object CarryOver {
    const val LEVEL = 0.18
    const val DENSITY = 1050.0
    const val PEAK_HOLD = 480

    private fun shapeParams(s: Shape): Pair<Double, Double> = when (s) {
        Shape.ROUND -> 0.112 to 0.43
        Shape.OBLONG -> 0.0894 to 0.44
        Shape.FLAT -> 0.0433 to 0.68
    }

    fun radiusCm(o: CarryInput): Double? {
        if (o.shape == Shape.FLAT) {
            val th = o.thicknessCm
            return if (th != null && th > 0) th / 2 else null
        }
        val w = o.weightKg
        if (w == null || !(w > 0)) return null
        val vol = w / DENSITY
        val r = if (o.shape == Shape.OBLONG) cbrt(vol / (5 * PI)) else cbrt((3 * vol) / (4 * PI))
        return r * 100
    }

    fun carryOverK(o: CarryInput): Double? {
        val shape = shapeParams(o.shape)
        val r = radiusCm(o) ?: return null
        val rest = o.rest?.factor ?: 1.0
        val calib = o.calib?.takeIf { it != 0.0 && !it.isNaN() } ?: 1.0
        return LEVEL * shape.first * r.pow(shape.second) * rest * calib
    }

    fun pullTemp(goalC: Double, ovenC: Double?, k: Double?): PullResult {
        if (ovenC == null || !ovenC.isFinite() || k == null || k == 0.0 || k.isNaN() || ovenC <= goalC) return PullResult(goalC, 0.0)
        var pull = (goalC - k * ovenC) / (1 - k)
        pull = max(pull, goalC - 15)
        return PullResult(pull, goalC - pull)
    }

    fun updateCalib(calib: Double, predictedRise: Double, measuredRise: Double): Double {
        if (!(predictedRise > 0) || !(measuredRise >= 0)) return calib
        return max(0.2, min(3.0, calib * (0.5 + 0.5 * (measuredRise / predictedRise))))
    }

    fun restPeak(samples: List<Sample>?, pullC: Double): RestPeak {
        if (samples.isNullOrEmpty()) return RestPeak(false, pullC, 0.0)
        var peak = Double.NEGATIVE_INFINITY; var tPeak = 0.0
        for (s in samples) if (s.c > peak) { peak = s.c; tPeak = s.t }
        val last = samples[samples.size - 1]
        return RestPeak(last.t - tPeak >= PEAK_HOLD || last.c <= peak - 1, peak, peak - pullC, tPeak)
    }
}
/**
 * Whether a finished rest may teach the carry-over factor. A gap in the readings, a rest that was too short, or an end
 * that is a sudden drop (the probe pulled out, a reading lost) would teach a wrong factor.
 */
object RestLearning {
    const val MAX_GAP_S = 180.0
    const val MIN_REST_S = 300.0
    const val DROP_C = 5.0
    const val DROP_WINDOW_S = 60.0

    /** [rest] are the readings from the pull on (the pull reading first), [pullT] the pull time in seconds. */
    fun canLearn(rest: List<Sample>, pullT: Double): Boolean {
        if (rest.size < 2) return false
        if (rest.last().t - pullT < MIN_REST_S) return false
        for (i in 1 until rest.size) if (rest[i].t - rest[i - 1].t > MAX_GAP_S) return false
        for (i in rest.indices) for (j in i + 1 until rest.size) {
            if (rest[j].t - rest[i].t > DROP_WINDOW_S) break
            if (rest[i].c - rest[j].c > DROP_C) return false
        }
        return true
    }
}
