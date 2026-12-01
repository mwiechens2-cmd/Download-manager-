package com.example.service

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

object SystemAudioCapturer {

    @SuppressLint("MissingPermission")
    @RequiresApi(Build.VERSION_CODES.Q)
    fun startCapture(
        scope: CoroutineScope,
        projection: MediaProjection,
        destM4a: File,
        mixMicrophone: Boolean = false
    ): Job = scope.launch(Dispatchers.IO) {
        runCatching {
            val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()

            val sampleRate = 44_100
            val channelConfig = AudioFormat.CHANNEL_IN_STEREO
            val encoding = AudioFormat.ENCODING_PCM_16BIT
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
                .coerceAtLeast(4096)

            val sysRecord = AudioRecord.Builder()
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(encoding)
                        .setSampleRate(sampleRate)
                        .setChannelMask(channelConfig)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setAudioPlaybackCaptureConfig(config)
                .build()

            val micRecord = if (mixMicrophone) {
                runCatching {
                    val micMin = AudioRecord.getMinBufferSize(
                        sampleRate,
                        AudioFormat.CHANNEL_IN_MONO,
                        encoding
                    ).coerceAtLeast(2048)
                    AudioRecord.Builder()
                        .setAudioSource(MediaRecorder.AudioSource.MIC)
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(encoding)
                                .setSampleRate(sampleRate)
                                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(micMin * 2)
                        .build()
                        .takeIf { it.state == AudioRecord.STATE_INITIALIZED }
                }.getOrNull()
            } else null

            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, minBuf)
            }
            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            val muxer = MediaMuxer(destM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            val sysBuffer = ByteArray(minBuf)
            val micBuffer = ByteArray(minBuf / 2)
            val info = MediaCodec.BufferInfo()
            var ptsUs = 0L

            sysRecord.startRecording()
            micRecord?.startRecording()
            try {
                while (isActive) {
                    val sysRead = sysRecord.read(sysBuffer, 0, sysBuffer.size)
                    val micRead = micRecord?.read(micBuffer, 0, minOf(micBuffer.size, (sysRead / 2).coerceAtLeast(0))) ?: 0

                    if (sysRead > 0) {
                        if (micRead > 1) {
                            mixMonoMicIntoStereoPcm(sysBuffer, sysRead, micBuffer, micRead)
                        }
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf: ByteBuffer? = codec.getInputBuffer(inIdx)
                            inBuf?.clear()
                            inBuf?.put(sysBuffer, 0, sysRead)
                            codec.queueInputBuffer(inIdx, 0, sysRead, ptsUs, 0)
                            ptsUs += (sysRead.toLong() * 1_000_000L) / (sampleRate * 4L)
                        }
                    }

                    var outIdx = codec.dequeueOutputBuffer(info, 0)
                    while (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            if (!muxerStarted) {
                                trackIndex = muxer.addTrack(codec.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            muxer.writeSampleData(trackIndex, outBuf, info)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        outIdx = codec.dequeueOutputBuffer(info, 0)
                    }
                }
            } finally {
                runCatching { sysRecord.stop() }
                runCatching { sysRecord.release() }
                runCatching { micRecord?.stop() }
                runCatching { micRecord?.release() }
                runCatching { codec.stop(); codec.release() }
                if (muxerStarted) runCatching { muxer.stop() }
                runCatching { muxer.release() }
            }
        }
    }

    internal fun mixMonoMicIntoStereoPcm(
        stereoOut: ByteArray,
        stereoBytes: Int,
        monoIn: ByteArray,
        monoBytes: Int
    ) {
        val stereoShorts = ByteBuffer.wrap(stereoOut, 0, stereoBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val monoShorts = ByteBuffer.wrap(monoIn, 0, monoBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val samplePairs = minOf(stereoShorts.limit() / 2, monoShorts.limit())
        for (i in 0 until samplePairs) {
            val micSample = monoShorts.get(i).toInt()
            val left = (stereoShorts.get(i * 2).toInt() + micSample).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            val right = (stereoShorts.get(i * 2 + 1).toInt() + micSample).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            stereoShorts.put(i * 2, left)
            stereoShorts.put(i * 2 + 1, right)
        }
    }
}
