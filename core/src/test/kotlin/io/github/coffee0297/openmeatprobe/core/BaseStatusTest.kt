package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Test

class BaseStatusTest {
    private fun of(follow: Boolean = true, cooking: Boolean = true, want: Int? = 50, heard: Int? = 60, silent: Boolean = false) =
        BaseStatus.of(follow, cooking, want, heard, silent)

    @Test fun no_goal_gives_no_line() = assertEquals(null, of(want = null))
    @Test fun the_echo_means_it_beeps_there() {
        assertEquals(BaseStatus.Beeps(50), of(heard = 50))
        assertEquals(BaseStatus.Beeps(50), of(heard = 50, follow = false))
    }
    @Test fun another_value_while_following_is_being_sent() = assertEquals(BaseStatus.Sending(50), of())
    @Test fun a_silent_write_is_reported() = assertEquals(BaseStatus.NotConfirmed(50, 60), of(silent = true))
    @Test fun not_connected() {
        assertEquals(BaseStatus.Later(50), of(heard = null))
        assertEquals(BaseStatus.LaterAfterApply(50), of(heard = null, follow = false))
        assertEquals(null, of(heard = null, cooking = false))
    }
    @Test fun not_following_offers_apply() = assertEquals(BaseStatus.StandsAt(60, 50), of(follow = false))
    @Test fun after_the_take_out_nothing_is_promised() {
        assertEquals(BaseStatus.StandsAt(60, null), of(cooking = false))
        assertEquals(BaseStatus.StandsAt(60, null), of(cooking = false, follow = false))
    }
}
