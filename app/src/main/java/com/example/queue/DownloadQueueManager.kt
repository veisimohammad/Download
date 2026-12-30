package com.example.queue

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.R
import com.example.data.db.DownloadDao
import com.example.data.db.HistoryEntity
import com.example.data.db.QueueTaskEntity
import com.example.data.settings.AppSettings
import com.example.data.settings.SettingsRepository
import com.example.engine.AppErrorCode
import com.example.engine.DownloadEngine
import com.example.engine.DownloadRequestSpec
import com.example.engine.DownloadRunResult
import com.example.engine.DownloadStatus
import com.example.engine.EngineInfo
import com.example.engine.FormatOption
import com.example.engine.MediaMetadata
import com.example.engine.MediaType
import com.example.service.DownloadForegroundService
import com.example.service.NotificationHelper
import com.example.storage.StorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ServiceNotificationState(
    val hasActiveWork: Boolean = false,
    val activeCount: Int = 0,
    val primaryTitle: String? = null,
    val statusText: String? = null,
    val progressPercent: Int = -1,
    val primaryTaskId: String? = null,
)

sealed class EngineInitState {
    data object NotStarted : EngineInitState()
    data object Initializing : EngineInitState()
    data class Ready(val info: EngineInfo) : EngineInitState()
    data class Failed(val errorMessage: String) : EngineInitState()
}

