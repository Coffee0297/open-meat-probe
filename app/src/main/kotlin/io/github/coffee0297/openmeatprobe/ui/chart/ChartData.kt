package io.github.coffee0297.openmeatprobe.ui.chart

import io.github.coffee0297.openmeatprobe.core.ChartMath
import io.github.coffee0297.openmeatprobe.core.Eta
import io.github.coffee0297.openmeatprobe.core.EtaState
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.cook.ControllerState

/** The chart of the cook in progress, or null before the first reading. */
fun liveChartData(s: ControllerState): ChartData? {
    val c = s.cook
    val last = c.samples.lastOrNull() ?: return null
    val rem = if (c.phase == Phase.COOKING) s.remainingSec else null
    val pullC = c.plan.pullC
    val forecast = if (ChartMath.showForecast(rem) && c.prediction.state == EtaState.OK && pullC != null)
        Eta.forecast(c.prediction.copy(etaSec = rem!!), last, pullC, 18) else emptyList()
    return ChartData(
        samples = c.samples,
        goalC = s.plan.goalC,
        pullC = if (pullC != null && c.plan.riseC > 0.5) pullC else null,
        pullT = c.pull?.t,
        forecast = forecast,
        remainingSec = rem,
        notes = s.notes,
        samples2 = s.samples2,
        startMs = c.startMs,
    )
}
