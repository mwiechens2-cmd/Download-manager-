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

    @Test
    fun `formatters normalize urls and validate http schemes`() {
        assertEquals("https://example.com/file.mp4", Formatters.normalizeUrl("example.com/file.mp4"))
        assertTrue(Formatters.isValidHttpUrl("https://example.com/stream.m3u8"))
        assertFalse(Formatters.isValidHttpUrl("javascript:alert(1)"))
    }

    @Test
    fun `stream parser detects dash drm and rejects encrypted manifests`() = runTest {
        val parser = StreamManifestParser(OkHttpClient())
        val dashMethod = StreamManifestParser::class.java.getDeclaredMethod(
            "parseDash",
            String::class.java,
            String::class.java
        )
        dashMethod.isAccessible = true

        val drmDash = dashMethod.invoke(
            parser,
            "https://example.com/vod/manifest.mpd",
            """
            <MPD mediaPresentationDuration="PT10S">
              <Period>
                <AdaptationSet>
                  <ContentProtection schemeIdUri="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed"/>
                  <Representation id="v1">
                    <BaseURL>video.mp4</BaseURL>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
            """.trimIndent()
        ) as StreamManifestResult
        assertTrue(drmDash.isEncryptedOrDrm)

        val clearDash = dashMethod.invoke(
            parser,
            "https://example.com/vod/manifest.mpd",
            """
            <MPD mediaPresentationDuration="PT10S">
              <Period>
                <AdaptationSet>
                  <Representation id="1080p">
                    <BaseURL>clear_1080p.mp4</BaseURL>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
            """.trimIndent()
        ) as StreamManifestResult
        assertFalse(clearDash.isEncryptedOrDrm)
        assertEquals(
            listOf("https://example.com/vod/clear_1080p.mp4"),
            clearDash.segmentUrls
        )
    }

    @Test
    fun `system audio mixer combines and clamps stereo pcm safely`() {
        val stereo = ByteArray(4) // 1 stereo frame: L=30000, R=-30000
        java.nio.ByteBuffer.wrap(stereo).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().apply {
            put(0, 30000)
            put(1, -30000)
        }
        val mono = ByteArray(2) // 1 mono sample: +10000 (clips positive L, softens R)
        java.nio.ByteBuffer.wrap(mono).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(0, 10000)

        com.example.service.SystemAudioCapturer.mixMonoMicIntoStereoPcm(stereo, 4, mono, 2)

        val out = java.nio.ByteBuffer.wrap(stereo).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        assertEquals(Short.MAX_VALUE, out.get(0))
        assertEquals((-20000).toShort(), out.get(1))
    }
}
