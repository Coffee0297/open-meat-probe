package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.cook.LogDirection
import io.github.coffee0297.openmeatprobe.cook.LogEntry
import io.github.coffee0297.openmeatprobe.ui.DiagnosticsReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsReportTest {
    private val entries = (1..5).map {
        LogEntry(it.toLong(), 1_000_000L + it * 1000L, LogDirection.IN, "CC DD 0A 01 4A 90 00 66 04 A2", "probe 1: 24 C")
    }

    @Test fun report_has_versions_and_frames_newest_first_and_nothing_identifying() {
        val text = DiagnosticsReport.build(entries, "0.1.0", 1, "14", 34)
        assertTrue(text.contains("App: 0.1.0 (1)"))
        assertTrue(text.contains("Android: 14 (SDK 34)"))
        assertFalse(text.contains("manufacturer", ignoreCase = true))
        assertFalse(text.contains("model", ignoreCase = true))
        val lines = text.lines().filter { it.contains("CC DD 0A") }
        assertEquals(5, lines.size)
        assertTrue(lines.first().startsWith("-0.0 s"))
        assertTrue(lines.last().startsWith("-4.0 s"))
        // no Bluetooth address pattern anywhere
        assertFalse(Regex("([0-9A-F]{2}:){5}[0-9A-F]{2}").containsMatchIn(text))
    }

    @Test fun report_is_limited_to_the_last_frames() {
        val many = (1..300).map { LogEntry(it.toLong(), it * 1000L, LogDirection.IN, "CC", "x") }
        val text = DiagnosticsReport.build(many, "1", 1, "13", 33, maxFrames = 200)
        assertEquals(200, text.lines().count { it.endsWith("x") })
    }
}
