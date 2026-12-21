package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartAndCsvTest {
    @Test fun time_axis_is_at_least_ten_minutes() {
        assertEquals(600.0, ChartMath.tMax(100.0, null), 0.0)
        assertEquals(3150.0, ChartMath.tMax(3000.0, null), 1e-9)
        assertEquals(1000.0 + 500 * 1.08, ChartMath.tMax(1000.0, 500.0), 1e-9)
        assertEquals(600.0, ChartMath.tMax(100.0, -5.0), 0.0)
    }

    @Test fun label_step_gives_at_most_five_labels() {
        assertEquals(5, ChartMath.stepMinutes(600.0))
        assertEquals(10, ChartMath.stepMinutes(3000.0))
        assertEquals(60, ChartMath.stepMinutes(5 * 3600.0))
        assertEquals(480, ChartMath.stepMinutes(100 * 3600.0))
    }

    @Test fun forecast_only_above_thirty_seconds() {
        assertFalse(ChartMath.showForecast(null)); assertFalse(ChartMath.showForecast(30.0)); assertTrue(ChartMath.showForecast(31.0))
    }

    private val start = 1_766_300_000_123L // 2025-12-21T06:53:20.123Z

    @Test fun csv_has_header_rows_and_phase() {
        val csv = CookCsv.build(CsvCook(start, listOf(Sample(0.0, 20.0), Sample(15.0, 21.0), Sample(30.0, 22.5)), pullT = 15.0, notes = emptyList()))
        val lines = csv.split("\r\n")
        assertEquals("seconds;iso_time;core_c;phase;probe", lines[0])
        assertEquals("0;2025-12-21T06:53:20.123Z;20;cooking;1", lines[1])
        assertEquals("15;2025-12-21T06:53:35.123Z;21;resting;1", lines[2])
        assertEquals("30;2025-12-21T06:53:50.123Z;22.5;resting;1", lines[3])
        assertEquals("", lines[4]); assertEquals(5, lines.size)
    }

    @Test fun notes_follow_in_a_second_block_with_quoting() {
        val csv = CookCsv.build(CsvCook(start, listOf(Sample(0.0, 20.0)), null, listOf(
            CookNote(60.0, "Wrapped; \"tight\"", "/data/files/photos/a.jpg"), CookNote(10.0, "Turned"),
        )))
        val lines = csv.trimEnd().split("\r\n")
        assertEquals(listOf("", "seconds;iso_time;note;photo"), lines.subList(2, 4))
        assertEquals("10;2025-12-21T06:53:30.123Z;Turned;", lines[4])
        assertEquals("60;2025-12-21T06:54:20.123Z;\"Wrapped; \"\"tight\"\"\";a.jpg", lines[5])
    }

    @Test fun file_name_comes_from_the_start_time() {
        assertEquals("open-meat-probe-2025-12-21-06-53.csv", CookCsv.fileName(start))
    }

    @Test fun restore_resting_cook_keeps_pull_and_does_not_realert() {
        val e = CookEngine(CookPlan(ovenC = 180.0, goalC = 55.0, shape = Shape.ROUND, weightKg = 1.2, thicknessCm = 3.0, rest = RestMethod.UNCOVERED))
        val samples = (0..20).map { Sample(it * 15.0, 30.0 + it) }
        e.restore(1000, samples, Phase.RESTING, PullInfo(300.0, 50.0, 4.0), null, 1000 + 300_000)
        assertEquals(Phase.RESTING, e.state.phase)
        assertEquals(50.0, e.state.pull!!.c, 0.0)
        assertEquals(21, e.state.samples.size)
        e.restore(1000, samples, Phase.DONE, null, null, 2000)
        assertEquals("a done cook without a pull falls back to cooking", Phase.COOKING, e.state.phase)
    }
}
