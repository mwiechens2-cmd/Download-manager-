package com.example.engine

import android.webkit.MimeTypeMap
import com.example.data.model.DownloadCategory
import com.example.data.model.DownloadKind
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URLDecoder
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object Formatters {

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "Unknown"
        if (bytes < 1024L) return "$bytes B"
        val exp = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceAtMost(4)
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val value = bytes / 1024.0.pow(exp.toDouble())
        return String.format(Locale.US, "%.2f %s", value, units[exp])
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0.0 KB/s"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatSpeedSplit(bytesPerSec: Long): Pair<String, String> {
        if (bytesPerSec <= 0L) return "0.0" to "KB/s"
        if (bytesPerSec < 1024L) return "$bytesPerSec" to "B/s"
        val exp = (log10(bytesPerSec.toDouble()) / log10(1024.0)).toInt().coerceAtMost(3)
        val units = arrayOf("B/s", "KB/s", "MB/s", "GB/s")
        val value = bytesPerSec / 1024.0.pow(exp.toDouble())
        val formatted = if (value >= 100.0) {
            String.format(Locale.US, "%.0f", value)
        } else if (value >= 10.0) {
            String.format(Locale.US, "%.1f", value)
        } else {
            String.format(Locale.US, "%.2f", value)
        }
        return formatted to units[exp]
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0L) return "--:--"
        val hrs = seconds / 3600L
        val mins = (seconds % 3600L) / 60L
        val secs = seconds % 60L
        return if (hrs > 0L) {
            String.format(Locale.US, "%dh %02dm", hrs, mins)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatDuration(millis: Long): String {
        if (millis <= 0L) return "00:00"
        return formatEta(millis / 1000L)
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun isValidHttpUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("http://", true) && !trimmed.startsWith("https://", true)) {
            return false
        }
        val parsed = trimmed.toHttpUrlOrNull() ?: return false
        return parsed.host.isNotBlank()
    }

    fun sanitizeFileName(rawName: String, fallbackExt: String? = null): String {
        val decoded = runCatching { URLDecoder.decode(rawName, "UTF-8") }.getOrDefault(rawName)
        val clean = decoded
            .substringAfterLast('/')
            .substringBefore('?')
            .substringBefore('#')
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .take(140)
        val base = clean.ifBlank { "download_${System.currentTimeMillis()}" }
        return if (!base.contains('.') && !fallbackExt.isNullOrBlank()) {
            "$base.$fallbackExt"
        } else {
            base
        }
    }

    fun parseContentDispositionFileName(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val utf8Match = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(header)
        if (utf8Match != null) {
            return sanitizeFileName(utf8Match.groupValues[1])
        }
        val stdMatch = Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(header)
        return stdMatch?.groupValues?.getOrNull(1)?.let { sanitizeFileName(it) }
    }

    fun resolveMimeType(fileName: String, headerMime: String?): String {
        val cleanHeader = headerMime?.substringBefore(';')?.trim()?.lowercase(Locale.US)
        if (!cleanHeader.isNullOrBlank() && cleanHeader != "application/octet-stream") {
            return cleanHeader
        }
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: when (ext) {
                "m3u8" -> "application/vnd.apple.mpegurl"
                "mpd" -> "application/dash+xml"
                "mkv" -> "video/x-matroska"
                "apk" -> "application/vnd.android.package-archive"
                "zip" -> "application/zip"
                "rar" -> "application/vnd.rar"
                "7z" -> "application/x-7z-compressed"
                else -> "application/octet-stream"
            }
    }

    fun resolveCategory(fileName: String, mimeType: String): DownloadCategory {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val mime = mimeType.lowercase(Locale.US)
        return when {
            ext == "apk" || mime == "application/vnd.android.package-archive" -> DownloadCategory.APK
            ext in setOf("mp4", "mkv", "webm", "avi", "mov", "flv", "ts", "m4v", "3gp") ||
                mime.startsWith("video/") -> DownloadCategory.VIDEO
            ext in setOf("mp3", "aac", "m4a", "flac", "wav", "ogg", "opus") ||
                mime.startsWith("audio/") -> DownloadCategory.MUSIC
            ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "svg", "heic") ||
                mime.startsWith("image/") -> DownloadCategory.IMAGE
            ext in setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz") ||
                mime.contains("zip") || mime.contains("compressed") || mime.contains("tar") -> DownloadCategory.ARCHIVE
            ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub", "md", "json") ||
                mime.startsWith("text/") || mime.contains("pdf") || mime.contains("document") -> DownloadCategory.DOCUMENT
            else -> DownloadCategory.OTHER
        }
    }

    fun detectKind(url: String, mimeType: String?): DownloadKind {
        val cleanUrl = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        val mime = mimeType?.lowercase(Locale.US).orEmpty()
        return when {
            cleanUrl.endsWith(".m3u8") || mime.contains("mpegurl") -> DownloadKind.HLS_STREAM
            cleanUrl.endsWith(".mpd") || mime.contains("dash+xml") -> DownloadKind.DASH_STREAM
            else -> DownloadKind.HTTP_FILE
        }
    }
}