class DownloadQueueManager(
    private val appContext: Context,
    private val dao: DownloadDao,
    private val engine: DownloadEngine,
    private val storageManager: StorageManager,
    private val settingsRepository: SettingsRepository,
    private val notificationHelper: NotificationHelper,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val schedulerMutex = Mutex()
    private val runningJobs = ConcurrentHashMap<String, Job>()

    val allTasks: Flow<List<QueueTaskEntity>> = dao.observeAllQueueTasks()

    private val _engineState = MutableStateFlow<EngineInitState>(EngineInitState.NotStarted)
    val engineState: StateFlow<EngineInitState> = _engineState.asStateFlow()

    private val _pausedForMetered = MutableStateFlow(false)
    val pausedForMetered: StateFlow<Boolean> = _pausedForMetered.asStateFlow()

    private val _serviceNotice = MutableStateFlow<String?>(null)
    val serviceNotice: StateFlow<String?> = _serviceNotice.asStateFlow()

    private val _serviceNotificationState = MutableStateFlow(ServiceNotificationState())
    val serviceNotificationState: StateFlow<ServiceNotificationState> = _serviceNotificationState.asStateFlow()

    private val _currentSettings = MutableStateFlow(AppSettings())
    private var networkCallbackRegistered = false

    private val started = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Starts queue observers and engine initialization exactly once.
     * The constructor is intentionally side-effect free.
     */
    fun start(initializedEngineInfo: EngineInfo? = null) {
        if (!started.compareAndSet(false, true)) return

        if (initializedEngineInfo != null) {
            _engineState.value = EngineInitState.Ready(initializedEngineInfo)
        }

        scope.launch {
            settingsRepository.settings.collect { settings ->
                _currentSettings.value = settings
                updateMeteredPauseState()
                kickScheduler()
            }
        }
        scope.launch {
            // Startup hygiene belongs to queue feature startup, not Application startup.
            storageManager.cleanAllTempFiles()
            try {
                dao.markInterruptedTasksFailed(System.currentTimeMillis())
            } catch (_: Throwable) {
            }
        }
        registerNetworkCallback()
        observeTasksForNotifications()
        if (initializedEngineInfo == null) initializeEngine()
    }

    fun initializeEngine() {
        _engineState.value = EngineInitState.Initializing
        scope.launch {
            val result = engine.initialize()
            result.fold(
                onSuccess = { info ->
                    _engineState.value = EngineInitState.Ready(info)
                    if (!info.ytdlpVersion.isNullOrBlank()) {
                        settingsRepository.recordYtDlpUpdate(
                            info.ytdlpVersion,
                            _currentSettings.value.lastYtDlpUpdateMillis,
                        )
                    }
                    kickScheduler()
                },
                onFailure = { throwable ->
                    _engineState.value = EngineInitState.Failed(
                        throwable.message ?: throwable.javaClass.simpleName,
                    )
                },
            )
        }
    }

    suspend fun hasDuplicate(mediaId: String, format: String, quality: String): Boolean {
        return try {
            dao.countActiveDuplicate(mediaId, format, quality) > 0 ||
                dao.countCompletedDuplicate(mediaId, format, quality) > 0
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun enqueueDownload(
        metadata: MediaMetadata,
        option: FormatOption,
        embedThumbnailAndMeta: Boolean,
        startServiceFromUserAction: Boolean = true,
    ): String {
        val taskId = "task_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val now = System.currentTimeMillis()
        val cachedThumb = storageManager.cacheThumbnail(metadata.thumbnailUrl, taskId)

        val entity = QueueTaskEntity(
            id = taskId,
            url = metadata.originalUrl,
            mediaId = metadata.mediaId,
            title = metadata.title ?: appContext.getString(R.string.unknown),
            uploader = metadata.uploader,
            thumbnailUrl = metadata.thumbnailUrl,
            thumbnailPath = cachedThumb,
            mediaType = option.mediaType.name,
            formatSelector = option.formatSelector,
            quality = option.qualityLabel,
            outputFormat = option.outputExt,
            estimatedSizeBytes = option.estimatedSizeBytes,
            requiresConversion = option.requiresConversion,
            embedThumbnailAndMeta = embedThumbnailAndMeta,
            status = DownloadStatus.QUEUED.name,
            progressPercent = -1f,
            downloadedBytes = 0L,
            totalBytes = option.estimatedSizeBytes ?: 0L,
            speedText = null,
            etaSeconds = null,
            fileContentUri = null,
            fileSizeBytes = 0L,
            errorCode = null,
            errorMessage = null,
            technicalDetails = null,
            fellBackToDefaultFolder = false,
            createdAt = now,
            updatedAt = now,
        )

        dao.insertQueueTask(entity)

        if (startServiceFromUserAction) {
            val started = DownloadForegroundService.startSafely(appContext)
            if (!started) {
                _serviceNotice.value = appContext.getString(R.string.err_service_restricted)
            }
        }
        kickScheduler()
        return taskId
    }

    suspend fun enqueueFromHistory(history: HistoryEntity): String {
        val taskId = "task_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val now = System.currentTimeMillis()
        val entity = QueueTaskEntity(
            id = taskId,
            url = history.originalUrl,
            mediaId = history.mediaId,
            title = history.title,
            uploader = null,
            thumbnailUrl = null,
            thumbnailPath = history.thumbnailPath,
            mediaType = history.mediaType,
            formatSelector = history.formatSelector,
            quality = history.quality,
            outputFormat = history.format,
            estimatedSizeBytes = history.fileSizeBytes.takeIf { it > 0L },
            requiresConversion = history.format.equals("mp3", ignoreCase = true),
            embedThumbnailAndMeta = history.embedThumbnailAndMeta,
            status = DownloadStatus.QUEUED.name,
            progressPercent = -1f,
            downloadedBytes = 0L,
            totalBytes = history.fileSizeBytes,
            speedText = null,
            etaSeconds = null,
            fileContentUri = null,
            fileSizeBytes = 0L,
            errorCode = null,
            errorMessage = null,
            technicalDetails = null,
            fellBackToDefaultFolder = false,
            createdAt = now,
            updatedAt = now,
        )
        dao.insertQueueTask(entity)
        DownloadForegroundService.startSafely(appContext)
        kickScheduler()
        return taskId
    }

    fun retryTask(taskId: String) {
        scope.launch {
            val existing = dao.getQueueTask(taskId) ?: return@launch
            dao.updateQueueTask(
                existing.copy(
                    status = DownloadStatus.QUEUED.name,
                    progressPercent = -1f,
                    downloadedBytes = 0L,
                    speedText = null,
                    etaSeconds = null,
                    errorCode = null,
                    errorMessage = null,
                    technicalDetails = null,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            DownloadForegroundService.startSafely(appContext)
            kickScheduler()
        }
    }

    fun cancelTask(taskId: String) {
        scope.launch {
            val existing = dao.getQueueTask(taskId) ?: return@launch
            val job = runningJobs[taskId]
            if (job == null) {
                storageManager.deleteTaskTempDir(taskId)
                dao.updateQueueTask(
                    existing.copy(
                        status = DownloadStatus.CANCELLED.name,
                        speedText = null,
                        etaSeconds = null,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                kickScheduler()
                return@launch
            }

            // Confirm child-process termination before marking Cancelled (Section 21.7)
            val confirmed = engine.cancel(taskId)
            job.join()
            storageManager.deleteTaskTempDir(taskId)
            val latest = dao.getQueueTask(taskId) ?: existing
            if (confirmed) {
                dao.updateQueueTask(
                    latest.copy(
                        status = DownloadStatus.CANCELLED.name,
                        speedText = null,
                        etaSeconds = null,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            } else {
                dao.updateQueueTask(
                    latest.copy(
                        status = DownloadStatus.CANCELLED.name,
                        errorCode = AppErrorCode.CANCELLED.name,
                        technicalDetails = "Cancellation requested; child FFmpeg termination could not be independently confirmed on this OS.",
                        speedText = null,
                        etaSeconds = null,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
            }
            kickScheduler()
        }
    }

    fun cancelAllActiveTasks() {
        scope.launch {
            val snapshot = dao.observeAllQueueTasks().first()
            snapshot.filter {
                runCatching { DownloadStatus.valueOf(it.status).isActive }.getOrDefault(false)
            }.forEach { task ->
                cancelTask(task.id)
            }
        }
    }

    fun removeQueueTask(taskId: String) {
        scope.launch {
            dao.deleteQueueTask(taskId)
        }
    }

    fun clearFinishedTasks() {
        scope.launch {
            dao.clearFinishedQueueTasks()
        }
    }

    fun consumeServiceNotice() {
        _serviceNotice.value = null
    }

    fun handleServiceTimeout() {
        scope.launch {
            val snapshot = dao.observeAllQueueTasks().first()
            snapshot.forEach { task ->
                val status = runCatching { DownloadStatus.valueOf(task.status) }.getOrNull()
                if (status != null && status.isActive) {
                    if (runningJobs.containsKey(task.id)) {
                        engine.cancel(task.id)
                    }
                    dao.updateQueueTask(
                        task.copy(
                            status = DownloadStatus.FAILED.name,
                            errorCode = AppErrorCode.SERVICE_TIMEOUT.name,
                            updatedAt = System.currentTimeMillis(),
                        ),
                    )
                }
            }
            notificationHelper.showResultNotification(
                notificationId = 2001,
                title = appContext.getString(R.string.app_name),
                message = appContext.getString(R.string.err_service_timeout),
                isError = true,
                enabledBySettings = _currentSettings.value.notificationsEnabled,
            )
            _serviceNotice.value = appContext.getString(R.string.err_service_timeout)
        }
    }

    fun kickScheduler() {
        scope.launch {
            schedulerMutex.withLock {
                if (_engineState.value !is EngineInitState.Ready) return@withLock
                if (updateMeteredPauseState()) return@withLock

                val maxConcurrent = _currentSettings.value.maxConcurrentDownloads.coerceIn(1, 3)
                val availableSlots = maxConcurrent - runningJobs.size
                if (availableSlots <= 0) return@withLock

                val queued = try {
                    dao.getQueuedTasks()
                } catch (_: Throwable) {
                    return@withLock
                }

                queued.take(availableSlots).forEach { task ->
                    if (!runningJobs.containsKey(task.id)) {
                        val job = scope.launch { executeTask(task) }
                        runningJobs[task.id] = job
                        job.invokeOnCompletion {
                            runningJobs.remove(task.id)
                            kickScheduler()
                        }
                    }
                }
            }
        }
    }

    private suspend fun executeTask(initial: QueueTaskEntity) {
        val taskId = initial.id
        var current = initial

        if (!storageManager.hasEnoughSpace(current.estimatedSizeBytes)) {
            val failed = current.copy(
                status = DownloadStatus.FAILED.name,
                errorCode = AppErrorCode.LOW_STORAGE.name,
                updatedAt = System.currentTimeMillis(),
            )
            dao.updateQueueTask(failed)
            recordHistory(failed)
            return
        }

        val tempDir = storageManager.createTaskTempDir(taskId)
        current = current.copy(
            status = DownloadStatus.PREPARING.name,
            updatedAt = System.currentTimeMillis(),
        )
        dao.updateQueueTask(current)

        val spec = DownloadRequestSpec(
            taskId = taskId,
            url = current.url,
            mediaType = runCatching { MediaType.valueOf(current.mediaType) }.getOrDefault(MediaType.VIDEO),
            formatSelector = current.formatSelector,
            outputExt = current.outputFormat,
            requiresConversion = current.requiresConversion,
            embedThumbnailAndMetadata = current.embedThumbnailAndMeta,
            outputDirPath = tempDir.absolutePath,
        )

        var lastDbProgressTime = 0L
        val result = engine.download(spec) { update ->
            val now = System.currentTimeMillis()
            val stageChanged = update.status.name != current.status
            if (stageChanged || now - lastDbProgressTime >= 400L) {
                lastDbProgressTime = now
                current = current.copy(
                    status = update.status.name,
                    progressPercent = update.percent,
                    downloadedBytes = update.downloadedBytes ?: current.downloadedBytes,
                    totalBytes = update.totalBytes ?: current.totalBytes,
                    speedText = update.speedText ?: current.speedText,
                    etaSeconds = update.etaSeconds ?: current.etaSeconds,
                    updatedAt = now,
                )
                scope.launch {
                    try {
                        dao.updateQueueTask(current)
                    } catch (_: Throwable) {
                    }
                }
            }
        }

        when (result) {
            is DownloadRunResult.Success -> {
                current = current.copy(
                    status = DownloadStatus.SAVING.name,
                    progressPercent = 100f,
                    updatedAt = System.currentTimeMillis(),
                )
                dao.updateQueueTask(current)

                try {
                    val mime = storageManager.mimeTypeForFormat(
                        result.actualExt,
                        current.mediaType == MediaType.AUDIO.name,
                    )
                    val saved = storageManager.saveCompletedFile(
                        sourceFile = File(result.outputFilePath),
                        desiredTitle = current.title,
                        extension = result.actualExt,
                        mimeType = mime,
                        customFolderUri = _currentSettings.value.customFolderUri,
                    )
                    if (saved.fellBackToDefault) {
                        _serviceNotice.value = appContext.getString(R.string.notice_folder_fallback)
                    }
                    val done = current.copy(
                        status = DownloadStatus.COMPLETED.name,
                        progressPercent = 100f,
                        fileContentUri = saved.contentUri.toString(),
                        fileSizeBytes = saved.fileSizeBytes,
                        totalBytes = saved.fileSizeBytes,
                        downloadedBytes = saved.fileSizeBytes,
                        speedText = null,
                        etaSeconds = 0L,
                        outputFormat = result.actualExt,
                        fellBackToDefaultFolder = saved.fellBackToDefault,
                        updatedAt = System.currentTimeMillis(),
                    )
                    dao.updateQueueTask(done)
                    recordHistory(done)
                    notificationHelper.showResultNotification(
                        notificationId = taskId.hashCode(),
                        title = appContext.getString(R.string.notif_completed_title),
                        message = done.title,
                        isError = false,
                        enabledBySettings = _currentSettings.value.notificationsEnabled,
                    )
                } catch (t: Throwable) {
                    val failed = current.copy(
                        status = DownloadStatus.FAILED.name,
                        errorCode = AppErrorCode.FILE_ERROR.name,
                        technicalDetails = t.message ?: t.javaClass.simpleName,
                        speedText = null,
                        updatedAt = System.currentTimeMillis(),
                    )
                    dao.updateQueueTask(failed)
                    recordHistory(failed)
                    notificationHelper.showResultNotification(
                        notificationId = taskId.hashCode(),
                        title = appContext.getString(R.string.notif_failed_title),
                        message = failed.title,
                        isError = true,
                        enabledBySettings = _currentSettings.value.notificationsEnabled,
                    )
                } finally {
                    storageManager.deleteTaskTempDir(taskId)
                }
            }

            is DownloadRunResult.Cancelled -> {
                storageManager.deleteTaskTempDir(taskId)
                val cancelled = current.copy(
                    status = DownloadStatus.CANCELLED.name,
                    speedText = null,
                    etaSeconds = null,
                    updatedAt = System.currentTimeMillis(),
                )
                dao.updateQueueTask(cancelled)
                recordHistory(cancelled)
            }

            is DownloadRunResult.Failure -> {
                storageManager.deleteTaskTempDir(taskId)
                val failed = current.copy(
                    status = DownloadStatus.FAILED.name,
                    errorCode = result.error.code.name,
                    technicalDetails = result.error.technicalDetails ?: result.redactedLog.takeLast(20).joinToString("\n"),
                    speedText = null,
                    etaSeconds = null,
                    updatedAt = System.currentTimeMillis(),
                )
                dao.updateQueueTask(failed)
                recordHistory(failed)
                notificationHelper.showResultNotification(
                    notificationId = taskId.hashCode(),
                    title = appContext.getString(R.string.notif_failed_title),
                    message = failed.title,
                    isError = true,
                    enabledBySettings = _currentSettings.value.notificationsEnabled,
                )
            }
        }
    }

    private suspend fun recordHistory(task: QueueTaskEntity) {
        try {
            dao.insertHistory(
                HistoryEntity(
                    title = task.title,
                    thumbnailPath = task.thumbnailPath,
                    originalUrl = task.url,
                    mediaId = task.mediaId,
                    createdAt = System.currentTimeMillis(),
                    fileContentUri = task.fileContentUri,
                    fileSizeBytes = task.fileSizeBytes,
                    quality = task.quality,
                    mediaType = task.mediaType,
                    format = task.outputFormat,
                    status = task.status,
                    errorCode = task.errorCode,
                    errorMessage = task.errorMessage,
                    technicalDetails = task.technicalDetails,
                    formatSelector = task.formatSelector,
                    embedThumbnailAndMeta = task.embedThumbnailAndMeta,
                ),
            )
        } catch (_: Throwable) {
        }
    }

    private fun observeTasksForNotifications() {
        scope.launch {
            dao.observeAllQueueTasks().collect { list ->
                val active = list.filter {
                    val s = runCatching { DownloadStatus.valueOf(it.status) }.getOrNull()
                    s != null && s.isActive && !(s == DownloadStatus.QUEUED && _pausedForMetered.value)
                }
                if (active.isEmpty()) {
                    _serviceNotificationState.value = ServiceNotificationState(hasActiveWork = false)
                } else {
                    val primary = active.firstOrNull { it.status != DownloadStatus.QUEUED.name } ?: active.first()
                    val statusLabel = when (runCatching { DownloadStatus.valueOf(primary.status) }.getOrNull()) {
                        DownloadStatus.PREPARING -> appContext.getString(R.string.status_preparing)
                        DownloadStatus.DOWNLOADING -> {
                            if (primary.progressPercent >= 0f) {
                                "${primary.progressPercent.toInt()}%" +
                                    (primary.speedText?.let { " • $it" } ?: "")
                            } else {
                                appContext.getString(R.string.status_downloading)
                            }
                        }
                        DownloadStatus.MERGING -> appContext.getString(R.string.status_merging)
                        DownloadStatus.CONVERTING -> appContext.getString(R.string.status_converting)
                        DownloadStatus.SAVING -> appContext.getString(R.string.status_saving)
                        else -> appContext.getString(R.string.status_queued)
                    }
                    _serviceNotificationState.update {
                        ServiceNotificationState(
                            hasActiveWork = true,
                            activeCount = active.size,
                            primaryTitle = primary.title,
                            statusText = statusLabel,
                            progressPercent = if (primary.status == DownloadStatus.DOWNLOADING.name) {
                                primary.progressPercent.toInt()
                            } else {
                                -1
                            },
                            primaryTaskId = primary.id,
                        )
                    }
                }
            }
        }
    }

    private fun updateMeteredPauseState(): Boolean {
        val wifiOnly = _currentSettings.value.wifiOnly
        if (!wifiOnly) {
            _pausedForMetered.value = false
            return false
        }
        val isMetered = isNetworkMetered()
        _pausedForMetered.value = isMetered
        return isMetered
    }

    fun hasActiveNetwork(): Boolean {
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun isNetworkMetered(): Boolean {
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
        return cm.isActiveNetworkMetered
    }

    private fun registerNetworkCallback() {
        if (networkCallbackRegistered) return
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        try {
            cm.registerNetworkCallback(
                request,
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        updateMeteredPauseState()
                        kickScheduler()
                    }

                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                        updateMeteredPauseState()
                        kickScheduler()
                    }

                    override fun onLost(network: Network) {
                        updateMeteredPauseState()
                    }
                },
            )
            networkCallbackRegistered = true
        } catch (_: Throwable) {
        }
    }
}
