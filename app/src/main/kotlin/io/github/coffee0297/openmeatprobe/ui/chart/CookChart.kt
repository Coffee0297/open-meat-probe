package io.github.coffee0297.openmeatprobe.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.IntSize
import io.github.coffee0297.openmeatprobe.container
import io.github.coffee0297.openmeatprobe.core.ChartRange
import io.github.coffee0297.openmeatprobe.core.ChartViewport
import io.github.coffee0297.openmeatprobe.core.ChartWindows
import io.github.coffee0297.openmeatprobe.core.TimeWindow
import io.github.coffee0297.openmeatprobe.core.YScale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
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

private class Geo(val w: Float, val h: Float, val l: Float, val r: Float, val t: Float, val b: Float, val win: TimeWindow, val scale: YScale) {
    fun x(sec: Double) = (l + (w - l - r) * ((sec - win.start) / win.span)).toFloat()
    fun y(c: Double) = (t + (h - t - b) * (1 - scale.fraction(c))).toFloat()
}

private const val PLOT_LEFT_DP = 38
private const val PLOT_RIGHT_DP = 8
private const val PLOT_TOP_DP = 8
private const val PLOT_BOTTOM_DP = 24

private fun windowOf(data: ChartData, vp: ChartViewport): TimeWindow =
    ChartWindows.window(vp, data.samples.last().t, data.remainingSec)

private fun geo(data: ChartData, vp: ChartViewport, w: Float, h: Float, l: Float, r: Float, t: Float, b: Float): Geo {
    val win = windowOf(data, vp)
    val last = data.samples.last()
    return Geo(w, h, l, r, t, b, win, ChartWindows.yScale(data.samples, data.forecast, win, data.goalC, data.pullC, last.c, data.samples2))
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

/** Chart plus the time range row and the legend; a port of the web app's drawChart with Compose Canvas. */
@Composable
fun CookChartBlock(data: ChartData, unit: TempUnit, onNoteClick: (CookNote) -> Unit, modifier: Modifier = Modifier) {
    val container = LocalContext.current.container
    var vp by remember { mutableStateOf(ChartWindows.select(container.chartRange)) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box {
            CookChart(data, unit, onNoteClick, Modifier.fillMaxWidth().height(240.dp), vp) { vp = it }
            if (vp.showNow) {
                FilledTonalButton(
                    onClick = { vp = ChartWindows.select(vp.range ?: container.chartRange) },
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 12.dp).heightIn(min = 48.dp).testTag("chart_now"),
                ) { Text(stringResource(R.string.chart_now)) }
            }
        }
        RangeRow(vp.range) { r -> container.chartRange = r; vp = ChartWindows.select(r) }
        Text(chartLegend(data), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("chart_legend"))
    }
}

private fun rangeLabel(r: ChartRange) = when (r) {
    ChartRange.MIN_15 -> R.string.chart_range_15
    ChartRange.MIN_30 -> R.string.chart_range_30
    ChartRange.HOUR_1 -> R.string.chart_range_60
    ChartRange.WHOLE -> R.string.chart_range_all
}

private fun rangeDescription(r: ChartRange) = when (r) {
    ChartRange.MIN_15 -> R.string.chart_range_15_desc
    ChartRange.MIN_30 -> R.string.chart_range_30_desc
    ChartRange.HOUR_1 -> R.string.chart_range_60_desc
    ChartRange.WHOLE -> R.string.chart_range_all_desc
}

/** The selectable time ranges under the graph. [selected] is null while a pinch-zoomed span matches none. */
@Composable
private fun RangeRow(selected: ChartRange?, onSelect: (ChartRange) -> Unit) {
    val groupDescription = stringResource(R.string.chart_range_group)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).semantics { contentDescription = groupDescription },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (r in ChartRange.entries) {
            val desc = stringResource(rangeDescription(r))
            FilterChip(
                selected = r == selected, onClick = { onSelect(r) }, label = { Text(stringResource(rangeLabel(r))) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("range_" + r.name).semantics { contentDescription = desc; this.selected = r == selected },
            )
        }
    }
}

