package io.github.coffee0297.openmeatprobe

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.core.Frames
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.data.DataStoreDeviceStore
import io.github.coffee0297.openmeatprobe.service.CookService
import io.github.coffee0297.openmeatprobe.service.Notifications
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** A thermometer that is driven by the test: its link state, its clock and the frames it "sends". */
class ScriptedLink : ThermometerLink {
    @Volatile var now = System.currentTimeMillis()
    val linkState = MutableStateFlow(LinkState.DISCONNECTED)
    private val frames = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    override val state: StateFlow<LinkState> = linkState
    override val incoming: SharedFlow<ByteArray> = frames
    override val clock = Clock { now }
    override val simulated = false
    override suspend fun write(frame: ByteArray) = true
    override fun connect(address: String?) { linkState.value = LinkState.CONNECTED }
    override fun disconnect() { linkState.value = LinkState.DISCONNECTED }

    fun probe(tempC: Int) {
        val f = Frames.withChecksum(byteArrayOf(
            0xcc.toByte(), 0xdd.toByte(), 0x0a, 1, (tempC + 50).toByte(), 0x8b.toByte(), 0, (75 + 50).toByte(), 4,
        ))
        frames.tryEmit(f)
    }
}

/**
 * The notification rules of the foreground service, on a real device or emulator with Bluetooth and notification permission
 * granted and a scripted thermometer instead of Bluetooth. The swipe-away is not a real swipe: the test calls
 * `onTaskRemoved` on the running service, which is what the system calls.
 */
@RunWith(AndroidJUnit4::class)
class CookServiceNotificationTest {
    @get:Rule(order = 0) val language = LanguageRule(AppLanguage.ENGLISH)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val target: Context get() = instrumentation.targetContext
    private val container get() = target.container
    private val nm get() = target.getSystemService(NotificationManager::class.java)
    private val en: Context get() = LanguageStore.wrap(target)
    private lateinit var link: ScriptedLink

    @Before fun setUp() {
        val perms = buildList {
            if (android.os.Build.VERSION.SDK_INT >= 31) { add("android.permission.BLUETOOTH_SCAN"); add("android.permission.BLUETOOTH_CONNECT") }
            else add("android.permission.ACCESS_FINE_LOCATION")
            if (android.os.Build.VERSION.SDK_INT >= 33) add("android.permission.POST_NOTIFICATIONS")
        }
        for (p in perms) instrumentation.uiAutomation.grantRuntimePermission(target.packageName, p)
        link = ScriptedLink()
        container.linkOverride = { link }
        nm.cancelAll()
    }

    @After fun tearDown() {
        instrumentation.runOnMainSync { container.controller.disconnect() }
        waitFor("service stops") { CookService.instance == null }
        container.linkOverride = null
        runBlocking { DataStoreDeviceStore(target).setLastDevice(null) }
        nm.cancelAll()
    }

    private fun describeState(): String = container.controller.state.value.let {
        "active=${it.active} link=${it.link} stale=${it.stale} live=${it.live} alarm=${it.alarm?.kind} phase=${it.cook.phase} " +
            "samples=${it.cook.samples.size} stopped=${it.stoppedLooking} heard=${it.lastHeardMs} now=${it.nowMs} status=${status()?.let { n -> title(n) }}"
    }

    private fun waitFor(what: String, timeoutMs: Long = 20_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!cond()) {
            if (System.currentTimeMillis() > end) throw AssertionError("timed out waiting for: $what; ${describeState()}")
            Thread.sleep(100)
        }
    }

    private fun status(): Notification? = nm.activeNotifications.firstOrNull { it.id == Notifications.STATUS_ID }?.notification
    private fun title(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    private fun text(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()

    /** Connects the scripted thermometer through the app and feeds a cook that is rising (so it counts as in progress). */
    private fun connectAndCook() {
        instrumentation.runOnMainSync { container.connect("AA:BB:CC:DD:EE:FF") }
        waitFor("status notification") { status() != null }
        // Each frame is handled before the scripted clock moves on, so it gets its own time (the first one is held until the
        // second confirms it, see ProbeGate). Emitting all four at once would stamp them with the same time and make one reading.
        for (t in listOf(20, 22, 25, 30)) {
            link.now += 20_000; link.probe(t)
            if (t != 20) waitFor("probe $t handled") { container.controller.state.value.cook.probe?.tempC == t }
        }
        waitFor("live title") { status()?.let { title(it) } == en.getString(R.string.notification_title, "30°C") }
    }

    @Test fun notification_is_present_while_active_and_is_ongoing_with_a_disconnect_action() {
        connectAndCook()
        val n = status()!!
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(listOf(en.getString(R.string.notification_disconnect)), n.actions.map { it.title.toString() })
        assertTrue(container.controller.state.value.active)
    }

    @Test fun disconnect_action_removes_the_notification_and_ends_the_session() {
        connectAndCook()
        val disconnect = status()!!.actions.single { it.title.toString() == en.getString(R.string.notification_disconnect) }
        disconnect.actionIntent.send()
        waitFor("notification gone") { status() == null }
        waitFor("service stopped") { CookService.instance == null }
        assertFalse(container.controller.state.value.active)
        assertNull(nm.activeNotifications.firstOrNull { it.id == Notifications.STATUS_ID })
    }

    @Test fun task_removal_with_a_link_that_is_not_connected_removes_the_notification() {
        connectAndCook()
        link.linkState.value = LinkState.RECONNECTING
        waitFor("lost title") { status()?.let { title(it) } == en.getString(R.string.notification_lost_title) }
        instrumentation.runOnMainSync { CookService.instance!!.onTaskRemoved(null) }
        waitFor("notification gone") { status() == null }
        waitFor("service stopped") { CookService.instance == null }
        assertFalse(container.controller.state.value.active)
    }

    @Test fun task_removal_with_a_fresh_connected_link_keeps_monitoring() {
        connectAndCook()
        instrumentation.runOnMainSync { CookService.instance!!.onTaskRemoved(null) }
        Thread.sleep(1500)
        assertNotNull(status())
        assertNotNull(CookService.instance)
        assertTrue(container.controller.state.value.active)
    }

    @Test fun stale_reading_says_connection_lost_instead_of_the_temperature() {
        connectAndCook()
        link.now += 100_000 // more than 90 s without a frame; the controller's 1 s tick notices
        waitFor("lost title") { status()?.let { title(it) } == en.getString(R.string.notification_lost_title) }
        val n = status()!!
        assertNotNull(text(n))
        assertTrue(text(n)!!, text(n)!!.startsWith("Last reading 30°C at "))
        assertFalse(title(n)!!.contains("30°"))
        // a new frame brings the live text back
        link.probe(31)
        waitFor("live again") { status()?.let { title(it) } == en.getString(R.string.notification_title, "31°C") }
    }
}
