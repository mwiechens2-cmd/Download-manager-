package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import com.example.data.model.BookmarkEntity
import com.example.data.model.DownloadCategory
import com.example.data.model.DownloadKind
import com.example.data.model.DownloadSegmentEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadTaskEntity
import com.example.data.model.DownloadWithSegments
import com.example.data.model.MediaItemEntity
import kotlinx.coroutines.flow.Flow

class DownloadConverters {
    @TypeConverter
    fun fromStatus(value: DownloadStatus): String = value.name

    @TypeConverter
    fun toStatus(value: String): DownloadStatus = DownloadStatus.valueOf(value)

    @TypeConverter
    fun fromCategory(value: DownloadCategory): String = value.name

    @TypeConverter
    fun toCategory(value: String): DownloadCategory = DownloadCategory.valueOf(value)

    @TypeConverter
    fun fromKind(value: DownloadKind): String = value.name

    @TypeConverter
    fun toKind(value: String): DownloadKind = DownloadKind.valueOf(value)
}

@Dao
interface DownloadDao {
    @Transaction
    @Query("SELECT * FROM download_tasks ORDER BY createdAtMillis DESC")
    fun observeAllWithSegments(): Flow<List<DownloadWithSegments>>

    @Transaction
    @Query("SELECT * FROM download_tasks WHERE id = :taskId")
    suspend fun getWithSegments(taskId: Long): DownloadWithSegments?

    @Query("SELECT * FROM download_tasks WHERE id = :taskId")
    suspend fun getTaskById(taskId: Long): DownloadTaskEntity?

    @Query("SELECT * FROM download_tasks WHERE status IN (:statuses) ORDER BY createdAtMillis ASC")
    suspend fun getTasksByStatuses(statuses: List<DownloadStatus>): List<DownloadTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: DownloadTaskEntity): Long

    @Update
    suspend fun updateTask(task: DownloadTaskEntity)

    @Query(
        "UPDATE download_tasks SET status = :status, errorMessage = :errorMessage, speedBytesPerSec = :speed, etaSeconds = :eta, updatedAtMillis = :updatedAt WHERE id = :taskId"
    )
    suspend fun updateTaskStatus(
        taskId: Long,
        status: DownloadStatus,
        errorMessage: String? = null,
        speed: Long = 0L,
        eta: Long = -1L,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE download_tasks SET downloadedBytes = :downloadedBytes, speedBytesPerSec = :speed, etaSeconds = :eta, updatedAtMillis = :updatedAt WHERE id = :taskId"
    )
    suspend fun updateProgress(
        taskId: Long,
        downloadedBytes: Long,
        speed: Long,
        eta: Long,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM download_tasks WHERE id = :taskId")
    suspend fun deleteTaskById(taskId: Long)

    @Query("DELETE FROM download_tasks WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinishedHistory()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<DownloadSegmentEntity>)

    @Query("SELECT * FROM download_segments WHERE taskId = :taskId ORDER BY segmentIndex ASC")
    suspend fun getSegmentsForTask(taskId: Long): List<DownloadSegmentEntity>

    @Query("UPDATE download_segments SET currentByte = :currentByte, completed = :completed WHERE id = :segmentId")
    suspend fun updateSegmentProgress(segmentId: Long, currentByte: Long, completed: Boolean)

    @Query("DELETE FROM download_segments WHERE taskId = :taskId")
    suspend fun deleteSegmentsForTask(taskId: Long)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE url = :url)")
    fun observeIsBookmarked(url: String): Flow<Boolean>
}

@Dao
interface MediaDao {
    @Query("SELECT * FROM media_items ORDER BY addedAtMillis DESC")
    fun observeAll(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE id = :id")
    suspend fun getById(id: Long): MediaItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: MediaItemEntity): Long

    @Update
    suspend fun update(item: MediaItemEntity)

    @Query("DELETE FROM media_items WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [
        DownloadTaskEntity::class,
        DownloadSegmentEntity::class,
        BookmarkEntity::class,
        MediaItemEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(DownloadConverters::class)
abstract class DownloadXDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun mediaDao(): MediaDao

    companion object {
        @Volatile
        private var INSTANCE: DownloadXDatabase? = null

        fun getInstance(context: Context): DownloadXDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DownloadXDatabase::class.java,
                    "downloadx.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
