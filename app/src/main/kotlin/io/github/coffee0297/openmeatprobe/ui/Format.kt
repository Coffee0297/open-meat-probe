package io.github.coffee0297.openmeatprobe.ui

import android.content.Context
import io.github.coffee0297.openmeatprobe.R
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
}
