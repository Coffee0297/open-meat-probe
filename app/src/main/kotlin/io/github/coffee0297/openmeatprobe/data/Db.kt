package io.github.coffee0297.openmeatprobe.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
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
    val phase: String = "COOKING",
    val pullT: Double? = null,
    val pullC: Double? = null,
    val pullRise: Double? = null,
    val peakC: Double? = null,
    val riseC: Double? = null,
    /** The user started another cook (or this one was thrown away); it will not be resumed. */
    val ended: Boolean = false,
)

@Entity(
    tableName = "reading",
    foreignKeys = [ForeignKey(CookEntity::class, ["id"], ["cookId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["cookId", "t"], unique = true)],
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
    @Query("SELECT * FROM reading WHERE cookId = :id ORDER BY t") suspend fun readings(id: Long): List<ReadingEntity>
    @Query("SELECT * FROM note WHERE cookId = :id ORDER BY t") suspend fun notes(id: Long): List<NoteEntity>
    @Query("SELECT * FROM note WHERE cookId = :id ORDER BY t") fun notesFlow(id: Long): Flow<List<NoteEntity>>

    @Query(
        "SELECT cook.*, (SELECT COUNT(*) FROM reading WHERE cookId = cook.id) AS readings, " +
            "(SELECT MAX(t) FROM reading WHERE cookId = cook.id) AS lastT, " +
            "(SELECT MAX(c) FROM reading WHERE cookId = cook.id) AS maxC " +
            "FROM cook WHERE simulated = 0 AND EXISTS (SELECT 1 FROM reading WHERE cookId = cook.id) ORDER BY startMs DESC",
    )
    fun summaries(): Flow<List<CookSummary>>

    @Query("SELECT * FROM note WHERE photoPath IS NOT NULL AND cookId = :id") suspend fun notesWithPhotos(id: Long): List<NoteEntity>
    @Query("DELETE FROM cook WHERE id = :id") suspend fun deleteCook(id: Long)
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

@Database(
    entities = [CalibrationEntity::class, CookEntity::class, ReadingEntity::class, NoteEntity::class],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun calibrations(): CalibrationDao
    abstract fun cooks(): CookDao

    companion object {
        const val NAME = "open-meat-probe.db"
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME).addMigrations(MIGRATION_1_2).build()
    }
}
