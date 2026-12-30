package com.example.engine

import android.content.Context
import android.os.Build
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

class YoutubeDlEngine(
    private val appContext: Context,
) : DownloadEngine {

    private val initMutex = Mutex()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var cachedInfo: EngineInfo? = null

    override suspend fun initialize(): Result<EngineInfo> = withContext(Dispatchers.IO) {
        initMutex.withLock {
            cachedInfo?.let { return@withContext Result.success(it) }
            try {
                YoutubeDL.getInstance().init(appContext)
                FFmpeg.getInstance().init(appContext)

                val nativeDir = appContext.applicationInfo.nativeLibraryDir.orEmpty()
                val qjsFile = File(nativeDir, "libqjs.so")
                val ffmpegFile = File(nativeDir, "libffmpeg.so")
                val versionName = getYtDlpVersion()

                val info = EngineInfo(
                    initialized = true,
                    ytdlpVersion = versionName,
                    deviceAbis = Build.SUPPORTED_ABIS.toList(),
                    qjsPresent = qjsFile.exists(),
                    qjsSizeBytes = if (qjsFile.exists()) qjsFile.length() else 0L,
                    ffmpegPresent = ffmpegFile.exists(),
                    ffmpegSizeBytes = if (ffmpegFile.exists()) ffmpegFile.length() else 0L,
                )
                cachedInfo = info
                Result.success(info)
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }
    }

    override suspend fun getYtDlpVersion(): String? = withContext(Dispatchers.IO) {
        try {
            YoutubeDL.getInstance().versionName(appContext)
        } catch (_: Throwable) {
            null
        }
    }

    override suspend fun updateYtDlp(): UpdateEngineResult = withContext(Dispatchers.IO) {
        try {
            val status = YoutubeDL.getInstance().updateYoutubeDL(
                appContext,
                YoutubeDL.UpdateChannel.STABLE,
            )
            val newVersion = getYtDlpVersion()
            cachedInfo = cachedInfo?.copy(ytdlpVersion = newVersion)
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> UpdateEngineResult.Updated(newVersion)
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> UpdateEngineResult.AlreadyUpToDate(newVersion)
                null -> UpdateEngineResult.AlreadyUpToDate(newVersion)
            }
        } catch (t: Throwable) {
            UpdateEngineResult.Failed(ErrorClassifier.classifyEngineMessage(t.message ?: t.javaClass.simpleName))
        }
    }

    override suspend fun extractMetadata(
        url: String,
        isPlaylistUrl: Boolean,
        processId: String,
        onLogLine: (String) -> Unit,
    ): ExtractResult = withContext(Dispatchers.IO) {
        cancelledIds.remove(processId)
        val redactedLines = Collections.synchronizedList(mutableListOf<String>())

        fun appendLog(raw: String) {
            val cleaned = LogRedactor.redactLine(raw.trimEnd())
            if (cleaned.isNotBlank()) {
                redactedLines.add(cleaned)
                onLogLine(cleaned)
            }
        }

        try {
            // URL and flags passed as separate arguments; never build shell strings.
            // youtubedl-android 0.18.1 automatically injects:
            //   --js-runtimes quickjs:<nativeLibraryDir>/libqjs.so
            //   --ffmpeg-location <nativeLibraryDir>/libffmpeg.so
            val request = YoutubeDLRequest(url)
            request.addOption("--no-playlist")
            request.addOption("--dump-single-json")
            request.addOption("--verbose")
            request.addOption("--socket-timeout", 25)

            val response = YoutubeDL.getInstance().execute(
                request,
                processId,
                false,
            ) { _, _, line ->
                if (line.isNotBlank()) appendLog(line)
            }

            if (response.err.isNotBlank()) {
                response.err.lineSequence().forEach { appendLog("[stderr] $it") }
            }

            if (cancelledIds.remove(processId)) {
                return@withContext ExtractResult.Cancelled(redactedLines.toList())
            }

            val snapshot = redactedLines.toList()
            val quickJsReport = LogRedactor.detectQuickJsReport(snapshot)
            val metadata = parseMetadataJson(
                jsonText = response.out.trim(),
                originalUrl = url,
                isPlaylistUrl = isPlaylistUrl,
                quickJsReport = quickJsReport,
                redactedLog = snapshot,
            )
            ExtractResult.Success(metadata)
        } catch (_: YoutubeDL.CanceledException) {
            cancelledIds.remove(processId)
            ExtractResult.Cancelled(redactedLines.toList())
        } catch (t: Throwable) {
            if (cancelledIds.remove(processId)) {
                return@withContext ExtractResult.Cancelled(redactedLines.toList())
            }
            val safe = LogRedactor.redactLine(t.message ?: t.javaClass.simpleName)
            appendLog("[error] $safe")
            val snapshot = redactedLines.toList()
            ExtractResult.Failure(
                error = ErrorClassifier.classifyEngineMessage(safe),
                redactedLog = snapshot,
                quickJsReport = LogRedactor.detectQuickJsReport(snapshot),
            )
        }
    }

    override suspend fun download(
        spec: DownloadRequestSpec,
        onProgress: (DownloadProgressUpdate) -> Unit,
    ): DownloadRunResult = withContext(Dispatchers.IO) {
        cancelledIds.remove(spec.taskId)
        val redactedLines = Collections.synchronizedList(mutableListOf<String>())
        val outDir = File(spec.outputDirPath).apply { if (!exists()) mkdirs() }

        fun appendLog(raw: String): String {
            val cleaned = LogRedactor.redactLine(raw.trimEnd())
            if (cleaned.isNotBlank()) redactedLines.add(cleaned)
            return cleaned
        }

        try {
            onProgress(
                DownloadProgressUpdate(
                    status = DownloadStatus.PREPARING,
                    percent = -1f,
                    downloadedBytes = null,
                    totalBytes = null,
                    speedText = null,
                    etaSeconds = null,
                    logLine = null,
                ),
            )

            val outputTemplate = File(outDir, "dl_%(id)s.%(ext)s").absolutePath
            val request = YoutubeDLRequest(spec.url)
            request.addOption("--no-playlist")
            request.addOption("--newline")
            request.addOption("--progress")
            request.addOption("--socket-timeout", 30)
            request.addOption("--retries", 3)
            request.addOption("-o", outputTemplate)

            if (spec.mediaType == MediaType.AUDIO) {
                request.addOption("-f", spec.formatSelector)
                request.addOption("-x")
                request.addOption("--audio-format", spec.outputExt)
                if (spec.outputExt == "mp3") {
                    request.addOption("--audio-quality", "0")
                }
                if (spec.embedThumbnailAndMetadata) {
                    request.addOption("--embed-thumbnail")
                    request.addOption("--embed-metadata")
                }
            } else {
                request.addOption("-f", spec.formatSelector)
                request.addOption("--merge-output-format", spec.outputExt)
            }

            val response = YoutubeDL.getInstance().execute(
                request,
                spec.taskId,
                true,
            ) { progress, etaInSeconds, line ->
                val safeLine = appendLog(line)
                val parsed = ProgressLineParser.parse(safeLine, progress, etaInSeconds)
                if (parsed != null) {
                    onProgress(
                        DownloadProgressUpdate(
                            status = parsed.status,
                            percent = parsed.percent,
                            downloadedBytes = parsed.downloadedBytes,
                            totalBytes = parsed.totalBytes,
                            speedText = parsed.speedText,
                            etaSeconds = parsed.etaSeconds,
                            logLine = safeLine.takeIf { it.isNotBlank() },
                        ),
                    )
                } else if (safeLine.isNotBlank()) {
                    onProgress(
                        DownloadProgressUpdate(
                            status = DownloadStatus.DOWNLOADING,
                            percent = progress,
                            downloadedBytes = null,
                            totalBytes = null,
                            speedText = null,
                            etaSeconds = etaInSeconds.takeIf { it >= 0L },
                            logLine = safeLine,
                        ),
                    )
                }
            }

            if (cancelledIds.remove(spec.taskId)) {
                outDir.listFiles()?.forEach { it.delete() }
                return@withContext DownloadRunResult.Cancelled(
                    confirmedChildTermination = true,
                    redactedLog = redactedLines.toList(),
                )
            }

            if (response.err.isNotBlank()) {
                response.err.lineSequence().forEach { appendLog("[stderr] $it") }
            }

            val finishedFile = outDir.listFiles()
                ?.filter {
                    it.isFile &&
                        !it.name.endsWith(".part") &&
                        !it.name.endsWith(".ytdl") &&
                        !it.name.endsWith(".temp")
                }
                ?.maxByOrNull { it.lastModified() }

            val snapshot = redactedLines.toList()
            val qjs = LogRedactor.detectQuickJsReport(snapshot)

            if (finishedFile != null && finishedFile.length() > 0L) {
                DownloadRunResult.Success(
                    outputFilePath = finishedFile.absolutePath,
                    fileSizeBytes = finishedFile.length(),
                    actualExt = finishedFile.extension.ifBlank { spec.outputExt },
                    redactedLog = snapshot,
                    quickJsReport = qjs,
                )
            } else {
                DownloadRunResult.Failure(
                    error = AppError(
                        code = AppErrorCode.FILE_ERROR,
                        technicalDetails = "yt-dlp exited with ${response.exitCode} without producing an output file.",
                    ),
                    redactedLog = snapshot,
                    quickJsReport = qjs,
                )
            }
        } catch (_: YoutubeDL.CanceledException) {
            cancelledIds.remove(spec.taskId)
            outDir.listFiles()?.forEach { it.delete() }
            DownloadRunResult.Cancelled(
                confirmedChildTermination = true,
                redactedLog = redactedLines.toList(),
            )
        } catch (t: Throwable) {
            outDir.listFiles()?.forEach { it.delete() }
            if (cancelledIds.remove(spec.taskId)) {
                return@withContext DownloadRunResult.Cancelled(
                    confirmedChildTermination = true,
                    redactedLog = redactedLines.toList(),
                )
            }
            val safe = LogRedactor.redactLine(t.message ?: t.javaClass.simpleName)
            appendLog("[error] $safe")
            val snapshot = redactedLines.toList()
            DownloadRunResult.Failure(
                error = ErrorClassifier.classifyEngineMessage(safe),
                redactedLog = snapshot,
                quickJsReport = LogRedactor.detectQuickJsReport(snapshot),
            )
        }
    }

    override suspend fun cancel(processId: String): Boolean = withContext(Dispatchers.IO) {
        cancelledIds.add(processId)
        val liveProcess = ProcessTreeKiller.lookupYoutubeDlProcess(processId)
        if (liveProcess != null) {
            val report = ProcessTreeKiller.terminateProcessTree(liveProcess)
            try {
                YoutubeDL.getInstance().destroyProcessById(processId)
            } catch (_: Throwable) {
            }
            return@withContext report.confirmedTerminated
        }
        return@withContext try {
            YoutubeDL.getInstance().destroyProcessById(processId)
        } catch (_: Throwable) {
            false
        }
    }

    private fun parseMetadataJson(
        jsonText: String,
        originalUrl: String,
        isPlaylistUrl: Boolean,
        quickJsReport: QuickJsReport,
        redactedLog: List<String>,
    ): MediaMetadata {
        val jsonStart = jsonText.indexOf('{')
        if (jsonStart < 0) {
            throw IllegalStateException("No JSON metadata returned by yt-dlp.")
        }
        val obj = JSONObject(jsonText.substring(jsonStart))
        val mediaId = obj.optString("id").takeIf { it.isNotBlank() } ?: originalUrl.hashCode().toString()
        val title = obj.optString("title").takeIf { it.isNotBlank() }
        val uploader = obj.optString("uploader").takeIf { it.isNotBlank() }
            ?: obj.optString("channel").takeIf { it.isNotBlank() }
        val duration = if (obj.has("duration") && !obj.isNull("duration")) {
            obj.optDouble("duration").takeIf { !it.isNaN() && it >= 0.0 }?.toLong()
        } else {
            null
        }
        val thumbnailUrl = obj.optString("thumbnail").takeIf { it.isNotBlank() }
        val ext = obj.optString("ext").takeIf { it.isNotBlank() }

        val bestAudioByHeight = mutableMapOf<String, Long>()
        var bestAudioSize = 0L
        var bestM4aAudioSize = 0L
        val bestVideoByHeight = mutableMapOf<Int, Pair<Long, Boolean>>()

        val formats = obj.optJSONArray("formats")
        if (formats != null) {
            for (i in 0 until formats.length()) {
                val f = formats.optJSONObject(i) ?: continue
                val vcodec = f.optString("vcodec", "none")
                val acodec = f.optString("acodec", "none")
                val fExt = f.optString("ext", "").lowercase()
                val height = f.optInt("height", 0)
                val size = f.optLong("filesize", -1L).takeIf { it > 0L }
                    ?: f.optLong("filesize_approx", -1L).takeIf { it > 0L }
                    ?: 0L

                if (vcodec == "none" && acodec != "none") {
                    if (size > bestAudioSize) bestAudioSize = size
                    if (fExt == "m4a" && size > bestM4aAudioSize) bestM4aAudioSize = size
                    bestAudioByHeight[fExt] = maxOf(bestAudioByHeight[fExt] ?: 0L, size)
                } else if (vcodec != "none" && height > 0) {
                    val isMuxed = acodec != "none"
                    val isAvc = vcodec.startsWith("avc1") || vcodec.startsWith("h264")
                    val existing = bestVideoByHeight[height]
                    if (existing == null || (isAvc && fExt == "mp4") || (!isMuxed && size > existing.first)) {
                        val est = if (isMuxed) size else (size + bestAudioSize)
                        bestVideoByHeight[height] = Pair(est, !isMuxed)
                    }
                }
            }
        }

        val sortedHeights = bestVideoByHeight.keys.sortedDescending()
        val videoOptions = sortedHeights.map { h ->
            val (estSize, needsMerge) = bestVideoByHeight[h] ?: Pair(0L, true)
            FormatOption(
                id = "video_${h}p",
                mediaType = MediaType.VIDEO,
                qualityLabel = "${h}p",
                height = h,
                outputExt = "mp4",
                formatSelector = "bestvideo[height=$h][vcodec^=avc1]+bestaudio[ext=m4a]/bestvideo[height=$h][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height=$h]+bestaudio/best[height=$h][ext=mp4]/best[height=$h]",
                estimatedSizeBytes = estSize.takeIf { it > 0L },
                requiresMerge = needsMerge,
                requiresConversion = false,
            )
        }

        val audioOptions = listOf(
            FormatOption(
                id = "audio_m4a",
                mediaType = MediaType.AUDIO,
                qualityLabel = "M4A",
                height = null,
                outputExt = "m4a",
                formatSelector = "bestaudio[ext=m4a]/bestaudio",
                estimatedSizeBytes = (if (bestM4aAudioSize > 0L) bestM4aAudioSize else bestAudioSize).takeIf { it > 0L },
                requiresMerge = false,
                requiresConversion = bestM4aAudioSize == 0L,
            ),
            FormatOption(
                id = "audio_mp3",
                mediaType = MediaType.AUDIO,
                qualityLabel = "MP3",
                height = null,
                outputExt = "mp3",
                formatSelector = "bestaudio/best",
                estimatedSizeBytes = bestAudioSize.takeIf { it > 0L },
                requiresMerge = false,
                requiresConversion = true,
            ),
        )

        return MediaMetadata(
            mediaId = mediaId,
            originalUrl = originalUrl,
            title = title,
            uploader = uploader,
            durationSeconds = duration,
            thumbnailUrl = thumbnailUrl,
            containerExt = ext,
            isPlaylistUrl = isPlaylistUrl,
            videoOptions = videoOptions,
            audioOptions = audioOptions,
            quickJsReport = quickJsReport,
            redactedLog = redactedLog,
        )
    }
}
