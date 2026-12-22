package io.github.coffee0297.openmeatprobe.ui.screens

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.Hero
import io.github.coffee0297.openmeatprobe.core.Heroes
import io.github.coffee0297.openmeatprobe.core.Rail
import io.github.coffee0297.openmeatprobe.core.RailScale
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.ui.Format
import io.github.coffee0297.openmeatprobe.ui.HeroText

/** Core temperature, lead, time to pull, range, and the vertical rail (the web app's renderHero). */
@Composable
fun HeroCard(state: ControllerState, unit: TempUnit) {
    val context = LocalContext.current
    val cook = state.cook
    val probe = cook.probe
    val lost = probe == null || probe.noSignal
    val old = !state.live && !state.simulated // last reading from before the connection dropped (or not yet heard on this connection): not live
    // An old reading is shown only as "last reading": no lead, time left or range is derived from it as if it were current.
    val hero: Hero? = Heroes.of(cook, state.plan, if (old) null else state.remainingSec, state.nowMs)?.takeUnless { old }
    val coreOld = Heroes.of(cook, state.plan, null, state.nowMs)?.coreC
    val bigText = LocalDensity.current.fontScale > 1.3f
    val textBlock = @Composable { m: Modifier ->
        Column(m, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.core_temperature), style = MaterialTheme.typography.labelLarge)
            val core = hero?.coreC ?: if (old) coreOld ?: probe?.tempC else probe?.tempC
            if (old && !lost && core != null) Text(stringResource(R.string.core_temp_last_reading), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge, modifier = Modifier.testTag("core_temp_old"))
            Text(
                if (lost || core == null) stringResource(R.string.core_temp_none)
                else stringResource(R.string.core_temp_value, Format.degUnit(core, unit)),
                fontSize = if (lost || core == null) 28.sp else 56.sp,
                color = if (old) MaterialTheme.colorScheme.onSurfaceVariant else androidx.compose.ui.graphics.Color.Unspecified,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("core_temp").semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (hero != null) {
                Text(HeroText.text(context, hero.lead, unit), style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("hero_lead"))
                if (!old) hero.eta?.let { Text(HeroText.text(context, it, unit), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("hero_eta")) }
                for (s in hero.sub) Text(HeroText.text(context, s, unit), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("hero_sub"))
            }
        }
    }
    val rail = @Composable {
        if (hero != null && cook.samples.isNotEmpty()) {
            val last = cook.samples.last().c
            val goal = state.plan.goalC
            val pull = cook.plan.pullC
            RailView(
                coreC = last,
                scale = Rail.scale(cook.samples, goal, last),
                goalC = goal,
                pullC = pull.takeIf { Rail.showPullMark(goal, pull, cook.plan.riseC) },
                unit = unit,
            )
        }
    }
    if (bigText) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) { textBlock(Modifier.fillMaxWidth()); rail() }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) { textBlock(Modifier.weight(1f)); rail() }
    }
}

@Composable
fun RailView(coreC: Double, scale: RailScale, goalC: Double?, pullC: Double?, unit: TempUnit) {
    val measurer = rememberTextMeasurer()
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val fillColor = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.tertiary
    val goalLabel = stringResource(R.string.rail_goal)
    val pullLabel = stringResource(R.string.rail_pull)
    val description = stringResource(R.string.rail_description, Format.degUnit(coreC, unit))
    Canvas(
        Modifier.width(112.dp).height(240.dp).testTag("rail").semantics { contentDescription = description },
    ) {
        val pad = 8.dp.toPx()
        val trackX = 34.dp.toPx(); val trackW = 16.dp.toPx()
        fun y(c: Double) = (pad + (size.height - 2 * pad) * (1 - scale.fraction(c))).toFloat()
        drawRoundRect(trackColor, Offset(trackX, pad), Size(trackW, size.height - 2 * pad), CornerRadius(trackW / 2))
        val top = y(coreC)
        drawRoundRect(fillColor, Offset(trackX, top), Size(trackW, size.height - pad - top), CornerRadius(trackW / 2))
        for (t in scale.ticks) label(measurer, Units.fromCelsius(t.toDouble(), unit).let { Math.round(it).toString() }, 0f, y(t.toDouble()), muted, 11.sp)
        fun mark(v: Double, color: Color, text: String) {
            val yy = y(v)
            drawLine(color, Offset(trackX - 4.dp.toPx(), yy), Offset(trackX + trackW + 6.dp.toPx(), yy), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            label(measurer, text, trackX + trackW + 10.dp.toPx(), yy, color, 12.sp)
        }
        if (goalC != null) mark(goalC, ink, goalLabel)
        if (pullC != null) mark(pullC, accent, pullLabel)
    }
}

private fun DrawScope.label(measurer: TextMeasurer, text: String, x: Float, centerY: Float, color: Color, size: androidx.compose.ui.unit.TextUnit) {
    val layout = measurer.measure(text, TextStyle(color = color, fontSize = size))
    drawText(layout, topLeft = Offset(x, centerY - layout.size.height / 2f))
}
