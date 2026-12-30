package com.example.ui.download

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.db.QueueTaskEntity
import com.example.data.settings.AppSettings
import com.example.engine.AppError
import com.example.engine.AppErrorCode
import com.example.engine.ExtractResult
import com.example.engine.EngineInfo
import com.example.engine.FormatOption
import com.example.engine.MediaMetadata
import com.example.engine.MediaType
import com.example.engine.QuickJsReport
import com.example.engine.UrlValidationResult
import com.example.engine.UrlValidator
import com.example.queue.EngineInitState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

data class DuplicatePrompt(
    val metadata: MediaMetadata,
    val option: FormatOption,
    val embedThumbAndMeta: Boolean,
)

data class DownloadScreenState(
    val urlInput: String = "",
    val validationError: Boolean = false,
    val isPlaylistUrl: Boolean = false,
    val isExtracting: Boolean = false,
    val extractionError: AppError? = null,
    val extractionLog: List<String> = emptyList(),
    val quickJsReport: QuickJsReport = QuickJsReport(),
    val metadata: MediaMetadata? = null,
    val selectedMediaType: MediaType = MediaType.VIDEO,
    val selectedOptionId: String? = null,
    val embedThumbnailAndMeta: Boolean = true,
    val duplicatePrompt: DuplicatePrompt? = null,
)

class DownloadViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DownloadScreenState())
    val uiState: StateFlow<DownloadScreenState> = _uiState.asStateFlow()

    private val _engineState = MutableStateFlow<EngineInitState>(EngineInitState.NotStarted)
    val engineState: StateFlow<EngineInitState> = _engineState.asStateFlow()

    private val _queueTasks = MutableStateFlow<List<QueueTaskEntity>>(emptyList())
    val queueTasks: StateFlow<List<QueueTaskEntity>> = _queueTasks.asStateFlow()

    private val _pausedForMetered = MutableStateFlow(false)
    val pausedForMetered: StateFlow<Boolean> = _pausedForMetered.asStateFlow()

    private val _serviceNotice = MutableStateFlow<String?>(null)
    val serviceNotice: StateFlow<String?> = _serviceNotice.asStateFlow()
    // In-memory defaults only: DataStore is not touched during cold start or URL entry.
    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private var extractJob: Job? = null
    private var activeExtractProcessId: String? = null
    private val engineInitMutex = Mutex()
    private var initializedEngineInfo: EngineInfo? = null
    private var queueManagerStarted = false

    fun retryEngineInit() {
        // Do not initialize the native extraction runtime from an empty screen.
        if (UrlValidator.validate(_uiState.value.urlInput) !is UrlValidationResult.Valid) return
        viewModelScope.launch { ensureEngineInitialized() }
    }

    fun consumeServiceNotice() {
        _serviceNotice.value = null
        if (queueManagerStarted) container.queueManager.consumeServiceNotice()
    }

    private suspend fun ensureEngineInitialized(): EngineInfo? = engineInitMutex.withLock {
        initializedEngineInfo?.let { return@withLock it }
        _engineState.value = EngineInitState.Initializing
        val result = container.engine.initialize()
        result.fold(
            onSuccess = { info ->
                initializedEngineInfo = info
                _engineState.value = EngineInitState.Ready(info)
                if (!info.ytdlpVersion.isNullOrBlank()) {
                    runCatching {
                        container.settingsRepository.recordYtDlpUpdate(
                            info.ytdlpVersion,
                            settings.value.lastYtDlpUpdateMillis,
                        )
                    }
                }
                info
            },
            onFailure = { error ->
                _engineState.value = EngineInitState.Failed(
                    error.message ?: error.javaClass.simpleName,
                )
                null
            },
        )
    }

    private fun startQueueManager(): com.example.queue.DownloadQueueManager {
        val queue = container.queueManager
        if (!queueManagerStarted) {
            queueManagerStarted = true
            queue.start(initializedEngineInfo)
            viewModelScope.launch { queue.engineState.collect { _engineState.value = it } }
            viewModelScope.launch { queue.allTasks.collect { _queueTasks.value = it } }
            viewModelScope.launch { queue.pausedForMetered.collect { _pausedForMetered.value = it } }
            viewModelScope.launch { queue.serviceNotice.collect { _serviceNotice.value = it } }
        }
        return queue
    }

    @Suppress("UNUSED_PARAMETER")
    fun onUrlChanged(raw: String, fromPaste: Boolean = false) {
        val validation = if (raw.isBlank()) null else UrlValidator.validate(raw)
        _uiState.update {
            it.copy(
                urlInput = raw,
                validationError = validation is UrlValidationResult.Invalid,
                isPlaylistUrl = (validation as? UrlValidationResult.Valid)?.isPlaylistUrl == true,
                extractionError = null,
            )
        }
        // Entering or pasting a URL is UI-only. Extraction requires an explicit tap.
    }

    fun onSharedText(sharedText: String?) {
        val extracted = UrlValidator.extractFirstUrl(sharedText) ?: return
        onUrlChanged(extracted, fromPaste = false)
    }

    fun clearUrl() {
        _uiState.update {
            it.copy(
                urlInput = "",
                validationError = false,
                isPlaylistUrl = false,
                extractionError = null,
                metadata = null,
                selectedOptionId = null,
            )
        }
    }

    fun extractMetadata() {
        val current = _uiState.value
        if (current.isExtracting) return

        val validation = UrlValidator.validate(current.urlInput)
        if (validation !is UrlValidationResult.Valid) {
            _uiState.update {
                it.copy(
                    validationError = true,
                    extractionError = AppError(
                        if (current.urlInput.isBlank()) AppErrorCode.INVALID_URL
                        else AppErrorCode.UNSUPPORTED_HOST,
                    ),
                )
            }
            return
        }

        // Connectivity is checked directly; this does not create DownloadQueueManager or Room.
        if (!container.hasActiveNetwork()) {
            _uiState.update { it.copy(extractionError = AppError(AppErrorCode.NO_NETWORK)) }
            return
        }

        val processId = "ext_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        activeExtractProcessId = processId

        _uiState.update {
            it.copy(
                isExtracting = true,
                validationError = false,
                isPlaylistUrl = validation.isPlaylistUrl,
                extractionError = null,
                extractionLog = emptyList(),
                quickJsReport = QuickJsReport(),
                metadata = null,
                selectedOptionId = null,
            )
        }

        extractJob = viewModelScope.launch {
            // Preferences are read only after the user explicitly requests extraction
            // for a valid URL. No DataStore collector runs while the screen is idle.
            val loadedSettings = container.settingsRepository.settings.first()
            _settings.value = loadedSettings
            _uiState.update { state ->
                if (state.metadata == null) {
                    state.copy(
                        selectedMediaType = loadedSettings.defaultMediaType,
                        embedThumbnailAndMeta = loadedSettings.embedThumbnailAndMetadata,
                    )
                } else state
            }

            val engineInfo = ensureEngineInitialized()
            if (engineInfo == null) {
                activeExtractProcessId = null
                _uiState.update {
                    it.copy(
                        isExtracting = false,
                        extractionError = AppError(AppErrorCode.ENGINE_INIT_FAILED),
                    )
                }
                return@launch
            }

            val result = container.engine.extractMetadata(
                url = validation.normalizedUrl,
                isPlaylistUrl = validation.isPlaylistUrl,
                processId = processId,
                onLogLine = { line ->
                    _uiState.update { st ->
                        val next = if (st.extractionLog.size >= 250) st.extractionLog.drop(1) + line
                        else st.extractionLog + line
                        st.copy(extractionLog = next)
                    }
                },
            )
            activeExtractProcessId = null

            when (result) {
                is ExtractResult.Success -> {
                    val s = settings.value
                    val defaultType = s.defaultMediaType
                    val meta = result.metadata
                    val pickedOption = pickDefaultOption(meta, defaultType, s)
                    _uiState.update {
                        it.copy(
                            isExtracting = false,
                            metadata = meta,
                            selectedMediaType = defaultType,
                            selectedOptionId = pickedOption?.id,
                            quickJsReport = meta.quickJsReport,
                            extractionLog = meta.redactedLog,
                            extractionError = null,
                        )
                    }
                    // Metadata extraction never starts a download. The user must
                    // explicitly press the Download button after reviewing the format.
                    // This keeps Room and DownloadQueueManager uninitialized until then.
                }
                is ExtractResult.Cancelled -> {
                    _uiState.update {
                        it.copy(
                            isExtracting = false,
                            extractionError = AppError(AppErrorCode.CANCELLED),
                            extractionLog = result.redactedLog,
                        )
                    }
                }
                is ExtractResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isExtracting = false,
                            extractionError = result.error,
                            extractionLog = result.redactedLog,
                            quickJsReport = result.quickJsReport,
                        )
                    }
                }
            }
        }
    }

    fun cancelExtraction() {
        val pid = activeExtractProcessId ?: return
        viewModelScope.launch {
            container.engine.cancel(pid)
            extractJob?.cancel()
        }
    }

    fun selectMediaType(type: MediaType) {
        val meta = _uiState.value.metadata
        val s = settings.value
        val picked = meta?.let { pickDefaultOption(it, type, s) }
        _uiState.update {
            it.copy(
                selectedMediaType = type,
                selectedOptionId = picked?.id,
            )
        }
    }

    fun selectFormatOption(optionId: String) {
        _uiState.update { it.copy(selectedOptionId = optionId) }
    }

    fun toggleEmbedThumbnailAndMeta(enabled: Boolean) {
        _uiState.update { it.copy(embedThumbnailAndMeta = enabled) }
        viewModelScope.launch {
            container.settingsRepository.setEmbedThumbnailAndMetadata(enabled)
        }
    }

    fun startSelectedDownload() {
        val state = _uiState.value
        val meta = state.metadata ?: return
        val options = if (state.selectedMediaType == MediaType.VIDEO) meta.videoOptions else meta.audioOptions
        val option = options.firstOrNull { it.id == state.selectedOptionId } ?: options.firstOrNull() ?: return
        requestEnqueue(meta, option, state.embedThumbnailAndMeta)
    }

    private fun requestEnqueue(
        meta: MediaMetadata,
        option: FormatOption,
        embedThumbAndMeta: Boolean,
    ) {
        viewModelScope.launch {
            val queue = startQueueManager()
            val isDuplicate = queue.hasDuplicate(
                mediaId = meta.mediaId,
                format = option.outputExt,
                quality = option.qualityLabel,
            )
            if (isDuplicate) {
                _uiState.update {
                    it.copy(duplicatePrompt = DuplicatePrompt(meta, option, embedThumbAndMeta))
                }
            } else {
                queue.enqueueDownload(meta, option, embedThumbAndMeta)
            }
        }
    }

    fun confirmDuplicateDownload() {
        val prompt = _uiState.value.duplicatePrompt ?: return
        _uiState.update { it.copy(duplicatePrompt = null) }
        viewModelScope.launch {
            startQueueManager().enqueueDownload(
                prompt.metadata,
                prompt.option,
                prompt.embedThumbAndMeta,
            )
        }
    }

    fun dismissDuplicatePrompt() {
        _uiState.update { it.copy(duplicatePrompt = null) }
    }

    fun cancelTask(taskId: String) = startQueueManager().cancelTask(taskId)
    fun retryTask(taskId: String) = startQueueManager().retryTask(taskId)
    fun removeTask(taskId: String) = startQueueManager().removeQueueTask(taskId)
    fun clearFinished() = startQueueManager().clearFinishedTasks()

    private fun pickDefaultOption(
        meta: MediaMetadata,
        type: MediaType,
        settings: AppSettings,
    ): FormatOption? {
        return if (type == MediaType.AUDIO) {
            meta.audioOptions.firstOrNull { it.outputExt.equals(settings.defaultAudioFormat, true) }
                ?: meta.audioOptions.firstOrNull()
        } else {
            meta.videoOptions.firstOrNull { it.height != null && it.height <= settings.defaultVideoQualityHeight }
                ?: meta.videoOptions.lastOrNull()
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DownloadViewModel(container) as T
        }
    }
}
