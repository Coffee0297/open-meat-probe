package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.core.AlertKind
import io.github.coffee0297.openmeatprobe.core.AlertSettings
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.core.Shape
import io.github.coffee0297.openmeatprobe.core.Units
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.cook.LinkFactory
import io.github.coffee0297.openmeatprobe.data.CalibrationDao
import io.github.coffee0297.openmeatprobe.data.CalibrationEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeCalibrationDao(vararg initial: CalibrationEntity) : CalibrationDao {
    val rows = LinkedHashMap<String, Double>().apply { initial.forEach { put(it.shape, it.factor) } }
    var writes = 0
    override suspend fun all() = rows.map { CalibrationEntity(it.key, it.value) }
    override suspend fun upsert(entity: CalibrationEntity) { rows[entity.shape] = entity.factor; writes++ }
}

@OptIn(ExperimentalCoroutinesApi::class)
class CookFlowControllerTest {
    private class Rig(val scope: TestScope, val dao: FakeCalibrationDao = FakeCalibrationDao()) {
        val fake = FakeLink { scope.currentTime }
        val controller = CookController(
            scope = scope.backgroundScope,
            store = MemoryStore(),
            factory = object : LinkFactory {
                override fun gatt(): ThermometerLink = fake
                override fun simulated(): ThermometerLink = fake
            },
            holdFirstFrame = false, wallClock = Clock { scope.currentTime },
            calibrations = dao,
        )
        val state get() = controller.state.value
    }

    private suspend fun TestScope.connected(dao: FakeCalibrationDao = FakeCalibrationDao()): Rig {
        val r = Rig(this, dao)
        r.controller.connect("AA"); runCurrent()
        return r
    }

    /** Pulls at 49 and rests with a rise of 3 degrees until the rest is detected as peaked. */
    private suspend fun TestScope.restUntilDone(r: Rig) {
        r.fake.emit(probeFrame(49)); runCurrent()
        r.controller.markPulled(); runCurrent()
        assertEquals(Phase.RESTING, r.state.cook.phase)
        val temps = listOf(50, 51, 52, 52) + List(24) { 52 } + listOf(51)
        for (c in temps) {
            advanceTimeBy(30_000)
            r.fake.emit(probeFrame(c)); runCurrent()
            if (r.state.cook.phase == Phase.DONE) return
        }
        error("rest never finished")
    }

    @Test fun calibration_is_stored_when_the_rest_finishes_and_restored_on_undo() = runTest {
        val dao = FakeCalibrationDao()
        val r = connected(dao)
        restUntilDone(r)
        val change = r.state.cook.calibration!!
        assertEquals(Shape.ROUND, change.shape)
        assertEquals(1.0, change.previous, 0.0)
        assertNotEquals(1.0, change.updated, 1e-9)
        assertEquals(change.updated, dao.rows["rund"]!!, 0.0)
        assertEquals(change.updated, r.state.plan.calib!!, 0.0)
        assertEquals(1, dao.writes)

        r.controller.undoPull(); runCurrent()
        assertEquals(Phase.COOKING, r.state.cook.phase)
        assertEquals(1.0, dao.rows["rund"]!!, 0.0)
        assertEquals(1.0, r.state.plan.calib!!, 0.0)
        assertNull(r.state.cook.calibration)
    }

    @Test fun undo_after_a_second_cook_restores_the_first_cooks_factor() = runTest {
        val dao = FakeCalibrationDao(CalibrationEntity("rund", 1.2))
        val r = connected(dao)
        r.controller.loadCalibrations(); runCurrent()
        restUntilDone(r)
        val change = r.state.cook.calibration!!
        assertEquals(1.2, change.previous, 1e-12)
        r.controller.undoPull(); runCurrent()
        assertEquals(1.2, dao.rows["rund"]!!, 1e-12)
    }

    @Test fun stored_factors_are_loaded_and_follow_the_shape() = runTest {
        val dao = FakeCalibrationDao(CalibrationEntity("rund", 1.3), CalibrationEntity("flad", 0.8))
        val r = Rig(this, dao)
        r.controller.loadCalibrations(); runCurrent()
        assertEquals(1.3, r.state.plan.calib!!, 0.0)
        r.controller.setPlan(r.state.plan.copy(shape = Shape.FLAT, thicknessCm = 3.0)); runCurrent()
        assertEquals(0.8, r.state.plan.calib!!, 0.0)
        r.controller.setPlan(r.state.plan.copy(shape = Shape.OBLONG)); runCurrent()
        assertNull(r.state.plan.calib)
        // a calibration passed in by the caller is ignored: the store is the source
        r.controller.setPlan(r.state.plan.copy(shape = Shape.ROUND, calib = 9.0)); runCurrent()
        assertEquals(1.3, r.state.plan.calib!!, 0.0)
    }

    @Test fun editing_the_plan_updates_the_pull_temperature_live() = runTest {
        val r = connected()
        r.fake.emit(probeFrame(20)); runCurrent()
        val before = r.state.cook.plan.pullC!!
        r.controller.setPlan(r.state.plan.copy(ovenC = 250.0)); runCurrent()
        assertTrue(r.state.cook.plan.pullC!! < before)
        r.controller.setPlan(r.state.plan.copy(goalC = 60.0)); runCurrent()
        assertTrue(r.state.cook.plan.pullC!! > before - 1)
    }

