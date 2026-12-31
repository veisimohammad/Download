package com.example.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.settings.AccentPreset
import com.example.data.settings.AppSettings
import com.example.data.settings.ThemeMode
import com.example.engine.MediaType
import com.example.engine.UpdateEngineResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed class YtDlpUpdateUiState {
    data object Idle : YtDlpUpdateUiState()
    data object Updating : YtDlpUpdateUiState()
    data class Updated(val version: String?) : YtDlpUpdateUiState()
    data class UpToDate(val version: String?) : YtDlpUpdateUiState()
    data class Failed(val errorCode: String) : YtDlpUpdateUiState()
}

class SettingsViewModel(
    private val container: AppContainer,
) : ViewModel() {

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    private val _availableBytes = MutableStateFlow(container.storageManager.getAvailableBytes())
    val availableBytes: StateFlow<Long> = _availableBytes.asStateFlow()

    private val _updateState = MutableStateFlow<YtDlpUpdateUiState>(YtDlpUpdateUiState.Idle)
    val updateState: StateFlow<YtDlpUpdateUiState> = _updateState.asStateFlow()

    fun refreshStorage() {
        _availableBytes.value = container.storageManager.getAvailableBytes()
    }

    fun setDefaultMediaType(type: MediaType) = viewModelScope.launch {
        container.settingsRepository.setDefaultMediaType(type)
    }

    fun setDefaultVideoQuality(height: Int) = viewModelScope.launch {
        container.settingsRepository.setDefaultVideoQuality(height)
    }

    fun setDefaultAudioFormat(format: String) = viewModelScope.launch {
        container.settingsRepository.setDefaultAudioFormat(format)
    }

    fun setCustomFolder(uri: Uri?, label: String?) = viewModelScope.launch {
        container.settingsRepository.setCustomFolder(uri?.toString(), label)
    }

    fun setAskFormatEveryTime(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setAskFormatEveryTime(enabled)
    }

    fun setAutoExtractAfterPaste(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setAutoExtractAfterPaste(enabled)
    }

    fun setWifiOnly(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setWifiOnly(enabled)
    }

    fun setMaxConcurrentDownloads(count: Int) = viewModelScope.launch {
        container.settingsRepository.setMaxConcurrentDownloads(count)
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch {
        container.settingsRepository.setThemeMode(mode)
    }

    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setDynamicColor(enabled)
    }

    fun setAccentPreset(preset: AccentPreset) = viewModelScope.launch {
        container.settingsRepository.setAccentPreset(preset)
    }

    fun setLanguageTag(tag: String) = viewModelScope.launch {
        container.settingsRepository.setLanguageTag(tag)
    }

    fun setNotificationsEnabled(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.setNotificationsEnabled(enabled)
    }

    fun clearCompletedHistory() = viewModelScope.launch {
        container.downloadDao.clearCompletedHistory()
    }

    fun resetSettings() = viewModelScope.launch {
        container.settingsRepository.resetAll()
    }

    fun updateYtDlp() {
        if (_updateState.value is YtDlpUpdateUiState.Updating) return
        _updateState.value = YtDlpUpdateUiState.Updating
        viewModelScope.launch {
            val initialized = container.engine.initialize()
            if (initialized.isFailure) {
                _updateState.value = YtDlpUpdateUiState.Failed(
                    com.example.engine.AppErrorCode.ENGINE_INIT_FAILED.name,
                )
                return@launch
            }
            when (val res = container.engine.updateYtDlp()) {
                is UpdateEngineResult.Updated -> {
                    container.settingsRepository.recordYtDlpUpdate(res.newVersion, System.currentTimeMillis())
                    _updateState.value = YtDlpUpdateUiState.Updated(res.newVersion)
                }
                is UpdateEngineResult.AlreadyUpToDate -> {
                    container.settingsRepository.recordYtDlpUpdate(res.currentVersion, System.currentTimeMillis())
                    _updateState.value = YtDlpUpdateUiState.UpToDate(res.currentVersion)
                }
                is UpdateEngineResult.Failed -> {
                    _updateState.value = YtDlpUpdateUiState.Failed(res.error.code.name)
                }
            }
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(container) as T
        }
    }
}
