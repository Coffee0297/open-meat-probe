package io.github.coffee0297.openmeatprobe.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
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

@Database(entities = [CalibrationEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun calibrations(): CalibrationDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "open-meat-probe.db").build()
    }
}
