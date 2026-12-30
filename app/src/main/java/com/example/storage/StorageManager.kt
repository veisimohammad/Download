package com.example.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class SaveResult(
    val contentUri: Uri,
    val displayName: String,
    val fileSizeBytes: Long,
    val fellBackToDefault: Boolean,
)

class StorageManager(private val appContext: Context) {

    val tempRootDir: File
        get() = File(appContext.cacheDir, "downloads_tmp").apply {
            if (!exists()) mkdirs()
        }

    val thumbnailCacheDir: File
        get() = File(appContext.filesDir, "thumbnails").apply {
            if (!exists()) mkdirs()
        }

    fun createTaskTempDir(taskId: String): File {
        val safeId = taskId.replace(Regex("[^A-Za-z0-9_-]"), "")
        return File(tempRootDir, safeId).apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
    }

    fun deleteTaskTempDir(taskId: String) {
        val safeId = taskId.replace(Regex("[^A-Za-z0-9_-]"), "")
        val dir = File(tempRootDir, safeId)
        try {
            if (dir.exists()) dir.deleteRecursively()
        } catch (_: Throwable) {
        }
    }

    fun cleanAllTempFiles() {
        try {
            tempRootDir.listFiles()?.forEach { it.deleteRecursively() }
        } catch (_: Throwable) {
        }
    }

    fun getAvailableBytes(): Long {
        return try {
            val stat = StatFs(appContext.cacheDir.absolutePath)
            stat.availableBytes
        } catch (_: Throwable) {
            0L
        }
    }

    fun hasEnoughSpace(estimatedBytes: Long?): Boolean {
        val available = getAvailableBytes()
        if (available <= 0L) return true
        val minRequired = if (estimatedBytes != null && estimatedBytes > 0L) {
            // Require ~1.5x file size (temp + destination headroom) + 64 MB buffer.
            (estimatedBytes * 3L / 2L) + 67_108_864L
        } else {
            100L * 1_048_576L
        }
        return available >= minRequired
    }

    fun hasValidSafPermission(treeUriString: String?): Boolean {
        if (treeUriString.isNullOrBlank()) return false
        return try {
            val uri = Uri.parse(treeUriString)
            val persisted = appContext.contentResolver.persistedUriPermissions
                .any { it.uri == uri && it.isWritePermission }
            if (!persisted) return false
            val doc = DocumentFile.fromTreeUri(appContext, uri)
            doc != null && doc.exists() && doc.canWrite()
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun saveCompletedFile(
        sourceFile: File,
        desiredTitle: String?,
        extension: String,
        mimeType: String,
        customFolderUri: String?,
    ): SaveResult = withContext(Dispatchers.IO) {
        val sanitized = FilenameSanitizer.sanitize(desiredTitle, extension)

        if (!customFolderUri.isNullOrBlank()) {
            if (hasValidSafPermission(customFolderUri)) {
                val savedSaf = saveToSafFolder(sourceFile, sanitized, mimeType, Uri.parse(customFolderUri))
                if (savedSaf != null) {
                    return@withContext savedSaf
                }
            }
            // Fall back to default Downloads/MediaDownloader and signal caller.
            val fallback = saveToDefaultDownloads(sourceFile, sanitized, mimeType)
            return@withContext fallback.copy(fellBackToDefault = true)
        }

        saveToDefaultDownloads(sourceFile, sanitized, mimeType)
    }

    private fun saveToSafFolder(
        sourceFile: File,
        sanitizedName: String,
        mimeType: String,
        treeUri: Uri,
    ): SaveResult? {
        return try {
            val dir = DocumentFile.fromTreeUri(appContext, treeUri) ?: return null
            val existingNames = dir.listFiles().mapNotNull { it.name }.toSet()
            val unique = FilenameSanitizer.uniqueName(sanitizedName) { it in existingNames }
            val created = dir.createFile(mimeType, unique) ?: return null
            appContext.contentResolver.openOutputStream(created.uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: return null
            SaveResult(
                contentUri = created.uri,
                displayName = created.name ?: unique,
                fileSizeBytes = sourceFile.length(),
                fellBackToDefault = false,
            )
        } catch (_: Throwable) {
            null
        }
    }

    private fun saveToDefaultDownloads(
        sourceFile: File,
        sanitizedName: String,
        mimeType: String,
    ): SaveResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = appContext.contentResolver
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/MediaDownloader/"
            val unique = FilenameSanitizer.uniqueName(sanitizedName) { name ->
                queryMediaStoreExists(name, relativePath)
            }

            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, unique)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }

            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore returned null URI")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Could not open MediaStore output stream")

