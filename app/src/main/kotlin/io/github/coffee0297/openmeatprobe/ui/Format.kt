package io.github.coffee0297.openmeatprobe.ui

import android.content.Context
import android.text.format.DateFormat
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.TempUnit
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.core.deltaFromCelsius
import java.util.Date
import kotlin.math.max
import kotlin.math.roundToInt

object Format {
    /** "12 min", "1 h", "1 h 5 min" from seconds, never below one minute. */
    fun duration(context: Context, seconds: Double): String {
        val m = max(1, (seconds / 60).roundToInt())
        if (m < 60) return context.getString(R.string.duration_minutes, m)
        val h = m / 60; val r = m % 60
        return if (r == 0) context.getString(R.string.duration_hours, h) else context.getString(R.string.duration_hours_minutes, h, r)
    }

    /** A temperature in whole degrees of [unit]: "49°" (the web app's `deg`). */
    fun deg(celsius: Double, unit: TempUnit): String = "${Units.jsRound(Units.fromCelsius(celsius, unit))}°"

    /** With the unit letter: "49°C". */
    fun degUnit(celsius: Double, unit: TempUnit): String = deg(celsius, unit) + unit.name

    fun degUnit(celsius: Int, unit: TempUnit): String = degUnit(celsius.toDouble(), unit)

    /** A temperature difference with [decimals] decimals; whole values lose the decimals: "5.4°", "3°". */
    fun delta(deltaCelsius: Double, unit: TempUnit, decimals: Int = 1): String {
        val v = Units.deltaFromCelsius(deltaCelsius, unit)
        val text = String.format(java.util.Locale.getDefault(), "%.${decimals}f", v)
        val whole = text.trimEnd('0').trimEnd('.', ',')
        return (if (text.contains('.') || text.contains(',')) whole else text) + "°"
    }

    /** Time since the start of a cook: "4:05" or "1:02:03". */
    fun elapsed(seconds: Double): String {
        val t = Math.round(seconds).coerceAtLeast(0)
        val h = t / 3600; val m = t % 3600 / 60; val sec = t % 60
        return if (h > 0) String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, sec) else String.format(java.util.Locale.ROOT, "%d:%02d", m, sec)
    }

    /** Date and time of a cook's start in the user's style. */
    fun dateTime(context: Context, ms: Long): String =
        DateFormat.getMediumDateFormat(context).format(Date(ms)) + " " + DateFormat.getTimeFormat(context).format(Date(ms))

    /** Clock time in the user's 12 or 24 hour style. */
    fun clock(context: Context, ms: Long): String = DateFormat.getTimeFormat(context).format(Date(ms))

    /** A number for a text field: whole values without decimals, otherwise one decimal, dot as mark. */
    fun field(v: Double?): String {
        if (v == null) return ""
        val r = Math.round(v * 10) / 10.0
        return if (r == Math.floor(r)) r.toLong().toString() else r.toString()
    }

    /** [field] with the decimal mark of the language in use (comma in Danish), for what is shown in a text field. */
    fun localField(v: Double?): String =
        field(v).replace('.', java.text.DecimalFormatSymbols.getInstance(java.util.Locale.getDefault()).decimalSeparator)
}
