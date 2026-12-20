package io.github.coffee0297.openmeatprobe.cook

/** Milliseconds on whatever clock the cook runs on: wall time, or the simulated thermometer's fast clock. */
fun interface Clock {
    fun nowMs(): Long

    companion object {
        val System = Clock { java.lang.System.currentTimeMillis() }
    }
}
