package io.github.coffee0297.openmeatprobe

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.coffee0297.openmeatprobe.data.AppDatabase
import io.github.coffee0297.openmeatprobe.data.CookEntity
import io.github.coffee0297.openmeatprobe.data.NoteEntity
import io.github.coffee0297.openmeatprobe.data.ReadingEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real SQL of `CookDao.joinCook`, on an in-memory Room database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ServiceTestApp::class)
class CookDaoJoinTest {
    @Test fun joining_moves_readings_of_both_probes_and_notes_shifted_deletes_the_temporary_cook_and_reopens_the_old_one() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Application>(), AppDatabase::class.java).allowMainThreadQueries().build()
        val dao = db.cooks()
        val old = dao.insertCook(CookEntity(startMs = 0, ended = true))
        val temp = dao.insertCook(CookEntity(startMs = 3_600_000))
        dao.insertReadings(listOf(ReadingEntity(cookId = old, t = 0.0, c = 10.0), ReadingEntity(cookId = old, t = 30.0, c = 20.0)))
        dao.insertReadings(listOf(
            ReadingEntity(cookId = temp, t = 0.0, c = 8.0), ReadingEntity(cookId = temp, t = 15.0, c = 9.0),
            ReadingEntity(cookId = temp, t = 0.0, c = 50.0, probe = 2),
        ))
        dao.insertNote(NoteEntity(cookId = temp, t = 5.0, text = "Turned"))

        dao.joinCook(CookEntity(id = old, startMs = 0, phase = "RESTING", pullT = 3600.0, pullC = 9.0), temp, 3600.0)

        assertEquals(listOf(10.0, 20.0, 8.0, 9.0), dao.readings(old).map { it.c })
        assertEquals(listOf(0.0, 30.0, 3600.0, 3615.0), dao.readings(old).map { it.t })
        assertEquals(listOf(3600.0), dao.readings2(old).map { it.t })
        assertEquals(listOf(3605.0), dao.notes(old).map { it.t })
        assertNull(dao.cook(temp))
        assertFalse(dao.cook(old)!!.ended)
        assertEquals("RESTING", dao.cook(old)!!.phase)
        assertEquals(old, dao.openCook()!!.id)
        db.close()
    }
}
