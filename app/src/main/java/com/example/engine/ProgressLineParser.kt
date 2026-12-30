package com.example.engine

object ProgressLineParser {
    private val PROGRESS_REGEX = Regex(
        """\[download\]\s+(\d+(?:\.\d+)?)%\s+of\s+~?\s*([\d.]+)\s*([KMGTP]?i?B)(?:\s+at\s+([^\s]+))?(?:\s+ETA\s+([\d:]+))?""",
        RegexOption.IGNORE_CASE,
    )

    data class ParsedProgress(
        val status: DownloadStatus,
        val percent: Float,
        val downloadedBytes: Long?,
        val totalBytes: Long?,
        val speedText: String?,
        val etaSeconds: Long?,
    )

    fun parse(line: String, fallbackPercent: Float, fallbackEta: Long): ParsedProgress? {
        val lower = line.lowercase()
        when {
            lower.contains("[merger]") || lower.contains("merging formats into") -> {
                return ParsedProgress(DownloadStatus.MERGING, 100f, null, null, null, 0L)
            }
            lower.contains("[extractaudio]") ||
                lower.contains("[ffmpeg]") && (lower.contains("converting") || lower.contains("audio")) -> {
                return ParsedProgress(DownloadStatus.CONVERTING, 100f, null, null, null, 0L)
            }
            lower.contains("[embedthumbnail]") || lower.contains("[metadata]") -> {
                return ParsedProgress(DownloadStatus.CONVERTING, 100f, null, null, null, 0L)
            }
        }

        val match = PROGRESS_REGEX.find(line)
        if (match != null) {
            val pct = match.groupValues[1].toFloatOrNull()?.coerceIn(0f, 100f) ?: fallbackPercent
            val totalNum = match.groupValues[2].toDoubleOrNull()
            val unit = match.groupValues[3]
            val totalBytes = totalNum?.let { toBytes(it, unit) }
            val downloadedBytes = totalBytes?.let { (it * (pct / 100.0)).toLong() }
            val speed = match.groupValues[4].takeIf { it.isNotBlank() && !it.equals("unknown", true) }
            val eta = parseEtaSeconds(match.groupValues[5]) ?: fallbackEta.takeIf { it >= 0L }
            return ParsedProgress(
                status = DownloadStatus.DOWNLOADING,
                percent = pct,
                downloadedBytes = downloadedBytes,
                totalBytes = totalBytes,
                speedText = speed,
                etaSeconds = eta,
            )
        }

        if (fallbackPercent >= 0f && lower.contains("[download]")) {
            return ParsedProgress(
                status = DownloadStatus.DOWNLOADING,
                percent = fallbackPercent.coerceIn(0f, 100f),
                downloadedBytes = null,
                totalBytes = null,
                speedText = null,
                etaSeconds = fallbackEta.takeIf { it >= 0L },
            )
        }

        return null
    }

    private fun toBytes(value: Double, unit: String): Long {
        val multiplier = when (unit.uppercase()) {
            "KIB" -> 1024.0
            "KB" -> 1000.0
            "MIB" -> 1024.0 * 1024.0
            "MB" -> 1000.0 * 1000.0
            "GIB" -> 1024.0 * 1024.0 * 1024.0
            "GB" -> 1000.0 * 1000.0 * 1000.0
            else -> 1.0
        }
        return (value * multiplier).toLong().coerceAtLeast(0L)
    }

    private fun parseEtaSeconds(text: String): Long? {
        if (text.isBlank()) return null
        val parts = text.split(':').mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> null
        }
    }
}
