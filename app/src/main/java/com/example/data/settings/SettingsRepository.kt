package com.example.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.engine.MediaType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "mediadownloader_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_MEDIA_TYPE = stringPreferencesKey("default_media_type")
        val DEFAULT_VIDEO_QUALITY = intPreferencesKey("default_video_quality")
        val DEFAULT_AUDIO_FORMAT = stringPreferencesKey("default_audio_format")
        val CUSTOM_FOLDER_URI = stringPreferencesKey("custom_folder_uri")
        val CUSTOM_FOLDER_LABEL = stringPreferencesKey("custom_folder_label")
        val ASK_FORMAT_EVERY_TIME = booleanPreferencesKey("ask_format_every_time")
        val AUTO_EXTRACT_AFTER_PASTE = booleanPreferencesKey("auto_extract_after_paste")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent_downloads")
        val EMBED_THUMB_META = booleanPreferencesKey("embed_thumbnail_and_metadata")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val LAST_YTDLP_VERSION = stringPreferencesKey("last_ytdlp_version")
        val LAST_YTDLP_UPDATE = longPreferencesKey("last_ytdlp_update_millis")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            AppSettings(
                defaultMediaType = prefs[Keys.DEFAULT_MEDIA_TYPE]
                    ?.let { runCatching { MediaType.valueOf(it) }.getOrNull() }
                    ?: MediaType.VIDEO,
                defaultVideoQualityHeight = prefs[Keys.DEFAULT_VIDEO_QUALITY] ?: 720,
                defaultAudioFormat = prefs[Keys.DEFAULT_AUDIO_FORMAT] ?: "mp3",
                customFolderUri = prefs[Keys.CUSTOM_FOLDER_URI],
                customFolderLabel = prefs[Keys.CUSTOM_FOLDER_LABEL],
                askFormatEveryTime = prefs[Keys.ASK_FORMAT_EVERY_TIME] ?: true,
                autoExtractAfterPaste = prefs[Keys.AUTO_EXTRACT_AFTER_PASTE] ?: false,
                wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
                maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 1).coerceIn(1, 3),
                embedThumbnailAndMetadata = prefs[Keys.EMBED_THUMB_META] ?: true,
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.DARK,
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
                accentPreset = prefs[Keys.ACCENT_PRESET]
                    ?.let { runCatching { AccentPreset.valueOf(it) }.getOrNull() }
                    ?: AccentPreset.CYAN,
                languageTag = prefs[Keys.LANGUAGE_TAG] ?: "",
                notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
                lastYtDlpVersion = prefs[Keys.LAST_YTDLP_VERSION],
                lastYtDlpUpdateMillis = prefs[Keys.LAST_YTDLP_UPDATE] ?: 0L,
            )
        }

    suspend fun setDefaultMediaType(type: MediaType) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_MEDIA_TYPE] = type.name }
    }

    suspend fun setDefaultVideoQuality(height: Int) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_VIDEO_QUALITY] = height }
    }

    suspend fun setDefaultAudioFormat(format: String) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_AUDIO_FORMAT] = format }
    }

    suspend fun setCustomFolder(uri: String?, label: String?) {
        context.settingsDataStore.edit {
            if (uri.isNullOrBlank()) {
                it.remove(Keys.CUSTOM_FOLDER_URI)
                it.remove(Keys.CUSTOM_FOLDER_LABEL)
            } else {
                it[Keys.CUSTOM_FOLDER_URI] = uri
                it[Keys.CUSTOM_FOLDER_LABEL] = label ?: uri
            }
        }
    }

    suspend fun setAskFormatEveryTime(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.ASK_FORMAT_EVERY_TIME] = value }
    }

    suspend fun setAutoExtractAfterPaste(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_EXTRACT_AFTER_PASTE] = value }
    }

    suspend fun setWifiOnly(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.WIFI_ONLY] = value }
    }

    suspend fun setMaxConcurrentDownloads(count: Int) {
        context.settingsDataStore.edit { it[Keys.MAX_CONCURRENT] = count.coerceIn(1, 3) }
    }

    suspend fun setEmbedThumbnailAndMetadata(value: Boolean) {
        context.settingsDataStore.edit { it[Keys.EMBED_THUMB_META] = value }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.settingsDataStore.edit { it[Keys.ACCENT_PRESET] = preset.name }
    }

    suspend fun setLanguageTag(tag: String) {
        context.settingsDataStore.edit { it[Keys.LANGUAGE_TAG] = tag }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun recordYtDlpUpdate(version: String?, timestampMillis: Long) {
        context.settingsDataStore.edit {
            if (!version.isNullOrBlank()) it[Keys.LAST_YTDLP_VERSION] = version
            it[Keys.LAST_YTDLP_UPDATE] = timestampMillis
        }
    }

    suspend fun resetAll() {
        context.settingsDataStore.edit { it.clear() }
    }
}
