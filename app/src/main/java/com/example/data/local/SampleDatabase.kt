package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "favorite_samples")
data class FavoriteSampleEntity(
    @PrimaryKey val sampleId: String,
    val addedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "imported_samples")
data class ImportedSampleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val bpm: Int,
    val musicalKey: String,
    val durationBeats: Float,
    val localFilePath: String,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Dao
interface SampleDao {
    @Query("SELECT sampleId FROM favorite_samples")
    fun observeFavoriteIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(entity: FavoriteSampleEntity)

    @Query("DELETE FROM favorite_samples WHERE sampleId = :sampleId")
    suspend fun removeFavorite(sampleId: String)

    @Query("SELECT * FROM imported_samples ORDER BY createdAtMs DESC")
    fun observeImportedSamples(): Flow<List<ImportedSampleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImportedSample(entity: ImportedSampleEntity)

    @Query("DELETE FROM imported_samples WHERE id = :id")
    suspend fun deleteImportedSample(id: String)
}

@Database(
    entities = [FavoriteSampleEntity::class, ImportedSampleEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class SampleDatabase : RoomDatabase() {
    abstract fun sampleDao(): SampleDao

    companion object {
        @Volatile
        private var INSTANCE: SampleDatabase? = null

        fun getInstance(context: Context): SampleDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SampleDatabase::class.java,
                    "echoforge_samples.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
