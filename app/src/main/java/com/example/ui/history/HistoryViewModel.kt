package com.example.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.db.HistoryEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryItemUi(
    val entity: HistoryEntity,
    val fileExists: Boolean,
)

data class HistoryFilterState(
    val query: String = "",
    val mediaTypeFilter: String = "", // "", "VIDEO", "AUDIO"
    val statusFilter: String = "", // "", "COMPLETED", "FAILED", "CANCELLED"
    val newestFirst: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val _filterState = MutableStateFlow(HistoryFilterState())
    val filterState: StateFlow<HistoryFilterState> = _filterState.asStateFlow()

    // Room is opened only when the History destination actually requests this flow.
    val items: StateFlow<List<HistoryItemUi>> by lazy(LazyThreadSafetyMode.NONE) {
        _filterState
            .flatMapLatest { f ->
                container.downloadDao.searchHistory(
                    query = f.query.trim(),
                    mediaType = f.mediaTypeFilter,
                    status = f.statusFilter,
                    newestFirst = f.newestFirst,
                )
            }
            .map { rows ->
                rows.map { entity ->
                    val exists = if (!entity.fileContentUri.isNullOrBlank()) {
                        container.storageManager.fileExists(entity.fileContentUri)
                    } else {
                        false
                    }
                    HistoryItemUi(entity = entity, fileExists = exists)
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    fun onQueryChange(q: String) {
        _filterState.update { it.copy(query = q) }
    }

    fun onMediaTypeFilter(type: String) {
        _filterState.update { it.copy(mediaTypeFilter = type) }
    }

    fun onStatusFilter(status: String) {
        _filterState.update { it.copy(statusFilter = status) }
    }

    fun toggleSortOrder() {
        _filterState.update { it.copy(newestFirst = !it.newestFirst) }
    }

    fun removeRecordOnly(id: Long) {
        viewModelScope.launch {
            container.downloadDao.deleteHistoryById(id)
        }
    }

    fun deleteFileAndRecord(item: HistoryEntity) {
        viewModelScope.launch {
            container.storageManager.deleteFile(item.fileContentUri)
            container.downloadDao.deleteHistoryById(item.id)
        }
    }

    fun redownload(item: HistoryEntity) {
        viewModelScope.launch {
            val queue = container.queueManager
            queue.start()
            queue.enqueueFromHistory(item)
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HistoryViewModel(container) as T
        }
    }
}