    @Test fun alert_switches_decide_whether_the_pull_alarm_is_raised() = runTest {
        val r = connected()
        val pull = Units.jsRound(r.state.cook.plan.pullC!!).toInt()
        r.controller.setAlerts(AlertSettings(AlertKind.entries.toSet() - AlertKind.PULL))
        r.fake.emit(probeFrame(pull)); runCurrent()
        assertNull(r.state.alarm)
        r.controller.setAlerts(AlertSettings.ALL)
        r.controller.setPlan(r.state.plan.copy(goalC = r.state.plan.goalC!! + 0.1)); runCurrent()
        // the pull alarm already counted as fired while it was switched off (re-arms below pull - 1)
        assertNull(r.state.alarm)
        r.fake.emit(probeFrame(pull - 3)); runCurrent()
        r.fake.emit(probeFrame(pull)); runCurrent()
        assertEquals(AlertKind.PULL, r.state.alarm!!.kind)
    }

    @Test fun minus_and_plus_are_debounced_700ms_and_sent_once() = runTest {
        val r = connected()
        r.fake.emit(probeFrame(20, target = 75)); runCurrent()
        r.controller.nudgeSetpoint(-1)
        advanceTimeBy(300); r.controller.nudgeSetpoint(-1)
        advanceTimeBy(300); r.controller.nudgeSetpoint(-1)
        assertEquals(72, r.state.draftTargetC)
        advanceTimeBy(699)
        assertTrue(r.fake.writesOfType(0x01).isEmpty())
        advanceTimeBy(2); runCurrent()
        val w = r.fake.writesOfType(0x01).single()
        assertEquals(72 + 50, w[7].toInt() and 0xff)
        assertNull(r.state.draftTargetC)
        assertEquals(72, r.state.cook.pendingSetpoint!!.value)
    }

    @Test fun nudge_is_clamped_and_needs_a_probe() = runTest {
        val r = connected()
        r.controller.nudgeSetpoint(1)
        assertNull(r.state.draftTargetC)
        r.fake.emit(probeFrame(20, target = 120)); runCurrent()
        r.controller.nudgeSetpoint(5)
        assertEquals(120, r.state.draftTargetC)
    }

    @Test fun use_pull_sends_the_rounded_pull_temperature() = runTest {
        val r = connected()
        r.fake.emit(probeFrame(20, target = 75)); runCurrent()
        val want = Units.jsRound(r.state.cook.plan.pullC!!).toInt()
        r.controller.usePullAsSetpoint(); runCurrent()
        assertEquals(want + 50, r.fake.writesOfType(0x01).single()[7].toInt() and 0xff)
    }

    @Test fun auto_send_writes_at_once_and_at_most_every_5_seconds() = runTest {
        val r = connected()
        r.fake.emit(probeFrame(20, target = 75)); runCurrent()
        assertTrue(r.fake.writesOfType(0x01).isEmpty())
        r.controller.setPlan(r.state.plan.copy(autoSend = true)); runCurrent()
        assertEquals(1, r.fake.writesOfType(0x01).size)
        advanceTimeBy(1_000); r.fake.emit(probeFrame(20, target = 75)); runCurrent()
        advanceTimeBy(1_000); r.fake.emit(probeFrame(21, target = 75)); runCurrent()
        assertEquals(1, r.fake.writesOfType(0x01).size)
        advanceTimeBy(3_500); r.fake.emit(probeFrame(21, target = 75)); runCurrent()
        assertEquals(2, r.fake.writesOfType(0x01).size)
        val want = Units.jsRound(r.state.cook.plan.pullC!!).toInt()
        r.fake.emit(probeFrame(21, target = want)); runCurrent()
        advanceTimeBy(10_000); r.fake.emit(probeFrame(21, target = want)); runCurrent()
        assertEquals(2, r.fake.writesOfType(0x01).size)
    }

    @Test fun silence_failure_is_reported_when_the_base_keeps_its_alarm() = runTest {
        val r = connected()
        r.fake.emit(baseFrame(alarm = true)); runCurrent()
        r.controller.silenceBase(); runCurrent()
        assertFalse(r.state.silenceFailed)
        advanceTimeBy(3_000); runCurrent()
        assertEquals(6, r.fake.writesOfType(0x0f).size)
        assertTrue(r.state.silenceFailed)
        r.fake.emit(baseFrame(alarm = false)); runCurrent()
        assertFalse(r.state.silenceFailed)
    }

    @Test fun silence_success_does_not_set_the_failure() = runTest {
        val r = connected()
        r.fake.emit(baseFrame(alarm = true)); runCurrent()
        r.controller.silenceBase(); runCurrent()
        advanceTimeBy(100); r.fake.emit(baseFrame(alarm = false)); runCurrent()
        advanceTimeBy(3_000)
        assertFalse(r.state.silenceFailed)
        assertNotNull(r.state.cook.base)
    }
}
