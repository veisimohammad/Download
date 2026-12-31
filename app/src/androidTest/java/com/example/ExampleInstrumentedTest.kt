package com.example

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {

    @Test
    fun applicationContextUsesExpectedPackage() {
        val appContext = androidx.test.platform.app.InstrumentationRegistry
            .getInstrumentation().targetContext
        assertEquals(BuildConfig.APPLICATION_ID, appContext.packageName)
    }

    @Test
    fun launcherActivityStartsAndReachesResumedState() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertEquals(false, activity.isFinishing)
                assertEquals(false, activity.isDestroyed)

                // Cold start must not open persistent features before user action.
                assertFalse(activity.getDatabasePath("mediadownloader.db").exists())
                assertFalse(
                    File(activity.filesDir, "datastore/mediadownloader_settings.preferences").exists(),
                )
            }
        }
    }
}
