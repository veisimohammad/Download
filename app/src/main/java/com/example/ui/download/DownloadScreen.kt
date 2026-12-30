package com.example.ui.download

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.db.QueueTaskEntity
import com.example.engine.AppError
import com.example.engine.DownloadStatus
import com.example.engine.FormatOption
import com.example.engine.MediaMetadata
import com.example.engine.MediaType
import com.example.engine.QuickJsReport
import com.example.engine.QuickJsStatus
import com.example.queue.EngineInitState
import com.example.storage.StorageManager
import com.example.ui.common.FormatUtils
import com.example.ui.common.errorStrings
import com.example.ui.common.statusLabel
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.LogMonoStyle
import kotlinx.coroutines.launch

@Composable
fun DownloadScreen(
    viewModel: DownloadViewModel,
    storageManager: () -> StorageManager,
    snackbarHostState: SnackbarHostState,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val queueTasks by viewModel.queueTasks.collectAsStateWithLifecycle()
    val pausedForMetered by viewModel.pausedForMetered.collectAsStateWithLifecycle()
    val serviceNotice by viewModel.serviceNotice.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val emptyClipMsg = stringResource(R.string.url_empty_clipboard)
    val copiedMsg = stringResource(R.string.log_copied)
    val noAppMsg = stringResource(R.string.err_no_app_found)

    val notificationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Downloads work even if denied */ }

    val legacyStorageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.startSelectedDownload()
        }
    }

    LaunchedEffect(serviceNotice) {
        serviceNotice?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeServiceNotice()
        }
    }

    val duplicate = uiState.duplicatePrompt
    if (duplicate != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDuplicatePrompt,
            title = { Text(stringResource(R.string.duplicate_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.duplicate_message,
                        duplicate.metadata.title ?: stringResource(R.string.unknown),
                        duplicate.option.qualityLabel,
                        duplicate.option.outputExt.uppercase(),
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmDuplicateDownload,
                    modifier = Modifier.testTag("duplicate_confirm_button"),
                ) {
                    Text(stringResource(R.string.duplicate_download_again))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissDuplicatePrompt,
                    modifier = Modifier.testTag("duplicate_cancel_button"),
                ) {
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "engine_banner") {
                EngineStatusBanner(
                    state = engineState,
                    onRetry = viewModel::retryEngineInit,
                )
            }

            if (pausedForMetered) {
                item(key = "wifi_paused") {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Outlined.WifiOff, contentDescription = null)
                            Text(
                                text = stringResource(R.string.notice_wifi_only_paused),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            item(key = "url_card") {
                UrlInputCard(
                    urlInput = uiState.urlInput,
                    validationError = uiState.validationError,
                    isPlaylistUrl = uiState.isPlaylistUrl,
                    isExtracting = uiState.isExtracting,
                    engineReady = engineState !is EngineInitState.Initializing,
                    onUrlChanged = { viewModel.onUrlChanged(it, fromPaste = false) },
                    onPaste = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clip = cm?.primaryClip
                        val text = if (clip != null && clip.itemCount > 0) {
                            clip.getItemAt(0)?.coerceToText(context)?.toString()
                        } else null
                        if (text.isNullOrBlank()) {
                            scope.launch { snackbarHostState.showSnackbar(emptyClipMsg) }
                        } else {
                            viewModel.onUrlChanged(text.trim(), fromPaste = true)
                        }
                    },
                    onClear = viewModel::clearUrl,
                    onExtract = viewModel::extractMetadata,
                    onCancelExtract = viewModel::cancelExtraction,
                )
            }

            val extractErr = uiState.extractionError
            if (extractErr != null) {
                item(key = "extract_error") {
                    ErrorCard(
                        error = extractErr,
                        extraLog = uiState.extractionLog,
                        quickJsReport = uiState.quickJsReport,
                        onRetry = viewModel::extractMetadata,
                        onCopy = { text ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("MediaDownloader", text))
                            scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
                        },
                    )
                }
            }

            val metadata = uiState.metadata
            if (metadata != null) {
                item(key = "metadata_card") {
                    MediaMetadataAndFormatCard(
                        metadata = metadata,
                        selectedMediaType = uiState.selectedMediaType,
                        selectedOptionId = uiState.selectedOptionId,
                        embedThumbnailAndMeta = uiState.embedThumbnailAndMeta,
                        onSelectMediaType = viewModel::selectMediaType,
                        onSelectOption = viewModel::selectFormatOption,
                        onToggleEmbed = viewModel::toggleEmbedThumbnailAndMeta,
                        onDownload = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                                legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            } else {
                                viewModel.startSelectedDownload()
                            }
                        },
                    )
                }
            }

            if (queueTasks.isNotEmpty()) {
                item(key = "queue_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.queue_title, FormatUtils.formatInt(queueTasks.size)),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        val hasFinished = queueTasks.any {
                            it.status == DownloadStatus.COMPLETED.name || it.status == DownloadStatus.CANCELLED.name
                        }
                        if (hasFinished) {
                            TextButton(
                                onClick = viewModel::clearFinished,
                                modifier = Modifier.testTag("clear_finished_queue_button"),
                            ) {
                                Text(stringResource(R.string.action_clear_finished))
                            }
                        }
                    }
                }

                items(items = queueTasks, key = { it.id }) { task ->
                    QueueTaskCard(
                        task = task,
                        onCancel = { viewModel.cancelTask(task.id) },
                        onRetry = { viewModel.retryTask(task.id) },
                        onRemove = { viewModel.removeTask(task.id) },
                        onOpen = {
                            val uri = task.fileContentUri ?: return@QueueTaskCard
                            val mime = storageManager().mimeTypeForFormat(
                                task.outputFormat,
                                task.mediaType == MediaType.AUDIO.name,
                            )
                            runCatching {
                                context.startActivity(storageManager().buildOpenIntent(uri, mime))
                            }.onFailure {
                                scope.launch { snackbarHostState.showSnackbar(noAppMsg) }
                            }
                        },
                        onShare = {
                            val uri = task.fileContentUri ?: return@QueueTaskCard
                            val mime = storageManager().mimeTypeForFormat(
                                task.outputFormat,
                                task.mediaType == MediaType.AUDIO.name,
                            )
                            runCatching {
                                val intent = storageManager().buildShareIntent(uri, mime, task.title)
                                context.startActivity(android.content.Intent.createChooser(intent, task.title))
                            }.onFailure {
                                scope.launch { snackbarHostState.showSnackbar(noAppMsg) }
                            }
                        },
                        onCopyDetails = { text ->
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("MediaDownloader", text))
                            scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
                        },
                    )
                }
            } else if (metadata == null && !uiState.isExtracting) {
                item(key = "empty_queue_hint") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp),
                            )
                            Text(
                                text = stringResource(R.string.download_empty_title),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = stringResource(R.string.download_empty_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item(key = "usage_footer") {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.usage_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun EngineStatusBanner(
    state: EngineInitState,
    onRetry: () -> Unit,
) {
    when (state) {
        EngineInitState.NotStarted -> Unit
        EngineInitState.Initializing -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = stringResource(R.string.engine_initializing),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        is EngineInitState.Ready -> {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Emerald400),
                    )
                    Text(
                        text = stringResource(
                            R.string.engine_ready_summary,
                            state.info.ytdlpVersion ?: stringResource(R.string.unknown),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        is EngineInitState.Failed -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.err_init_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = state.errorMessage,
                            style = LogMonoStyle,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.testTag("retry_engine_init_button"),
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.engine_retry))
                    }
                }
            }
        }
    }
}

