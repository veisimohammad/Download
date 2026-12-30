package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "history",
    indices = [
        Index(value = ["createdAt"]),
        Index(value = ["mediaId", "format", "quality"]),
    ],
)
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val thumbnailPath: String?,
    val originalUrl: String,
    val mediaId: String,
    val createdAt: Long,
    val fileContentUri: String?,
    val fileSizeBytes: Long,
    val quality: String,
    val mediaType: String,
    val format: String,
    val status: String,
    val errorCode: String?,
    val errorMessage: String?,
    val technicalDetails: String?,
    val formatSelector: String,
    val embedThumbnailAndMeta: Boolean,
)

@Entity(
    tableName = "queue_tasks",
    indices = [Index(value = ["status"]), Index(value = ["createdAt"])],
)
data class QueueTaskEntity(
    @PrimaryKey val id: String,
    val url: String,
    val mediaId: String,
    val title: String,
    val uploader: String?,
    val thumbnailUrl: String?,
    val thumbnailPath: String?,
    val mediaType: String,
    val formatSelector: String,
    val quality: String,
    val outputFormat: String,
    val estimatedSizeBytes: Long?,
    val requiresConversion: Boolean,
    val embedThumbnailAndMeta: Boolean,
    val status: String,
    val progressPercent: Float,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedText: String?,
    val etaSeconds: Long?,
    val fileContentUri: String?,
    val fileSizeBytes: Long,
    val errorCode: String?,
    val errorMessage: String?,
    val technicalDetails: String?,
    val fellBackToDefaultFolder: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)
