package com.example.engine

import java.net.URI

sealed class UrlValidationResult {
    data class Valid(
        val normalizedUrl: String,
        val host: String,
        val isPlaylistUrl: Boolean,
        val platform: MediaPlatform,
    ) : UrlValidationResult()

    data object Invalid : UrlValidationResult()
}

enum class MediaPlatform {
    YOUTUBE,
    INSTAGRAM,
}

object UrlValidator {
    private val YOUTUBE_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be",
        "www.youtu.be",
    )

    private val INSTAGRAM_HOSTS = setOf(
        "instagram.com",
        "www.instagram.com",
        "m.instagram.com",
    )

    private val URL_EXTRACT_REGEX = Regex("""https?://[^\s<>"'()]+""", RegexOption.IGNORE_CASE)

    fun extractFirstUrl(sharedText: String?): String? {
        if (sharedText.isNullOrBlank()) return null
        val match = URL_EXTRACT_REGEX.find(sharedText) ?: return null
        return match.value.trimEnd('.', ',', ';', ':', '!', '?')
    }

    fun validate(rawInput: String): UrlValidationResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return UrlValidationResult.Invalid

        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return UrlValidationResult.Invalid
        }

        val scheme = uri.scheme?.lowercase() ?: return UrlValidationResult.Invalid
        if (scheme != "http" && scheme != "https") return UrlValidationResult.Invalid

        val host = uri.host?.lowercase()?.trimEnd('.') ?: return UrlValidationResult.Invalid
        val path = uri.rawPath.orEmpty()
        val query = uri.rawQuery.orEmpty()

        return when {
            host in YOUTUBE_HOSTS -> {
                if (!isSupportedYouTubePath(host, path, query)) {
                    UrlValidationResult.Invalid
                } else {
                    val hasListParam = query.split('&').any { param ->
                        param.startsWith("list=", ignoreCase = true)
                    } || path.startsWith("/playlist", ignoreCase = true)
                    UrlValidationResult.Valid(
                        normalizedUrl = trimmed,
                        host = host,
                        isPlaylistUrl = hasListParam,
                        platform = MediaPlatform.YOUTUBE,
                    )
                }
            }
            host in INSTAGRAM_HOSTS -> {
                if (!isSupportedInstagramPath(path)) {
                    UrlValidationResult.Invalid
                } else {
                    UrlValidationResult.Valid(
                        normalizedUrl = trimmed,
                        host = host,
                        isPlaylistUrl = false,
                        platform = MediaPlatform.INSTAGRAM,
                    )
                }
            }
            else -> UrlValidationResult.Invalid
        }
    }

    private fun isSupportedYouTubePath(host: String, path: String, query: String): Boolean {
        if (host == "youtu.be" || host == "www.youtu.be") {
            return path.length > 1 && !path.substring(1).contains(' ')
        }
        return when {
            path.equals("/watch", ignoreCase = true) -> {
                query.split('&').any { it.startsWith("v=", ignoreCase = true) && it.length > 2 }
            }
            path.startsWith("/shorts/", ignoreCase = true) -> path.length > "/shorts/".length
            path.startsWith("/live/", ignoreCase = true) -> path.length > "/live/".length
            path.startsWith("/embed/", ignoreCase = true) -> path.length > "/embed/".length
            path.startsWith("/playlist", ignoreCase = true) -> {
                query.split('&').any { it.startsWith("list=", ignoreCase = true) && it.length > 5 }
            }
            else -> false
        }
    }

    private fun isSupportedInstagramPath(path: String): Boolean {
        val segments = path.split('/').filter { it.isNotBlank() }
        if (segments.size < 2) return false
        return when (segments[0].lowercase()) {
            "p", "reel", "reels", "tv" -> segments[1].isNotBlank()
            else -> false
        }
    }
}
