package io.github.coffee0297.openmeatprobe.cook

/** Milliseconds on whatever clock the cook runs on: wall time, or the simulated thermometer's fast clock. */
fun interface Clock {
    fun nowMs(): Long

    companion object {
        /**
         * Real time for a cook: wall time at the moment the app process started, advanced by elapsed real time (which keeps
         * counting in sleep and ignores clock changes). A user or network clock change therefore cannot end a cook, reorder
         * readings or fake a silence. Wall time is still what is displayed and stored.
         */
        val System: Clock = SteadyClock({ java.lang.System.currentTimeMillis() }, { elapsedRealtime() })
    }
}

/** [wall] is read once; afterwards the clock advances with [elapsed] only. */
class SteadyClock(wall: () -> Long, private val elapsed: () -> Long) : Clock {
    private val anchorWall = wall()
    private val anchorElapsed = elapsed()
    override fun nowMs(): Long = anchorWall + (elapsed() - anchorElapsed)
}

private fun elapsedRealtime(): Long =
    try { android.os.SystemClock.elapsedRealtime() } catch (e: RuntimeException) { java.lang.System.nanoTime() / 1_000_000 } // plain JVM tests
