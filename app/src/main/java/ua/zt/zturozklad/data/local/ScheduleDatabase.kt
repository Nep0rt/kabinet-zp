package ua.zt.zturozklad.data.local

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

@Entity(tableName = "schedule_cache")
data class ScheduleCacheEntity(
    @PrimaryKey val id: Int = 1,
    val snapshotJson: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "cabinet_section_cache")
data class CabinetSectionCacheEntity(
    @PrimaryKey val sectionKey: String,
    val payloadJson: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "schedule_changes")
data class ChangeLogEntity(
    @PrimaryKey val id: String,
    val dateLabel: String,
    val isoDate: String,
    val dayName: String,
    val lessonTitle: String,
    val kind: String,
    val summary: String,
    val detectedAtMillis: Long,
    val isRead: Boolean = false
)

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedule_cache WHERE id = 1")
    fun observeCache(): Flow<ScheduleCacheEntity?>

    @Query("SELECT * FROM schedule_cache WHERE id = 1")
    suspend fun getCache(): ScheduleCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCache(entity: ScheduleCacheEntity)

    @Query("DELETE FROM schedule_cache")
    suspend fun clearCache()

    @Query("SELECT * FROM cabinet_section_cache WHERE sectionKey = :key")
    fun observeSection(key: String): Flow<CabinetSectionCacheEntity?>

    @Query("SELECT * FROM cabinet_section_cache WHERE sectionKey = :key")
    suspend fun getSection(key: String): CabinetSectionCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSection(entity: CabinetSectionCacheEntity)

    @Query("DELETE FROM cabinet_section_cache")
    suspend fun clearSections()

    @Query(
        """
        DELETE FROM cabinet_section_cache
        WHERE sectionKey LIKE 'other_sched_%'
          AND sectionKey NOT IN (
              SELECT sectionKey FROM cabinet_section_cache
              WHERE sectionKey LIKE 'other_sched_%'
              ORDER BY updatedAtMillis DESC
              LIMIT :keepCount
          )
        """
    )
    suspend fun trimOtherSchedulesCache(keepCount: Int = 20)

    @Query("SELECT * FROM schedule_changes ORDER BY detectedAtMillis DESC LIMIT 60")
    fun observeChanges(): Flow<List<ChangeLogEntity>>

    @Query("SELECT COUNT(*) FROM schedule_changes WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChanges(items: List<ChangeLogEntity>)

    @Query(
        """
        DELETE FROM schedule_changes
        WHERE id NOT IN (
            SELECT id FROM schedule_changes
            ORDER BY detectedAtMillis DESC
            LIMIT :keepCount
        )
        """
    )
    suspend fun trimOldChanges(keepCount: Int = 100)

    @Query("UPDATE schedule_changes SET isRead = 1 WHERE isRead = 0")
    suspend fun markAllChangesRead()

    @Query("DELETE FROM schedule_changes")
    suspend fun clearChanges()
}

@Database(
    entities = [ScheduleCacheEntity::class, CabinetSectionCacheEntity::class, ChangeLogEntity::class],
    version = 2,
    exportSchema = false
)
abstract class ScheduleDatabase : RoomDatabase() {
    abstract fun scheduleDao(): ScheduleDao

    companion object {
        @Volatile
        private var INSTANCE: ScheduleDatabase? = null

        fun getInstance(context: Context): ScheduleDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ScheduleDatabase::class.java,
                    "ztu_rozklad.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
