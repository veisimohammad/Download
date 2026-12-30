package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.data.settings.AccentPreset
import com.example.data.settings.ThemeMode
import com.example.ui.theme.MediaDownloaderTheme

/**
 * Diagnostic stage 2:
 * Validate ComponentActivity + Compose + app theme only.
 *
 * Do not access AppContainer, ViewModels, navigation, Room, DataStore,
 * download queue, storage, notifications, or native download engines here.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MediaDownloaderTheme(
                themeMode = ThemeMode.DARK,
                dynamicColor = false,
                accentPreset = AccentPreset.CYAN,
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("MediaDownloader\n\nمرحله دوم آزمایش اجرا شد")
                    }
                }
            }
        }
    }
}
