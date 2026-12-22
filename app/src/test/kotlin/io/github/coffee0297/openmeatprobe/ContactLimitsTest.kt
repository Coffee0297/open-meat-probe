package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.cook.LinkFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Giving up on a silent thermometer, stale readings, and reconnecting after a disconnect, with virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class ContactLimitsTest {
    private class Rig(val scope: TestScope) {
        val fake = FakeLink(Clock { scope.currentTime })
        val store = MemoryStore()
        val controller = CookController(
            scope = scope.backgroundScope, store = store,
            factory = object : LinkFactory {
                override fun gatt(): ThermometerLink = fake
                override fun simulated(): ThermometerLink = fake
            },
            holdFirstFrame = false, wallClock = Clock { scope.currentTime }, cooks = FakeCookDao(),
        )
        val state get() = controller.state.value
    }

    private suspend fun TestScope.connected(): Rig { val r = Rig(this); r.controller.connect("AA"); runCurrent(); return r }

    /** A cook in progress: core risen from 20 to 30. */
    private suspend fun TestScope.cooking(r: Rig) {
        r.fake.emit(probeFrame(20)); runCurrent()
        advanceTimeBy(16_000); r.fake.emit(probeFrame(30)); runCurrent()
    }

    @Test fun idle_gives_up_after_one_minute_without_any_message() = runTest {
        val r = connected()
        r.fake.emit(probeFrame(20)); runCurrent()
        advanceTimeBy(59_000); assertTrue(r.state.active)
        advanceTimeBy(2_000)
        assertFalse(r.state.active); assertFalse(r.state.stoppedLooking); assertNull(r.state.alarm)
        assertEquals(1, r.state.cook.samples.size) // the cook data stays
    }

    @Test fun a_cook_in_progress_gives_up_after_ten_minutes_with_the_message_flag() = runTest {
        val r = connected(); cooking(r)
        advanceTimeBy(599_000); assertTrue(r.state.active); assertFalse(r.state.stoppedLooking)
        advanceTimeBy(2_000)
        assertFalse(r.state.active); assertTrue(r.state.stoppedLooking)
        assertEquals(2, r.state.cook.samples.size)
    }

    @Test fun a_frame_inside_the_limit_resets_the_count() = runTest {
        val r = connected()
        r.fake.emit(probeFrame(20)); runCurrent()
        advanceTimeBy(50_000); r.fake.emit(probeFrame(20)); runCurrent()
        advanceTimeBy(50_000); assertTrue(r.state.active)
        advanceTimeBy(11_000); assertFalse(r.state.active)
    }

    @Test fun a_connection_started_by_hand_that_never_got_a_frame_is_not_given_up() = runTest {
        val r = connected()
        advanceTimeBy(30 * 60_000L)
        assertTrue(r.state.active)
    }

    @Test fun the_user_disconnect_posts_nothing_and_keeps_the_cook() = runTest {
        val r = connected(); cooking(r)
        r.controller.disconnect(); runCurrent()
        assertFalse(r.state.active); assertFalse(r.state.stoppedLooking)
        assertEquals(2, r.state.cook.samples.size)
    }

    @Test fun readings_are_stale_when_reconnecting_or_silent() = runTest {
        val r = connected(); cooking(r) // a cook in progress, so the app keeps looking for ten minutes
        assertTrue(r.state.live); assertFalse(r.state.stale)
        advanceTimeBy(92_000)
        assertTrue(r.state.stale); assertFalse(r.state.live)
        r.fake.emit(probeFrame(21)); runCurrent()
        assertTrue(r.state.live)
        r.fake._state.value = LinkState.RECONNECTING; runCurrent()
        assertTrue(r.state.stale); assertFalse(r.state.live)
    }

    @Test fun reopening_after_a_disconnect_reconnects_and_continues_the_same_cook() = runTest {
        val r = connected(); cooking(r)
        r.controller.disconnect(); runCurrent()
        assertFalse(r.controller.resume()) // the process survived: the cook is already in memory, so resume has nothing to do
        assertTrue(r.controller.autoReconnect()); runCurrent()
        assertEquals(LinkState.CONNECTED, r.state.link)
        advanceTimeBy(16_000); r.fake.emit(probeFrame(35)); runCurrent()
        assertEquals(3, r.state.cook.samples.size)
    }
}
