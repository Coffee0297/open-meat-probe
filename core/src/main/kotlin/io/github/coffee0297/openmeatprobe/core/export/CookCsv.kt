package io.github.coffee0297.openmeatprobe.core

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** A note pinned to the cook: [t] seconds after the start, [photo] a file name or path, if any. */
data class CookNote(val t: Double, val text: String, val photo: String? = null, val id: Long = 0)

/** Everything the CSV needs; [pullT] is the time of the pull in seconds, if the meat was taken out. */
data class CsvCook(val startMs: Long, val samples: List<Sample>, val pullT: Double?, val notes: List<CookNote>, val probe: Int = 1)

/**
 * CSV of one cook. Semicolon separated, CRLF line ends, UTF-8. First block: one row per reading
 * `seconds;iso_time;core_c;phase;probe` (phase `cooking` or `resting`, the web app's steger/hviler).
 * After an empty line a second block lists the notes: `seconds;iso_time;note;photo`.
 */
object CookCsv {
    private val iso = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)
    const val HEADER = "seconds;iso_time;core_c;phase;probe"
    const val NOTES_HEADER = "seconds;iso_time;note;photo"

    fun isoTime(startMs: Long, t: Double): String = iso.format(Instant.ofEpochMilli(startMs + Math.round(t * 1000)))

    fun num(v: Double): String = if (v == Math.floor(v) && Math.abs(v) < 1e15) v.toLong().toString() else v.toString()

    /** Quotes a text field when it holds a semicolon, a quote or a line break. */
    fun field(s: String): String =
        if (s.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    fun build(c: CsvCook): String {
        val rows = ArrayList<String>()
        rows += HEADER
        for (s in c.samples) {
            val phase = if (c.pullT != null && s.t >= c.pullT) "resting" else "cooking"
            rows += listOf(num(s.t), isoTime(c.startMs, s.t), num(s.c), phase, c.probe.toString()).joinToString(";")
        }
        if (c.notes.isNotEmpty()) {
            rows += ""
            rows += NOTES_HEADER
            for (n in c.notes.sortedBy { it.t }) {
                rows += listOf(num(n.t), isoTime(c.startMs, n.t), field(n.text), field(n.photo?.substringAfterLast('/')?.substringAfterLast('\\') ?: "")).joinToString(";")
            }
        }
        return rows.joinToString("\r\n") + "\r\n"
    }

    /** `open-meat-probe-2026-12-21-19-20.csv` from the start time (UTC, like the web app's file name). */
    fun fileName(startMs: Long): String =
        "open-meat-probe-" + DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm").withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(startMs)) + ".csv"
}
