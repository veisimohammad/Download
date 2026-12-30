package com.example

import com.example.engine.AppErrorCode
import com.example.engine.DownloadStatus
import com.example.engine.ErrorClassifier
import com.example.engine.LogRedactor
import com.example.engine.MediaPlatform
import com.example.engine.ProcessTreeKiller
import com.example.engine.ProgressLineParser
import com.example.engine.QuickJsStatus
import com.example.engine.UrlValidationResult
import com.example.engine.UrlValidator
import com.example.storage.FilenameSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaDownloaderUnitTest {

    @Test
    fun acceptsValidYouTubeAndInstagramUrls() {
        val watch = UrlValidator.validate("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertTrue(watch is UrlValidationResult.Valid)
        assertEquals(MediaPlatform.YOUTUBE, (watch as UrlValidationResult.Valid).platform)
        assertFalse(watch.isPlaylistUrl)

        val playlist = UrlValidator.validate("https://m.youtube.com/watch?v=abc123&list=PL123")
        assertTrue(playlist is UrlValidationResult.Valid)
        assertTrue((playlist as UrlValidationResult.Valid).isPlaylistUrl)

        assertTrue(UrlValidator.validate("https://youtu.be/dQw4w9WgXcQ") is UrlValidationResult.Valid)
        assertTrue(UrlValidator.validate("https://youtube.com/shorts/abcDEF123") is UrlValidationResult.Valid)
        assertTrue(UrlValidator.validate("https://www.instagram.com/reel/CxYz12345/") is UrlValidationResult.Valid)
        assertTrue(UrlValidator.validate("https://instagram.com/p/AbCdEf123/") is UrlValidationResult.Valid)
    }

    @Test
    fun rejectsSpoofedAndInvalidUrls() {
        assertTrue(UrlValidator.validate("https://evil.com/youtube.com/watch?v=123") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validate("https://notyoutube.com/watch?v=123") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validate("https://instagram.com.evil.org/reel/123/") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validate("javascript:alert(1)") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validate("https://www.youtube.com/watch") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validate("") is UrlValidationResult.Invalid)
    }

    @Test
    fun extractsFirstUrlFromSharedText() {
        val shared = "Check this out: https://youtu.be/dQw4w9WgXcQ?t=10. Very cool!"
        assertEquals("https://youtu.be/dQw4w9WgXcQ?t=10", UrlValidator.extractFirstUrl(shared))
        assertNull(UrlValidator.extractFirstUrl("No link here at all"))
    }

    @Test
    fun redactsSensitiveParametersAndDetectsQuickJs() {
        val line = "[debug] https://rr1.googlevideo.com/videoplayback?expire=1700000&sig=SECRET123&token=TOK456&itag=18"
        val redacted = LogRedactor.redactLine(line)
        assertFalse(redacted.contains("SECRET123"))
        assertFalse(redacted.contains("TOK456"))
        assertTrue(redacted.contains("sig=[REDACTED]"))
        assertTrue(redacted.contains("token=[REDACTED]"))
        assertTrue(redacted.contains("itag=18"))

        val detected = LogRedactor.detectQuickJsReport(
            listOf("[debug] JS runtimes: quickjs (/data/app/.../libqjs.so)"),
        )
        assertEquals(QuickJsStatus.DETECTED, detected.status)

        val missing = LogRedactor.detectQuickJsReport(
            listOf("WARNING: [youtube] No supported JavaScript runtime could be found."),
        )
        assertEquals(QuickJsStatus.MISSING_RUNTIME_ERROR, missing.status)
    }

    @Test
    fun sanitizesPersianTitlesIllegalCharsAndCollisions() {
        val persian = FilenameSanitizer.sanitize("ویدیو آموزشی: کاتلین / اندروید * ۲۰۲۵?", "MP4")
        assertEquals("ویدیو آموزشی کاتلین اندروید ۲۰۲۵.mp4", persian)

        val reserved = FilenameSanitizer.sanitize("CON", "mp3")
        assertEquals("CON_file.mp3", reserved)

        val longTitle = FilenameSanitizer.sanitize("A".repeat(200), "mp4", maxBaseLength = 40)
        assertEquals(44, longTitle.length) // 40 + ".mp4"

        val existing = setOf("video.mp4", "video (1).mp4")
        assertEquals("video (2).mp4", FilenameSanitizer.uniqueName("video.mp4") { it in existing })
    }

    @Test
    fun classifiesEngineErrorsAccurately() {
        assertEquals(AppErrorCode.PRIVATE_MEDIA, ErrorClassifier.classifyEngineMessage("ERROR: Private video").code)
        assertEquals(AppErrorCode.AGE_RESTRICTED, ErrorClassifier.classifyEngineMessage("Sign in to confirm your age").code)
        assertEquals(AppErrorCode.DELETED_MEDIA, ErrorClassifier.classifyEngineMessage("Video unavailable").code)
        assertEquals(AppErrorCode.REGION_BLOCKED, ErrorClassifier.classifyEngineMessage("Not available in your country").code)
        assertEquals(AppErrorCode.LOGIN_REQUIRED, ErrorClassifier.classifyEngineMessage("Login required").code)
        assertEquals(AppErrorCode.RATE_LIMITED, ErrorClassifier.classifyEngineMessage("HTTP Error 429: Too Many Requests").code)
        assertEquals(AppErrorCode.NO_NETWORK, ErrorClassifier.classifyEngineMessage("Connection timed out").code)
        assertEquals(AppErrorCode.LOW_STORAGE, ErrorClassifier.classifyEngineMessage("No space left on device").code)
        assertEquals(AppErrorCode.FFMPEG_FAILED, ErrorClassifier.classifyEngineMessage("Postprocessing: ffmpeg failed").code)
        assertEquals(AppErrorCode.PERMISSION_DENIED, ErrorClassifier.classifyEngineMessage("EACCES: Permission denied").code)
    }

    @Test
    fun parsesDownloadProgressAndStages() {
        val dl = ProgressLineParser.parse(
            "[download]  42.5% of   10.00MiB at  2.50MiB/s ETA 00:02",
            fallbackPercent = 0f,
            fallbackEta = -1L,
        )
        assertNotNull(dl)
        assertEquals(DownloadStatus.DOWNLOADING, dl!!.status)
        assertEquals(42.5f, dl.percent, 0.01f)
        assertEquals("2.50MiB/s", dl.speedText)
        assertEquals(2L, dl.etaSeconds)

        val merge = ProgressLineParser.parse("[Merger] Merging formats into \"out.mp4\"", 100f, 0L)
        assertEquals(DownloadStatus.MERGING, merge?.status)

        val convert = ProgressLineParser.parse("[ExtractAudio] Converting audio", 100f, 0L)
        assertEquals(DownloadStatus.CONVERTING, convert?.status)
    }

    @Test
    fun parsesPpidFromProcStatLineWithSpacesAndParens() {
        assertEquals(1234L, ProcessTreeKiller.parsePpidFromStatLine("5678 (ffmpeg (worker)) R 1234 5678 1"))
        assertNull(ProcessTreeKiller.parsePpidFromStatLine("malformed"))
    }
}
