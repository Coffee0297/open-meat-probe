package io.github.coffee0297.openmeatprobe

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.coffee0297.openmeatprobe.data.AppDatabase
import io.github.coffee0297.openmeatprobe.data.MIGRATION_1_2
import io.github.coffee0297.openmeatprobe.data.MIGRATION_2_3
import io.github.coffee0297.openmeatprobe.data.MIGRATION_3_4
import io.github.coffee0297.openmeatprobe.data.MIGRATION_4_5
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
        val room = androidx.room.Room.databaseBuilder(ctx, AppDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            val all = kotlinx.coroutines.runBlocking { room.calibrations().all() }
            assertEquals(listOf("flad"), all.map { it.shape })
            assertEquals(0, kotlinx.coroutines.runBlocking { room.cooks().openCook() }?.let { 1 } ?: 0)
        } finally { room.close(); ctx.deleteDatabase(name) }
    }

    @Test fun migrate_2_to_3_keeps_cooks_and_readings_and_allows_probe_2_at_the_same_second() {
        helper.createDatabase(name, 2).apply {
            execSQL("INSERT INTO cook (startMs, simulated, title, shape, phase, ended) VALUES (1, 0, 'Roast', 'ROUND', 'COOKING', 0)")
            execSQL("INSERT INTO reading (cookId, t, c, probe) VALUES (1, 0.0, 20.0, 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 3, true, MIGRATION_2_3)
        db.query("SELECT title, category FROM cook").use { c ->
            assertEquals(1, c.count); c.moveToFirst()
            assertEquals("Roast", c.getString(0)); assertEquals("OFF", c.getString(1))
        }
        db.execSQL("INSERT INTO reading (cookId, t, c, probe) VALUES (1, 0.0, 18.0, 2)")
        db.query("SELECT COUNT(*) FROM reading WHERE t = 0.0").use { c -> c.moveToFirst(); assertEquals(2, c.getInt(0)) }
        db.execSQL("INSERT INTO custom_alert (kind, value, repeat, label) VALUES ('RISES_TO', 60.0, 0, 'Glaze')")
        db.query("SELECT label FROM custom_alert").use { c -> c.moveToFirst(); assertEquals("Glaze", c.getString(0)) }
        db.close()
    }

    @Test fun the_app_opens_a_version_1_database_through_both_migrations() {
        helper.createDatabase(name, 1).apply { execSQL("INSERT INTO calibration (shape, factor) VALUES ('rund', 1.1)"); close() }
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val room = androidx.room.Room.databaseBuilder(ctx, AppDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            assertEquals(listOf("rund"), kotlinx.coroutines.runBlocking { room.calibrations().all() }.map { it.shape })
            assertEquals(0, kotlinx.coroutines.runBlocking { room.customAlerts().all() }.size)
        } finally { room.close(); ctx.deleteDatabase(name) }
    }

    @Test fun migrate_3_to_4_keeps_cooks_and_adds_the_food_id_empty() {
        helper.createDatabase(name, 3).apply {
            execSQL("INSERT INTO cook (startMs, simulated, title, shape, category, phase, ended) VALUES (1, 0, 'Roast', 'ROUND', 'POULTRY', 'COOKING', 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 4, true, MIGRATION_3_4)
        db.query("SELECT title, category, foodId FROM cook").use { c ->
            assertEquals(1, c.count); c.moveToFirst()
            assertEquals("Roast", c.getString(0)); assertEquals("POULTRY", c.getString(1)); assertEquals(true, c.isNull(2))
        }
        db.execSQL("INSERT INTO cook (startMs, simulated, title, shape, category, phase, ended, foodId) VALUES (2, 0, '', 'ROUND', 'OFF', 'COOKING', 0, 'other_rye_bread')")
        db.query("SELECT foodId FROM cook WHERE startMs = 2").use { c -> c.moveToFirst(); assertEquals("other_rye_bread", c.getString(0)) }
        db.close()
    }

    @Test fun the_app_opens_a_version_3_database_through_the_real_migration() {
        helper.createDatabase(name, 3).apply { execSQL("INSERT INTO calibration (shape, factor) VALUES ('rund', 1.2)"); close() }
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val room = androidx.room.Room.databaseBuilder(ctx, AppDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            assertEquals(listOf("rund"), kotlinx.coroutines.runBlocking { room.calibrations().all() }.map { it.shape })
        } finally { room.close(); ctx.deleteDatabase(name) }
    }
    @Test fun migrate_4_to_5_adds_the_calibration_before_column_and_keeps_cooks() {
        helper.createDatabase(name, 4).apply {
            execSQL("INSERT INTO cook (startMs, simulated, title, shape, category, phase, ended) VALUES (1, 0, 'Roast', 'ROUND', 'OFF', 'DONE', 0)")
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 5, true, MIGRATION_4_5)
        db.query("SELECT title, calibPrev FROM cook").use { c ->
            assertEquals(1, c.count); c.moveToFirst()
            assertEquals("Roast", c.getString(0)); assertEquals(true, c.isNull(1))
        }
        db.close()
    }

    @Test fun the_app_opens_a_version_1_database_through_all_migrations() {
        helper.createDatabase(name, 1).apply { execSQL("INSERT INTO calibration (shape, factor) VALUES ('rund', 1.1)"); close() }
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val room = androidx.room.Room.databaseBuilder(ctx, AppDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            assertEquals(listOf("rund"), kotlinx.coroutines.runBlocking { room.calibrations().all() }.map { it.shape })
            assertEquals(0, kotlinx.coroutines.runBlocking { room.cooks().openCook() }?.let { 1 } ?: 0)
        } finally { room.close(); ctx.deleteDatabase(name) }
    }
}
