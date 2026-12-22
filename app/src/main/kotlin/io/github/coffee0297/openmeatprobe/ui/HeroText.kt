package io.github.coffee0297.openmeatprobe.ui

import android.content.Context
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.HeroKey
import io.github.coffee0297.openmeatprobe.core.HeroMsg
import io.github.coffee0297.openmeatprobe.core.PlanHint
import io.github.coffee0297.openmeatprobe.core.TempUnit

object HeroText {
    fun text(c: Context, m: HeroMsg, u: TempUnit, food: Boolean = false): String = when (m.key) {
        HeroKey.LEAD_NO_GOAL -> c.getString(R.string.lead_no_goal)
        HeroKey.LEAD_PULL_AT -> c.getString(R.string.lead_pull_at, Format.deg(m.a, u))
        HeroKey.LEAD_GOAL -> c.getString(R.string.lead_goal, Format.deg(m.a, u))
        HeroKey.LEAD_PULL_NOW -> c.getString(if (food) R.string.lead_pull_now_food else R.string.lead_pull_now)
        HeroKey.LEAD_GOAL_REACHED -> c.getString(R.string.lead_goal_reached)
        HeroKey.LEAD_RESTING -> c.getString(R.string.lead_resting)
        HeroKey.LEAD_PEAKED -> c.getString(R.string.lead_peaked, Format.deg(m.a, u))
        HeroKey.ETA_RISES_TO -> c.getString(R.string.eta_rises_to, Format.deg(m.a, u))
        HeroKey.ETA_SOON -> c.getString(R.string.eta_soon)
        HeroKey.ETA_IN -> c.getString(R.string.eta_in, Format.duration(c, m.a), Format.clock(c, m.atMs))
        HeroKey.ETA_COLLECTING -> c.getString(R.string.eta_collecting)
        HeroKey.ETA_TOO_EARLY -> c.getString(R.string.eta_too_early)
        HeroKey.ETA_NOT_RISING -> c.getString(R.string.eta_not_rising)
        HeroKey.ETA_OVEN_COLD -> c.getString(R.string.eta_oven_cold)
        HeroKey.ETA_REACHED -> c.getString(R.string.eta_reached)
        HeroKey.ETA_RISEN_SINCE -> c.getString(if (food) R.string.eta_risen_since_food else R.string.eta_risen_since, Format.delta(m.a, u, 0), Format.deg(m.b, u))
        HeroKey.ETA_ROSE -> c.getString(R.string.eta_rose, Format.delta(m.a, u, 0))
        HeroKey.SUB_RANGE -> c.getString(R.string.sub_range, Format.duration(c, m.a), Format.duration(c, m.b))
        HeroKey.SUB_ROUGH -> c.getString(R.string.sub_rough)
        HeroKey.SUB_TOO_EARLY -> c.getString(R.string.sub_too_early)
        HeroKey.SUB_EXPECTED_PEAK -> c.getString(R.string.sub_expected_peak, Format.deg(m.a, u))
        HeroKey.SUB_PREDICTED -> c.getString(R.string.sub_predicted, Format.delta(m.a, u, 1))
    }

    fun plan(c: Context, h: PlanHint, u: TempUnit, food: Boolean = false): String = when (h) {
        PlanHint.NoGoal -> c.getString(R.string.plan_no_goal)
        PlanHint.NoOven -> c.getString(R.string.plan_no_oven)
        PlanHint.OvenTooCold -> c.getString(if (food) R.string.plan_oven_cold_food else R.string.plan_oven_cold)
        PlanHint.NeedThickness -> c.getString(R.string.plan_need_thickness)
        PlanHint.NeedWeight -> c.getString(R.string.plan_need_weight)
        PlanHint.TargetOnly -> c.getString(R.string.plan_target_only)
        is PlanHint.Ready -> {
            val base = if (h.riseC > 0.5) c.getString(R.string.plan_rises, Format.delta(h.riseC, u, 0)) else c.getString(if (food) R.string.plan_no_carry_food else R.string.plan_no_carry)
            if (h.adjusted) base + " " + c.getString(R.string.plan_adjusted_suffix) else base
        }
    }
}
