package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.data.settings.AccentPreset
import com.example.data.settings.ThemeMode

@Composable
fun MediaDownloaderTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    accentPreset: AccentPreset = AccentPreset.CYAN,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme(
            primary = Color(accentPreset.hexPrimaryDark),
            onPrimary = Navy950,
            primaryContainer = Color(accentPreset.hexPrimaryLight).copy(alpha = 0.28f),
            onPrimaryContainer = Color(accentPreset.hexPrimaryDark),
            secondary = Teal400,
            onSecondary = Navy950,
            secondaryContainer = Teal900,
            onSecondaryContainer = Slate100,
            background = Navy950,
            onBackground = Slate100,
            surface = Navy950,
            onSurface = Slate100,
            surfaceVariant = Navy900,
            onSurfaceVariant = Slate300,
            surfaceContainerLowest = Color(0xFF080E1A),
            surfaceContainerLow = Navy900,
            surfaceContainer = Navy850,
            surfaceContainerHigh = Navy800,
            outline = Slate700,
            outlineVariant = Color(0xFF23324E),
            error = Rose400,
            onError = Navy950,
            errorContainer = Rose900,
            onErrorContainer = Rose100,
        )
        else -> lightColorScheme(
            primary = Color(accentPreset.hexPrimaryLight),
            onPrimary = Color.White,
            primaryContainer = Color(accentPreset.hexPrimaryLight).copy(alpha = 0.14f),
            onPrimaryContainer = Color(accentPreset.hexPrimaryLight),
            secondary = Teal700,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFCCFBF1),
            onSecondaryContainer = Teal900,
            background = Slate50,
            onBackground = Slate900,
            surface = Slate50,
            onSurface = Slate900,
            surfaceVariant = Slate100,
            onSurfaceVariant = Slate600,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color.White,
            surfaceContainer = Slate100,
            surfaceContainerHigh = Slate200,
            outline = Slate300,
            outlineVariant = Slate200,
            error = Rose700,
            onError = Color.White,
            errorContainer = Rose100,
            onErrorContainer = Rose900,
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
