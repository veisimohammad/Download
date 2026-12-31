package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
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
  fun `diagnostic activity launches compose content without feature container`() {
    val activity = Robolectric.buildActivity(MainActivity::class.java)
      .setup()
      .get()

    val content = activity.findViewById<android.view.ViewGroup>(android.R.id.content)
    assertTrue("Activity content must be attached", content.childCount > 0)
  }

  @Test
  fun `diagnostic activity creates download viewmodel with idle in-memory state`() {
    val activity = Robolectric.buildActivity(MainActivity::class.java)
      .setup()
      .get()

    val state = activity.diagnosticDownloadViewModel.uiState.value
    assertEquals("", state.urlInput)
    assertEquals(false, state.isExtracting)
    assertEquals(null, state.metadata)
    assertTrue(
      "Engine must remain uninitialized until an explicit valid extraction request",
      activity.diagnosticDownloadViewModel.engineState.value is
        com.example.queue.EngineInitState.NotStarted
    )
    assertTrue(
      "Queue tasks must remain an empty in-memory list",
      activity.diagnosticDownloadViewModel.queueTasks.value.isEmpty()
    )
  }
}
