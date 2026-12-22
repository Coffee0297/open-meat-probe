package io.github.coffee0297.openmeatprobe.core

/** Where the cook is, as the screen colours it. [NO_LIVE] is never one of the live colours. */
enum class Stage { COOKING, NEARLY, TAKE_OUT, RESTING, DONE, NO_LIVE }

/** Pure: the stage of a cook for the hero colour. */
object Stages {
    /** "Nearly there": this many seconds or fewer to the pull temperature, or within [NEAR_C] degrees of it. */
    const val NEAR_S = 300.0
    const val NEAR_C = 2.0

    /**
     * @param live a fresh reading is arriving and the probe has signal; false for lost connection, lost probe signal, Bluetooth off
     * @param lastC the latest reading (°C), null before the first
     * @param pullC the take-out temperature (the goal when carry-over does not matter), null when there is no goal
     * @param remainingSec seconds to the take-out temperature from the estimate, null when there is none
     * @param pullAlarm the take-out alarm is sounding
     */
    fun of(phase: Phase, live: Boolean, lastC: Double?, pullC: Double?, remainingSec: Double?, pullAlarm: Boolean): Stage {
        if (!live || lastC == null) return Stage.NO_LIVE
        return when (phase) {
            Phase.RESTING -> Stage.RESTING
            Phase.DONE -> Stage.DONE
            Phase.COOKING -> when {
                pullAlarm -> Stage.TAKE_OUT
                pullC != null && lastC >= Units.jsRound(pullC) -> Stage.TAKE_OUT
                remainingSec != null && remainingSec <= NEAR_S -> Stage.NEARLY
                pullC != null && pullC - lastC <= NEAR_C -> Stage.NEARLY
                else -> Stage.COOKING
            }
        }
    }
}
