package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {

    // --- History ---
    @Query("SELECT * FROM history ORDER BY createdAt DESC")
    fun observeHistoryNewest(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history ORDER BY createdAt ASC")
    fun observeHistoryOldest(): Flow<List<HistoryEntity>>

    @Query(
        """
        SELECT * FROM history
        WHERE (:query = '' OR title LIKE '%' || :query || '%')
          AND (:mediaType = '' OR mediaType = :mediaType)
          AND (:status = '' OR status = :status)
        ORDER BY
          CASE WHEN :newestFirst = 1 THEN createdAt END DESC,
          CASE WHEN :newestFirst = 0 THEN createdAt END ASC
        """
    )
    fun searchHistory(
        query: String,
        mediaType: String,
        status: String,
        newestFirst: Boolean,
    ): Flow<List<HistoryEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM history
        WHERE mediaId = :mediaId AND format = :format AND quality = :quality AND status = 'COMPLETED'
        """
    )
    suspend fun countCompletedDuplicate(mediaId: String, format: String, quality: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entity: HistoryEntity): Long

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteHistoryById(id: Long)

    @Query("DELETE FROM history WHERE status = 'COMPLETED'")
    suspend fun clearCompletedHistory()

    // --- Persistent Queue ---
    @Query("SELECT * FROM queue_tasks ORDER BY createdAt DESC")
    fun observeAllQueueTasks(): Flow<List<QueueTaskEntity>>

    @Query("SELECT * FROM queue_tasks WHERE id = :taskId LIMIT 1")
    suspend fun getQueueTask(taskId: String): QueueTaskEntity?

    @Query("SELECT * FROM queue_tasks WHERE status = 'QUEUED' ORDER BY createdAt ASC")
    suspend fun getQueuedTasks(): List<QueueTaskEntity>

    @Query(
        """
        SELECT COUNT(*) FROM queue_tasks
        WHERE mediaId = :mediaId AND outputFormat = :format AND quality = :quality
          AND status IN ('QUEUED', 'PREPARING', 'DOWNLOADING', 'MERGING', 'CONVERTING', 'SAVING')
        """
    )
    suspend fun countActiveDuplicate(mediaId: String, format: String, quality: String): Int

    @Query(
        """
        UPDATE queue_tasks
        SET status = 'FAILED', errorCode = 'INTERRUPTED', updatedAt = :now
        WHERE status IN ('PREPARING', 'DOWNLOADING', 'MERGING', 'CONVERTING', 'SAVING')
        """
    )
    suspend fun markInterruptedTasksFailed(now: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueueTask(task: QueueTaskEntity)

    @Update
    suspend fun updateQueueTask(task: QueueTaskEntity)

    @Query("DELETE FROM queue_tasks WHERE id = :taskId")
    suspend fun deleteQueueTask(taskId: String)

    @Query("DELETE FROM queue_tasks WHERE status IN ('COMPLETED', 'CANCELLED')")
    suspend fun clearFinishedQueueTasks()
}