/**
 * One-finger horizontal drag pans, two fingers pinch. Vertical drags are left alone so the page still scrolls; once a gesture is
 * recognised as ours its movement is consumed.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.chartGestures(
    onStart: () -> Unit, onPan: (dxPx: Float) -> Unit, onZoom: (factor: Float, centroidX: Float) -> Unit,
) {
    val slop = viewConfiguration.touchSlop
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        onStart()
        var ours = false
        var accX = 0f; var accY = 0f
        do {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val cancelled = event.changes.any { it.isConsumed }
            if (!cancelled) {
                val zoom = event.calculateZoom(); val pan = event.calculatePan()
                var dx = pan.x
                if (!ours) {
                    accX += pan.x; accY += pan.y
                    val pinching = event.changes.count { it.pressed } > 1 && abs(zoom - 1f) > 0.01f
                    if (pinching || (abs(accX) > slop && abs(accX) > abs(accY))) { ours = true; dx = accX }
                }
                if (ours) {
                    if (dx != 0f) onPan(dx)
                    if (zoom != 1f) onZoom(zoom, event.calculateCentroid().x)
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            }
        } while (!cancelled && event.changes.any { it.pressed })
    }
}

@Composable
fun CookChart(
    data: ChartData, unit: TempUnit, onNoteClick: ((CookNote) -> Unit)?, modifier: Modifier = Modifier,
    viewport: ChartViewport = ChartViewport(), onViewportChange: ((ChartViewport) -> Unit)? = null,
) {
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
    val vp by rememberUpdatedState(viewport)
    val current by rememberUpdatedState(data)
    val change by rememberUpdatedState(onViewportChange)
    val noteTap = if (onNoteClick == null || data.notes.isEmpty()) Modifier else Modifier.pointerInput(data.notes, data.samples.size, data.remainingSec, viewport) {
        detectTapGestures { p ->
            val g = geo(data, viewport, size.width.toFloat(), size.height.toFloat(), px(PLOT_LEFT_DP.dp), px(PLOT_RIGHT_DP.dp), px(PLOT_TOP_DP.dp), px(PLOT_BOTTOM_DP.dp))
            val hit = data.notes.filter { it.t in g.win }.minByOrNull { abs(g.x(it.t) - p.x) }
            if (hit != null && abs(g.x(hit.t) - p.x) <= px(28.dp)) onNoteClick(hit)
        }
    }
    val gestures = if (onViewportChange == null) Modifier else Modifier.pointerInput(Unit) {
        // each gesture works on its own copy of the viewport: recomposition may lag behind the pointer events
        var live = vp
        chartGestures(
            onStart = { live = vp },
            onPan = { dx ->
                val d = current; val last = d.samples.last().t
                val w = ChartWindows.window(live, last, d.remainingSec)
                val plotW = size.width - px(PLOT_LEFT_DP.dp) - px(PLOT_RIGHT_DP.dp)
                if (plotW > 0f) { live = ChartWindows.pan(live, (-dx / plotW * w.span).toDouble(), last, d.remainingSec); change?.invoke(live) }
            },
            onZoom = { factor, cx ->
                val d = current; val last = d.samples.last().t
                val plotW = size.width - px(PLOT_LEFT_DP.dp) - px(PLOT_RIGHT_DP.dp)
                val focus = if (plotW > 0f) ((cx - px(PLOT_LEFT_DP.dp)) / plotW).toDouble() else 0.5
                live = ChartWindows.zoom(live, factor.toDouble(), focus, last, d.remainingSec); change?.invoke(live)
            },
        )
    }
    Canvas(modifier.testTag("cook_chart").semantics { contentDescription = description }.then(noteTap).then(gestures)) {
        val g = geo(data, viewport, size.width, size.height, PLOT_LEFT_DP.dp.toPx(), PLOT_RIGHT_DP.dp.toPx(), PLOT_TOP_DP.dp.toPx(), PLOT_BOTTOM_DP.dp.toPx())
        val sc = g.scale
        val labelSize = 11.sp
        for (v in sc.ticks) {
            val yy = g.y(v.toDouble())
            drawLine(line, Offset(g.l, yy), Offset(size.width - g.r, yy), strokeWidth = 1.dp.toPx())
            val text = Math.round(Units.fromCelsius(v.toDouble(), unit)).toString()
            drawLabel(measurer, text, g.l - 5.dp.toPx(), yy, muted, labelSize, alignRight = true)
        }
        val step = ChartMath.stepMinutes(g.win.span)
        var m = max(step, (ceil(g.win.start / 60 / step) * step).toInt())
        while (m * 60 <= g.win.end) {
            drawLabel(measurer, Format.duration(context, m * 60.0), g.x(m * 60.0), size.height - 10.dp.toPx(), muted, labelSize, center = true)
            m += step
        }
        clipRect(left = g.l, top = 0f, right = size.width - g.r, bottom = size.height) {
            fun hline(v: Double, color: Color, dash: FloatArray?) {
                drawLine(color, Offset(g.l, g.y(v)), Offset(size.width - g.r, g.y(v)), strokeWidth = 1.5.dp.toPx(), pathEffect = dash?.let { PathEffect.dashPathEffect(it, 0f) })
            }
            data.goalC?.let { hline(it, ink, null) }
            data.pullC?.let { hline(it, accent, floatArrayOf(5.dp.toPx(), 4.dp.toPx())) }
            data.pullT?.takeIf { it in g.win }?.let {
                drawLine(muted, Offset(g.x(it), g.t), Offset(g.x(it), size.height - g.b), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()), 0f))
            }
            if (data.forecast.size > 1) {
                drawCurve(g, data.forecast, accent, 1.5.dp.toPx(), PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()), 0f))
            }
            if (data.samples2.size > 1) drawCurve(g, data.samples2, probe2Color, 1.5.dp.toPx(), null)
            drawCurve(g, data.samples, accent, 2.5.dp.toPx(), null)
            val last = data.samples.last()
            if (last.t in g.win) drawCircle(accent, 4.dp.toPx(), Offset(g.x(last.t), g.y(last.c)))
            for (n in data.notes) {
                if (n.t !in g.win) continue
                val xx = g.x(n.t); val base = size.height - g.b
                drawLine(noteColor, Offset(xx, base), Offset(xx, base - 8.dp.toPx()), strokeWidth = 1.5.dp.toPx())
                drawCircle(noteColor, 5.dp.toPx(), Offset(xx, base))
            }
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
        val g = geo(ChartData(samples, goalC), ChartViewport(), size.width, size.height, 2.dp.toPx(), 2.dp.toPx(), 2.dp.toPx(), 2.dp.toPx())
        goalC?.let { drawLine(ink, Offset(g.l, g.y(it)), Offset(size.width - g.r, g.y(it)), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f)) }
        drawCurve(g, samples, accent, 2.dp.toPx(), null)
    }
}

private fun DrawScope.drawCurve(g: Geo, pts: List<Sample>, color: Color, width: Float, effect: PathEffect?) {
    val path = Path()
    // keep one point on each side of the window so the line enters and leaves the plot; the rest is off screen
    val from = max(0, pts.indexOfLast { it.t < g.win.start })
    val to = pts.indexOfFirst { it.t > g.win.end }.let { if (it < 0) pts.lastIndex else it }
    for (i in from..to) { val p = pts[i]; if (i == from) path.moveTo(g.x(p.t), g.y(p.c)) else path.lineTo(g.x(p.t), g.y(p.c)) }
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
