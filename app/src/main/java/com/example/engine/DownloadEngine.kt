package com.example.engine

enum class MediaType {
    VIDEO,
    AUDIO,
}

enum class DownloadStatus {
    QUEUED,
    PREPARING,
    DOWNLOADING,
    MERGING,
    CONVERTING,
    SAVING,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isActive: Boolean
        get() = this == QUEUED ||
            this == PREPARING ||
            this == DOWNLOADING ||
            this == MERGING ||
            this == CONVERTING ||
            this == SAVING
}

enum class QuickJsStatus {
    NOT_CHECKED,
    DETECTED,
    MISSING_RUNTIME_ERROR,
    INCONCLUSIVE,
}

data class QuickJsReport(
    val status: QuickJsStatus = QuickJsStatus.NOT_CHECKED,
    val evidenceLines: List<String> = emptyList(),
)

data class EngineInfo(
    val initialized: Boolean,
    val ytdlpVersion: String?,
    val deviceAbis: List<String>,
    val qjsPresent: Boolean,
    val qjsSizeBytes: Long,
    val ffmpegPresent: Boolean,
    val ffmpegSizeBytes: Long,
)

data class FormatOption(
    val id: String,
    val mediaType: MediaType,
    val qualityLabel: String,
    val height: Int?,
    val outputExt: String,
    val formatSelector: String,
    val estimatedSizeBytes: Long?,
    val requiresMerge: Boolean,
    val requiresConversion: Boolean,
    val note: String? = null,
)

data class MediaMetadata(
    val mediaId: String,
    val originalUrl: String,
    val title: String?,
    val uploader: String?,
    val durationSeconds: Long?,
    val thumbnailUrl: String?,
    val containerExt: String?,
    val isPlaylistUrl: Boolean,
    val videoOptions: List<FormatOption>,
    val audioOptions: List<FormatOption>,
    val quickJsReport: QuickJsReport,
    val redactedLog: List<String>,
)

data class DownloadProgressUpdate(
    val status: DownloadStatus,
    val percent: Float,
    val downloadedBytes: Long?,
    val totalBytes: Long?,
    val speedText: String?,
    val etaSeconds: Long?,
    val logLine: String?,
)

data class DownloadRequestSpec(
    val taskId: String,
    val url: String,
    val mediaType: MediaType,
    val formatSelector: String,
    val outputExt: String,
    val requiresConversion: Boolean,
    val embedThumbnailAndMetadata: Boolean,
    val outputDirPath: String,
)

sealed class DownloadRunResult {
    data class Success(
        val outputFilePath: String,
        val fileSizeBytes: Long,
        val actualExt: String,
        val redactedLog: List<String>,
        val quickJsReport: QuickJsReport,
    ) : DownloadRunResult()

    data class Cancelled(
        val confirmedChildTermination: Boolean,
        val redactedLog: List<String>,
    ) : DownloadRunResult()

    data class Failure(
        val error: AppError,
        val redactedLog: List<String>,
        val quickJsReport: QuickJsReport,
    ) : DownloadRunResult()
}

sealed class ExtractResult {
    data class Success(val metadata: MediaMetadata) : ExtractResult()
    data class Cancelled(val redactedLog: List<String>) : ExtractResult()
    data class Failure(
        val error: AppError,
        val redactedLog: List<String>,
        val quickJsReport: QuickJsReport,
    ) : ExtractResult()
}

sealed class UpdateEngineResult {
    data class Updated(val newVersion: String?) : UpdateEngineResult()
    data class AlreadyUpToDate(val currentVersion: String?) : UpdateEngineResult()
    data class Failed(val error: AppError) : UpdateEngineResult()
}

interface DownloadEngine {
    suspend fun initialize(): Result<EngineInfo>

    suspend fun getYtDlpVersion(): String?

    suspend fun updateYtDlp(): UpdateEngineResult

    suspend fun extractMetadata(
        url: String,
        isPlaylistUrl: Boolean,
        processId: String,
        onLogLine: (String) -> Unit,
    ): ExtractResult

    suspend fun download(
        spec: DownloadRequestSpec,
        onProgress: (DownloadProgressUpdate) -> Unit,
    ): DownloadRunResult

    suspend fun cancel(processId: String): Boolean
}