@Composable
private fun UrlInputCard(
    urlInput: String,
    validationError: Boolean,
    isPlaylistUrl: Boolean,
    isExtracting: Boolean,
    engineReady: Boolean,
    onUrlChanged: (String) -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onExtract: () -> Unit,
    onCancelExtract: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.url_section_title),
                style = MaterialTheme.typography.titleMedium,
            )

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = onUrlChanged,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("url_input"),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.url_placeholder),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    isError = validationError,
                    singleLine = true,
                    trailingIcon = {
                        if (urlInput.isNotEmpty()) {
                            IconButton(
                                onClick = onClear,
                                modifier = Modifier.testTag("clear_url_button"),
                            ) {
                                Icon(Icons.Outlined.Clear, contentDescription = stringResource(R.string.url_clear))
                            }
                        }
                    },
                )
            }

            if (validationError) {
                Text(
                    text = stringResource(R.string.err_unsupported_host),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else if (isPlaylistUrl) {
                Text(
                    text = stringResource(R.string.url_playlist_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onPaste,
                    modifier = Modifier.testTag("paste_url_button"),
                ) {
                    Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.url_paste))
                }
                if (isExtracting) {
                    Button(
                        onClick = onCancelExtract,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cancel_extract_button"),
                    ) {
                        Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_cancel))
                    }
                } else {
                    Button(
                        onClick = onExtract,
                        enabled = engineReady && urlInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("fetch_info_button"),
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_fetch_info))
                    }
                }
            }

            if (isExtracting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = stringResource(R.string.status_extracting),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaMetadataAndFormatCard(
    metadata: MediaMetadata,
    selectedMediaType: MediaType,
    selectedOptionId: String?,
    embedThumbnailAndMeta: Boolean,
    onSelectMediaType: (MediaType) -> Unit,
    onSelectOption: (String) -> Unit,
    onToggleEmbed: (Boolean) -> Unit,
    onDownload: () -> Unit,
) {
    val unknown = stringResource(R.string.unknown)
    val options = if (selectedMediaType == MediaType.VIDEO) metadata.videoOptions else metadata.audioOptions
    val selectedOption = options.firstOrNull { it.id == selectedOptionId } ?: options.firstOrNull()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!metadata.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = metadata.thumbnailUrl,
                    contentDescription = metadata.title ?: unknown,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                )
            }

            Text(
                text = metadata.title ?: unknown,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = metadata.uploader ?: unknown,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = metadata.durationSeconds?.let { FormatUtils.formatDuration(it) } ?: unknown,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = metadata.containerExt?.uppercase() ?: unknown,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (metadata.quickJsReport.status == QuickJsStatus.MISSING_RUNTIME_ERROR) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = stringResource(R.string.quickjs_error_missing),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedMediaType == MediaType.VIDEO,
                    onClick = { onSelectMediaType(MediaType.VIDEO) },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    icon = { Icon(Icons.Outlined.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("type_video_button"),
                ) {
                    Text(stringResource(R.string.media_type_video))
                }
                SegmentedButton(
                    selected = selectedMediaType == MediaType.AUDIO,
                    onClick = { onSelectMediaType(MediaType.AUDIO) },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { Icon(Icons.Outlined.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("type_audio_button"),
                ) {
                    Text(stringResource(R.string.media_type_audio))
                }
            }

            if (options.isEmpty()) {
                Text(
                    text = stringResource(R.string.no_formats_available),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    options.forEach { option ->
                        val sizePart = option.estimatedSizeBytes?.let { " • ~${FormatUtils.formatBytes(it)}" }.orEmpty()
                        val tag = when {
                            option.requiresConversion -> " (${stringResource(R.string.format_converts)})"
                            option.requiresMerge -> " (${stringResource(R.string.format_merges)})"
                            else -> ""
                        }
                        FilterChip(
                            selected = selectedOption?.id == option.id,
                            onClick = { onSelectOption(option.id) },
                            label = { Text("${option.qualityLabel}$sizePart$tag") },
                            modifier = Modifier.testTag("format_chip_${option.id}"),
                        )
                    }
                }
            }

            if (selectedMediaType == MediaType.AUDIO) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Checkbox(
                        checked = embedThumbnailAndMeta,
                        onCheckedChange = onToggleEmbed,
                        modifier = Modifier.testTag("embed_thumb_checkbox"),
                    )
                    Text(
                        text = stringResource(R.string.audio_embed_thumb_meta),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Button(
                onClick = onDownload,
                enabled = selectedOption != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("start_download_button"),
            ) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_start_download))
            }
        }
    }
}

