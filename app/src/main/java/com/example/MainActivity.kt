package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import com.example.data.settings.AccentPreset
import com.example.data.settings.ThemeMode
import com.example.ui.MainAppScaffold
import com.example.ui.download.DownloadViewModel
import com.example.ui.theme.MediaDownloaderTheme

/**
 * Production application entry point.
 *
 * The dependency container and its services remain lazy. Opening the app renders
 * the real navigation and download UI without initializing Room, DataStore,
 * the queue manager, or native download runtimes until the user requests them.
 */
class MainActivity : ComponentActivity() {

    internal lateinit var diagnosticDownloadViewModel: DownloadViewModel
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as MediaDownloaderApplication
        diagnosticDownloadViewModel = ViewModelProvider(
            this,
            DownloadViewModel.Factory(app.container),
        )[DownloadViewModel::class.java]

        setContent {
            MediaDownloaderTheme(
                themeMode = ThemeMode.DARK,
                dynamicColor = false,
                accentPreset = AccentPreset.CYAN,
            ) {
                MainAppScaffold(
                    container = app.container,
                    downloadViewModel = diagnosticDownloadViewModel,
                )
            }
        }
    }
}
