package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.HistoryEntity
import com.example.data.db.QueueTaskEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HistoryDaoRobolectricTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun searchFilterAndSortHistory() = runBlocking {
        val dao = db.downloadDao()
        dao.insertHistory(
            HistoryEntity(
                title = "Kotlin Coroutines Guide",
                thumbnailPath = null,
                originalUrl = "https://youtu.be/aaa",
                mediaId = "aaa",
                createdAt = 100L,
                fileContentUri = "content://downloads/1",
                fileSizeBytes = 1024L,
                quality = "720p",
                mediaType = "VIDEO",
                format = "mp4",
                status = "COMPLETED",
                errorCode = null,
                errorMessage = null,
                technicalDetails = null,
                formatSelector = "best",
                embedThumbnailAndMeta = false,
            ),
        )
        dao.insertHistory(
            HistoryEntity(
                title = "Persian Podcast Episode",
                thumbnailPath = null,
                originalUrl = "https://youtu.be/bbb",
                mediaId = "bbb",
                createdAt = 200L,
                fileContentUri = null,
                fileSizeBytes = 0L,
                quality = "MP3",
                mediaType = "AUDIO",
                format = "mp3",
                status = "FAILED",
                errorCode = "NO_NETWORK",
                errorMessage = null,
                technicalDetails = null,
                formatSelector = "bestaudio",
                embedThumbnailAndMeta = true,
            ),
        )

        val newest = dao.searchHistory("", "", "", newestFirst = true).first()
        assertEquals(2, newest.size)
        assertEquals("bbb", newest[0].mediaId)

        val oldest = dao.searchHistory("", "", "", newestFirst = false).first()
        assertEquals("aaa", oldest[0].mediaId)

        val searched = dao.searchHistory("Podcast", "", "", newestFirst = true).first()
        assertEquals(1, searched.size)
        assertEquals("AUDIO", searched[0].mediaType)

        val completedOnly = dao.searchHistory("", "VIDEO", "COMPLETED", newestFirst = true).first()
        assertEquals(1, completedOnly.size)
        assertEquals(1, dao.countCompletedDuplicate("aaa", "mp4", "720p"))
    }

    @Test
    fun recoversInterruptedQueueTasks() = runBlocking {
        val dao = db.downloadDao()
        dao.insertQueueTask(
            QueueTaskEntity(
                id = "t1",
                url = "https://youtu.be/xyz",
                mediaId = "xyz",
                title = "Test",
                uploader = null,
                thumbnailUrl = null,
                thumbnailPath = null,
                mediaType = "VIDEO",
                formatSelector = "best",
                quality = "720p",
                outputFormat = "mp4",
                estimatedSizeBytes = null,
                requiresConversion = false,
                embedThumbnailAndMeta = false,
                status = "DOWNLOADING",
                progressPercent = 45f,
                downloadedBytes = 450L,
                totalBytes = 1000L,
                speedText = "1MB/s",
                etaSeconds = 5L,
                fileContentUri = null,
                fileSizeBytes = 0L,
                errorCode = null,
                errorMessage = null,
                technicalDetails = null,
                fellBackToDefaultFolder = false,
                createdAt = 10L,
                updatedAt = 10L,
            ),
        )

        val changed = dao.markInterruptedTasksFailed(999L)
        assertEquals(1, changed)
        val recovered = dao.getQueueTask("t1")!!
        assertEquals("FAILED", recovered.status)
        assertEquals("INTERRUPTED", recovered.errorCode)
    }
}