@Composable
private fun QueueTaskCard(
    task: QueueTaskEntity,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onCopyDetails: (String) -> Unit,
) {
    val status = runCatching { DownloadStatus.valueOf(task.status) }.getOrDefault(DownloadStatus.FAILED)
    var showTechDetails by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                if (!task.thumbnailPath.isNullOrBlank()) {
                    AsyncImage(
                        model = task.thumbnailPath,
                        contentDescription = task.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 76.dp, height = 46.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${task.quality} • ${task.outputFormat.uppercase()} • ${statusLabel(status)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = when (status) {
                            DownloadStatus.COMPLETED -> Emerald400
                            DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
                            DownloadStatus.CANCELLED -> Amber400
                            else -> MaterialTheme.colorScheme.primary
                        },
                    )
                }
                if (!status.isActive) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.testTag("remove_queue_${task.id}"),
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_remove_record),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (status.isActive) {
                if (status == DownloadStatus.DOWNLOADING && task.progressPercent >= 0f) {
                    LinearProgressIndicator(
                        progress = { (task.progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                val metaParts = buildList {
                    if (status == DownloadStatus.DOWNLOADING && task.progressPercent >= 0f) {
                        add("${task.progressPercent.toInt()}%")
                    }
                    if (task.downloadedBytes > 0L && task.totalBytes > 0L) {
                        add("${FormatUtils.formatBytes(task.downloadedBytes)} / ${FormatUtils.formatBytes(task.totalBytes)}")
                    }
                    task.speedText?.let { add(it) }
                    task.etaSeconds?.takeIf { it > 0L }?.let { add("ETA ${FormatUtils.formatDuration(it)}") }
                }
                if (metaParts.isNotEmpty()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = metaParts.joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("cancel_task_${task.id}"),
                    ) {
                        Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }

            if (status == DownloadStatus.COMPLETED && !task.fileContentUri.isNullOrBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpen, modifier = Modifier.testTag("open_task_${task.id}")) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_open))
                    }
                    OutlinedButton(onClick = onShare, modifier = Modifier.testTag("share_task_${task.id}")) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_share))
                    }
                }
            }

            if (status == DownloadStatus.FAILED || status == DownloadStatus.CANCELLED) {
                val errUi = errorStrings(task.errorCode)
                Text(
                    text = if (status == DownloadStatus.FAILED) "${errUi.message} ${errUi.suggestion}" else errUi.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRetry, modifier = Modifier.testTag("retry_task_${task.id}")) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_retry))
                    }
                    if (!task.technicalDetails.isNullOrBlank()) {
                        TextButton(onClick = { showTechDetails = !showTechDetails }) {
                            Icon(
                                if (showTechDetails) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(stringResource(R.string.technical_details))
                        }
                    }
                }
                AnimatedVisibility(visible = showTechDetails && !task.technicalDetails.isNullOrBlank()) {
                    TechnicalLogBox(
                        text = task.technicalDetails.orEmpty(),
                        onCopy = { onCopyDetails(task.technicalDetails.orEmpty()) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ErrorCard(
    error: AppError,
    extraLog: List<String>,
    quickJsReport: QuickJsReport,
    onRetry: () -> Unit,
    onCopy: (String) -> Unit,
) {
    val errUi = errorStrings(error.code.name)
    var expanded by remember { mutableStateOf(false) }
    val details = buildString {
        if (!error.technicalDetails.isNullOrBlank()) appendLine(error.technicalDetails)
        if (quickJsReport.evidenceLines.isNotEmpty()) {
            appendLine("--- QuickJS Evidence ---")
            quickJsReport.evidenceLines.forEach { appendLine(it) }
        }
        if (extraLog.isNotEmpty()) {
            appendLine("--- Redacted Log ---")
            extraLog.takeLast(60).forEach { appendLine(it) }
        }
    }.trim()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = errUi.message,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Text(
                text = errUi.suggestion,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (error.code.retryable) {
                    Button(onClick = onRetry, modifier = Modifier.testTag("retry_extract_button")) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_retry))
                    }
                }
                if (details.isNotBlank()) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Icon(
                            if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(stringResource(R.string.technical_details))
                    }
                }
            }
            AnimatedVisibility(visible = expanded && details.isNotBlank()) {
                TechnicalLogBox(text = details, onCopy = { onCopy(details) })
            }
        }
    }
}

@Composable
fun TechnicalLogBox(
    text: String,
    onCopy: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp),
            ) {
                Text(
                    text = text,
                    style = LogMonoStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        OutlinedButton(onClick = onCopy) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_copy_log))
        }
    }
}
