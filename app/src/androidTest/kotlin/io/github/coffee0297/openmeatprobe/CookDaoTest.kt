package io.github.coffee0297.openmeatprobe

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.coffee0297.openmeatprobe.data.AppDatabase
import io.github.coffee0297.openmeatprobe.data.CookDao
import io.github.coffee0297.openmeatprobe.data.CookEntity
import io.github.coffee0297.openmeatprobe.data.NoteEntity
import io.github.coffee0297.openmeatprobe.data.CustomAlertEntity
import io.github.coffee0297.openmeatprobe.data.ReadingEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The cook tables against a real (in-memory) Room database. */
@RunWith(AndroidJUnit4::class)
class CookDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: CookDao

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
        dao = db.cooks()
    }

    @After fun close() { db.close() }

    @Test fun readings_come_back_in_time_order_and_the_same_second_is_replaced() = runBlocking {
        val id = dao.insertCook(CookEntity(startMs = 1000))
        dao.insertReadings(listOf(ReadingEntity(cookId = id, t = 30.0, c = 22.0), ReadingEntity(cookId = id, t = 15.0, c = 21.0)))
        dao.insertReadings(listOf(ReadingEntity(cookId = id, t = 30.0, c = 23.0)))
        assertEquals(listOf(15.0 to 21.0, 30.0 to 23.0), dao.readings(id).map { it.t to it.c })
    }

    @Test fun probe_2_readings_are_kept_apart_and_do_not_replace_probe_1_at_the_same_second() = runBlocking {
        val id = dao.insertCook(CookEntity(startMs = 1000, category = "POULTRY"))
        dao.insertReadings(listOf(ReadingEntity(cookId = id, t = 0.0, c = 20.0), ReadingEntity(cookId = id, t = 0.0, c = 18.0, probe = 2)))
        assertEquals(listOf(20.0), dao.readings(id).map { it.c })
        assertEquals(listOf(18.0), dao.readings2(id).map { it.c })
        assertEquals("POULTRY", dao.cook(id)!!.category)
        // the history row only counts probe 1
        dao.insertReadings(listOf(ReadingEntity(cookId = id, t = 60.0, c = 90.0, probe = 2)))
        val row = dao.summaries().first().single()
        assertEquals(1, row.readings); assertEquals(20.0, row.maxC!!, 0.0)
    }

    @Test fun custom_alerts_can_be_saved_edited_and_deleted() = runBlocking {
        val c = db.customAlerts()
        val id = c.upsert(CustomAlertEntity(kind = "RISES_TO", value = 60.0, repeat = false, label = "Glaze"))
        c.upsert(CustomAlertEntity(id = id, kind = "FALLS_TO", value = 50.0, repeat = true, label = "Cool"))
        assertEquals(listOf("FALLS_TO"), c.all().map { it.kind })
        c.delete(id)
        assertEquals(0, c.all().size)
    }

    @Test fun deleting_a_cook_deletes_its_readings_and_notes() = runBlocking {
        val id = dao.insertCook(CookEntity(startMs = 1000))
        dao.insertReadings(listOf(ReadingEntity(cookId = id, t = 0.0, c = 20.0)))
        dao.insertNote(NoteEntity(cookId = id, t = 5.0, text = "Turned", photoPath = "/p.jpg"))
        assertEquals(1, dao.notesWithPhotos(id).size)
        dao.deleteCook(id)
        assertNull(dao.cook(id)); assertEquals(0, dao.readings(id).size); assertEquals(0, dao.notes(id).size)
    }

    @Test fun notes_are_ordered_by_time() = runBlocking {
        val id = dao.insertCook(CookEntity(startMs = 1000))
        dao.insertNote(NoteEntity(cookId = id, t = 90.0, text = "b"))
        dao.insertNote(NoteEntity(cookId = id, t = 10.0, text = "a"))
        assertEquals(listOf("a", "b"), dao.notes(id).map { it.text })
        assertEquals(listOf("a", "b"), dao.notesFlow(id).first().map { it.text })
    }

    @Test fun history_lists_real_cooks_with_readings_newest_first() = runBlocking {
        val old = dao.insertCook(CookEntity(startMs = 1000, goalC = 55.0))
        val new = dao.insertCook(CookEntity(startMs = 9000, peakC = 58.0))
        val empty = dao.insertCook(CookEntity(startMs = 99999))
        val sim = dao.insertCook(CookEntity(startMs = 5000, simulated = true))
        for (id in listOf(old, new, sim)) dao.insertReadings(listOf(ReadingEntity(cookId = id, t = 0.0, c = 20.0), ReadingEntity(cookId = id, t = 60.0, c = 40.0 + id)))
        val rows = dao.summaries().first()
        assertEquals(listOf(new, old), rows.map { it.cook.id })
        assertEquals(2, rows[0].readings); assertEquals(60.0, rows[0].lastT!!, 0.0); assertEquals(40.0 + new, rows[0].maxC!!, 0.0)
        assert(empty !in rows.map { it.cook.id })
    }

    @Test fun open_cook_is_the_latest_unended_real_one() = runBlocking {
        dao.insertCook(CookEntity(startMs = 1000, ended = true))
        dao.insertCook(CookEntity(startMs = 9000, simulated = true))
        val open = dao.insertCook(CookEntity(startMs = 5000))
        assertEquals(open, dao.openCook()!!.id)
        dao.endOpenCooks()
        assertNull(dao.openCook())
        assertNotNull(dao.cook(open))
    }
}
