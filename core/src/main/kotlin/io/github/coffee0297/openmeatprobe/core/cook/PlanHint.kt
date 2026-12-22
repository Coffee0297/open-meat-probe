package io.github.coffee0297.openmeatprobe.core

import kotlin.math.abs

/** What the plan card says, port of the web app's renderPlan. Temperatures are °C; the UI converts. */
sealed interface PlanHint {
    data object NoGoal : PlanHint
    data object NoOven : PlanHint
    data object OvenTooCold : PlanHint
    data object NeedThickness : PlanHint
    data object NeedWeight : PlanHint

    /** A food without an estimate (bread, cake, potatoes, reheating): only the target and an alarm at it. */
    data object TargetOnly : PlanHint

    /** [adjusted]: the shape's calibration factor differs from 1 by more than 0.02. */
    data class Ready(val riseC: Double, val pullC: Double, val goalC: Double, val adjusted: Boolean) : PlanHint
}

object PlanHints {
    const val ADJUSTED_EPS = 0.02

    fun of(plan: CookPlan, result: PlanResult): PlanHint {
        val goal = plan.goalC ?: return PlanHint.NoGoal
        if (!plan.estimates) return PlanHint.TargetOnly
        val oven = plan.ovenC ?: return PlanHint.NoOven
        if (oven <= goal) return PlanHint.OvenTooCold
        val pull = result.pullC
        if (result.k == null || pull == null) {
            return if (plan.shape == Shape.FLAT) PlanHint.NeedThickness else PlanHint.NeedWeight
        }
        val adjusted = abs((plan.calib ?: 1.0) - 1.0) > ADJUSTED_EPS
        return PlanHint.Ready(result.riseC, pull, goal, adjusted)
    }
}
