package com.example.service

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

object Mp4TrackMuxer {

    /**
     * Merges a video-only (or primary) MP4 file and an AAC/M4A audio file into a single
     * self-contained MP4 file. Returns true if both video and audio tracks were successfully muxed.
     */
    suspend fun muxVideoAndAudio(
        videoFile: File,
        audioFile: File,
        outputFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        if (!videoFile.exists() || !audioFile.exists() || audioFile.length() < 512L) {
            return@withContext false
        }

        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val videoTrackIdx = findTrackIndex(videoExtractor, "video/")
            val audioTrackIdx = findTrackIndex(audioExtractor, "audio/")
            if (videoTrackIdx < 0 || audioTrackIdx < 0) {
                return@withContext false
            }

            videoExtractor.selectTrack(videoTrackIdx)
            audioExtractor.selectTrack(audioTrackIdx)

            val videoFormat = videoExtractor.getTrackFormat(videoTrackIdx)
            val audioFormat = audioExtractor.getTrackFormat(audioTrackIdx)

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxVideoTrack = muxer.addTrack(videoFormat)
            val muxAudioTrack = muxer.addTrack(audioFormat)
            muxer.start()
            muxerStarted = true

            val bufferSize = resolveMaxBufferSize(videoFormat, audioFormat)
            val buffer = ByteBuffer.allocateDirect(bufferSize)
            val info = MediaCodec.BufferInfo()

            val videoWritten = copyTrackSamples(videoExtractor, muxer, muxVideoTrack, buffer, info)
            val audioWritten = copyTrackSamples(audioExtractor, muxer, muxAudioTrack, buffer, info)
            videoWritten > 0 && audioWritten > 0
        } catch (_: Throwable) {
            runCatching { outputFile.delete() }
            false
        } finally {
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(mimePrefix)) {
                return i
            }
        }
        return -1
    }

    private fun resolveMaxBufferSize(videoFormat: MediaFormat, audioFormat: MediaFormat): Int {
        val vMax = if (videoFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
            videoFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
        } else 512 * 1024
        val aMax = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
            audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
        } else 128 * 1024
        return maxOf(vMax, aMax, 512 * 1024)
    }

    private fun copyTrackSamples(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        muxTrackIndex: Int,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo
    ): Int {
        var count = 0
        var lastPtsUs = -1L
        while (true) {
            buffer.clear()
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) break

            val pts = extractor.sampleTime.coerceAtLeast(0L)
            if (pts <= lastPtsUs) {
                extractor.advance()
                continue
            }
            lastPtsUs = pts

            info.offset = 0
            info.size = sampleSize
            info.presentationTimeUs = pts
            info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                MediaCodec.BUFFER_FLAG_KEY_FRAME
            } else {
                0
            }

            buffer.position(0)
            buffer.limit(sampleSize)
            muxer.writeSampleData(muxTrackIndex, buffer, info)
            count++
            extractor.advance()
        }
        return count
    }
}
