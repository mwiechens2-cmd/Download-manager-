package com.example.engine

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.local.DownloadDao
import com.example.data.local.SettingsDataStore
import com.example.data.model.AppSettings
import com.example.data.model.DownloadKind
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadTaskEntity
import com.example.data.model.MobileDataPreference
import com.example.data.model.UrlProbeResult
import com.example.service.DownloadForegroundService
import com.example.service.ScheduledDownloadWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class DownloadCoordinator(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val settingsDataStore: SettingsDataStore,
    private val engine: SegmentedDownloadEngine,
    private val storageManager: MediaStorageManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val dispatchMutex = Mutex()

    private val _networkWarning = MutableStateFlow<String?>(null)
    val networkWarning: StateFlow<String?> = _networkWarning.asStateFlow()

    init {
        scope.launch {
            settingsDataStore.settingsFlow.collect { settings ->
                if (settings.wifiOnlyMode && !isOnWifiOrEthernet()) {
                    pauseActiveForNetworkConstraint("Waiting for Wi-Fi")
                }
            }
        }
    }

    suspend fun enqueueDownload(
        probeResult: UrlProbeResult,
        customFileName: String? = null,
        connectionCount: Int? = null,
        scheduledDelayMinutes: Long = 0L
    ): Long {
        val settings = settingsDataStore.settingsFlow.first()
        val finalName = Formatters.sanitizeFileName(
            customFileName?.takeIf { it.isNotBlank() } ?: probeResult.fileName
        )
        val mime = Formatters.resolveMimeType(finalName, probeResult.mimeType)
        val category = Formatters.resolveCategory(finalName, mime)
        val connections = if (probeResult.supportsRanges) {
            (connectionCount ?: settings.maxConnectionsPerDownload).coerceIn(1, 8)
        } else {
            1
        }

        val now = System.currentTimeMillis()
        val isScheduled = scheduledDelayMinutes > 0L
        val scheduledAt = if (isScheduled) now + TimeUnit.MINUTES.toMillis(scheduledDelayMinutes) else null

        val task = DownloadTaskEntity(
            url = probeResult.url,
            fileName = finalName,
            mimeType = mime,
            category = category,
            kind = probeResult.kind,
            totalBytes = probeResult.totalBytes,
            downloadedBytes = 0L,
            status = if (isScheduled) DownloadStatus.SCHEDULED else DownloadStatus.QUEUED,
            connectionCount = connections,
            supportsRanges = probeResult.supportsRanges,
            eTag = probeResult.eTag,
            scheduledAtMillis = scheduledAt,
            createdAtMillis = now,
            updatedAtMillis = now
        )

        val taskId = downloadDao.insertTask(task)
        if (isScheduled) {
            scheduleWorkManagerTask(taskId, scheduledDelayMinutes, settings.wifiOnlyMode)
        } else {
            triggerQueue()
        }
        return taskId
    }

    suspend fun enqueueDirectUrl(
        rawUrl: String,
        customFileName: String? = null,
        kindOverride: DownloadKind? = null
    ): Long {
        val settings = settingsDataStore.settingsFlow.first()
        val url = Formatters.normalizeUrl(rawUrl)
        val fileName = Formatters.sanitizeFileName(customFileName ?: url)
        val mime = Formatters.resolveMimeType(fileName, null)
        val kind = kindOverride ?: Formatters.detectKind(url, mime)
        val task = DownloadTaskEntity(
            url = url,
            fileName = fileName,
            mimeType = mime,
            category = Formatters.resolveCategory(fileName, mime),
            kind = kind,
            status = DownloadStatus.QUEUED,
            connectionCount = settings.maxConnectionsPerDownload
        )
        val id = downloadDao.insertTask(task)
        triggerQueue()
        return id
    }

    fun triggerQueue() {
        scope.launch {
            dispatchMutex.withLock {
                val settings = settingsDataStore.settingsFlow.first()
                if (!canDownloadOnCurrentNetwork(settings)) {
                    return@withLock
                }

                // Recover orphaned DOWNLOADING/PROBING/MERGING tasks after app restart
                val orphaned = downloadDao.getTasksByStatuses(
                    listOf(DownloadStatus.DOWNLOADING, DownloadStatus.PROBING, DownloadStatus.MERGING)
                )
                for (orphan in orphaned) {
                    if (!activeJobs.containsKey(orphan.id)) {
                        downloadDao.updateTaskStatus(orphan.id, DownloadStatus.QUEUED)
                    }
                }

                val runningCount = activeJobs.count { it.value.isActive }
                val availableSlots = (settings.maxSimultaneousDownloads - runningCount).coerceAtLeast(0)
                if (availableSlots <= 0) return@withLock

                val queued = downloadDao.getTasksByStatuses(listOf(DownloadStatus.QUEUED))
                val toStart = queued.take(availableSlots)
                if (toStart.isNotEmpty()) {
                    startForegroundServiceIfNeeded()
                }
                for (task in toStart) {
                    launchTaskJob(task.id, settings)
                }
            }
        }
    }

    private fun launchTaskJob(taskId: Long, settings: AppSettings) {
        if (activeJobs[taskId]?.isActive == true) return
        val job = scope.launch {
            try {
                engine.executeTask(taskId, settings)
                val updated = downloadDao.getTaskById(taskId)
                if (updated?.status == DownloadStatus.FAILED &&
                    settings.autoRetryEnabled &&
                    updated.retryCount < settings.maxRetryAttempts
                ) {
                    downloadDao.updateTask(
                        updated.copy(
                            retryCount = updated.retryCount + 1,
                            status = DownloadStatus.QUEUED,
                            errorMessage = "Auto-retrying (${updated.retryCount + 1}/${settings.maxRetryAttempts})..."
                        )
                    )
                    delay(1500L)
                }
            } finally {
                activeJobs.remove(taskId)
                triggerQueue()
            }
        }
        activeJobs[taskId] = job
    }

    fun pauseDownload(taskId: Long) {
        scope.launch {
            activeJobs.remove(taskId)?.cancel()
            downloadDao.updateTaskStatus(taskId, DownloadStatus.PAUSED, speed = 0L, eta = -1L)
        }
    }

    fun resumeDownload(taskId: Long) {
        scope.launch {
            val task = downloadDao.getTaskById(taskId) ?: return@launch
            if (task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.FAILED || task.status == DownloadStatus.SCHEDULED) {
                downloadDao.updateTaskStatus(taskId, DownloadStatus.QUEUED, errorMessage = null)
                triggerQueue()
            }
        }
    }

    fun retryDownload(taskId: Long) {
        scope.launch {
            val task = downloadDao.getTaskById(taskId) ?: return@launch
            downloadDao.updateTask(
                task.copy(
                    status = DownloadStatus.QUEUED,
                    errorMessage = null,
                    speedBytesPerSec = 0L,
                    etaSeconds = -1L
                )
            )
            triggerQueue()
        }
    }

    fun cancelDownload(taskId: Long, deleteRecord: Boolean = false) {
        scope.launch {
            activeJobs.remove(taskId)?.cancel()
            WorkManager.getInstance(context).cancelAllWorkByTag("scheduled_dl_$taskId")
            storageManager.cleanupTempDirectory(taskId)
            if (deleteRecord) {
                downloadDao.deleteTaskById(taskId)
            } else {
                downloadDao.updateTaskStatus(taskId, DownloadStatus.CANCELLED, speed = 0L, eta = -1L)
            }
        }
    }

    fun pauseAll() {
        scope.launch {
            val keys = activeJobs.keys.toList()
            keys.forEach { id ->
                activeJobs.remove(id)?.cancel()
                downloadDao.updateTaskStatus(id, DownloadStatus.PAUSED, speed = 0L, eta = -1L)
            }
        }
    }

    fun resumeAll() {
        scope.launch {
            val paused = downloadDao.getTasksByStatuses(listOf(DownloadStatus.PAUSED))
            paused.forEach { task ->
                downloadDao.updateTaskStatus(task.id, DownloadStatus.QUEUED)
            }
            triggerQueue()
        }
    }

    fun scheduleExistingTask(taskId: Long, delayMinutes: Long) {
        scope.launch {
            activeJobs.remove(taskId)?.cancel()
            val settings = settingsDataStore.settingsFlow.first()
            val targetAt = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(delayMinutes.coerceAtLeast(1L))
            val existing = downloadDao.getTaskById(taskId) ?: return@launch
            downloadDao.updateTask(
                existing.copy(
                    status = DownloadStatus.SCHEDULED,
                    scheduledAtMillis = targetAt,
                    speedBytesPerSec = 0L,
                    etaSeconds = -1L
                )
            )
            scheduleWorkManagerTask(taskId, delayMinutes.coerceAtLeast(1L), settings.wifiOnlyMode)
        }
    }

    private fun scheduleWorkManagerTask(taskId: Long, delayMinutes: Long, wifiOnly: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val input = Data.Builder()
            .putLong(ScheduledDownloadWorker.KEY_TASK_ID, taskId)
            .build()
        val request = OneTimeWorkRequestBuilder<ScheduledDownloadWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setInputData(input)
            .addTag("scheduled_dl_$taskId")
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }

    private suspend fun pauseActiveForNetworkConstraint(reason: String) {
        _networkWarning.value = reason
        val keys = activeJobs.keys.toList()
        keys.forEach { id ->
            activeJobs.remove(id)?.cancel()
            downloadDao.updateTaskStatus(id, DownloadStatus.PAUSED, errorMessage = reason)
        }
    }

    private fun canDownloadOnCurrentNetwork(settings: AppSettings): Boolean {
        if (!isNetworkConnected()) {
            _networkWarning.value = "No active network connection"
            return false
        }
        val onWifi = isOnWifiOrEthernet()
        if (settings.wifiOnlyMode && !onWifi) {
            _networkWarning.value = "Wi-Fi Only mode active — waiting for Wi-Fi"
            return false
        }
        if (!onWifi && settings.mobileDataPreference == MobileDataPreference.PAUSE) {
            _networkWarning.value = "Paused on mobile data per Settings"
            return false
        }
        _networkWarning.value = null
        return true
    }

    fun isOnWifiOrEthernet(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun startForegroundServiceIfNeeded() {
        runCatching {
            val intent = Intent(context, DownloadForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
