package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import com.example.data.settings.AccentPreset
import com.example.data.settings.ThemeMode
import com.example.ui.download.DownloadViewModel
import com.example.ui.theme.MediaDownloaderTheme

/**
 * Diagnostic stage 3:
 * Validate Activity + Compose + theme + DownloadViewModel construction/state.
 *
 * AppContainer itself is created lazily, but this stage must not access Room,
 * DataStore, the queue manager, storage, notifications, or native download engines.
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
                val uiState by diagnosticDownloadViewModel.uiState.collectAsState()

                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "MediaDownloader\n\nمرحله سوم آزمایش اجرا شد\n" +
                                "ViewModel فعال است\n" +
                                "ورودی لینک: " + if (uiState.urlInput.isBlank()) "خالی" else "ثبت شده"
                        )
                    }
                }
            }
        }
    }
}
