package com.example.engine

import android.util.Xml
import com.example.data.model.DownloadKind
import com.example.data.model.StreamManifestResult
import com.example.data.model.StreamVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

class StreamManifestParser(private val okHttpClient: OkHttpClient) {

    suspend fun parseManifest(url: String, kind: DownloadKind): StreamManifestResult =
        withContext(Dispatchers.IO) {
            val text = fetchText(url)
            when (kind) {
                DownloadKind.HLS_STREAM -> parseHls(url, text)
                DownloadKind.DASH_STREAM -> parseDash(url, text)
                DownloadKind.HTTP_FILE -> StreamManifestResult(
                    kind = DownloadKind.HTTP_FILE,
                    isEncryptedOrDrm = false,
                    segmentUrls = listOf(url)
                )
            }
        }

    private fun fetchText(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UrlProber.USER_AGENT)
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Manifest HTTP ${resp.code}")
            }
            return resp.body?.string() ?: throw IllegalStateException("Empty manifest")
        }
    }

    private fun parseHls(baseUrl: String, manifest: String): StreamManifestResult {
        val lines = manifest.lines().map { it.trim() }
        val hasEncryption = lines.any { line ->
            line.startsWith("#EXT-X-KEY", ignoreCase = true) &&
                !line.contains("METHOD=NONE", ignoreCase = true)
        } || lines.any { it.startsWith("#EXT-X-SESSION-KEY", ignoreCase = true) }

        if (hasEncryption) {
            return StreamManifestResult(
                kind = DownloadKind.HLS_STREAM,
                isEncryptedOrDrm = true,
                errorMessage = "Encrypted or DRM-protected HLS streams cannot be downloaded."
            )
        }

        // Master playlist?
        if (lines.any { it.startsWith("#EXT-X-STREAM-INF", ignoreCase = true) }) {
            val variants = mutableListOf<StreamVariant>()
            var pendingInfo: String? = null
            for (line in lines) {
                if (line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
                    pendingInfo = line
                } else if (pendingInfo != null && line.isNotEmpty() && !line.startsWith("#")) {
                    val bw = Regex("BANDWIDTH=(\\d+)").find(pendingInfo)?.groupValues?.get(1)
                        ?.toLongOrNull() ?: 0L
                    val res = Regex("RESOLUTION=([0-9]+x[0-9]+)").find(pendingInfo)?.groupValues?.get(1)
                    val resolvedUrl = resolveRelativeUrl(baseUrl, line)
                    val label = res ?: if (bw > 0) "${bw / 1000} kbps" else "Stream ${variants.size + 1}"
                    variants += StreamVariant(label = label, url = resolvedUrl, bandwidth = bw, resolution = res)
                    pendingInfo = null
                }
            }
            val best = variants.maxByOrNull { it.bandwidth }
            if (best != null) {
                val subManifest = fetchText(best.url)
                val parsedSub = parseHls(best.url, subManifest)
                return parsedSub.copy(variants = variants)
            }
        }

        var initUrl: String? = null
        val segments = mutableListOf<String>()
        for (line in lines) {
            if (line.startsWith("#EXT-X-MAP:", ignoreCase = true)) {
                val uri = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                if (!uri.isNullOrBlank()) {
                    initUrl = resolveRelativeUrl(baseUrl, uri)
                }
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                segments += resolveRelativeUrl(baseUrl, line)
            }
        }

        return StreamManifestResult(
            kind = DownloadKind.HLS_STREAM,
            isEncryptedOrDrm = false,
            segmentUrls = segments,
            initializationUrl = initUrl,
            errorMessage = if (segments.isEmpty()) "No playable media segments found in M3U8 playlist." else null
        )
    }

    private fun parseDash(baseUrl: String, xmlText: String): StreamManifestResult {
        if (xmlText.contains("ContentProtection", ignoreCase = true) ||
            xmlText.contains("cenc:", ignoreCase = true)
        ) {
            return StreamManifestResult(
                kind = DownloadKind.DASH_STREAM,
                isEncryptedOrDrm = true,
                errorMessage = "DRM-protected MPEG-DASH streams are not supported."
            )
        }

        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xmlText))

        val baseUrls = mutableListOf<String>()
        val segmentUrls = mutableListOf<String>()
        var initUrl: String? = null
        var mediaTemplate: String? = null
        var startNumber = 1
        var durationAttr = 0L
        var timescale = 1L
        var currentPeriodDurationSec = 0.0
        var representationId: String? = null

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "MPD" -> {
                        val dur = parser.getAttributeValue(null, "mediaPresentationDuration")
                        currentPeriodDurationSec = parseIsoDurationSeconds(dur)
                    }
                    "Representation" -> {
                        if (representationId == null) {
                            representationId = parser.getAttributeValue(null, "id")
                        }
                    }
                    "BaseURL" -> {
                        val text = parser.nextText().trim()
                        if (text.isNotEmpty()) {
                            baseUrls += resolveRelativeUrl(baseUrl, text)
                        }
                    }
                    "SegmentURL" -> {
                        val media = parser.getAttributeValue(null, "media")
                        if (!media.isNullOrBlank()) {
                            segmentUrls += resolveRelativeUrl(baseUrl, media)
                        }
                    }
                    "Initialization" -> {
                        val src = parser.getAttributeValue(null, "sourceURL")
                        if (!src.isNullOrBlank() && initUrl == null) {
                            initUrl = resolveRelativeUrl(baseUrl, src)
                        }
                    }
                    "SegmentTemplate" -> {
                        if (mediaTemplate == null) {
                            mediaTemplate = parser.getAttributeValue(null, "media")
                            val initAttr = parser.getAttributeValue(null, "initialization")
                            if (!initAttr.isNullOrBlank()) {
                                val resolvedInit = initAttr.replace("\$RepresentationID\$", representationId.orEmpty())
                                initUrl = resolveRelativeUrl(baseUrl, resolvedInit)
                            }
                            startNumber = parser.getAttributeValue(null, "startNumber")?.toIntOrNull() ?: 1
                            durationAttr = parser.getAttributeValue(null, "duration")?.toLongOrNull() ?: 0L
                            timescale = parser.getAttributeValue(null, "timescale")?.toLongOrNull() ?: 1L
                        }
                    }
                }
            }
            eventType = parser.next()
        }

        if (segmentUrls.isEmpty() && !mediaTemplate.isNullOrBlank() && durationAttr > 0L && currentPeriodDurationSec > 0.0) {
            val segDurationSec = durationAttr.toDouble() / timescale.coerceAtLeast(1L).toDouble()
            val count = ((currentPeriodDurationSec / segDurationSec).toInt()).coerceIn(1, 500)
            for (idx in 0 until count) {
                val number = startNumber + idx
                val expanded = mediaTemplate
                    .replace("\$Number\$", number.toString())
                    .replace("\$RepresentationID\$", representationId.orEmpty())
                segmentUrls += resolveRelativeUrl(baseUrl, expanded)
            }
        }

        if (segmentUrls.isEmpty() && baseUrls.isNotEmpty()) {
            segmentUrls += baseUrls.first()
        }

        return StreamManifestResult(
            kind = DownloadKind.DASH_STREAM,
            isEncryptedOrDrm = false,
            segmentUrls = segmentUrls,
            initializationUrl = initUrl,
            errorMessage = if (segmentUrls.isEmpty()) "No unencrypted DASH segments found in MPD." else null
        )
    }

    private fun parseIsoDurationSeconds(iso: String?): Double {
        if (iso.isNullOrBlank()) return 0.0
        val h = Regex("(\\d+(?:\\.\\d+)?)H").find(iso)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        val m = Regex("(\\d+(?:\\.\\d+)?)M").find(iso)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        val s = Regex("(\\d+(?:\\.\\d+)?)S").find(iso)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        return h * 3600.0 + m * 60.0 + s
    }

    private fun resolveRelativeUrl(baseUrl: String, relative: String): String {
        if (relative.startsWith("http://", true) || relative.startsWith("https://", true)) {
            return relative
        }
        val base = baseUrl.toHttpUrlOrNull() ?: return relative
        return base.resolve(relative)?.toString() ?: relative
    }
}
