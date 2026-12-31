package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `main activity launches the real application navigation`() {
    val activity = Robolectric.buildActivity(MainActivity::class.java)
      .setup()
      .get()

    val content = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
    assertTrue("Activity content must be attached", content.childCount > 0)
    assertTrue(
      "Download screen ViewModel must start idle",
      activity.diagnosticDownloadViewModel.uiState.value.urlInput.isEmpty(),
    )
    assertFalse(
      "Native engine must remain uninitialized on cold start",
      activity.diagnosticDownloadViewModel.engineState.value !is
        com.example.queue.EngineInitState.NotStarted,
    )
    assertTrue(
      "Queue must remain idle until a download is requested",
      activity.diagnosticDownloadViewModel.queueTasks.value.isEmpty(),
    )
    assertFalse(
      "Opening the home screen must not create the database",
      activity.getDatabasePath("mediadownloader.db").exists(),
    )
  }
}
