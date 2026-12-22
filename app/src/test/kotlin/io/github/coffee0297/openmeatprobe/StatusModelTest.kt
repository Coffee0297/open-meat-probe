package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.core.CookState
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.InFrame
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.service.StatusModel
import org.junit.Assert.assertEquals
import org.junit.Test

class StatusModelTest {
    private val probe = Frames.parseFrame(probeFrame(23)) as InFrame.Probe

    private fun st(link: LinkState, stale: Boolean, p: InFrame.Probe? = probe, at: Long? = 1000, rem: Double? = 600.0) =
        ControllerState(link = link, cook = CookState(probe = p), remainingSec = rem, stale = stale, lastFrameMs = at, lastReadingMs = at, live = link == LinkState.CONNECTED && !stale)

    @Test fun live_shows_the_core_and_the_time_left() =
        assertEquals(StatusModel.Live(23, 600.0), StatusModel.of(st(LinkState.CONNECTED, false)))

    @Test fun connecting_never_shows_an_old_reading_or_time_left_as_current() =
        assertEquals(StatusModel.Waiting(), StatusModel.of(st(LinkState.CONNECTING, false)))

    @Test fun reconnecting_is_lost_with_the_last_reading_and_no_time_left() =
        assertEquals(StatusModel.Lost(23, 1000, false), StatusModel.of(st(LinkState.RECONNECTING, true)))

    @Test fun connected_but_silent_is_lost_too() =
        assertEquals(StatusModel.Lost(23, 1000, false), StatusModel.of(st(LinkState.CONNECTED, true)))

    @Test fun bluetooth_off_is_lost_and_says_so() =
        assertEquals(StatusModel.Lost(23, 1000, true), StatusModel.of(st(LinkState.WAITING_FOR_BLUETOOTH, true)))

    @Test fun lost_without_a_reading_has_no_reading_part() =
        assertEquals(StatusModel.Lost(null, null, false), StatusModel.of(st(LinkState.RECONNECTING, true, p = null)))

    @Test fun connecting_keeps_the_waiting_text() =
        assertEquals(StatusModel.Waiting(), StatusModel.of(st(LinkState.CONNECTING, false, p = null)))
}
