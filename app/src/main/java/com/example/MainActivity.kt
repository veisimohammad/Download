package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MainAppScaffold
import com.example.ui.download.DownloadViewModel
import com.example.ui.history.HistoryViewModel
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.MediaDownloaderTheme
import com.example.data.settings.AccentPreset
import com.example.data.settings.ThemeMode

class MainActivity : AppCompatActivity() {

    private val appContainer: AppContainer
        get() = (application as MediaDownloaderApplication).container

    private val downloadViewModel: DownloadViewModel by viewModels {
        DownloadViewModel.Factory(appContainer)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleSendIntent(intent)
        setContent {
            // Keep the cold-start path UI-only. Preferences, storage, Room,
            // queue and native runtimes are opened only from their feature actions.
            MediaDownloaderTheme(
                themeMode = ThemeMode.DARK,
                dynamicColor = false,
                accentPreset = AccentPreset.CYAN,
            ) {
                MainAppScaffold(
                    container = appContainer,
                    downloadViewModel = downloadViewModel,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSendIntent(intent)
    }

    private fun handleSendIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            downloadViewModel.onSharedText(sharedText)
        }
    }
}
