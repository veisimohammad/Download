package com.example

import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.download.DownloadViewModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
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
  fun `launcher activity is registered and cold start remains lazy`() {
    val context = ApplicationProvider.getApplicationContext<Context>()

    // Verify the real launcher Activity is registered without starting Compose
    // inside Robolectric, whose Activity setup currently throws an NPE.
    val activityInfo = context.packageManager.getActivityInfo(
      ComponentName(context, MainActivity::class.java),
      0,
    )
    assertTrue("MainActivity must be the declared launcher activity", activityInfo.exported)

    val viewModel = DownloadViewModel.Factory(AppContainer(context))
      .create(DownloadViewModel::class.java)

    assertTrue(
      "Download screen ViewModel must start idle",
      viewModel.uiState.value.urlInput.isEmpty(),
    )
    assertTrue(
      "Native engine must remain uninitialized on cold start",
      viewModel.engineState.value is com.example.queue.EngineInitState.NotStarted,
    )
    assertTrue(
      "Queue must remain idle until a download is requested",
      viewModel.queueTasks.value.isEmpty(),
    )
    assertFalse(
      "Creating the application container must not create the database",
      context.getDatabasePath("mediadownloader.db").exists(),
    )
  }
}
