package io.github.coffee0297.openmeatprobe.core

import kotlin.math.floor
import kotlin.math.max

enum class HeroKey {
    LEAD_NO_GOAL, LEAD_PULL_AT, LEAD_GOAL, LEAD_PULL_NOW, LEAD_GOAL_REACHED, LEAD_RESTING, LEAD_PEAKED,
    ETA_RISES_TO, ETA_SOON, ETA_IN, ETA_COLLECTING, ETA_TOO_EARLY, ETA_NOT_RISING, ETA_OVEN_COLD, ETA_REACHED,
    ETA_RISEN_SINCE, ETA_ROSE,
    SUB_RANGE, SUB_ROUGH, SUB_TOO_EARLY, SUB_EXPECTED_PEAK, SUB_PREDICTED,
}

/**
 * One line of hero text: a [key] and its numbers. Temperatures are °C (or a °C difference),
 * durations seconds, [atMs] a clock time on the cook clock. The UI picks the wording.
 */
data class HeroMsg(val key: HeroKey, val a: Double = 0.0, val b: Double = 0.0, val atMs: Long = 0)

data class Hero(val coreC: Int, val lead: HeroMsg, val eta: HeroMsg?, val sub: List<HeroMsg>)

/** Port of the web app's renderHero. */
object Heroes {
    private const val SOON_S = 45.0

    fun of(state: CookState, plan: CookPlan, remainingSec: Double?, nowMs: Long): Hero? {
        val last = state.samples.lastOrNull() ?: return null
        val core = Units.jsRound(last.c).toInt()
        return when (state.phase) {
            Phase.COOKING -> cooking(state, plan, last, core, remainingSec, nowMs)
            Phase.RESTING -> {
                val pull = state.pull
                val rise = max(0.0, state.rest?.riseC ?: 0.0)
                val sub = if (pull != null && pull.rise > 0) listOf(HeroMsg(HeroKey.SUB_EXPECTED_PEAK, pull.c + pull.rise)) else emptyList()
                Hero(core, HeroMsg(HeroKey.LEAD_RESTING), HeroMsg(HeroKey.ETA_RISEN_SINCE, rise, pull?.c ?: 0.0), sub)
            }
            Phase.DONE -> {
                val r = state.result
                if (r == null) Hero(core, HeroMsg(HeroKey.LEAD_RESTING), null, emptyList())
                else Hero(
                    core, HeroMsg(HeroKey.LEAD_PEAKED, r.peakC), HeroMsg(HeroKey.ETA_ROSE, r.riseC),
                    if (r.predicted > 0) listOf(HeroMsg(HeroKey.SUB_PREDICTED, r.predicted)) else emptyList(),
                )
            }
        }
    }

    private fun cooking(state: CookState, plan: CookPlan, last: Sample, core: Int, rem: Double?, nowMs: Long): Hero {
        val pullC = state.plan.pullC
        val rise = state.plan.riseC
        var lead = when {
            pullC == null -> HeroMsg(HeroKey.LEAD_NO_GOAL)
            rise > 0.5 -> HeroMsg(HeroKey.LEAD_PULL_AT, pullC)
            else -> HeroMsg(HeroKey.LEAD_GOAL, pullC)
        }
        var eta: HeroMsg? = null
        val sub = ArrayList<HeroMsg>()
        val pred = state.prediction
        if (pullC != null && last.c >= Units.jsRound(pullC)) {
            lead = if (rise > 0.5) HeroMsg(HeroKey.LEAD_PULL_NOW) else HeroMsg(HeroKey.LEAD_GOAL_REACHED)
            if (rise > 0.5) eta = HeroMsg(HeroKey.ETA_RISES_TO, plan.goalC ?: pullC)
        } else if (pred.state == EtaState.OK && rem != null) {
            if (rem < SOON_S) eta = HeroMsg(HeroKey.ETA_SOON)
            else {
                eta = HeroMsg(HeroKey.ETA_IN, rem, atMs = nowMs + (rem * 1000).toLong())
                val f = rem / pred.etaSec
                sub += HeroMsg(HeroKey.SUB_RANGE, pred.lowSec * f, pred.highSec * f)
                if (pred.method == EtaMethod.LINE && plan.ovenC == null) sub += HeroMsg(HeroKey.SUB_ROUGH)
            }
        } else {
            eta = when (pred.state) {
                EtaState.NEED_DATA -> HeroMsg(HeroKey.ETA_COLLECTING)
                EtaState.TOO_EARLY -> HeroMsg(HeroKey.ETA_TOO_EARLY)
                EtaState.NOT_RISING -> HeroMsg(HeroKey.ETA_NOT_RISING)
                EtaState.OVEN_TOO_COLD -> HeroMsg(HeroKey.ETA_OVEN_COLD)
                EtaState.REACHED -> HeroMsg(HeroKey.ETA_REACHED)
                else -> null
            }
            if (pred.state == EtaState.TOO_EARLY) sub += HeroMsg(HeroKey.SUB_TOO_EARLY)
        }
        return Hero(core, lead, eta, sub)
    }
}

/** The vertical rail: scale in whole tens of °C, and the marks drawn on it. */
data class RailScale(val lo: Int, val hi: Int) {
    fun fraction(c: Double): Double = ((c - lo) / (hi - lo)).coerceIn(0.0, 1.0)
    val ticks: List<Int> get() = (lo..hi step 10).toList()
}

object Rail {
    /** Port of scaleFor: [lastC] is the latest reading. */
    fun scale(samples: List<Sample>, goalC: Double?, lastC: Double): RailScale {
        var lo = Double.POSITIVE_INFINITY; var hi = Double.NEGATIVE_INFINITY
        for (s in samples) { if (s.c < lo) lo = s.c; if (s.c > hi) hi = s.c }
        if (goalC != null) hi = max(hi, goalC)
        if (lo.isInfinite()) { lo = lastC; hi = max(hi.takeIf { it.isFinite() } ?: lastC, lastC) }
        val l = floor((minOf(lo, lastC) - 2) / 10).toInt() * 10
        var h = kotlin.math.ceil((hi + 3) / 10).toInt() * 10
        if (h - l < 30) h = l + 30
        return RailScale(l, h)
    }

    /** The "out" mark is shown only when carry-over matters and sits at least 2 degrees under the goal. */
    fun showPullMark(goalC: Double?, pullC: Double?, riseC: Double): Boolean =
        goalC != null && pullC != null && riseC > 0.5 && goalC - pullC >= 2
}
