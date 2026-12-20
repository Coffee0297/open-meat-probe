package io.github.coffee0297.openmeatprobe.core

enum class RestMethod { UNCOVERED, FOIL, WRAPPED }

data class CarryInput(
    val shape: Shape, val weightKg: Double? = null, val thicknessCm: Double? = null,
    val rest: RestMethod? = null, val calib: Double? = null,
)

data class PullResult(val pullC: Double, val riseC: Double)
data class RestPeak(val peaked: Boolean, val peakC: Double, val riseC: Double, val tPeak: Double? = null)

object CarryOver {
    fun radiusCm(o: CarryInput): Double? = TODO()
    fun carryOverK(o: CarryInput): Double? = TODO()
    fun pullTemp(goalC: Double, ovenC: Double?, k: Double?): PullResult = TODO()
    fun updateCalib(calib: Double, predictedRise: Double, measuredRise: Double): Double = TODO()
    fun restPeak(samples: List<Sample>?, pullC: Double): RestPeak = TODO()
}