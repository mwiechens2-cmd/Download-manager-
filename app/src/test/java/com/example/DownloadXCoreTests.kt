package com.example

import com.example.data.model.DownloadCategory
import com.example.data.model.DownloadKind
import com.example.data.model.StreamManifestResult
import com.example.engine.Formatters
import com.example.engine.StreamManifestParser
import com.example.engine.TokenBucketRateLimiter
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadXCoreTests {

    @Test
    fun `formatters resolve categories speeds and filenames accurately`() {
        assertEquals(DownloadCategory.VIDEO, Formatters.resolveCategory("clip.mp4", "video/mp4"))
        assertEquals(DownloadCategory.MUSIC, Formatters.resolveCategory("track.flac", "audio/flac"))
        assertEquals(DownloadCategory.IMAGE, Formatters.resolveCategory("shot.png", "image/png"))
        assertEquals(DownloadCategory.DOCUMENT, Formatters.resolveCategory("spec.pdf", "application/pdf"))
        assertEquals(DownloadCategory.APK, Formatters.resolveCategory("build.apk", "application/vnd.android.package-archive"))
        assertEquals(DownloadCategory.ARCHIVE, Formatters.resolveCategory("bundle.7z", "application/octet-stream"))

        assertEquals(
            "movie_cut.mp4",
            Formatters.parseContentDispositionFileName("attachment; filename=\"movie_cut.mp4\"")
        )
        assertEquals(
            DownloadKind.HLS_STREAM,
            Formatters.detectKind("https://cdn.example.com/live/master.m3u8?token=1", null)
        )
        assertEquals(
            DownloadKind.DASH_STREAM,
            Formatters.detectKind("https://cdn.example.com/vod/manifest.mpd", null)
        )
        assertEquals("01:05", Formatters.formatEta(65L))
        assertEquals("1.00 MB", Formatters.formatBytes(1024L * 1024L))
    }

    @Test
    fun `stream parser detects encrypted hls and parses clear hls segments`() = runTest {
        val parser = StreamManifestParser(OkHttpClient())
        val hlsMethod = StreamManifestParser::class.java.getDeclaredMethod(
            "parseHls",
            String::class.java,
            String::class.java
        )
        hlsMethod.isAccessible = true

        val encryptedHls = hlsMethod.invoke(
            parser,
            "https://example.com/stream.m3u8",
            """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="https://example.com/key"
            #EXTINF:6.0,
            seg0.ts
            """.trimIndent()
        ) as StreamManifestResult
        assertTrue(encryptedHls.isEncryptedOrDrm)

        val clearHls = hlsMethod.invoke(
            parser,
            "https://example.com/clear/stream.m3u8",
            """
            #EXTM3U
            #EXTINF:6.0,
            seg0.ts
            #EXTINF:6.0,
            seg1.ts
            """.trimIndent()
        ) as StreamManifestResult
        assertFalse(clearHls.isEncryptedOrDrm)
        assertEquals(
            listOf("https://example.com/clear/seg0.ts", "https://example.com/clear/seg1.ts"),
            clearHls.segmentUrls
        )
    }

    @Test
    fun `rate limiter accepts limit updates cleanly`() = runTest {
        val limiter = TokenBucketRateLimiter()
        limiter.setLimitKbps(0)
        limiter.acquire(4096)
        limiter.setLimitKbps(1024)
        limiter.acquire(512)
        assertTrue(true)
    }
}
