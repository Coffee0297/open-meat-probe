package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartWindowTest {
    private val m = 60.0

    @Test fun whole_cook_window_is_the_old_time_axis() {
        val w = ChartWindows.window(ChartViewport(), 3000.0, null)
        assertEquals(0.0, w.start, 0.0); assertEquals(ChartMath.tMax(3000.0, null), w.end, 1e-9)
        assertEquals(ChartRange.WHOLE, ChartViewport().range)
    }

    @Test fun following_keeps_thirty_percent_free_on_the_right() {
        val vp = ChartWindows.select(ChartRange.MIN_30)
        val w = ChartWindows.window(vp, 100 * m, null)
        assertEquals(1800.0, w.span, 1e-9)
        assertEquals(100 * m + 0.3 * 1800, w.end, 1e-9)
        assertEquals(0.7, (100 * m - w.start) / w.span, 1e-9)
    }

    @Test fun early_in_a_cook_the_window_starts_at_zero() {
        val w = ChartWindows.window(ChartWindows.select(ChartRange.MIN_15), 2 * m, null)
        assertEquals(0.0, w.start, 0.0); assertEquals(900.0, w.end, 0.0)
        val big = ChartWindows.window(ChartWindows.select(ChartRange.HOUR_1), 5 * m, null)
        assertEquals(0.0, big.start, 0.0); assertEquals(3600.0, big.end, 0.0)
    }

    @Test fun pan_back_stops_following_and_never_passes_the_start() {
        val vp = ChartWindows.select(ChartRange.MIN_15)
        val p = ChartWindows.pan(vp, -300.0, 60 * m, null)
        assertFalse(p.following); assertTrue(p.showNow)
        val w = ChartWindows.window(p, 60 * m, null)
        assertEquals(ChartWindows.window(vp, 60 * m, null).start - 300, w.start, 1e-9)
        val far = ChartWindows.window(ChartWindows.pan(vp, -1e9, 60 * m, null), 60 * m, null)
        assertEquals(0.0, far.start, 0.0)
    }

    @Test fun pan_forward_stops_at_the_forecast_end() {
        val last = 60 * m; val rem = 20 * m
        val vp = ChartViewport(900.0, 0.0, following = false)
        val w = ChartWindows.window(ChartWindows.pan(vp, 1e9, last, rem), last, rem)
        assertEquals(ChartWindows.forecastEnd(last, rem), w.end, 1e-9)
        assertEquals(last + rem * 1.08, w.end, 1e-9)
    }

    @Test fun without_a_forecast_the_furthest_view_is_the_following_view() {
        val last = 60 * m
        val vp = ChartWindows.pan(ChartWindows.select(ChartRange.MIN_15), -600.0, last, null)
        val w = ChartWindows.window(ChartWindows.pan(vp, 1e9, last, null), last, null)
        assertEquals(ChartWindows.window(ChartWindows.select(ChartRange.MIN_15), last, null), w)
    }

    @Test fun panning_with_nowhere_to_go_changes_nothing() {
        val vp = ChartWindows.select(ChartRange.HOUR_1)
        assertSame(vp, ChartWindows.pan(vp, -500.0, 5 * m, null))
        val whole = ChartViewport()
        assertSame(whole, ChartWindows.pan(whole, -500.0, 60 * m, null))
    }

    @Test fun a_panned_window_stays_put_while_new_readings_arrive() {
        val p = ChartWindows.pan(ChartWindows.select(ChartRange.MIN_15), -300.0, 60 * m, null)
        assertEquals(ChartWindows.window(p, 60 * m, null), ChartWindows.window(p, 70 * m, null))
    }

    @Test fun selecting_a_range_follows_again() {
        val p = ChartWindows.pan(ChartWindows.select(ChartRange.MIN_15), -300.0, 60 * m, null)
        val s = ChartWindows.select(ChartRange.MIN_15)
        assertTrue(s.following); assertFalse(s.showNow); assertEquals(ChartRange.MIN_15, s.range)
        assertTrue(p.showNow)
    }

    @Test fun zoom_stays_between_five_minutes_and_the_whole_cook() {
        val last = 120 * m
        val whole = ChartWindows.wholeSpan(last, null)
        val tight = ChartWindows.zoom(ChartViewport(), 1000.0, 0.5, last, null)
        assertEquals(300.0, ChartWindows.window(tight, last, null).span, 1e-9)
        val out = ChartWindows.zoom(tight, 0.0001, 0.5, last, null)
        assertEquals(ChartViewport(), out)
        assertEquals(whole, ChartWindows.window(out, last, null).span, 1e-9)
        assertEquals(ChartViewport(), ChartWindows.zoom(ChartViewport(), 0.5, 0.5, last, null))
    }

    @Test fun zoom_keeps_the_focus_point_when_not_following() {
        val last = 120 * m
        val vp = ChartViewport(1800.0, 1000.0, following = false)
        val z = ChartWindows.zoom(vp, 2.0, 0.25, last, null)
        val a = ChartWindows.window(vp, last, null); val b = ChartWindows.window(z, last, null)
        assertEquals(900.0, b.span, 1e-9)
        assertEquals(a.start + 0.25 * a.span, b.start + 0.25 * b.span, 1e-9)
        assertFalse(z.following)
    }

    @Test fun zoom_while_following_keeps_following() {
        val z = ChartWindows.zoom(ChartWindows.select(ChartRange.MIN_30), 2.0, 0.9, 120 * m, null)
        assertTrue(z.following); assertEquals(ChartRange.MIN_15, z.range)
    }

    @Test fun a_zoomed_span_has_no_selected_range() {
        assertNull(ChartViewport(1234.0).range)
    }

    private fun ramp(t0: Int, t1: Int, c0: Double, c1: Double) =
        (t0..t1 step 15).map { Sample(it.toDouble(), c0 + (c1 - c0) * (it - t0) / (t1 - t0)) }

    @Test fun y_axis_has_a_minimum_span_of_fifteen_degrees() {
        val s = listOf(Sample(0.0, 60.0), Sample(60.0, 60.5))
        val y = ChartWindows.yScale(s, emptyList(), TimeWindow(0.0, 100.0), null, null, 60.5)
        assertTrue(y.hi - y.lo >= 15)
        assertTrue(y.lo <= 60 && y.hi >= 61)
    }

    @Test fun y_axis_fits_the_window_not_the_whole_cook() {
        val s = ramp(0, 3600, 10.0, 70.0)
        val early = ChartWindows.yScale(s, emptyList(), TimeWindow(0.0, 600.0), null, null, 70.0)
        val late = ChartWindows.yScale(s, emptyList(), TimeWindow(3000.0, 3600.0), null, null, 70.0)
        assertTrue(early.hi < 40); assertTrue(early.lo <= 10)
        assertTrue(late.lo >= 50); assertTrue(late.hi >= 70)
    }

    @Test fun y_axis_includes_goal_and_pull_lines_and_the_forecast() {
        val s = ramp(0, 600, 20.0, 30.0)
        val y = ChartWindows.yScale(s, listOf(Sample(700.0, 40.0), Sample(5000.0, 90.0)), TimeWindow(0.0, 1000.0), 63.0, 58.0, 30.0)
        assertTrue(y.hi >= 65); assertTrue(y.lo <= 18)
        val noLines = ChartWindows.yScale(s, emptyList(), TimeWindow(0.0, 1000.0), null, null, 30.0)
        assertTrue(noLines.hi < 40)
    }

    @Test fun y_axis_uses_the_interpolated_edge_of_the_curve() {
        val s = listOf(Sample(0.0, 20.0), Sample(1000.0, 80.0))
        val y = ChartWindows.yScale(s, emptyList(), TimeWindow(400.0, 600.0), null, null, 80.0)
        assertTrue(y.lo <= 44 && y.hi >= 56)
        assertTrue(y.hi < 70)
    }

    @Test fun y_axis_covers_data_for_any_input() {
        for (lo in listOf(-5.0, 0.0, 22.3, 59.9, 120.0)) for (d in listOf(0.0, 0.4, 3.0, 8.0, 12.0, 44.0, 150.0)) {
            val y = ChartWindows.yScale(listOf(Sample(0.0, lo), Sample(10.0, lo + d)), emptyList(), TimeWindow(0.0, 10.0), null, null, lo)
            assertTrue("$lo $d", y.lo <= lo && y.hi >= lo + d && y.hi - y.lo >= 15)
            assertTrue(y.ticks.isNotEmpty() && y.ticks.all { it in y.lo..y.hi && it % y.step == 0 })
        }
    }

    @Test fun y_axis_without_points_in_the_window_falls_back_to_the_latest_reading() {
        val y = ChartWindows.yScale(listOf(Sample(0.0, 50.0), Sample(10.0, 52.0)), emptyList(), TimeWindow(100.0, 200.0), null, null, 52.0)
        assertTrue(y.lo <= 52 && y.hi >= 52)
    }

    @Test fun value_at_interpolates() {
        val s = listOf(Sample(0.0, 0.0), Sample(10.0, 10.0), Sample(20.0, 0.0))
        assertEquals(5.0, ChartWindows.valueAt(s, 5.0)!!, 1e-9)
        assertEquals(5.0, ChartWindows.valueAt(s, 15.0)!!, 1e-9)
        assertNull(ChartWindows.valueAt(s, 25.0)); assertNull(ChartWindows.valueAt(s, -1.0))
    }
}
