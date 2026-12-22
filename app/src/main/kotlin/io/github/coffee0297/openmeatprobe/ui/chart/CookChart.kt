package io.github.coffee0297.openmeatprobe.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Stable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import io.github.coffee0297.openmeatprobe.ui.theme.HeroColors
import java.util.TimeZone
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
    /** Cook clock time (ms) of second 0; with it the time axis shows clock times. */
    val startMs: Long? = null,
)

private class Geo(val w: Float, val h: Float, val l: Float, val r: Float, val t: Float, val b: Float, val win: TimeWindow, val scale: YScale) {
    fun x(sec: Double) = (l + (w - l - r) * ((sec - win.start) / win.span)).toFloat()
    fun y(c: Double) = (t + (h - t - b) * (1 - scale.fraction(c))).toFloat()
}

private const val PLOT_LEFT_DP = 40
private const val PLOT_RIGHT_DP = 12
private const val PLOT_TOP_DP = 8
private const val PLOT_BOTTOM_DP = 26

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

/** Colours and widths of one chart: on a page, or inside the coloured hero. */
class ChartStyle(
    val curve: Color, val fill: Color?, val grid: Color, val label: Color, val goal: Color, val pull: Color, val note: Color, val probe2: Color,
    val curveWidth: Dp, val lineLabels: Boolean,
)

@Composable
fun pageChartStyle(): ChartStyle {
    val c = MaterialTheme.colorScheme
    return ChartStyle(c.secondary, c.secondary.copy(alpha = 0.16f), c.outlineVariant, c.onSurfaceVariant, c.onSurface, c.tertiary, c.tertiary, c.onSurfaceVariant, 3.dp, true)
}

fun heroChartStyle(h: HeroColors) = ChartStyle(h.on, h.on.copy(alpha = 0.22f), h.on.copy(alpha = 0.22f), h.onMuted, h.on, h.on, h.on, h.onMuted, 4.dp, true)

/** The selected window of a chart; shared by the chart and its range row so they can sit in different places. */
@Stable
class ChartState(private val container: io.github.coffee0297.openmeatprobe.AppContainer) {
    var vp by mutableStateOf(ChartWindows.select(container.chartRange))
    fun select(r: ChartRange) { container.chartRange = r; vp = ChartWindows.select(r) }
    fun now() { vp = ChartWindows.select(vp.range ?: container.chartRange) }
}

@Composable
fun rememberChartState(): ChartState {
    val container = LocalContext.current.container
    return remember { ChartState(container) }
}

/** Chart plus (optionally) the time range row; the detail page uses both together. */
@Composable
fun CookChartBlock(
    data: ChartData, unit: TempUnit, onNoteClick: (CookNote) -> Unit, modifier: Modifier = Modifier,
    state: ChartState = rememberChartState(), style: ChartStyle = pageChartStyle(), showRange: Boolean = true,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CookChartWithNow(data, unit, onNoteClick, state, style, Modifier.fillMaxWidth().height(220.dp))
        if (showRange) ChartRangeRow(state)
    }
}

/** The chart with the "Now" button that appears once it has been panned away from the newest reading. */
@Composable
fun CookChartWithNow(data: ChartData, unit: TempUnit, onNoteClick: (CookNote) -> Unit, state: ChartState, style: ChartStyle, modifier: Modifier = Modifier) {
    Box(modifier) {
        CookChart(data, unit, onNoteClick, Modifier.matchParentSize(), state.vp, { state.vp = it }, style)
        if (state.vp.showNow) {
            Text(
                stringResource(R.string.chart_now),
                style = MaterialTheme.typography.labelLarge, color = style.curve,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 12.dp).heightIn(min = 48.dp).widthIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.medium).background(style.fill ?: Color.Transparent).clickable(role = Role.Button, onClick = state::now)
                    .padding(horizontal = 14.dp, vertical = 12.dp).testTag("chart_now"),
            )
        }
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

