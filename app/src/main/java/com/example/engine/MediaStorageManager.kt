package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import com.example.data.model.DownloadCategory
import com.example.data.model.MediaItemEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

class MediaStorageManager(private val context: Context) {

    fun getTempDirectory(taskId: Long): File {
        val dir = File(context.filesDir, "download_segments/$taskId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getLibraryDirectory(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val dir = File(base, "DownloadX")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getRecordingsDirectory(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val dir = File(base, "DownloadX_Recordings")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun createUniqueTargetFile(directory: File, desiredName: String): File {
        val clean = Formatters.sanitizeFileName(desiredName)
        var candidate = File(directory, clean)
        if (!candidate.exists()) return candidate

        val dotIdx = clean.lastIndexOf('.')
        val stem = if (dotIdx > 0) clean.substring(0, dotIdx) else clean
        val ext = if (dotIdx > 0) clean.substring(dotIdx) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(directory, "${stem}_($index)$ext")
            index++
        }
        return candidate
    }

    suspend fun publishToSystemMediaOrSaf(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        category: DownloadCategory,
        safTreeUriString: String?
    ): String? = withContext(Dispatchers.IO) {
        // 1. If user chose a custom SAF folder in Settings, copy there
        if (!safTreeUriString.isNullOrBlank()) {
            runCatching {
                val treeUri = safTreeUriString.toUri()
                val tree = DocumentFile.fromTreeUri(context, treeUri)
                if (tree != null && tree.canWrite()) {
                    val created = tree.createFile(mimeType, fileName)
                    if (created != null) {
                        context.contentResolver.openOutputStream(created.uri)?.use { out ->
                            FileInputStream(sourceFile).use { input ->
                                input.copyTo(out, bufferSize = 64 * 1024)
                            }
                        }
                        return@withContext created.uri.toString()
                    }
                }
            }
        }

        // 2. Also index into MediaStore on API 29+ (zero broad storage permissions needed)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val collection = when (category) {
                    DownloadCategory.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    DownloadCategory.MUSIC -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    DownloadCategory.IMAGE -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                    else -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val relativePath = when (category) {
                    DownloadCategory.VIDEO -> "${Environment.DIRECTORY_MOVIES}/DownloadX"
                    DownloadCategory.MUSIC -> "${Environment.DIRECTORY_MUSIC}/DownloadX"
                    DownloadCategory.IMAGE -> "${Environment.DIRECTORY_PICTURES}/DownloadX"
                    else -> "${Environment.DIRECTORY_DOWNLOADS}/DownloadX"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(collection, values)
                if (itemUri != null) {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        FileInputStream(sourceFile).use { input ->
                            input.copyTo(out, bufferSize = 64 * 1024)
                        }
                    }
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    return@withContext itemUri.toString()
                }
            }
        }
        null
    }

    fun probeMediaDurationMillis(file: File): Long {
        if (!file.exists()) return 0L
        val retriever = MediaMetadataRetriever()
        return runCatching {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        }.getOrDefault(0L).also {
            runCatching { retriever.release() }
        }
    }

    fun getShareUri(item: MediaItemEntity): Uri {
        val file = File(item.localPath)
        if (file.exists()) {
            return FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }
        return (item.contentUri ?: "").toUri()
    }

    fun buildShareIntent(item: MediaItemEntity): Intent {
        val uri = getShareUri(item)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "Share ${item.title}")
    }

    suspend fun renameMediaFile(item: MediaItemEntity, newName: String): MediaItemEntity? =
        withContext(Dispatchers.IO) {
            val sanitized = Formatters.sanitizeFileName(newName)
            val oldFile = File(item.localPath)
            if (!oldFile.exists()) return@withContext null
            val target = File(oldFile.parentFile, sanitized)
            if (target.exists()) return@withContext null
            if (!oldFile.renameTo(target)) return@withContext null

            val ext = sanitized.substringAfterLast('.', "").lowercase()
            val newMime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: item.mimeType
            val newCategory = Formatters.resolveCategory(sanitized, newMime)
            item.copy(
                title = sanitized,
                localPath = target.absolutePath,
                mimeType = newMime,
                category = newCategory
            )
        }

    suspend fun exportToSafUri(item: MediaItemEntity, destinationUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val src = File(item.localPath)
                if (!src.exists()) return@withContext false
                context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                    FileInputStream(src).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                }
                true
            }.getOrDefault(false)
        }

    suspend fun moveFileToSafTree(item: MediaItemEntity, treeUri: Uri): MediaItemEntity? =
        withContext(Dispatchers.IO) {
            runCatching {
                val src = File(item.localPath)
                if (!src.exists()) return@withContext null
                val tree = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext null
                val created = tree.createFile(item.mimeType, item.title) ?: return@withContext null
                context.contentResolver.openOutputStream(created.uri)?.use { out ->
                    FileInputStream(src).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                }
                item.copy(contentUri = created.uri.toString())
            }.getOrNull()
        }

    suspend fun deleteMediaFile(item: MediaItemEntity) = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(item.localPath)
            if (f.exists()) f.delete()
        }
        item.contentUri?.let { uriStr ->
            runCatching {
                context.contentResolver.delete(uriStr.toUri(), null, null)
            }
        }
    }

    fun cleanupTempDirectory(taskId: Long) {
        val dir = File(context.filesDir, "download_segments/$taskId")
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }
}
