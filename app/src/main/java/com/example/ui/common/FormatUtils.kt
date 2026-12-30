package com.example.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.engine.AppErrorCode
import com.example.engine.DownloadStatus
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

object FormatUtils {
    fun formatBytes(bytes: Long, locale: Locale = Locale.getDefault()): String {
        val nf = NumberFormat.getNumberInstance(locale).apply {
            maximumFractionDigits = 1
            minimumFractionDigits = 0
        }
        return when {
            bytes >= 1_073_741_824L -> "${nf.format(bytes / 1_073_741_824.0)} GB"
            bytes >= 1_048_576L -> "${nf.format(bytes / 1_048_576.0)} MB"
            bytes >= 1_024L -> "${nf.format(bytes / 1_024.0)} KB"
            else -> "${nf.format(bytes)} B"
        }
    }

    fun formatDuration(totalSeconds: Long, locale: Locale = Locale.getDefault()): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            String.format(locale, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(locale, "%d:%02d", minutes, seconds)
        }
    }

    fun formatDateTime(millis: Long, locale: Locale = Locale.getDefault()): String {
        if (millis <= 0L) return ""
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
            .format(Date(millis))
    }

    fun formatInt(value: Int, locale: Locale = Locale.getDefault()): String {
        return NumberFormat.getIntegerInstance(locale).format(value)
    }
}

data class LocalizedError(
    val message: String,
    val suggestion: String,
)

@Composable
fun errorStrings(codeName: String?): LocalizedError {
    val code = codeName?.let { runCatching { AppErrorCode.valueOf(it) }.getOrNull() }
        ?: AppErrorCode.UNKNOWN
    return when (code) {
        AppErrorCode.INVALID_URL -> LocalizedError(
            stringResource(R.string.err_invalid_url),
            stringResource(R.string.sug_check_url),
        )
        AppErrorCode.UNSUPPORTED_HOST -> LocalizedError(
            stringResource(R.string.err_unsupported_host),
            stringResource(R.string.sug_supported_hosts),
        )
        AppErrorCode.PRIVATE_MEDIA -> LocalizedError(
            stringResource(R.string.err_private_media),
            stringResource(R.string.sug_public_only),
        )
        AppErrorCode.AGE_RESTRICTED -> LocalizedError(
            stringResource(R.string.err_age_restricted),
            stringResource(R.string.sug_public_only),
        )
        AppErrorCode.DELETED_MEDIA -> LocalizedError(
            stringResource(R.string.err_deleted_media),
            stringResource(R.string.sug_check_url),
        )
        AppErrorCode.REGION_BLOCKED -> LocalizedError(
            stringResource(R.string.err_region_blocked),
            stringResource(R.string.sug_try_another),
        )
        AppErrorCode.LOGIN_REQUIRED -> LocalizedError(
            stringResource(R.string.err_login_required),
            stringResource(R.string.sug_public_only),
        )
        AppErrorCode.RATE_LIMITED -> LocalizedError(
            stringResource(R.string.err_rate_limited),
            stringResource(R.string.sug_wait_retry),
        )
        AppErrorCode.NO_NETWORK -> LocalizedError(
            stringResource(R.string.err_no_network),
            stringResource(R.string.sug_check_network),
        )
        AppErrorCode.ENGINE_INIT_FAILED -> LocalizedError(
            stringResource(R.string.err_init_failed),
            stringResource(R.string.sug_retry_init),
        )
        AppErrorCode.EXTRACTION_FAILED -> LocalizedError(
            stringResource(R.string.err_extraction_failed),
            stringResource(R.string.sug_update_ytdlp),
        )
        AppErrorCode.FFMPEG_FAILED -> LocalizedError(
            stringResource(R.string.err_ffmpeg_failed),
            stringResource(R.string.sug_try_other_format),
        )
        AppErrorCode.LOW_STORAGE -> LocalizedError(
            stringResource(R.string.err_low_storage),
            stringResource(R.string.sug_free_space),
        )
        AppErrorCode.PERMISSION_DENIED -> LocalizedError(
            stringResource(R.string.err_permission_denied),
            stringResource(R.string.sug_grant_permission),
        )
        AppErrorCode.FILE_ERROR -> LocalizedError(
            stringResource(R.string.err_file_error),
            stringResource(R.string.sug_check_folder),
        )
        AppErrorCode.DATABASE_ERROR -> LocalizedError(
            stringResource(R.string.err_database_error),
            stringResource(R.string.sug_retry),
        )
        AppErrorCode.SERVICE_RESTRICTED -> LocalizedError(
            stringResource(R.string.err_service_restricted),
            stringResource(R.string.sug_retry_foreground),
        )
        AppErrorCode.SERVICE_TIMEOUT -> LocalizedError(
            stringResource(R.string.err_service_timeout),
            stringResource(R.string.sug_retry),
        )
        AppErrorCode.INTERRUPTED -> LocalizedError(
            stringResource(R.string.err_interrupted),
            stringResource(R.string.sug_retry),
        )
        AppErrorCode.CANCELLED -> LocalizedError(
            stringResource(R.string.status_cancelled),
            stringResource(R.string.sug_retry),
        )
        AppErrorCode.UNKNOWN -> LocalizedError(
            stringResource(R.string.err_unknown),
            stringResource(R.string.sug_retry),
        )
    }
}

@Composable
fun statusLabel(status: DownloadStatus): String = when (status) {
    DownloadStatus.QUEUED -> stringResource(R.string.status_queued)
    DownloadStatus.PREPARING -> stringResource(R.string.status_preparing)
    DownloadStatus.DOWNLOADING -> stringResource(R.string.status_downloading)
    DownloadStatus.MERGING -> stringResource(R.string.status_merging)
    DownloadStatus.CONVERTING -> stringResource(R.string.status_converting)
    DownloadStatus.SAVING -> stringResource(R.string.status_saving)
    DownloadStatus.COMPLETED -> stringResource(R.string.status_completed)
    DownloadStatus.FAILED -> stringResource(R.string.status_failed)
    DownloadStatus.CANCELLED -> stringResource(R.string.status_cancelled)
}
