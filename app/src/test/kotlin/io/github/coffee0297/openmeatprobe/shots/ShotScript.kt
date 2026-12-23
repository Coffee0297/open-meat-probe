package io.github.coffee0297.openmeatprobe.shots

import io.github.coffee0297.openmeatprobe.FakeLink
import io.github.coffee0297.openmeatprobe.MemoryStore
import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.baseFrame
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.cook.ControllerState
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.cook.LinkFactory
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.CookPlan
import io.github.coffee0297.openmeatprobe.core.LinkState
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.RestMethod
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.probe2Frame
import io.github.coffee0297.openmeatprobe.probeFrame
import io.github.coffee0297.openmeatprobe.versionFrame
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.math.exp

/** A controller that has been driven through a scripted cook, and the state it ended in. */
class Scripted(val controller: CookController, val state: ControllerState)

/** The plan most scenes cook: a 1.8 kg round roast at 160 C, finished temperature 54 C. */
val ROAST_PLAN = CookPlan(ovenC = 160.0, goalC = 54.0, shape = Shape.ROUND, weightKg = 1.8, rest = RestMethod.FOIL, foodId = "beef_roast")

/**
 * Drives the real [CookController] with the test [FakeLink] and a virtual clock, the way the controller tests do,
 * so every live scene is a state the app itself computed (estimate, alerts, staleness), not a hand-built one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Driver(private val scope: TestScope, plan: CookPlan) {
    val link = FakeLink { scope.currentTime }
    val controller = CookController(
        scope = scope.backgroundScope,
        store = MemoryStore(),
        factory = object : LinkFactory {
            override fun gatt(): ThermometerLink = link
            override fun simulated(): ThermometerLink = link
        },
        wallClock = Clock { scope.currentTime },
        plan = plan,
    )
    var alarmC = 50
    var sound = true
    val state: ControllerState get() = controller.state.value
    private var cookStartMs = 0L

    /** Probe temperature after [tS] seconds in the oven: from 8 C towards 55 C, 54 C after about 1 h 50 min. */
    fun curve(tS: Double): Int = (8 + 47 * (1 - exp(-tS / 3300.0))).toInt()
    val elapsedS: Double get() = (scope.currentTime - cookStartMs) / 1000.0

    suspend fun connect() {
        controller.connect("C4:0F:AA:10:77:21"); scope.runCurrent()
        link.emit(versionFrame()); link.emit(baseFrame(probes = 1, sound = sound)); scope.runCurrent()
    }

    suspend fun wait(sec: Int) { scope.advanceTimeBy(sec * 1000L); scope.runCurrent() }
    suspend fun frame(temp: Int, status: Int = 4) { link.emit(probeFrame(temp, alarmC, status)); scope.runCurrent() }
    suspend fun base(timerSec: Int = 300, probes: Int = 1) { link.emit(baseFrame(timerSec = timerSec, probes = probes, sound = sound)); scope.runCurrent() }

    /** Connects and plays a reading every 30 s along [curve] until [stop] holds (or [maxS] seconds pass). */
    suspend fun cook(maxS: Int = 8000, status: Int = 4, stop: (ControllerState) -> Boolean) {
        if (state.link == LinkState.DISCONNECTED) { connect(); cookStartMs = scope.currentTime }
        var n = 0
        while (!stop(state)) {
            check(n * 30 < maxS) { "cook script did not reach its goal in $maxS s; last state alarm=${state.alarm?.kind} eta=${state.cook.prediction.state} t=${state.cook.probe?.tempC}" }
            wait(30); frame(curve(elapsedS), status)
            if (n % 2 == 0) base()
            n++
        }
    }

    suspend fun cookFor(minutes: Int, status: Int = 4) { val end = minutes * 60; cook(stop = { elapsedS >= end }, status = status) }

    suspend fun cookToAlarm(kind: AlertKind) = cook { it.alarm?.kind == kind }

    /** After the pull alarm: the meat is out, the temperature carries over a few degrees, then falls. */
    suspend fun rest(minutes: Int) {
        val from = state.cook.probe!!.tempC
        controller.markPulled(); scope.runCurrent()
        for (i in 1..minutes * 2) { wait(30); frame(from + minOf(i, 4)); if (i % 2 == 0) base() }
    }

    suspend fun restUntilDone() {
        val from = state.cook.probe!!.tempC
        val temps = listOf(1, 2, 3, 3) + List(24) { 3 } + listOf(2)
        for (d in temps) { wait(30); frame(from + d); if (state.cook.phase == Phase.DONE) return }
        check(state.cook.phase == Phase.DONE) { "rest never finished" }
    }
}

/** Runs [body] against a fresh [Driver] and returns the controller with its final state. */
@OptIn(ExperimentalCoroutinesApi::class)
fun script(plan: CookPlan = ROAST_PLAN, body: suspend Driver.() -> Unit = {}): Scripted {
    var out: Scripted? = null
    runTest {
        val d = Driver(this, plan)
        d.body()
        out = Scripted(d.controller, d.state)
    }
    return out!!
}

/** Re-exported so the scene table reads naturally. */
fun probe2(temp: Int, target: Int = 60, status: Int = 4) = probe2Frame(temp, target, status)
