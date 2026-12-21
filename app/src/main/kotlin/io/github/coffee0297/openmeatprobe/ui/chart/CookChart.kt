package io.github.coffee0297.openmeatprobe.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.ChartMath
import io.github.coffee0297.openmeatprobe.core.CookNote
import io.github.coffee0297.openmeatprobe.core.Rail
import io.github.coffee0297.openmeatprobe.core.RailScale
import io.github.coffee0297.openmeatprobe.core.Sample
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.ui.Format

/** What the chart draws. Temperatures °C, times seconds since the start of the cook. */
data class ChartData(
    val samples: List<Sample>,
    val goalC: Double? = null,
    /** The pull temperature line; null when carry-over does not matter. */
    val pullC: Double? = null,
    /** When the meat came out (vertical line). */
    val pullT: Double? = null,
    val forecast: List<Sample> = emptyList(),
    /** Seconds until the pull temperature; widens the time axis for the forecast. */
    val remainingSec: Double? = null,
    val notes: List<CookNote> = emptyList(),
    /** Probe 2's readings, drawn as a second, thinner curve. */
    val samples2: List<Sample> = emptyList(),
)

private class Geo(val w: Float, val h: Float, val l: Float, val r: Float, val t: Float, val b: Float, val tMax: Double, val scale: RailScale) {
    fun x(sec: Double) = (l + (w - l - r) * (sec / tMax)).toFloat()
    fun y(c: Double) = (t + (h - t - b) * (1 - scale.fraction(c))).toFloat()
}

private fun geo(data: ChartData, w: Float, h: Float, l: Float, r: Float, t: Float, b: Float): Geo {
    val last = data.samples.last()
    return Geo(w, h, l, r, t, b, ChartMath.tMax(last.t, data.remainingSec), Rail.scale(data.samples + data.samples2, data.goalC, last.c))
}

/** The chart's text for screen readers: latest temperature, goal and time left. */
@Composable
fun chartDescription(data: ChartData, unit: TempUnit): String {
    val context = LocalContext.current
    val last = data.samples.lastOrNull() ?: return ""
    val parts = ArrayList<String>()
    parts += stringResource(R.string.chart_desc_now, Format.degUnit(last.c, unit))
    data.goalC?.let { parts += stringResource(R.string.chart_desc_goal, Format.degUnit(it, unit)) }
    if (ChartMath.showForecast(data.remainingSec)) parts += stringResource(R.string.chart_desc_left, Format.duration(context, data.remainingSec!!))
    if (data.notes.isNotEmpty()) parts += pluralStringResource(R.plurals.chart_desc_notes, data.notes.size, data.notes.size)
    return parts.joinToString(" ")
}

/** The legend sentences for what the chart currently shows. */
@Composable
fun chartLegend(data: ChartData): String {
    val parts = ArrayList<String>()
    parts += stringResource(R.string.chart_legend_measured)
    if (data.forecast.isNotEmpty()) parts += stringResource(R.string.chart_legend_forecast)
    parts += stringResource(if (data.pullC != null) R.string.chart_legend_pull else R.string.chart_legend_goal)
    if (data.pullT != null) parts += stringResource(R.string.chart_legend_pulled)
    if (data.notes.isNotEmpty()) parts += stringResource(R.string.chart_legend_notes)
    if (data.samples2.size > 1) parts += stringResource(R.string.chart_legend_probe2)
    return parts.joinToString(" ")
}

/** Chart plus legend; a port of the web app's drawChart with Compose Canvas. */
@Composable
fun CookChartBlock(data: ChartData, unit: TempUnit, onNoteClick: (CookNote) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
        CookChart(data, unit, onNoteClick, Modifier.fillMaxWidth().height(240.dp))
        Text(chartLegend(data), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("chart_legend"))
    }
}