                val publish = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(uri, publish, null, null)
            } catch (t: Throwable) {
                try {
                    resolver.delete(uri, null, null)
                } catch (_: Throwable) {
                }
                throw t
            }

            return SaveResult(
                contentUri = uri,
                displayName = unique,
                fileSizeBytes = sourceFile.length(),
                fellBackToDefault = false,
            )
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "MediaDownloader",
            )
            if (!downloadsDir.exists() && !downloadsDir.mkdirs()) {
                throw IllegalStateException("Failed to create Downloads/MediaDownloader directory")
            }
            val unique = FilenameSanitizer.uniqueName(sanitizedName) { File(downloadsDir, it).exists() }
            val target = File(downloadsDir, unique)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(target).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            return SaveResult(
                contentUri = Uri.fromFile(target),
                displayName = unique,
                fileSizeBytes = target.length(),
                fellBackToDefault = false,
            )
        }
    }

    private fun queryMediaStoreExists(displayName: String, relativePath: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return try {
            val projection = arrayOf(MediaStore.Downloads._ID)
            val selection = "${MediaStore.Downloads.DISPLAY_NAME} = ? AND ${MediaStore.Downloads.RELATIVE_PATH} = ?"
            val args = arrayOf(displayName, relativePath)
            appContext.contentResolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                null,
            )?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        } catch (_: Throwable) {
            false
        }
    }

    fun fileExists(contentUriString: String?): Boolean {
        if (contentUriString.isNullOrBlank()) return false
        return try {
            val uri = Uri.parse(contentUriString)
            if (uri.scheme == "file") {
                File(uri.path.orEmpty()).exists()
            } else {
                appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use {
                    true
                } ?: false
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun deleteFile(contentUriString: String?): Boolean {
        if (contentUriString.isNullOrBlank()) return false
        return try {
            val uri = Uri.parse(contentUriString)
            if (uri.scheme == "file") {
                val f = File(uri.path.orEmpty())
                f.exists() && f.delete()
            } else {
                val doc = DocumentFile.fromSingleUri(appContext, uri)
                if (doc != null && doc.exists() && doc.canWrite()) {
                    doc.delete()
                } else {
                    appContext.contentResolver.delete(uri, null, null) > 0
                }
            }
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun cacheThumbnail(thumbnailUrl: String?, taskId: String): String? = withContext(Dispatchers.IO) {
        if (thumbnailUrl.isNullOrBlank() || !thumbnailUrl.startsWith("https://")) return@withContext null
        return@withContext try {
            val safeId = taskId.replace(Regex("[^A-Za-z0-9_-]"), "")
            val outFile = File(thumbnailCacheDir, "$safeId.jpg")
            val conn = (URL(thumbnailUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                instanceFollowRedirects = true
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        input.copyTo(output)
                    }
                }
                conn.disconnect()
                outFile.absolutePath.takeIf { outFile.length() > 0L }
            } else {
                conn.disconnect()
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun buildOpenIntent(contentUriString: String, mimeType: String): Intent {
        val uri = Uri.parse(contentUriString)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildShareIntent(contentUriString: String, mimeType: String, title: String): Intent {
        val uri = Uri.parse(contentUriString)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun mimeTypeForFormat(format: String, isAudio: Boolean): String {
        return when (format.lowercase()) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "opus" -> "audio/ogg"
            "webm" -> if (isAudio) "audio/webm" else "video/webm"
            "mkv" -> "video/x-matroska"
            else -> "video/mp4"
        }
    }
}
