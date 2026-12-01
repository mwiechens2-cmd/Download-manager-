package com.example.service

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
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
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.DownloadXApplication
import com.example.MainActivity
import com.example.R
import com.example.data.model.DownloadCategory
import com.example.data.model.MediaItemEntity
import com.example.data.model.RecorderAudioSource
import com.example.data.model.RecorderFps
import com.example.data.model.RecorderResolution
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RecorderLiveState(
    val isRecording: Boolean = false,
    val elapsedMillis: Long = 0L,
    val activeFileName: String? = null,
    val lastSavedFileName: String? = null,
    val infoMessage: String? = null,
    val errorMessage: String? = null
)

class ScreenRecordService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var timerJob: Job? = null
    private var systemAudioJob: Job? = null

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var systemAudioTempFile: File? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            scope.launch { stopRecordingInternal() }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val audioName = intent.getStringExtra(EXTRA_AUDIO_SOURCE) ?: RecorderAudioSource.MUTE.name
                val resName = intent.getStringExtra(EXTRA_RESOLUTION) ?: RecorderResolution.FHD_1080.name
                val fpsName = intent.getStringExtra(EXTRA_FPS) ?: RecorderFps.FPS_30.name

                val audioSource = runCatching { RecorderAudioSource.valueOf(audioName) }
                    .getOrDefault(RecorderAudioSource.MUTE)
                val resolution = runCatching { RecorderResolution.valueOf(resName) }
                    .getOrDefault(RecorderResolution.FHD_1080)
                val fps = runCatching { RecorderFps.valueOf(fpsName) }
                    .getOrDefault(RecorderFps.FPS_30)

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    _liveState.value = _liveState.value.copy(
                        isRecording = false,
                        errorMessage = "Screen capture permission was not granted."
                    )
                    stopSelf()
                    return START_NOT_STICKY
                }

                startForegroundWithType(audioSource)
                beginCapture(resultCode, resultData, audioSource, resolution, fps)
            }
            ACTION_STOP -> {
                scope.launch { stopRecordingInternal() }
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundWithType(audioSource: RecorderAudioSource) {
        val notif = buildNotification("Recording screen • 00:00")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = if (audioSource == RecorderAudioSource.MICROPHONE ||
                audioSource == RecorderAudioSource.MIC_AND_SYSTEM
            ) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            startForeground(NOTIFICATION_ID, notif, fgsType)
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
    }

    @SuppressLint("MissingPermission")
    private fun beginCapture(
        resultCode: Int,
        resultData: Intent,
        audioSource: RecorderAudioSource,
        resolution: RecorderResolution,
        fps: RecorderFps
    ) {
        try {
            val container = (applicationContext as DownloadXApplication).container
            val storage = container.storageManager
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = storage.createUniqueTargetFile(
                storage.getRecordingsDirectory(),
                "DownloadX_Rec_$stamp.mp4"
            )
            outputFile = outFile

            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, resultData)
            mediaProjection = projection
            projection?.registerCallback(projectionCallback, null)

            val (width, height, densityDpi) = resolveMetrics(resolution)

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            val useMicInRecorder = audioSource == RecorderAudioSource.MICROPHONE ||
                audioSource == RecorderAudioSource.MIC_AND_SYSTEM

            if (useMicInRecorder) {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setOutputFile(outFile.absolutePath)
            recorder.setVideoSize(width, height)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            recorder.setVideoEncodingBitRate(resolution.bitrate)
            recorder.setVideoFrameRate(fps.fps)
            if (useMicInRecorder) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(128_000)
                recorder.setAudioSamplingRate(44_100)
            }
            recorder.prepare()

            val display = projection?.createVirtualDisplay(
                "DownloadXRecorder",
                width,
                height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface,
                null,
                null
            )
            virtualDisplay = display
            mediaRecorder = recorder
            recorder.start()

            // Optional Android 10+ AudioPlaybackCapture companion track when System Audio is selected
            var infoMsg: String? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                (audioSource == RecorderAudioSource.SYSTEM_AUDIO || audioSource == RecorderAudioSource.MIC_AND_SYSTEM) &&
                projection != null
            ) {
                val sysFile = storage.createUniqueTargetFile(
                    storage.getRecordingsDirectory(),
                    "DownloadX_SysAudio_$stamp.m4a"
                )
                systemAudioTempFile = sysFile
                startSystemAudioCapture(projection, sysFile)
                infoMsg = "System audio capture active where permitted by source apps."
            } else if (audioSource == RecorderAudioSource.SYSTEM_AUDIO && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                infoMsg = "System audio capture requires Android 10+."
            }

            val startTime = System.currentTimeMillis()
            _liveState.value = RecorderLiveState(
                isRecording = true,
                elapsedMillis = 0L,
                activeFileName = outFile.name,
                infoMessage = infoMsg,
                errorMessage = null
            )

            timerJob?.cancel()
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            timerJob = scope.launch {
                while (isActive) {
                    val elapsed = System.currentTimeMillis() - startTime
                    _liveState.value = _liveState.value.copy(elapsedMillis = elapsed)
                    nm.notify(
                        NOTIFICATION_ID,
                        buildNotification("Recording • ${formatClock(elapsed)}")
                    )
                    delay(500L)
                }
            }
        } catch (t: Throwable) {
            _liveState.value = RecorderLiveState(
                isRecording = false,
                errorMessage = t.message ?: "Unable to start screen recording"
            )
            cleanupRecorderResources()
            stopSelf()
        }
    }

    @SuppressLint("MissingPermission")
    private fun startSystemAudioCapture(projection: MediaProjection, destM4a: File) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        systemAudioJob = scope.launch(Dispatchers.IO) {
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

                val audioRecord = AudioRecord.Builder()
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
                val pcmBuffer = ByteArray(minBuf)
                val info = MediaCodec.BufferInfo()
                var ptsUs = 0L

                audioRecord.startRecording()
                try {
                    while (isActive) {
                        val read = audioRecord.read(pcmBuffer, 0, pcmBuffer.size)
                        if (read > 0) {
                            val inIdx = codec.dequeueInputBuffer(10_000)
                            if (inIdx >= 0) {
                                val inBuf: ByteBuffer? = codec.getInputBuffer(inIdx)
                                inBuf?.clear()
                                inBuf?.put(pcmBuffer, 0, read)
                                codec.queueInputBuffer(inIdx, 0, read, ptsUs, 0)
                                ptsUs += (read.toLong() * 1_000_000L) / (sampleRate * 4L)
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
                    runCatching { audioRecord.stop() }
                    runCatching { audioRecord.release() }
                    runCatching { codec.stop(); codec.release() }
                    if (muxerStarted) runCatching { muxer.stop() }
                    runCatching { muxer.release() }
                }
            }
        }
    }

    private suspend fun stopRecordingInternal() {
        timerJob?.cancel()
        systemAudioJob?.cancel()
        cleanupRecorderResources()

        val savedFile = outputFile
        val sysAudioFile = systemAudioTempFile
        outputFile = null
        systemAudioTempFile = null

        val container = (applicationContext as DownloadXApplication).container
        val settings = container.settingsDataStore.settingsFlow.first()

        var savedName: String? = null
        if (savedFile != null && savedFile.exists() && savedFile.length() > 0L) {
            val publishedUri = container.storageManager.publishToSystemMediaOrSaf(
                sourceFile = savedFile,
                fileName = savedFile.name,
                mimeType = "video/mp4",
                category = DownloadCategory.VIDEO,
                safTreeUriString = settings.defaultDirectoryUri
            )
            val durationMs = container.storageManager.probeMediaDurationMillis(savedFile)
            container.database.mediaDao().insert(
                MediaItemEntity(
                    title = savedFile.name,
                    category = DownloadCategory.VIDEO,
                    mimeType = "video/mp4",
                    sizeBytes = savedFile.length(),
                    durationMillis = durationMs,
                    localPath = savedFile.absolutePath,
                    contentUri = publishedUri,
                    isRecording = true
                )
            )
            savedName = savedFile.name
        }

        if (sysAudioFile != null && sysAudioFile.exists() && sysAudioFile.length() > 1024L) {
            val publishedAudio = container.storageManager.publishToSystemMediaOrSaf(
                sourceFile = sysAudioFile,
                fileName = sysAudioFile.name,
                mimeType = "audio/mp4",
                category = DownloadCategory.MUSIC,
                safTreeUriString = settings.defaultDirectoryUri
            )
            container.database.mediaDao().insert(
                MediaItemEntity(
                    title = sysAudioFile.name,
                    category = DownloadCategory.MUSIC,
                    mimeType = "audio/mp4",
                    sizeBytes = sysAudioFile.length(),
                    durationMillis = container.storageManager.probeMediaDurationMillis(sysAudioFile),
                    localPath = sysAudioFile.absolutePath,
                    contentUri = publishedAudio,
                    isRecording = true
                )
            )
        } else {
            sysAudioFile?.delete()
        }

        _liveState.value = RecorderLiveState(
            isRecording = false,
            elapsedMillis = 0L,
            activeFileName = null,
            lastSavedFileName = savedName,
            infoMessage = if (savedName != null) "Saved $savedName to Media Library" else null,
            errorMessage = null
        )

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cleanupRecorderResources() {
        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
    }

    private fun resolveMetrics(preset: RecorderResolution): Triple<Int, Int, Int> {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(dm)
        val density = dm.densityDpi.coerceAtLeast(160)
        return when (preset) {
            RecorderResolution.HD_720 -> Triple(720, 1280, density)
            RecorderResolution.FHD_1080 -> Triple(1080, 1920, density)
            RecorderResolution.NATIVE -> {
                val w = (dm.widthPixels / 2) * 2
                val h = (dm.heightPixels / 2) * 2
                Triple(w.coerceAtLeast(480), h.coerceAtLeast(640), density)
            }
        }
    }

    private fun formatClock(ms: Long): String {
        val totalSec = ms / 1000L
        return String.format(Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_recorder),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_recorder_desc)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, ScreenRecordService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("DownloadX Screen Recorder")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopIntent)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        timerJob?.cancel()
        systemAudioJob?.cancel()
        cleanupRecorderResources()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "downloadx_recorder_channel"
        const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.downloadx.recorder.START"
        const val ACTION_STOP = "com.downloadx.recorder.STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_AUDIO_SOURCE = "audio_source"
        const val EXTRA_RESOLUTION = "resolution"
        const val EXTRA_FPS = "fps"

        private val _liveState = MutableStateFlow(RecorderLiveState())
        val liveState: StateFlow<RecorderLiveState> = _liveState.asStateFlow()
    }
}
