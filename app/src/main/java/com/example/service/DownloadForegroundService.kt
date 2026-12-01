package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.DownloadXApplication
import com.example.MainActivity
import com.example.R
import com.example.data.model.DownloadStatus
import com.example.engine.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class DownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val initialNotif = buildNotification("Preparing DownloadX Engine...", 0, 0, true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotif)
        }

        val container = (applicationContext as DownloadXApplication).container
        val notifManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        var lastNotifTimeMs = 0L

        serviceScope.launch {
            combine(
                container.database.downloadDao().observeAllWithSegments(),
                container.settingsDataStore.settingsFlow
            ) { all, settings ->
                all to settings.notificationsEnabled
            }.collect { (allTasks, notificationsEnabled) ->
                val active = allTasks.map { it.task }.filter {
                    it.status == DownloadStatus.DOWNLOADING ||
                        it.status == DownloadStatus.PROBING ||
                        it.status == DownloadStatus.MERGING ||
                        it.status == DownloadStatus.QUEUED
                }

                if (active.isEmpty()) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@collect
                }

                val now = System.currentTimeMillis()
                if (notificationsEnabled && now - lastNotifTimeMs >= 750L) {
                    lastNotifTimeMs = now
                    val totalSpeed = active.sumOf { it.speedBytesPerSec }
                    val knownTotal = active.filter { it.totalBytes > 0L }.sumOf { it.totalBytes }
                    val knownDone = active.filter { it.totalBytes > 0L }.sumOf { it.downloadedBytes }
                    val progressPct = if (knownTotal > 0L) ((knownDone * 100L) / knownTotal).toInt().coerceIn(0, 100) else 0
                    val title = if (active.size == 1) {
                        active.first().fileName
                    } else {
                        "${active.size} active downloads • ${Formatters.formatSpeed(totalSpeed)}"
                    }
                    val sub = if (active.size == 1) {
                        "${Formatters.formatSpeed(totalSpeed)} • ${Formatters.formatBytes(active.first().downloadedBytes)}"
                    } else {
                        "$progressPct% overall"
                    }

                    notifManager.notify(
                        NOTIFICATION_ID,
                        buildNotification("$title ($sub)", progressPct, 100, knownTotal <= 0L)
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE_ALL -> {
                val container = (applicationContext as DownloadXApplication).container
                container.downloadCoordinator.pauseAll()
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_downloads),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_downloads_desc)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        contentText: String,
        progress: Int,
        max: Int,
        indeterminate: Boolean
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val pauseAllIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadForegroundService::class.java).apply { action = ACTION_PAUSE_ALL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("DownloadX Engine")
            .setContentText(contentText)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(max, progress, indeterminate)
            .addAction(android.R.drawable.ic_media_pause, "Pause All", pauseAllIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "downloadx_engine_channel"
        const val NOTIFICATION_ID = 4101
        const val ACTION_PAUSE_ALL = "com.downloadx.action.PAUSE_ALL"
    }
}
