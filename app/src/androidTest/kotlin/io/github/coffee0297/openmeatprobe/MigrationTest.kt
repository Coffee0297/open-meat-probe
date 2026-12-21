package io.github.coffee0297.openmeatprobe

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.coffee0297.openmeatprobe.data.AppDatabase
import io.github.coffee0297.openmeatprobe.data.MIGRATION_1_2
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Database version 1 (calibration only) to 2 (cooks, readings, notes), against the exported schemas. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val name = "migration-test.db"

    @get:Rule val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java, emptyList(), FrameworkSQLiteOpenHelperFactory(),
    )

    @Test fun migrate_1_to_2_keeps_calibration_and_adds_the_cook_tables() {
        helper.createDatabase(name, 1).apply {
            execSQL("INSERT INTO calibration (shape, factor) VALUES ('rund', 1.25)")
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 2, true, MIGRATION_1_2)
        db.query("SELECT shape, factor FROM calibration").use { c ->
            assertEquals(1, c.count); c.moveToFirst()
            assertEquals("rund", c.getString(0)); assertEquals(1.25, c.getDouble(1), 0.0)
        }
        db.execSQL("INSERT INTO cook (startMs, simulated, title, shape, phase, ended) VALUES (1, 0, '', 'ROUND', 'COOKING', 0)")
        db.execSQL("INSERT INTO reading (cookId, t, c, probe) VALUES (1, 0.0, 20.0, 1)")
        db.execSQL("INSERT INTO note (cookId, t, text) VALUES (1, 5.0, 'Turned')")
        db.query("SELECT COUNT(*) FROM reading").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        db.close()
    }

    @Test fun the_app_opens_a_version_1_database_with_the_real_migration() {
        helper.createDatabase(name, 1).apply { execSQL("INSERT INTO calibration (shape, factor) VALUES ('flad', 0.9)"); close() }
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val room = androidx.room.Room.databaseBuilder(ctx, AppDatabase::class.java, name).addMigrations(MIGRATION_1_2).build()
        try {
            val all = kotlinx.coroutines.runBlocking { room.calibrations().all() }
            assertEquals(listOf("flad"), all.map { it.shape })
            assertEquals(0, kotlinx.coroutines.runBlocking { room.cooks().openCook() }?.let { 1 } ?: 0)
        } finally { room.close(); ctx.deleteDatabase(name) }
    }
}