/** The selectable time ranges. The selected one is a filled pill; none is selected while a pinch-zoomed span matches no range. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChartRangeRow(state: ChartState, modifier: Modifier = Modifier) {
    val groupDescription = stringResource(R.string.chart_range_group)
    FlowRow(
        modifier.fillMaxWidth().semantics { contentDescription = groupDescription },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (r in ChartRange.entries) {
            val on = r == state.vp.range
            val desc = stringResource(rangeDescription(r))
            Text(
                stringResource(rangeLabel(r)), style = MaterialTheme.typography.labelMedium,
                color = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium)
                    .background(if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(role = Role.Tab) { state.select(r) }
                    .padding(horizontal = 12.dp, vertical = 15.dp)
                    .testTag("range_" + r.name).semantics { contentDescription = desc; this.selected = on },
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
    viewport: ChartViewport = ChartViewport(), onViewportChange: ((ChartViewport) -> Unit)? = null, style: ChartStyle = pageChartStyle(),
) {
    if (data.samples.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val context = LocalContext.current
    val line = style.grid
    val muted = style.label
    val ink = style.goal
    val accent = style.curve
    val noteColor = style.note
    val probe2Color = style.probe2
    val goalWord = stringResource(R.string.chart_label_goal)
    val pullWord = stringResource(R.string.chart_label_pull)
    val probe2Word = stringResource(R.string.chart_label_probe2)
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
        val labelSize = 12.sp
        val ticks = if (sc.ticks.size > 4) sc.ticks.filterIndexed { i, _ -> i % 2 == 0 } else sc.ticks
        for (v in sc.ticks) {
            val yy = g.y(v.toDouble())
            drawLine(line, Offset(g.l, yy), Offset(size.width - g.r, yy), strokeWidth = 1.dp.toPx())
        }
        for (v in ticks) {
            val text = Math.round(Units.fromCelsius(v.toDouble(), unit)).toString()
            drawLabel(measurer, text, g.l - 6.dp.toPx(), g.y(v.toDouble()), muted, labelSize, alignRight = true)
        }
        val step = ChartMath.stepMinutes(g.win.span)
        val baseY = size.height - 11.dp.toPx()
        val startMs = data.startMs
        // a time label that would run over the edge of the chart, or over the label before it, is left out
        var lastRight = -Float.MAX_VALUE
        fun timeLabel(text: String, x: Float) {
            val l = measurer.measure(text, TextStyle(color = muted, fontSize = labelSize), softWrap = false)
            val left = x - l.size.width / 2f
            if (left < lastRight + 4.dp.toPx() || left + l.size.width > size.width) return
            lastRight = left + l.size.width
            drawText(l, topLeft = Offset(left, baseY - l.size.height / 2f))
        }
        if (startMs == null) {
            var m = max(step, (ceil(g.win.start / 60 / step) * step).toInt())
            while (m * 60 <= g.win.end) {
                timeLabel(Format.duration(context, m * 60.0), g.x(m * 60.0))
                m += step
            }
        } else {
            // clock times at whole multiples of the step, in the phone's time zone
            val stepSec = step * 60L
            val offset = TimeZone.getDefault().getOffset(startMs) / 1000L
            val startSec = startMs / 1000L + offset
            var k = ceil((startSec + g.win.start) / stepSec).toLong()
            while (k * stepSec - startSec <= g.win.end) {
                val t = (k * stepSec - startSec).toDouble()
                timeLabel(Format.clock(context, startMs + (t * 1000).toLong()), g.x(t))
                k++
            }
        }
        clipRect(left = g.l, top = 0f, right = size.width - g.r, bottom = size.height) {
            fun hline(v: Double, color: Color, dash: FloatArray?, w: Float) {
                drawLine(color, Offset(g.l, g.y(v)), Offset(size.width - g.r, g.y(v)), strokeWidth = w, pathEffect = dash?.let { PathEffect.dashPathEffect(it, 0f) })
            }
            if (style.fill != null) drawFill(g, data.samples, style.fill, size.height - g.b)
            data.goalC?.let { hline(it, ink.copy(alpha = 0.75f), null, 1.5.dp.toPx()) }
            data.pullC?.let { hline(it, accent, floatArrayOf(8.dp.toPx(), 6.dp.toPx()), 2.dp.toPx()) }
            data.pullT?.takeIf { it in g.win }?.let {
                drawLine(muted, Offset(g.x(it), g.t), Offset(g.x(it), size.height - g.b), strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()), 0f))
            }
            if (data.forecast.size > 1) {
                drawCurve(g, data.forecast, accent, 2.5.dp.toPx(), PathEffect.dashPathEffect(floatArrayOf(1f, 7.dp.toPx()), 0f))
            }
            if (data.samples2.size > 1) drawCurve(g, data.samples2, probe2Color, 1.5.dp.toPx(), null)
            drawCurve(g, data.samples, accent, style.curveWidth.toPx(), null)
            val last = data.samples.last()
            if (last.t in g.win) {
                drawCircle(accent.copy(alpha = 0.3f), 10.dp.toPx(), Offset(g.x(last.t), g.y(last.c)))
                drawCircle(accent, 5.dp.toPx(), Offset(g.x(last.t), g.y(last.c)))
            }
            for (n in data.notes) {
                if (n.t !in g.win) continue
                val xx = g.x(n.t); val base = size.height - g.b
                drawLine(noteColor, Offset(xx, base), Offset(xx, base - 8.dp.toPx()), strokeWidth = 1.5.dp.toPx())
                drawCircle(noteColor, 5.dp.toPx(), Offset(xx, base))
            }
        }
        if (style.lineLabels) {
            val left = g.l + 8.dp.toPx()
            data.goalC?.let {
                val l = measurer.measure(goalWord + " " + Format.deg(it, unit), TextStyle(color = ink, fontSize = labelSize, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
                drawText(l, topLeft = Offset(left, g.y(it) - l.size.height - 2.dp.toPx()))
            }
            data.pullC?.let {
                val l = measurer.measure(pullWord + " " + Format.deg(it, unit), TextStyle(color = accent, fontSize = labelSize, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
                drawText(l, topLeft = Offset(left, g.y(it) + 3.dp.toPx()))
            }
            if (data.samples2.size > 1) {
                val e = data.samples2.last()
                if (e.t in g.win) {
                    val l = measurer.measure(probe2Word, TextStyle(color = probe2Color, fontSize = labelSize))
                    drawText(l, topLeft = Offset(minOf(g.x(e.t) + 6.dp.toPx(), size.width - g.r - l.size.width), g.y(e.c) - l.size.height - 4.dp.toPx()))
                }
            }
        }
    }
}

private fun DrawScope.drawFill(g: Geo, pts: List<Sample>, color: Color, bottom: Float) {
    val from = max(0, pts.indexOfLast { it.t < g.win.start })
    val to = pts.indexOfFirst { it.t > g.win.end }.let { if (it < 0) pts.lastIndex else it }
    if (to <= from) return
    val path = Path()
    path.moveTo(g.x(pts[from].t), bottom)
    for (i in from..to) path.lineTo(g.x(pts[i].t), g.y(pts[i].c))
    path.lineTo(g.x(pts[to].t), bottom)
    path.close()
    drawPath(path, Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), startY = g.t, endY = bottom))
}

/** A small chart for history rows: only the measured line and the goal. */
@Composable
fun MiniChart(samples: List<Sample>, goalC: Double?, modifier: Modifier = Modifier) {
    if (samples.size < 2) return
    val accent = MaterialTheme.colorScheme.secondary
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
