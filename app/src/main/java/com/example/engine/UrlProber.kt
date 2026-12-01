package com.example.engine

import android.webkit.MimeTypeMap
import com.example.data.model.DownloadKind
import com.example.data.model.UrlProbeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class UrlProber(
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) {
    suspend fun probe(rawUrl: String): Result<UrlProbeResult> = withContext(Dispatchers.IO) {
        runCatching {
            val url = Formatters.normalizeUrl(rawUrl)
            require(Formatters.isValidHttpUrl(url)) { "Enter a valid http:// or https:// URL" }

            var finalUrl = url
            var fileName: String? = null
            var mimeType: String? = null
            var contentLength = -1L
            var supportsRanges = false
            var eTag: String? = null

            // Attempt HEAD first
            val headRequest = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", USER_AGENT)
                .build()

            runCatching {
                okHttpClient.newCall(headRequest).execute().use { resp ->
                    finalUrl = resp.request.url.toString()
                    if (resp.isSuccessful) {
                        mimeType = resp.header("Content-Type")
                        contentLength = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                        supportsRanges = resp.header("Accept-Ranges")
                            ?.contains("bytes", ignoreCase = true) == true
                        fileName = Formatters.parseContentDispositionFileName(
                            resp.header("Content-Disposition")
                        )
                        eTag = resp.header("ETag")
                    }
                }
            }

            // Fallback to Range: bytes=0-0 GET when HEAD doesn't reveal length or range support
            if (contentLength <= 0L || !supportsRanges) {
                val rangeRequest = Request.Builder()
                    .url(finalUrl)
                    .get()
                    .header("User-Agent", USER_AGENT)
                    .header("Range", "bytes=0-0")
                    .build()

                okHttpClient.newCall(rangeRequest).execute().use { resp ->
                    finalUrl = resp.request.url.toString()
                    if (!resp.isSuccessful && resp.code != 206) {
                        throw IllegalStateException("Server returned HTTP ${resp.code}")
                    }
                    if (mimeType.isNullOrBlank()) {
                        mimeType = resp.header("Content-Type")
                    }
                    if (fileName.isNullOrBlank()) {
                        fileName = Formatters.parseContentDispositionFileName(
                            resp.header("Content-Disposition")
                        )
                    }
                    if (eTag.isNullOrBlank()) {
                        eTag = resp.header("ETag")
                    }
                    if (resp.code == 206) {
                        supportsRanges = true
                        val contentRange = resp.header("Content-Range")
                        val totalFromRange = contentRange?.substringAfter('/')?.toLongOrNull()
                        if (totalFromRange != null && totalFromRange > 0L) {
                            contentLength = totalFromRange
                        }
                    } else if (contentLength <= 0L) {
                        contentLength = resp.header("Content-Length")?.toLongOrNull()
                            ?: resp.body?.contentLength()?.takeIf { it > 0L } ?: -1L
                        if (!supportsRanges) {
                            supportsRanges = resp.header("Accept-Ranges")
                                ?.contains("bytes", ignoreCase = true) == true
                        }
                    }
                }
            }

            val resolvedMime = Formatters.resolveMimeType(
                fileName = fileName ?: finalUrl,
                headerMime = mimeType
            )
            val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(resolvedMime)
            val resolvedFileName = fileName ?: Formatters.sanitizeFileName(finalUrl, extFromMime)
            val kind = Formatters.detectKind(finalUrl, resolvedMime)

            val warning = when {
                kind == DownloadKind.HLS_STREAM -> "Unencrypted HLS stream detected"
                kind == DownloadKind.DASH_STREAM -> "Unencrypted MPEG-DASH stream detected"
                !supportsRanges -> "Server does not advertise Byte-Range; single connection will be used"
                else -> null
            }

            UrlProbeResult(
                url = finalUrl,
                fileName = resolvedFileName,
                mimeType = resolvedMime,
                totalBytes = contentLength,
                supportsRanges = supportsRanges && kind == DownloadKind.HTTP_FILE && contentLength > 0L,
                eTag = eTag,
                kind = kind,
                warningMessage = warning
            )
        }
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; DownloadX) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"
    }
}
