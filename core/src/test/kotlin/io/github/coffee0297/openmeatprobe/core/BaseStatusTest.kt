package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Test

class BaseStatusTest {
    private fun of(
        follow: Boolean = true, phase: Phase = Phase.COOKING, want: Int? = 50, heard: Int? = 60, silent: Boolean = false,
        sound: Boolean = true, connected: Boolean = true, changed: Boolean = false,
    ) = BaseStatus.of(follow, phase, want, heard, silent, sound, connected, changed)

    @Test fun no_goal_gives_no_line() = assertEquals(null, of(want = null))
    @Test fun the_echo_means_it_beeps_there() {
        assertEquals(BaseStatus.Beeps(50), of(heard = 50))
        assertEquals(BaseStatus.Beeps(50), of(heard = 50, follow = false))
    }
    @Test fun with_the_sound_off_it_is_never_said_to_beep() {
        assertEquals(BaseStatus.SetButSoundOff(50), of(heard = 50, sound = false))
        assertEquals(BaseStatus.NotConfirmedSoundOff(50, 60), of(silent = true, sound = false))
    }
    @Test fun another_value_while_following_is_being_sent() = assertEquals(BaseStatus.Sending(50), of())
    @Test fun a_silent_write_is_reported() = assertEquals(BaseStatus.NotConfirmed(50, 60), of(silent = true))
    @Test fun connected_but_not_heard_is_waiting() {
        assertEquals(BaseStatus.Waiting, of(heard = null))
        assertEquals(BaseStatus.Waiting, of(heard = null, follow = false))
    }
    @Test fun not_connected() {
        assertEquals(BaseStatus.Later(50), of(heard = null, connected = false))
        assertEquals(BaseStatus.LaterAfterApply(50), of(heard = null, connected = false, follow = false))
    }
    @Test fun not_following_offers_apply() = assertEquals(BaseStatus.StandsAt(60, 50), of(follow = false))
    @Test fun after_the_take_out_nothing_is_promised() {
        assertEquals(BaseStatus.FoodResting, of(phase = Phase.RESTING))
        assertEquals(BaseStatus.FoodResting, of(phase = Phase.RESTING, heard = null, connected = false))
        assertEquals(BaseStatus.PreviousDone, of(phase = Phase.DONE, heard = 50))
    }
    @Test fun a_change_on_the_thermometer_is_told_first() {
        assertEquals(BaseStatus.ChangedOnThermometer, of(follow = false, changed = true))
        assertEquals(BaseStatus.ChangedOnThermometer, of(follow = false, changed = true, phase = Phase.RESTING, want = null))
    }
}
