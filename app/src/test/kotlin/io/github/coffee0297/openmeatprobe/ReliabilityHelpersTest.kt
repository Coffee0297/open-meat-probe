package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.cook.AlarmInfo
import io.github.coffee0297.openmeatprobe.cook.AlarmStack
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.cook.SteadyClock
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.service.WakeLockPolicy
import io.github.coffee0297.openmeatprobe.ui.AlarmAudibility
import io.github.coffee0297.openmeatprobe.ui.AlarmProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReliabilityHelpersTest {
    private fun a(id: Long, k: AlertKind, label: String? = null) = AlarmInfo(id, k, null, null, label)

    @Test fun the_highest_alarm_is_shown_pull_then_looping_then_notices() {
        val s = AlarmStack()
        s.raise(a(1, AlertKind.LOW_BATTERY)); assertEquals(AlertKind.LOW_BATTERY, s.top?.kind)
        s.raise(a(2, AlertKind.CONNECTION_LOST)); assertEquals(AlertKind.CONNECTION_LOST, s.top?.kind)
        s.raise(a(3, AlertKind.PULL)); assertEquals(AlertKind.PULL, s.top?.kind)
        s.raise(a(4, AlertKind.SIGNAL_LOST)); assertEquals(AlertKind.PULL, s.top?.kind)
        s.remove(3); assertEquals(AlertKind.SIGNAL_LOST, s.top?.kind)        // newest of the looping ones
        s.clearKind(AlertKind.SIGNAL_LOST); assertEquals(AlertKind.CONNECTION_LOST, s.top?.kind)
        s.clearKind(AlertKind.CONNECTION_LOST); assertEquals(AlertKind.LOW_BATTERY, s.top?.kind)
        s.remove(1); assertNull(s.top)
    }

    @Test fun a_repeated_custom_alert_is_a_new_alarm_even_with_the_same_text() {
        val s = AlarmStack()
        val first = a(1, AlertKind.CUSTOM, "turn")
        s.raise(first)
        val second = a(2, AlertKind.CUSTOM, "turn")
        s.raise(second)
        assertNotEquals(first, second)
        assertEquals(second, s.top); assertEquals(1, s.size)
        s.raise(a(3, AlertKind.CUSTOM, "other")); assertEquals(2, s.size)
    }

    @Test fun a_device_alarm_waits_only_for_other_looping_alarms() {
        val s = AlarmStack()
        s.raise(a(1, AlertKind.DEVICE_ALARM)); assertFalse(s.hasLoopingOtherThanDevice())
        s.raise(a(2, AlertKind.PULL)); assertTrue(s.hasLoopingOtherThanDevice())
    }

    @Test fun the_clock_ignores_changes_of_the_wall_clock() {
        var wall = 1_000_000L; var elapsed = 5_000L
        val c = SteadyClock({ wall }, { elapsed })
        assertEquals(1_000_000L, c.nowMs())
        elapsed += 60_000; wall -= 3_600_000   // an hour back
        assertEquals(1_060_000L, c.nowMs())
    }

    @Test fun the_wake_lock_is_held_only_for_a_real_session() {
        assertFalse(WakeLockPolicy.shouldHold(ControllerState()))
        assertTrue(WakeLockPolicy.shouldHold(ControllerState(link = LinkState.CONNECTING)))
        assertTrue(WakeLockPolicy.shouldHold(ControllerState(link = LinkState.RECONNECTING)))
        assertTrue(WakeLockPolicy.shouldHold(ControllerState(link = LinkState.WAITING_FOR_BLUETOOTH)))
        assertFalse(WakeLockPolicy.shouldHold(ControllerState(link = LinkState.SIMULATED, simulated = true)))
    }

    @Test fun alarm_audibility_problems() {
        assertEquals(emptyList<AlarmProblem>(), AlarmAudibility.problems(5, 1, true, false))
        assertEquals(listOf(AlarmProblem.VOLUME_OFF), AlarmAudibility.problems(0, 1, true, false))
        assertEquals(listOf(AlarmProblem.TOTAL_SILENCE), AlarmAudibility.problems(5, android.app.NotificationManager.INTERRUPTION_FILTER_NONE, true, false))
        assertEquals(listOf(AlarmProblem.NOTIFICATIONS_OFF), AlarmAudibility.problems(5, null, false, false))
        assertEquals(listOf(AlarmProblem.NOTIFICATIONS_OFF), AlarmAudibility.problems(5, null, true, true))
    }
}
