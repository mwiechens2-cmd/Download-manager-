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
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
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
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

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
    private val isStopping = AtomicBoolean(false)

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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val fgsType = if (audioSource == RecorderAudioSource.MICROPHONE ||
                audioSource == RecorderAudioSource.MIC_AND_SYSTEM
            ) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            startForeground(NOTIFICATION_ID, notif, fgsType)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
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
        isStopping.set(false)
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
            val mainHandler = Handler(Looper.getMainLooper())
            projection?.registerCallback(projectionCallback, mainHandler)

            val (width, height, densityDpi) = resolveMetrics(resolution)

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            val useExternalSystemCapture = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                (audioSource == RecorderAudioSource.SYSTEM_AUDIO || audioSource == RecorderAudioSource.MIC_AND_SYSTEM) &&
                projection != null

            val useMicInRecorder = audioSource == RecorderAudioSource.MICROPHONE ||
                (audioSource == RecorderAudioSource.MIC_AND_SYSTEM && !useExternalSystemCapture)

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

            // Optional Android 10+ AudioPlaybackCapture track (muxed into single MP4 on stop)
            var infoMsg: String? = null
            if (useExternalSystemCapture && projection != null) {
                val sysFile = File(storage.getRecordingsDirectory(), ".tmp_sysaudio_$stamp.m4a")
                systemAudioTempFile = sysFile
                systemAudioJob = SystemAudioCapturer.startCapture(
                    scope = scope,
                    projection = projection,
                    destM4a = sysFile,
                    mixMicrophone = audioSource == RecorderAudioSource.MIC_AND_SYSTEM
                )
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
                var lastNotifSec = -1L
                while (isActive) {
                    val elapsed = System.currentTimeMillis() - startTime
                    _liveState.value = _liveState.value.copy(elapsedMillis = elapsed)
                    val sec = elapsed / 1000L
                    if (sec != lastNotifSec) {
                        lastNotifSec = sec
                        nm.notify(
                            NOTIFICATION_ID,
                            buildNotification("Recording • ${formatClock(elapsed)}")
                        )
                    }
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

    private suspend fun stopRecordingInternal() {
        if (!isStopping.compareAndSet(false, true)) return
        timerJob?.cancel()
        systemAudioJob?.cancelAndJoin()
        cleanupRecorderResources()

        val savedFile = outputFile
        val sysAudioFile = systemAudioTempFile
        outputFile = null
        systemAudioTempFile = null

        val container = (applicationContext as DownloadXApplication).container
        val settings = container.settingsDataStore.settingsFlow.first()

        var finalVideoFile = savedFile
        var muxedAudio = false
        if (savedFile != null && savedFile.exists() && sysAudioFile != null && sysAudioFile.exists()) {
            val mergedTemp = File(savedFile.parentFile, ".tmp_mux_${savedFile.name}")
            val muxSuccess = Mp4TrackMuxer.muxVideoAndAudio(savedFile, sysAudioFile, mergedTemp)
            if (muxSuccess && mergedTemp.exists() && mergedTemp.length() > 0L) {
                savedFile.delete()
                if (mergedTemp.renameTo(savedFile)) {
                    finalVideoFile = savedFile
                } else {
                    finalVideoFile = mergedTemp
                }
                muxedAudio = true
            } else {
                mergedTemp.delete()
            }
            sysAudioFile.delete()
        } else {
            sysAudioFile?.delete()
        }

        var savedName: String? = null
        if (finalVideoFile != null && finalVideoFile.exists() && finalVideoFile.length() > 0L) {
            val publishedUri = container.storageManager.publishToSystemMediaOrSaf(
                sourceFile = finalVideoFile,
                fileName = finalVideoFile.name,
                mimeType = "video/mp4",
                category = DownloadCategory.VIDEO,
                safTreeUriString = settings.defaultDirectoryUri
            )
            val durationMs = container.storageManager.probeMediaDurationMillis(finalVideoFile)
            container.database.mediaDao().insert(
                MediaItemEntity(
                    title = finalVideoFile.name,
                    category = DownloadCategory.VIDEO,
                    mimeType = "video/mp4",
                    sizeBytes = finalVideoFile.length(),
                    durationMillis = durationMs,
                    localPath = finalVideoFile.absolutePath,
                    contentUri = publishedUri,
                    isRecording = true
                )
            )
            savedName = finalVideoFile.name
        }

        _liveState.value = RecorderLiveState(
            isRecording = false,
            elapsedMillis = 0L,
            activeFileName = null,
            lastSavedFileName = savedName,
            infoMessage = when {
                savedName != null && muxedAudio -> "Saved $savedName (with synced audio) to Media Library"
                savedName != null -> "Saved $savedName to Media Library"
                else -> null
            },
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
        val density = resources.displayMetrics.densityDpi.coerceAtLeast(160)
        val rawWidth: Int
        val rawHeight: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            rawWidth = bounds.width()
            rawHeight = bounds.height()
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            rawWidth = dm.widthPixels
            rawHeight = dm.heightPixels
        }
        val isLandscape = rawWidth > rawHeight
        return when (preset) {
            RecorderResolution.HD_720 -> {
                if (isLandscape) Triple(1280, 720, density) else Triple(720, 1280, density)
            }
            RecorderResolution.FHD_1080 -> {
                if (isLandscape) Triple(1920, 1080, density) else Triple(1080, 1920, density)
            }
            RecorderResolution.NATIVE -> {
                val w = (rawWidth / 2) * 2
                val h = (rawHeight / 2) * 2
                Triple(w.coerceAtLeast(480), h.coerceAtLeast(480), density)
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
