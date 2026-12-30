package com.example

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView

/**
 * Temporary diagnostic launcher.
 *
 * Keep this Activity isolated: no Compose, ViewModels, AppContainer,
 * navigation, database, DataStore, download queue, or native engines.
 */
class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val message = TextView(this).apply {
            text = "MediaDownloader\n\nصفحه آزمایشی اجرا شد"
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }

        setContentView(
            FrameLayout(this).apply {
                addView(
                    message,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    ),
                )
            },
        )
    }
}
