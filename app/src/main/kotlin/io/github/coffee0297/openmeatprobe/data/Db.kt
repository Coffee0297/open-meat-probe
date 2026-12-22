package io.github.coffee0297.openmeatprobe.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert

/** The user's measured-rest correction for one shape; [shape] is `Shape.key`. */
@Entity(tableName = "calibration")
data class CalibrationEntity(@PrimaryKey val shape: String, val factor: Double)

@Dao
interface CalibrationDao {
    @Query("SELECT * FROM calibration")
    suspend fun all(): List<CalibrationEntity>

    @Upsert
    suspend fun upsert(entity: CalibrationEntity)
}

/** One cook. Plan fields are the plan when the cook last changed; temperatures °C, times seconds since [startMs]. */
@Entity(tableName = "cook", indices = [Index("startMs")])
data class CookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startMs: Long,
    val simulated: Boolean = false,
    val title: String = "",
    val ovenC: Double? = null,
    val goalC: Double? = null,
    val shape: String = "ROUND",
    val weightKg: Double? = null,
    val thicknessCm: Double? = null,
    val rest: String? = null,
    /** `PasteurCategory` name: which food-safety table the card uses. */
    @ColumnInfo(defaultValue = "'OFF'") val category: String = "OFF",
    /** The preset cut the plan came from (stable id), or null; decides whether the cook shows an estimate. */
    val foodId: String? = null,
    val phase: String = "COOKING",
    val pullT: Double? = null,
    val pullC: Double? = null,
    val pullRise: Double? = null,
    val peakC: Double? = null,
    val riseC: Double? = null,
    /** The user started another cook (or this one was thrown away); it will not be resumed. */
    val ended: Boolean = false,
    /** The calibration factor before this cook's rest taught a new one (null: it taught nothing); lets Undo work after a restart. */
    val calibPrev: Double? = null,
)

