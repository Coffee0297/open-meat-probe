package io.github.coffee0297.openmeatprobe.core

/** What the thermometer's own alarm does, as far as the app knows from the thermometer (the plan page's status line). */
sealed interface BaseStatus {
    data class Beeps(val c: Int) : BaseStatus
    data class Sending(val c: Int) : BaseStatus
    data class NotConfirmed(val c: Int, val atC: Int) : BaseStatus
    data class Later(val c: Int) : BaseStatus
    data class LaterAfterApply(val c: Int) : BaseStatus
    data class StandsAt(val atC: Int, val applyC: Int) : BaseStatus
    data class SetButSoundOff(val c: Int) : BaseStatus
    data class NotConfirmedSoundOff(val c: Int, val atC: Int) : BaseStatus
    data object Waiting : BaseStatus
    data object FoodResting : BaseStatus
    data object PreviousDone : BaseStatus
    data object ChangedOnThermometer : BaseStatus

    companion object {
        /**
         * [wantC] is the plan's take-out temperature (null without a goal), [heardC] the alarm temperature the thermometer
         * reported on this connection (null: not heard), [silent] a write of [wantC] that was never echoed.
         * The app only writes while [follow] and cooking.
         */
        fun of(follow: Boolean, phase: Phase, wantC: Int?, heardC: Int?, silent: Boolean, soundOn: Boolean, connected: Boolean, changedOnBase: Boolean): BaseStatus? = when {
            changedOnBase -> ChangedOnThermometer
            wantC == null -> null
            phase == Phase.DONE -> PreviousDone
            phase == Phase.RESTING -> FoodResting
            heardC == wantC -> if (soundOn) Beeps(wantC) else SetButSoundOff(wantC)
            heardC == null -> if (connected) Waiting else if (follow) Later(wantC) else LaterAfterApply(wantC)
            !follow -> StandsAt(heardC, wantC)
            silent -> if (soundOn) NotConfirmed(wantC, heardC) else NotConfirmedSoundOff(wantC, heardC)
            else -> Sending(wantC)
        }
    }
}
