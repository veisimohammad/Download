package com.example.ui.settings

import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.settings.AccentPreset
import com.example.data.settings.ThemeMode
import com.example.engine.MediaType
import com.example.ui.common.FormatUtils
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val availableBytes by viewModel.availableBytes.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showClearDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    val clearedMsg = stringResource(R.string.msg_completed_cleared)
    val resetMsg = stringResource(R.string.msg_settings_reset)

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            } catch (_: SecurityException) {
            }
            val label = DocumentFile.fromTreeUri(context, uri)?.name ?: uri.lastPathSegment ?: uri.toString()
            viewModel.setCustomFolder(uri, label)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshStorage()
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.settings_clear_completed)) },
            text = { Text(stringResource(R.string.confirm_clear_completed_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearCompletedHistory()
                        showClearDialog = false
                        scope.launch { snackbarHostState.showSnackbar(clearedMsg) }
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.settings_reset)) },
            text = { Text(stringResource(R.string.confirm_reset_settings_desc)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        viewModel.resetSettings()
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
                        showResetDialog = false
                        scope.launch { snackbarHostState.showSnackbar(resetMsg) }
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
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
            item(key = "defaults") {
                SettingsCard(title = stringResource(R.string.settings_section_defaults)) {
                    Text(stringResource(R.string.settings_default_type), style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.defaultMediaType == MediaType.VIDEO,
                            onClick = { viewModel.setDefaultMediaType(MediaType.VIDEO) },
                            label = { Text(stringResource(R.string.media_type_video)) },
                        )
                        FilterChip(
                            selected = settings.defaultMediaType == MediaType.AUDIO,
                            onClick = { viewModel.setDefaultMediaType(MediaType.AUDIO) },
                            label = { Text(stringResource(R.string.media_type_audio)) },
                        )
                    }

                    Text(stringResource(R.string.settings_default_quality), style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2160, 1440, 1080, 720, 480, 360).forEach { h ->
                            FilterChip(
                                selected = settings.defaultVideoQualityHeight == h,
                                onClick = { viewModel.setDefaultVideoQuality(h) },
                                label = { Text("${h}p") },
                            )
                        }
                    }

                    Text(stringResource(R.string.settings_default_audio), style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("mp3", "m4a").forEach { fmt ->
                            FilterChip(
                                selected = settings.defaultAudioFormat == fmt,
                                onClick = { viewModel.setDefaultAudioFormat(fmt) },
                                label = { Text(fmt.uppercase()) },
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ToggleRow(
                        label = stringResource(R.string.settings_ask_format),
                        checked = settings.askFormatEveryTime,
                        onCheckedChange = viewModel::setAskFormatEveryTime,
                        testTag = "switch_ask_format",
                    )
                    ToggleRow(
                        label = stringResource(R.string.settings_auto_extract),
                        checked = settings.autoExtractAfterPaste,
                        onCheckedChange = viewModel::setAutoExtractAfterPaste,
                        testTag = "switch_auto_extract",
                    )
                }
            }

            item(key = "queue_network") {
                SettingsCard(title = stringResource(R.string.settings_section_queue)) {
                    ToggleRow(
                        label = stringResource(R.string.settings_wifi_only),
                        checked = settings.wifiOnly,
                        onCheckedChange = viewModel::setWifiOnly,
                        testTag = "switch_wifi_only",
                    )
                    Text(
                        text = stringResource(
                            R.string.settings_concurrent_fmt,
                            FormatUtils.formatInt(settings.maxConcurrentDownloads),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Slider(
                        value = settings.maxConcurrentDownloads.toFloat(),
                        onValueChange = { viewModel.setMaxConcurrentDownloads(it.toInt()) },
                        valueRange = 1f..3f,
                        steps = 1,
                        modifier = Modifier.testTag("slider_concurrent"),
                    )
                    ToggleRow(
                        label = stringResource(R.string.settings_notifications),
                        checked = settings.notificationsEnabled,
                        onCheckedChange = viewModel::setNotificationsEnabled,
                        testTag = "switch_notifications",
                    )
                }
            }

            item(key = "storage") {
                SettingsCard(title = stringResource(R.string.settings_section_storage)) {
                    Text(
                        text = settings.customFolderLabel
                            ?: stringResource(R.string.settings_default_folder_name),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(
                            R.string.settings_available_storage,
                            FormatUtils.formatBytes(availableBytes),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { folderPicker.launch(null) },
                            modifier = Modifier.testTag("choose_folder_button"),
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.settings_choose_folder))
                        }
                        if (!settings.customFolderUri.isNullOrBlank()) {
                            TextButton(onClick = { viewModel.setCustomFolder(null, null) }) {
                                Text(stringResource(R.string.settings_use_default_folder))
                            }
                        }
                    }
                }
            }

            item(key = "appearance") {
                SettingsCard(title = stringResource(R.string.settings_section_appearance)) {
                    Text(stringResource(R.string.settings_theme_label), style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.themeMode == ThemeMode.SYSTEM,
                            onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                            label = { Text(stringResource(R.string.lang_system)) },
                        )
                        FilterChip(
                            selected = settings.themeMode == ThemeMode.LIGHT,
                            onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) },
                            label = { Text(stringResource(R.string.theme_light)) },
                        )
                        FilterChip(
                            selected = settings.themeMode == ThemeMode.DARK,
                            onClick = { viewModel.setThemeMode(ThemeMode.DARK) },
                            label = { Text(stringResource(R.string.theme_dark)) },
                        )
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        ToggleRow(
                            label = stringResource(R.string.settings_dynamic_color),
                            checked = settings.dynamicColor,
                            onCheckedChange = viewModel::setDynamicColor,
                            testTag = "switch_dynamic_color",
                        )
                    }

                    Text(stringResource(R.string.settings_accent_color), style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AccentPreset.entries.forEach { preset ->
                            val isSelected = settings.accentPreset == preset && !settings.dynamicColor
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.hexPrimaryDark))
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .clickable {
                                        viewModel.setDynamicColor(false)
                                        viewModel.setAccentPreset(preset)
                                    },
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(stringResource(R.string.settings_language_label), style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val activeTag = remember {
                            val loc = AppCompatDelegate.getApplicationLocales()
                            if (loc.isEmpty) "" else loc.toLanguageTags()
                        }
                        listOf(
                            "" to stringResource(R.string.lang_system),
                            "en" to stringResource(R.string.lang_en),
                            "fa" to stringResource(R.string.lang_fa),
                        ).forEach { (tag, label) ->
                            FilterChip(
                                selected = if (tag.isEmpty()) activeTag.isEmpty() else activeTag.startsWith(tag),
                                onClick = {
                                    viewModel.setLanguageTag(tag)
                                    val list = if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                                    else LocaleListCompat.forLanguageTags(tag)
                                    AppCompatDelegate.setApplicationLocales(list)
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("settings_lang_${tag.ifEmpty { "sys" }}"),
                            )
                        }
                    }
                }
            }

            item(key = "engine_update") {
                SettingsCard(title = stringResource(R.string.settings_section_engine)) {
                    Text(
                        text = stringResource(
                            R.string.settings_ytdlp_version,
                            settings.lastYtDlpVersion ?: stringResource(R.string.unknown),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (settings.lastYtDlpUpdateMillis > 0L) {
                        Text(
                            text = stringResource(
                                R.string.settings_ytdlp_last_update,
                                FormatUtils.formatDateTime(settings.lastYtDlpUpdateMillis),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    when (val st = updateState) {
                        YtDlpUpdateUiState.Updating -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text(stringResource(R.string.ytdlp_updating))
                            }
                        }
                        is YtDlpUpdateUiState.Updated -> {
                            Text(
                                text = stringResource(R.string.ytdlp_updated, st.version ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        is YtDlpUpdateUiState.UpToDate -> {
                            Text(
                                text = stringResource(R.string.ytdlp_up_to_date),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        is YtDlpUpdateUiState.Failed -> {
                            Text(
                                text = stringResource(R.string.ytdlp_update_failed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        YtDlpUpdateUiState.Idle -> Unit
                    }
                    Button(
                        onClick = viewModel::updateYtDlp,
                        enabled = updateState !is YtDlpUpdateUiState.Updating,
                        modifier = Modifier.testTag("update_ytdlp_button"),
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_update_ytdlp))
                    }
                }
            }

            item(key = "maintenance") {
                SettingsCard(title = stringResource(R.string.settings_section_maintenance)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showClearDialog = true },
                            modifier = Modifier.testTag("clear_completed_button"),
                        ) {
                            Text(stringResource(R.string.settings_clear_completed))
                        }
                        OutlinedButton(
                            onClick = { showResetDialog = true },
                            modifier = Modifier.testTag("reset_settings_button"),
                        ) {
                            Text(stringResource(R.string.settings_reset))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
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
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}
