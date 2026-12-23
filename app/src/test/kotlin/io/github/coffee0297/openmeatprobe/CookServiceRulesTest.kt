package io.github.coffee0297.openmeatprobe

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.cook.LinkFactory
import io.github.coffee0297.openmeatprobe.service.CookService
import io.github.coffee0297.openmeatprobe.service.Notifications
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** An application whose container does not touch the real database or settings; each test installs its own controller. */
class ServiceTestApp : OpenMeatProbeApp() {
    override fun newContainer() = AppContainer(this, CookController(
        scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Job()), store = MemoryStore(),
        factory = object : LinkFactory {
            override fun gatt(): ThermometerLink = error("not used")
            override fun simulated(): ThermometerLink = error("not used")
        },
    ))
}

/** The service rules that need the service itself (Robolectric): swiping the app away, and the "stopped looking" message. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ServiceTestApp::class)
class CookServiceRulesTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>() as OpenMeatProbeApp
    private val nm get() = app.getSystemService(NotificationManager::class.java)

    private class Rig(val scope: TestScope) {
        val link = FakeLink(Clock { scope.currentTime })
        val controller = CookController(
            scope = scope.backgroundScope, store = MemoryStore("AA"),
            factory = object : LinkFactory {
                override fun gatt(): ThermometerLink = link
                override fun simulated(): ThermometerLink = link
            },
            holdFirstFrame = false, wallClock = Clock { scope.currentTime },
            plan = CookPlan(ovenC = null, goalC = 40.0, shape = Shape.ROUND, weightKg = 1.2),
        )
        val state get() = controller.state.value
        fun frame(temp: Int) { link.emit(probeFrame(temp)); scope.runCurrent(); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        fun wait(sec: Int) { scope.advanceTimeBy(sec * 1000L); scope.runCurrent(); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
    }

    private fun shown(id: Int) = nm.activeNotifications.any { it.id == id }

    private fun service(r: Rig, start: Int = 1): org.robolectric.android.controller.ServiceController<CookService> {
        app.container = AppContainer(app, r.controller)
        val sc = Robolectric.buildService(CookService::class.java, Intent(app, CookService::class.java))
        sc.create().startCommand(0, start)
        return sc
    }


    @Test fun swiping_the_app_away_does_not_acknowledge_a_sounding_alarm_and_leaves_nothing_behind() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        val sc = service(r)
        for (c in 30..40) { r.wait(30); r.frame(c) }
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
        assertTrue(shown(Notifications.ALARM_ID))
        r.link._state.value = LinkState.RECONNECTING; runCurrent()      // base off: the swipe closes everything
        sc.get().onTaskRemoved(null)
        assertFalse(r.state.active)
        assertFalse(shown(Notifications.ALARM_ID)); assertFalse(shown(Notifications.STATUS_ID))
        // not acknowledged: the take-out alarm sounds again in the next session
        r.controller.connect("AA"); runCurrent()
        r.frame(41)
        assertEquals(AlertKind.PULL, r.state.alarm?.kind)
    }

    @Test fun reconnecting_within_two_seconds_of_the_stopped_looking_message_cancels_it_and_a_later_loss_is_announced_again() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.frame(12)                                                       // cold meat in: a cook in progress
        val sc = service(r)
        r.wait(11 * 60)                                                   // nothing heard: the app gives up with one message
        assertFalse(r.state.active); assertTrue(r.state.stoppedLooking)
        assertTrue(shown(Notifications.STOPPED_ID))
        r.controller.connect("AA"); runCurrent()                          // back within the 2 s the notice lasts
        sc.startCommand(0, 2)
        assertFalse("the old message is out of date", shown(Notifications.STOPPED_ID))
        r.frame(13)
        r.wait(11 * 60)
        assertTrue(r.state.stoppedLooking)
        assertTrue("the second loss is announced too", shown(Notifications.STOPPED_ID))
    }

    @Test fun a_base_gone_just_after_the_start_gives_one_message_that_connecting_again_cancels() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        r.frame(20)                                                       // just in: nothing has risen yet
        val sc = service(r)
        r.wait(61)
        assertFalse(r.state.active)
        assertFalse("the ongoing notification goes", shown(Notifications.STATUS_ID))
        val n = nm.activeNotifications.single { it.id == Notifications.STOPPED_ID }.notification
        assertEquals(app.getString(R.string.notification_gone_title), n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString())
        assertEquals(app.getString(R.string.notification_gone), n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString())
        r.controller.connect("AA"); runCurrent()
        sc.startCommand(0, 2)
        assertFalse(shown(Notifications.STOPPED_ID))
    }
}
