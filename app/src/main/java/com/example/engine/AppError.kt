package com.example.engine

enum class AppErrorCode(val retryable: Boolean) {
    INVALID_URL(false),
    UNSUPPORTED_HOST(false),
    PRIVATE_MEDIA(false),
    AGE_RESTRICTED(false),
    DELETED_MEDIA(false),
    REGION_BLOCKED(false),
    LOGIN_REQUIRED(false),
    RATE_LIMITED(true),
    NO_NETWORK(true),
    ENGINE_INIT_FAILED(true),
    EXTRACTION_FAILED(true),
    FFMPEG_FAILED(true),
    LOW_STORAGE(false),
    PERMISSION_DENIED(true),
    FILE_ERROR(true),
    DATABASE_ERROR(true),
    SERVICE_RESTRICTED(true),
    SERVICE_TIMEOUT(true),
    INTERRUPTED(true),
    CANCELLED(true),
    UNKNOWN(true),
}

data class AppError(
    val code: AppErrorCode,
    val technicalDetails: String? = null,
)

object ErrorClassifier {

    fun classifyEngineMessage(rawMessage: String?): AppError {
        val safeDetails = rawMessage?.let { LogRedactor.redactLine(it) }?.take(2000)
        val lower = safeDetails.orEmpty().lowercase()

        val code = when {
            lower.contains("private video") ||
                lower.contains("this content is private") ||
                lower.contains("account is private") -> AppErrorCode.PRIVATE_MEDIA

            lower.contains("age-restricted") ||
                lower.contains("sign in to confirm your age") ||
                lower.contains("confirm your age") -> AppErrorCode.AGE_RESTRICTED

            lower.contains("video unavailable") ||
                lower.contains("has been removed") ||
                lower.contains("does not exist") ||
                lower.contains("404") ||
                lower.contains("deleted") -> AppErrorCode.DELETED_MEDIA

            lower.contains("not available in your country") ||
                lower.contains("geo-restricted") ||
                lower.contains("region") -> AppErrorCode.REGION_BLOCKED

            lower.contains("login required") ||
                lower.contains("sign in to confirm") ||
                lower.contains("cookies") ||
                lower.contains("requested content is not available, rate-limit") -> AppErrorCode.LOGIN_REQUIRED

            lower.contains("429") ||
                lower.contains("too many requests") ||
                lower.contains("rate limit") ||
                lower.contains("rate-limit") -> AppErrorCode.RATE_LIMITED

            lower.contains("no address associated") ||
                lower.contains("failed to resolve") ||
                lower.contains("network is unreachable") ||
                lower.contains("connection reset") ||
                lower.contains("timed out") ||
                lower.contains("unable to download webpage") -> AppErrorCode.NO_NETWORK

            lower.contains("no space left") ||
                lower.contains("enospc") ||
                lower.contains("insufficient storage") -> AppErrorCode.LOW_STORAGE

            lower.contains("ffmpeg") ||
                lower.contains("postprocessing") ||
                lower.contains("error while decoding") ||
                lower.contains("conversion failed") -> AppErrorCode.FFMPEG_FAILED

            lower.contains("permission denied") ||
                lower.contains("eacces") -> AppErrorCode.PERMISSION_DENIED

            lower.contains("unsupported url") -> AppErrorCode.UNSUPPORTED_HOST

            lower.contains("canceled") ||
                lower.contains("cancelled") -> AppErrorCode.CANCELLED

            else -> AppErrorCode.EXTRACTION_FAILED
        }

        return AppError(code = code, technicalDetails = safeDetails)
    }
}
