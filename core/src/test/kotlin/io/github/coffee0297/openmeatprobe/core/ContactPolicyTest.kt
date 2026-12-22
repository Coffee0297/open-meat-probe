package io.github.coffee0297.openmeatprobe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactPolicyTest {
    private fun s(vararg c: Double) = c.mapIndexed { i, v -> Sample(i * 10.0, v) }

    @Test fun in_progress_needs_a_rise_of_three_or_a_rest() {
        assertTrue(ContactPolicy.cookInProgress(Phase.RESTING, emptyList()))
        assertFalse(ContactPolicy.cookInProgress(Phase.DONE, s(20.0, 60.0)))
        assertFalse(ContactPolicy.cookInProgress(Phase.COOKING, emptyList()))
        assertFalse(ContactPolicy.cookInProgress(Phase.COOKING, s(20.0)))   // room temperature, never risen: idle
        assertFalse(ContactPolicy.cookInProgress(Phase.COOKING, s(20.0, 22.9)))
        assertTrue(ContactPolicy.cookInProgress(Phase.COOKING, s(20.0, 23.0)))
    }

    @Test fun idle_gives_up_quietly_after_one_minute() {
        assertEquals(ContactPolicy.GiveUp.NONE, ContactPolicy.giveUp(59_999, 0, false))
        assertEquals(ContactPolicy.GiveUp.QUIET, ContactPolicy.giveUp(60_000, 0, false))
    }

    @Test fun a_cook_in_progress_notifies_after_ten_minutes() {
        assertEquals(ContactPolicy.GiveUp.NONE, ContactPolicy.giveUp(599_999, 0, true))
        assertEquals(ContactPolicy.GiveUp.NOTIFY, ContactPolicy.giveUp(600_000, 0, true))
    }

    @Test fun no_frame_ever_means_no_giving_up() {
        assertEquals(ContactPolicy.GiveUp.NONE, ContactPolicy.giveUp(10_000_000, null, false))
        assertEquals(ContactPolicy.GiveUp.NONE, ContactPolicy.giveUp(10_000_000, null, true))
    }

    @Test fun task_removal_keeps_only_a_fresh_real_connection() {
        assertTrue(ContactPolicy.keepOnTaskRemoved(LinkState.CONNECTED, 1_000, 0))
        assertTrue(ContactPolicy.keepOnTaskRemoved(LinkState.CONNECTED, 90_000, 0))
        assertFalse(ContactPolicy.keepOnTaskRemoved(LinkState.CONNECTED, 90_001, 0))
        assertFalse(ContactPolicy.keepOnTaskRemoved(LinkState.RECONNECTING, 0, 0))
        assertFalse(ContactPolicy.keepOnTaskRemoved(LinkState.WAITING_FOR_BLUETOOTH, 0, 0))
        assertFalse(ContactPolicy.keepOnTaskRemoved(LinkState.CONNECTING, 0, null))
        assertFalse(ContactPolicy.keepOnTaskRemoved(LinkState.SIMULATED, 0, 0))
        assertFalse(ContactPolicy.keepOnTaskRemoved(LinkState.DISCONNECTED, 0, null))
    }

    @Test fun stale_readings() {
        assertTrue(ContactPolicy.stale(LinkState.RECONNECTING, 0, 0))
        assertTrue(ContactPolicy.stale(LinkState.WAITING_FOR_BLUETOOTH, 0, null))
        assertFalse(ContactPolicy.stale(LinkState.CONNECTING, 1_000_000, 0))
        assertFalse(ContactPolicy.stale(LinkState.CONNECTED, 90_000, 0))
        assertTrue(ContactPolicy.stale(LinkState.CONNECTED, 90_001, 0))
        assertFalse(ContactPolicy.stale(LinkState.CONNECTED, 1_000_000, null))
        assertFalse(ContactPolicy.stale(LinkState.SIMULATED, 1_000_000, 0))
        assertFalse(ContactPolicy.stale(LinkState.DISCONNECTED, 1_000_000, 0))
    }

    @Test fun cold_meat_with_a_probe_in_it_is_a_cook_in_progress() {
        assertTrue(ContactPolicy.cookInProgress(Phase.COOKING, s(4.0)))
        assertTrue(ContactPolicy.cookInProgress(Phase.COOKING, s(14.9, 14.9)))
        assertFalse(ContactPolicy.cookInProgress(Phase.COOKING, s(15.0, 16.0)))
        assertFalse(ContactPolicy.cookInProgress(Phase.DONE, s(4.0)))
        // the latest reading counts: a cold start that has since warmed past 15 without a 3 degree rise is idle again
        assertTrue(ContactPolicy.cookInProgress(Phase.COOKING, s(4.0, 16.0)))   // rose 12
    }

    @Test fun unreachable_needs_connecting_a_cook_and_a_minute() {
        assertFalse(ContactPolicy.unreachable(LinkState.CONNECTING, true, 59_999, 0))
        assertTrue(ContactPolicy.unreachable(LinkState.CONNECTING, true, 60_000, 0))
        assertFalse(ContactPolicy.unreachable(LinkState.CONNECTING, false, 600_000, 0))
        assertFalse(ContactPolicy.unreachable(LinkState.CONNECTED, true, 600_000, 0))
    }

    @Test fun only_a_session_the_app_started_counts_silence_from_its_start() {
        assertEquals(5L, ContactPolicy.giveUpReference(5, 1, true))
        assertEquals(1L, ContactPolicy.giveUpReference(null, 1, true))
        assertEquals(null, ContactPolicy.giveUpReference(null, 1, false))
    }
}