@Entity(
    tableName = "reading",
    foreignKeys = [ForeignKey(CookEntity::class, ["id"], ["cookId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["cookId", "probe", "t"], unique = true)],
)
data class ReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cookId: Long,
    val t: Double,
    val c: Double,
    val probe: Int = 1,
)

@Entity(
    tableName = "note",
    foreignKeys = [ForeignKey(CookEntity::class, ["id"], ["cookId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("cookId")],
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cookId: Long,
    val t: Double,
    val text: String,
    val photoPath: String? = null,
)

/** A custom alert on probe 1; [kind] is a `CustomTrigger` name, [value] °C or minutes. */
@Entity(tableName = "custom_alert")
data class CustomAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val value: Double,
    val repeat: Boolean,
    val label: String,
)

@Dao
interface CustomAlertDao {
    @Query("SELECT * FROM custom_alert ORDER BY id") fun flow(): Flow<List<CustomAlertEntity>>
    @Query("SELECT * FROM custom_alert ORDER BY id") suspend fun all(): List<CustomAlertEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(a: CustomAlertEntity): Long
    @Query("DELETE FROM custom_alert WHERE id = :id") suspend fun delete(id: Long)
}

/** A history row: the cook with its reading count and last reading time. */
data class CookSummary(
    @androidx.room.Embedded val cook: CookEntity,
    val readings: Int,
    val lastT: Double?,
    val maxC: Double?,
)

@Dao
interface CookDao {
    @Insert suspend fun insertCook(c: CookEntity): Long
    @Update suspend fun updateCook(c: CookEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertReadings(r: List<ReadingEntity>)
    @Insert suspend fun insertNote(n: NoteEntity): Long
    @Query("DELETE FROM note WHERE id = :id") suspend fun deleteNote(id: Long)

    @Query("UPDATE cook SET ended = 1 WHERE ended = 0") suspend fun endOpenCooks()

    @Query("SELECT * FROM cook WHERE simulated = 0 AND ended = 0 ORDER BY startMs DESC LIMIT 1")
    suspend fun openCook(): CookEntity?

    @Query("SELECT * FROM cook WHERE id = :id") suspend fun cook(id: Long): CookEntity?
    @Query("SELECT * FROM reading WHERE cookId = :id AND probe = 1 ORDER BY t") suspend fun readings(id: Long): List<ReadingEntity>
    @Query("SELECT * FROM reading WHERE cookId = :id AND probe = 2 ORDER BY t") suspend fun readings2(id: Long): List<ReadingEntity>
    @Query("SELECT * FROM note WHERE cookId = :id ORDER BY t") suspend fun notes(id: Long): List<NoteEntity>
    @Query("SELECT * FROM note WHERE cookId = :id ORDER BY t") fun notesFlow(id: Long): Flow<List<NoteEntity>>

    @Query(
        "SELECT cook.*, (SELECT COUNT(*) FROM reading WHERE cookId = cook.id AND probe = 1) AS readings, " +
            "(SELECT MAX(t) FROM reading WHERE cookId = cook.id AND probe = 1) AS lastT, " +
            "(SELECT MAX(c) FROM reading WHERE cookId = cook.id AND probe = 1) AS maxC " +
            "FROM cook WHERE simulated = 0 AND EXISTS (SELECT 1 FROM reading WHERE cookId = cook.id AND probe = 1) ORDER BY startMs DESC",
    )
    fun summaries(): Flow<List<CookSummary>>

    @Query("SELECT * FROM note WHERE photoPath IS NOT NULL AND cookId = :id") suspend fun notesWithPhotos(id: Long): List<NoteEntity>
    @Query("SELECT photoPath FROM note WHERE photoPath IS NOT NULL") suspend fun allPhotoPaths(): List<String>
    @Query("DELETE FROM cook WHERE id = :id") suspend fun deleteCook(id: Long)

    /** Moves the readings of [from] (both probes) to cook [to], [dt] seconds later; a reading already there at that time is replaced (a retried join). */
    @Query("UPDATE OR REPLACE reading SET cookId = :to, t = t + :dt WHERE cookId = :from") suspend fun moveReadings(from: Long, to: Long, dt: Double)
    @Query("UPDATE note SET cookId = :to, t = t + :dt WHERE cookId = :from") suspend fun moveNotes(from: Long, to: Long, dt: Double)

    /**
     * Joins the temporary cook [tempId] onto the saved cook [old] in one transaction: its readings and notes move to [old]
     * ([shiftSec] later, onto the old cook's clock), [old] is written as given (and open again) and the temporary cook is deleted.
     */
    @Transaction
    suspend fun joinCook(old: CookEntity, tempId: Long, shiftSec: Double) {
        moveReadings(tempId, old.id, shiftSec)
        moveNotes(tempId, old.id, shiftSec)
        deleteCook(tempId)
        updateCook(old.copy(ended = false))
    }
}

/** Version 1 held only the calibration; version 2 adds cooks, readings and notes. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `cook` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startMs` INTEGER NOT NULL, `simulated` INTEGER NOT NULL, `title` TEXT NOT NULL, `ovenC` REAL, `goalC` REAL, `shape` TEXT NOT NULL, `weightKg` REAL, `thicknessCm` REAL, `rest` TEXT, `phase` TEXT NOT NULL, `pullT` REAL, `pullC` REAL, `pullRise` REAL, `peakC` REAL, `riseC` REAL, `ended` INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_cook_startMs` ON `cook` (`startMs`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `reading` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `cookId` INTEGER NOT NULL, `t` REAL NOT NULL, `c` REAL NOT NULL, `probe` INTEGER NOT NULL, FOREIGN KEY(`cookId`) REFERENCES `cook`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_reading_cookId_t` ON `reading` (`cookId`, `t`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `note` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `cookId` INTEGER NOT NULL, `t` REAL NOT NULL, `text` TEXT NOT NULL, `photoPath` TEXT, FOREIGN KEY(`cookId`) REFERENCES `cook`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_cookId` ON `note` (`cookId`)")
    }
}

/** Version 3: custom alerts, the food-safety category of a cook, and readings of probe 2 (unique per probe and time). */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `cook` ADD COLUMN `category` TEXT NOT NULL DEFAULT 'OFF'")
        db.execSQL("DROP INDEX IF EXISTS `index_reading_cookId_t`")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_reading_cookId_probe_t` ON `reading` (`cookId`, `probe`, `t`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `custom_alert` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, `value` REAL NOT NULL, `repeat` INTEGER NOT NULL, `label` TEXT NOT NULL)")
    }
}

/** Version 4: the preset cut a cook was planned from (null for older cooks and hand-typed plans). */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `cook` ADD COLUMN `foodId` TEXT")
    }
}

/** Version 5: the calibration factor before a cook's rest taught a new one (for Undo after a restart). */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `cook` ADD COLUMN `calibPrev` REAL")
    }
}

@Database(
    entities = [CalibrationEntity::class, CookEntity::class, ReadingEntity::class, NoteEntity::class, CustomAlertEntity::class],
    version = 5,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun calibrations(): CalibrationDao
    abstract fun cooks(): CookDao
    abstract fun customAlerts(): CustomAlertDao

    companion object {
        const val NAME = "open-meat-probe.db"
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
    }
}
