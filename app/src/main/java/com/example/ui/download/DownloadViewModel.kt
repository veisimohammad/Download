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
import kotlinx.coroutines.yield
import kotlinx.coroutines.flow.collect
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

    private val _engineState = MutableStateFlow<EngineInitState>(EngineInitState.Initializing)
    val engineState: StateFlow<EngineInitState> = _engineState.asStateFlow()

    private val _queueTasks = MutableStateFlow<List<QueueTaskEntity>>(emptyList())
    val queueTasks: StateFlow<List<QueueTaskEntity>> = _queueTasks.asStateFlow()

    private val _pausedForMetered = MutableStateFlow(false)
    val pausedForMetered: StateFlow<Boolean> = _pausedForMetered.asStateFlow()

    private val _serviceNotice = MutableStateFlow<String?>(null)
    val serviceNotice: StateFlow<String?> = _serviceNotice.asStateFlow()
    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private var extractJob: Job? = null
    private var activeExtractProcessId: String? = null

    init {
        // Let the first Activity/Compose frame progress before constructing the
        // Room-backed queue manager, registering connectivity callbacks or
        // initializing native download runtimes.
        viewModelScope.launch {
            yield()
            val queue = container.queueManager
            queue.start()
            launch { queue.engineState.collect { _engineState.value = it } }
            launch { queue.allTasks.collect { _queueTasks.value = it } }
            launch { queue.pausedForMetered.collect { _pausedForMetered.value = it } }
            launch { queue.serviceNotice.collect { _serviceNotice.value = it } }
        }
        viewModelScope.launch {
            settings.collect { s ->
                _uiState.update { state ->
                    if (state.metadata == null) {
                        state.copy(
                            selectedMediaType = s.defaultMediaType,
                            embedThumbnailAndMeta = s.embedThumbnailAndMetadata,
                        )
                    } else state
                }
            }
        }
    }

    fun retryEngineInit() = container.queueManager.initializeEngine()

    fun consumeServiceNotice() = container.queueManager.consumeServiceNotice()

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
        if (fromPaste && settings.value.autoExtractAfterPaste && validation is UrlValidationResult.Valid) {
            extractMetadata()
        }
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
        if (engineState.value !is EngineInitState.Ready) {
            _uiState.update {
                it.copy(extractionError = AppError(AppErrorCode.ENGINE_INIT_FAILED))
            }
            return
        }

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

        if (!container.queueManager.hasActiveNetwork()) {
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
                    if (!s.askFormatEveryTime && pickedOption != null) {
                        requestEnqueue(meta, pickedOption, s.embedThumbnailAndMetadata)
                    }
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
            val isDuplicate = container.queueManager.hasDuplicate(
                mediaId = meta.mediaId,
                format = option.outputExt,
                quality = option.qualityLabel,
            )
            if (isDuplicate) {
                _uiState.update {
                    it.copy(duplicatePrompt = DuplicatePrompt(meta, option, embedThumbAndMeta))
                }
            } else {
                container.queueManager.enqueueDownload(meta, option, embedThumbAndMeta)
            }
        }
    }

    fun confirmDuplicateDownload() {
        val prompt = _uiState.value.duplicatePrompt ?: return
        _uiState.update { it.copy(duplicatePrompt = null) }
        viewModelScope.launch {
            container.queueManager.enqueueDownload(
                prompt.metadata,
                prompt.option,
                prompt.embedThumbAndMeta,
            )
        }
    }

    fun dismissDuplicatePrompt() {
        _uiState.update { it.copy(duplicatePrompt = null) }
    }

    fun cancelTask(taskId: String) = container.queueManager.cancelTask(taskId)
    fun retryTask(taskId: String) = container.queueManager.retryTask(taskId)
    fun removeTask(taskId: String) = container.queueManager.removeQueueTask(taskId)
    fun clearFinished() = container.queueManager.clearFinishedTasks()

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
