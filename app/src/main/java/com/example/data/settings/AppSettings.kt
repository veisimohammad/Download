package com.example.data.settings

import com.example.engine.MediaType

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class AccentPreset(val hexPrimaryDark: Long, val hexPrimaryLight: Long) {
    CYAN(0xFF22D3EE, 0xFF0E7490),
    TEAL(0xFF2DD4BF, 0xFF0F766E),
    BLUE(0xFF60A5FA, 0xFF1D4ED8),
    EMERALD(0xFF34D399, 0xFF047857),
    AMBER(0xFFFBBF24, 0xFFB45309),
    ROSE(0xFFFB7185, 0xFFBE123C),
}

data class AppSettings(
    val defaultMediaType: MediaType = MediaType.VIDEO,
    val defaultVideoQualityHeight: Int = 720,
    val defaultAudioFormat: String = "mp3",
    val customFolderUri: String? = null,
    val customFolderLabel: String? = null,
    val askFormatEveryTime: Boolean = true,
    val autoExtractAfterPaste: Boolean = false,
    val wifiOnly: Boolean = false,
    val maxConcurrentDownloads: Int = 1,
    val embedThumbnailAndMetadata: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val accentPreset: AccentPreset = AccentPreset.CYAN,
    val languageTag: String = "",
    val notificationsEnabled: Boolean = true,
    val lastYtDlpVersion: String? = null,
    val lastYtDlpUpdateMillis: Long = 0L,
)
