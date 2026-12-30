package com.example.ui.history

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.HistoryEntity
import com.example.engine.DownloadStatus
import com.example.engine.MediaType
import com.example.storage.StorageManager
import com.example.ui.common.FormatUtils
import com.example.ui.common.statusLabel
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    storageManager: StorageManager,
    snackbarHostState: SnackbarHostState,
    onRedownloadTriggered: () -> Unit,
) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val filters by viewModel.filterState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val noAppMsg = stringResource(R.string.err_no_app_found)

    var deleteFileTarget by remember { mutableStateOf<HistoryEntity?>(null) }

    val targetToDelete = deleteFileTarget
    if (targetToDelete != null) {
        AlertDialog(
            onDismissRequest = { deleteFileTarget = null },
            title = { Text(stringResource(R.string.delete_file_confirm_title)) },
            text = { Text(stringResource(R.string.delete_file_confirm_desc, targetToDelete.title)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        viewModel.deleteFileAndRecord(targetToDelete)
                        deleteFileTarget = null
                    },
                    modifier = Modifier.testTag("confirm_delete_file_button"),
                ) {
                    Text(stringResource(R.string.action_delete_file))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteFileTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "search_bar") {
                OutlinedTextField(
                    value = filters.query,
                    onValueChange = viewModel::onQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_search_input"),
                    placeholder = { Text(stringResource(R.string.history_search_hint)) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (filters.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(Icons.Outlined.Clear, contentDescription = stringResource(R.string.url_clear))
                            }
                        }
                    },
                )
            }

            item(key = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FilterChip(
                            selected = filters.mediaTypeFilter.isEmpty(),
                            onClick = { viewModel.onMediaTypeFilter("") },
                            label = { Text(stringResource(R.string.filter_all)) },
                        )
                        FilterChip(
                            selected = filters.mediaTypeFilter == MediaType.VIDEO.name,
                            onClick = { viewModel.onMediaTypeFilter(MediaType.VIDEO.name) },
                            label = { Text(stringResource(R.string.media_type_video)) },
                        )
                        FilterChip(
                            selected = filters.mediaTypeFilter == MediaType.AUDIO.name,
                            onClick = { viewModel.onMediaTypeFilter(MediaType.AUDIO.name) },
                            label = { Text(stringResource(R.string.media_type_audio)) },
                        )
                        FilterChip(
                            selected = filters.statusFilter == DownloadStatus.COMPLETED.name,
                            onClick = {
                                viewModel.onStatusFilter(
                                    if (filters.statusFilter == DownloadStatus.COMPLETED.name) ""
                                    else DownloadStatus.COMPLETED.name,
                                )
                            },
                            label = { Text(stringResource(R.string.status_completed)) },
                        )
                        FilterChip(
                            selected = filters.statusFilter == DownloadStatus.FAILED.name,
                            onClick = {
                                viewModel.onStatusFilter(
                                    if (filters.statusFilter == DownloadStatus.FAILED.name) ""
                                    else DownloadStatus.FAILED.name,
                                )
                            },
                            label = { Text(stringResource(R.string.status_failed)) },
                        )
                        FilterChip(
                            selected = filters.statusFilter == DownloadStatus.CANCELLED.name,
                            onClick = {
                                viewModel.onStatusFilter(
                                    if (filters.statusFilter == DownloadStatus.CANCELLED.name) ""
                                    else DownloadStatus.CANCELLED.name,
                                )
                            },
                            label = { Text(stringResource(R.string.status_cancelled)) },
                        )
                    }
                    TextButton(
                        onClick = viewModel::toggleSortOrder,
                        modifier = Modifier.testTag("history_sort_button"),
                    ) {
                        Icon(Icons.Outlined.Sort, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (filters.newestFirst) stringResource(R.string.sort_newest)
                            else stringResource(R.string.sort_oldest),
                        )
                    }
                }
            }

            if (items.isEmpty()) {
                item(key = "history_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Outlined.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp),
                        )
                        Text(
                            text = stringResource(R.string.history_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.history_empty_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(items = items, key = { it.entity.id }) { row ->
                    val item = row.entity
                    val status = runCatching { DownloadStatus.valueOf(item.status) }.getOrDefault(DownloadStatus.FAILED)

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (!item.thumbnailPath.isNullOrBlank()) {
                                    AsyncImage(
                                        model = item.thumbnailPath,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 80.dp, height = 50.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${item.quality} • ${item.format.uppercase()} • ${
                                            if (item.fileSizeBytes > 0) FormatUtils.formatBytes(item.fileSizeBytes)
                                            else stringResource(R.string.unknown)
                                        }",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = statusLabel(status),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = when (status) {
                                                DownloadStatus.COMPLETED -> Emerald400
                                                DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
                                                DownloadStatus.CANCELLED -> Amber400
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                        if (status == DownloadStatus.COMPLETED && !row.fileExists) {
                                            Text(
                                                text = stringResource(R.string.history_file_missing),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                    Text(
                                        text = FormatUtils.formatDateTime(item.createdAt),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (status == DownloadStatus.COMPLETED && row.fileExists && !item.fileContentUri.isNullOrBlank()) {
                                    val mime = storageManager.mimeTypeForFormat(
                                        item.format,
                                        item.mediaType == MediaType.AUDIO.name,
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(storageManager.buildOpenIntent(item.fileContentUri, mime))
                                            }.onFailure {
                                                scope.launch { snackbarHostState.showSnackbar(noAppMsg) }
                                            }
                                        },
                                    ) {
                                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.action_open))
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                val intent = storageManager.buildShareIntent(item.fileContentUri, mime, item.title)
                                                context.startActivity(Intent.createChooser(intent, item.title))
                                            }.onFailure {
                                                scope.launch { snackbarHostState.showSnackbar(noAppMsg) }
                                            }
                                        },
                                    ) {
                                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.action_share))
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        viewModel.redownload(item)
                                        onRedownloadTriggered()
                                    },
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_download_again))
                                }
                                TextButton(onClick = { viewModel.removeRecordOnly(item.id) }) {
                                    Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_remove_record))
                                }
                                if (status == DownloadStatus.COMPLETED && row.fileExists && !item.fileContentUri.isNullOrBlank()) {
                                    TextButton(onClick = { deleteFileTarget = item }) {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            stringResource(R.string.action_delete_file),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
