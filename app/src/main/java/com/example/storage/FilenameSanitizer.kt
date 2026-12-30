package com.example.storage

import java.text.Normalizer

object FilenameSanitizer {
    private val ILLEGAL_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F\u007F]""")
    private val MULTI_SPACE = Regex("""\s+""")
    private val RESERVED_NAMES = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
    )

    fun sanitize(rawTitle: String?, extension: String, maxBaseLength: Int = 80): String {
        val cleanExt = extension.lowercase().trimStart('.').replace(Regex("[^a-z0-9]"), "").ifBlank { "mp4" }
        val normalized = Normalizer.normalize(rawTitle.orEmpty(), Normalizer.Form.NFC)
        val stripped = normalized
            .replace(ILLEGAL_CHARS, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
            .trim('.', ' ')

        var base = if (stripped.isBlank()) "media_${System.currentTimeMillis()}" else stripped
        if (base.uppercase() in RESERVED_NAMES) {
            base = "${base}_file"
        }

        if (base.length > maxBaseLength) {
            base = base.take(maxBaseLength).trimEnd('.', ' ')
        }
        if (base.isBlank()) {
            base = "media"
        }
        return "$base.$cleanExt"
    }

    fun uniqueName(desiredFilename: String, existsCheck: (String) -> Boolean): String {
        if (!existsCheck(desiredFilename)) return desiredFilename
        val dot = desiredFilename.lastIndexOf('.')
        val base = if (dot > 0) desiredFilename.substring(0, dot) else desiredFilename
        val ext = if (dot > 0) desiredFilename.substring(dot) else ""

        var index = 1
        while (index < 10_000) {
            val candidate = "$base ($index)$ext"
            if (!existsCheck(candidate)) return candidate
            index++
        }
        return "${base}_${System.currentTimeMillis()}$ext"
    }
}
