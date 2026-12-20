package io.github.coffee0297.openmeatprobe.core

data class Sample(val t: Double, val c: Double)

enum class EtaState { NEED_DATA, TOO_EARLY, REACHED, OVEN_TOO_COLD, NOT_RISING, NO_GOAL, OK }
enum class EtaMethod { MODEL, LINE, BLEND }

class Fit(val sse: Double, val ts: Double, val t0: Double, val startC: Double, val ovenC: Double, val shape: Shape)

/** Fields other than [state] are meaningful only when state == OK. */
data class EtaPrediction(
    val state: EtaState, val method: EtaMethod? = null, val etaSec: Double = 0.0,
    val lowSec: Double = 0.0, val highSec: Double = 0.0, val progress: Double = 0.0, val fit: Fit? = null,
)

object Eta {
    fun theta(tp: HeatTable, fo: Double): Double = TODO()
    fun thetaInv(tp: HeatTable, th: Double): Double = TODO()
    fun regress(xs: DoubleArray, ys: DoubleArray): Pair<Double, Double>? = TODO()
    fun geom(a: Double, b: Double, n: Int): DoubleArray = TODO()
    fun lin(a: Double, b: Double, n: Int): DoubleArray = TODO()
    fun modelTemp(fit: Fit, t: Double): Double = TODO()
    fun fitModel(samples: List<Sample>, ovenC: Double, shape: Shape): Fit? = TODO()
    fun predictEta(samples: List<Sample>?, goalC: Double, ovenC: Double?, shape: Shape): EtaPrediction = TODO()
    fun forecast(p: EtaPrediction, now: Sample, goalC: Double, n: Int): List<Sample> = TODO()
}