package io.github.coffee0297.openmeatprobe.core

/** What the thermometer's own alarm does, as far as the app knows from the thermometer (the plan page's status line). */
sealed interface BaseStatus {
    data class Beeps(val c: Int) : BaseStatus
    data class Sending(val c: Int) : BaseStatus
    data class NotConfirmed(val c: Int, val atC: Int) : BaseStatus
    data class Later(val c: Int) : BaseStatus
    data class LaterAfterApply(val c: Int) : BaseStatus
    data class StandsAt(val atC: Int, val applyC: Int?) : BaseStatus

    companion object {
        /**
         * [wantC] is the plan's take-out temperature (null without a goal), [heardC] the alarm temperature the thermometer
         * reported on this connection (null: not heard), [silent] a write of [wantC] that was never echoed.
         * The app only writes while [follow] and [cooking].
         */
        fun of(follow: Boolean, cooking: Boolean, wantC: Int?, heardC: Int?, silent: Boolean): BaseStatus? = when {
            wantC == null -> null
            heardC == wantC -> Beeps(wantC)
            heardC == null -> if (!cooking) null else if (follow) Later(wantC) else LaterAfterApply(wantC)
            !cooking -> StandsAt(heardC, null)
            !follow -> StandsAt(heardC, wantC)
            silent -> NotConfirmed(wantC, heardC)
            else -> Sending(wantC)
        }
    }
}
