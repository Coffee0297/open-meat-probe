package io.github.coffee0297.openmeatprobe

import io.github.coffee0297.openmeatprobe.ble.ThermometerLink
import io.github.coffee0297.openmeatprobe.core.Phase
import io.github.coffee0297.openmeatprobe.cook.Clock
import io.github.coffee0297.openmeatprobe.cook.CookController
import io.github.coffee0297.openmeatprobe.cook.LinkFactory
import io.github.coffee0297.openmeatprobe.data.CookEntity
import io.github.coffee0297.openmeatprobe.data.ReadingEntity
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

@OptIn(ExperimentalCoroutinesApi::class)
class CookPersistenceTest {
    private class Rig(val scope: TestScope, val dao: FakeCookDao = FakeCookDao(), simulated: Boolean = false, clockOffset: Long = 0) {
        val link = FakeLink(Clock { scope.currentTime + clockOffset })
        val controller = CookController(
            scope = scope.backgroundScope, store = MemoryStore(),
            factory = object : LinkFactory {
                override fun gatt(): ThermometerLink = link
                override fun simulated(): ThermometerLink = SimLink(link, true)
            },
            holdFirstFrame = false, wallClock = Clock { scope.currentTime + clockOffset }, cooks = dao,
        )
    }

    /** A FakeLink that reports itself as simulated. */
    private class SimLink(private val l: FakeLink, override val simulated: Boolean) : ThermometerLink by l

    private suspend fun TestScope.feed(r: Rig, temps: List<Int>) {
        for (t in temps) { r.link.emit(probeFrame(t)); advanceTimeBy(16_000); runCurrent() }
    }

    @Test fun real_cook_writes_every_reading_and_the_cook_row() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        feed(r, listOf(20, 21, 22, 23))
        assertEquals(1, r.dao.cooks.size)
        assertEquals(listOf(20.0, 21.0, 22.0, 23.0), r.dao.readings.sortedBy { it.t }.map { it.c })
        assertEquals("COOKING", r.dao.cooks.values.single().phase)
        assertFalse(r.dao.cooks.values.single().simulated)
    }

    @Test fun pull_and_result_update_the_row() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        feed(r, listOf(40, 45, 49))
        r.controller.markPulled(); runCurrent()
        val row = r.dao.cooks.values.single()
        assertEquals("RESTING", row.phase)
        assertEquals(49.0, row.pullC!!, 0.0)
    }

    @Test fun simulated_cook_is_not_stored() = runTest {
        val r = Rig(this)
        r.controller.startSimulated(); runCurrent()
        feed(r, listOf(20, 21, 22))
        assertTrue(r.controller.state.value.cook.samples.isNotEmpty())
        assertTrue(r.dao.cooks.isEmpty()); assertTrue(r.dao.readings.isEmpty())
        assertTrue(r.controller.addNote("sim note"))
        assertTrue(r.dao.notes.isEmpty())
        assertEquals(1, r.controller.state.value.notes.size)
        assertEquals(20 + 0, r.controller.csvCook()!!.samples.first().c.toInt())
    }

    @Test fun note_is_stored_with_its_time_and_photo() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        assertFalse("no reading yet", r.controller.addNote("too early"))
        feed(r, listOf(20, 21, 22))
        assertTrue(r.controller.addNote("Wrapped in foil", "/files/photos/a.jpg")); runCurrent()
        val n = r.dao.notes.single()
        assertEquals("Wrapped in foil", n.text); assertEquals("/files/photos/a.jpg", n.photoPath)
        assertEquals(r.dao.cooks.keys.single(), n.cookId)
        assertTrue(n.t >= r.dao.readings.maxOf { it.t })
    }

    @Test fun new_cook_ends_the_stored_cook_and_starts_another() = runTest {
        val r = Rig(this)
        r.controller.connect("AA"); runCurrent()
        feed(r, listOf(20, 21))
        r.controller.newCook(); runCurrent()
        assertTrue(r.dao.cooks.values.single().ended)
        feed(r, listOf(30, 31))
        assertEquals(2, r.dao.cooks.size)
        assertEquals(1, r.dao.cooks.values.count { !it.ended })
    }

    @Test fun recent_unfinished_cook_is_resumed() = runTest {
        val dao = FakeCookDao()
        val id = dao.insertCook(CookEntity(startMs = 1_000_000, ovenC = 180.0, goalC = 55.0))
        dao.insertReadings((0..10).map { ReadingEntity(cookId = id, t = it * 15.0, c = 20.0 + it) })
        dao.insertNote(io.github.coffee0297.openmeatprobe.data.NoteEntity(cookId = id, t = 60.0, text = "Turned"))
        // last reading at 1_000_000 + 150_000 ms; now = 2 hours later
        val r = Rig(this, dao, clockOffset = 1_150_000 + 2 * 3600_000L)
        assertTrue(r.controller.resume())
        val s = r.controller.state.value
        assertEquals(11, s.cook.samples.size)
        assertEquals(Phase.COOKING, s.cook.phase)
        assertEquals("Turned", s.notes.single().text)
        // carrying on appends to the same cook
        r.controller.connect("AA"); runCurrent()
        r.link.emit(probeFrame(35)); runCurrent()   // the cook is 2 hours old: a new cook runs until the user answers
        r.controller.continueCook(); runCurrent()
        assertEquals(1, dao.cooks.size)
        assertEquals(12, dao.readings(id).size)
    }

    @Test fun a_cook_older_than_eight_hours_is_not_resumed() = runTest {
        val dao = FakeCookDao()
        val id = dao.insertCook(CookEntity(startMs = 0))
        dao.insertReadings(listOf(ReadingEntity(cookId = id, t = 0.0, c = 20.0), ReadingEntity(cookId = id, t = 60.0, c = 22.0)))
        val r = Rig(this, dao, clockOffset = 60_000 + 8 * 3600_000L)
        assertFalse(r.controller.resume())
        assertTrue(r.controller.state.value.cook.samples.isEmpty())
        val r2 = Rig(this, dao, clockOffset = 60_000 + 8 * 3600_000L - 1)
        assertTrue(r2.controller.resume())
    }

    @Test fun an_ended_cook_is_not_resumed() = runTest {
        val dao = FakeCookDao()
        val id = dao.insertCook(CookEntity(startMs = 0, ended = true))
        dao.insertReadings(listOf(ReadingEntity(cookId = id, t = 0.0, c = 20.0)))
        assertFalse(Rig(this, dao, clockOffset = 1000).controller.resume())
        assertNull(dao.openCook())
    }
}