@Composable
fun CookChart(data: ChartData, unit: TempUnit, onNoteClick: ((CookNote) -> Unit)?, modifier: Modifier = Modifier) {
    if (data.samples.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val context = LocalContext.current
    val line = MaterialTheme.colorScheme.outlineVariant
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val noteColor = MaterialTheme.colorScheme.tertiary
    val probe2Color = MaterialTheme.colorScheme.secondary
    val description = chartDescription(data, unit)
    val density = androidx.compose.ui.platform.LocalDensity.current
    fun px(d: Dp) = with(density) { d.toPx() }
    val tap = if (onNoteClick == null || data.notes.isEmpty()) Modifier else Modifier.pointerInput(data.notes, data.samples.size, data.remainingSec) {
        detectTapGestures { p ->
            val g = geo(data, size.width.toFloat(), size.height.toFloat(), px(38.dp), px(8.dp), px(8.dp), px(24.dp))
            val hit = data.notes.minByOrNull { Math.abs(g.x(it.t) - p.x) }
            if (hit != null && Math.abs(g.x(hit.t) - p.x) <= px(28.dp)) onNoteClick(hit)
        }
    }
    Canvas(modifier.testTag("cook_chart").semantics { contentDescription = description }.then(tap)) {
        val g = geo(data, size.width, size.height, 38.dp.toPx(), 8.dp.toPx(), 8.dp.toPx(), 24.dp.toPx())
        val sc = g.scale
        val labelSize = 11.sp
        for (v in sc.ticks) {
            val yy = g.y(v.toDouble())
            drawLine(line, Offset(g.l, yy), Offset(size.width - g.r, yy), strokeWidth = 1.dp.toPx())
            val text = Math.round(Units.fromCelsius(v.toDouble(), unit)).toString()
            drawLabel(measurer, text, g.l - 5.dp.toPx(), yy, muted, labelSize, alignRight = true)
        }
        val step = ChartMath.stepMinutes(g.tMax)
        var m = step
        while (m * 60 <= g.tMax) {
            drawLabel(measurer, Format.duration(context, m * 60.0), g.x(m * 60.0), size.height - 10.dp.toPx(), muted, labelSize, center = true)
            m += step
        }
        fun hline(v: Double, color: Color, dash: FloatArray?) {
            drawLine(color, Offset(g.l, g.y(v)), Offset(size.width - g.r, g.y(v)), strokeWidth = 1.5.dp.toPx(), pathEffect = dash?.let { PathEffect.dashPathEffect(it, 0f) })
        }
        data.goalC?.let { hline(it, ink, null) }
        data.pullC?.let { hline(it, accent, floatArrayOf(5.dp.toPx(), 4.dp.toPx())) }
        data.pullT?.let {
            drawLine(muted, Offset(g.x(it), g.t), Offset(g.x(it), size.height - g.b), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()), 0f))
        }
        if (data.forecast.size > 1) {
            drawCurve(g, data.forecast, accent, 1.5.dp.toPx(), PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()), 0f))
        }
        if (data.samples2.size > 1) drawCurve(g, data.samples2, probe2Color, 1.5.dp.toPx(), null)
        drawCurve(g, data.samples, accent, 2.5.dp.toPx(), null)
        val last = data.samples.last()
        drawCircle(accent, 4.dp.toPx(), Offset(g.x(last.t), g.y(last.c)))
        for (n in data.notes) {
            val xx = g.x(n.t); val base = size.height - g.b
            drawLine(noteColor, Offset(xx, base), Offset(xx, base - 8.dp.toPx()), strokeWidth = 1.5.dp.toPx())
            drawCircle(noteColor, 5.dp.toPx(), Offset(xx, base))
        }
    }
}

/** A small chart for history rows: only the measured line and the goal. */
@Composable
fun MiniChart(samples: List<Sample>, goalC: Double?, modifier: Modifier = Modifier) {
    if (samples.size < 2) return
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        val g = geo(ChartData(samples, goalC), size.width, size.height, 2.dp.toPx(), 2.dp.toPx(), 2.dp.toPx(), 2.dp.toPx())
        goalC?.let { drawLine(ink, Offset(g.l, g.y(it)), Offset(size.width - g.r, g.y(it)), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f)) }
        drawCurve(g, samples, accent, 2.dp.toPx(), null)
    }
}

private fun DrawScope.drawCurve(g: Geo, pts: List<Sample>, color: Color, width: Float, effect: PathEffect?) {
    val path = Path()
    pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(g.x(p.t), g.y(p.c)) else path.lineTo(g.x(p.t), g.y(p.c)) }
    drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = effect))
}

private fun DrawScope.drawLabel(
    measurer: TextMeasurer, text: String, x: Float, centerY: Float, color: Color, size: androidx.compose.ui.unit.TextUnit,
    alignRight: Boolean = false, center: Boolean = false,
) {
    val layout = measurer.measure(text, TextStyle(color = color, fontSize = size))
    val left = when { alignRight -> x - layout.size.width; center -> x - layout.size.width / 2f; else -> x }
    drawText(layout, topLeft = Offset(left, centerY - layout.size.height / 2f))
}
