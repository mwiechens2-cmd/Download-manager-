package com.example.data.repository

import android.content.Intent
import android.net.Uri
import com.example.data.local.BookmarkDao
import com.example.data.local.DownloadDao
import com.example.data.local.MediaDao
import com.example.data.local.SettingsDataStore
import com.example.data.model.AppSettings
import com.example.data.model.BookmarkEntity
import com.example.data.model.DownloadWithSegments
import com.example.data.model.MediaItemEntity
import com.example.data.model.MobileDataPreference
import com.example.data.model.UrlProbeResult
import com.example.engine.DownloadCoordinator
import com.example.engine.MediaStorageManager
import com.example.engine.UrlProber
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

class DownloadXRepository(
    private val downloadDao: DownloadDao,
    private val bookmarkDao: BookmarkDao,
    private val mediaDao: MediaDao,
    private val settingsDataStore: SettingsDataStore,
    private val urlProber: UrlProber,
    private val coordinator: DownloadCoordinator,
    private val storageManager: MediaStorageManager
) {
    val allDownloads: Flow<List<DownloadWithSegments>> = downloadDao.observeAllWithSegments()
    val allBookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()
    val allMediaItems: Flow<List<MediaItemEntity>> = mediaDao.observeAll()
    val settingsFlow: Flow<AppSettings> = settingsDataStore.settingsFlow
    val networkWarning: StateFlow<String?> = coordinator.networkWarning

    suspend fun probeUrl(url: String): Result<UrlProbeResult> = urlProber.probe(url)

    suspend fun startDownload(
        probe: UrlProbeResult,
        customFileName: String? = null,
        connectionCount: Int? = null,
        scheduleDelayMinutes: Long = 0L
    ): Long = coordinator.enqueueDownload(
        probeResult = probe,
        customFileName = customFileName,
        connectionCount = connectionCount,
        scheduledDelayMinutes = scheduleDelayMinutes
    )

    suspend fun startDirectUrl(rawUrl: String, fileName: String? = null): Long =
        coordinator.enqueueDirectUrl(rawUrl, fileName)

    fun pauseDownload(taskId: Long) = coordinator.pauseDownload(taskId)
    fun resumeDownload(taskId: Long) = coordinator.resumeDownload(taskId)
    fun retryDownload(taskId: Long) = coordinator.retryDownload(taskId)
    fun cancelDownload(taskId: Long, deleteRecord: Boolean = false) =
        coordinator.cancelDownload(taskId, deleteRecord)
    fun pauseAll() = coordinator.pauseAll()
    fun resumeAll() = coordinator.resumeAll()
    fun scheduleDownload(taskId: Long, delayMinutes: Long) =
        coordinator.scheduleExistingTask(taskId, delayMinutes)

    suspend fun clearFinishedHistory() = downloadDao.clearFinishedHistory()

    fun observeIsBookmarked(url: String): Flow<Boolean> = bookmarkDao.observeIsBookmarked(url)

    suspend fun toggleBookmark(title: String, url: String, currentlyBookmarked: Boolean) {
        if (currentlyBookmarked) {
            bookmarkDao.deleteByUrl(url)
        } else {
            bookmarkDao.insert(BookmarkEntity(title = title.ifBlank { url }, url = url))
        }
    }

    suspend fun removeBookmark(url: String) = bookmarkDao.deleteByUrl(url)

    suspend fun renameMedia(item: MediaItemEntity, newName: String): Boolean {
        val updated = storageManager.renameMediaFile(item, newName) ?: return false
        mediaDao.update(updated)
        return true
    }

    suspend fun deleteMedia(item: MediaItemEntity) {
        storageManager.deleteMediaFile(item)
        mediaDao.deleteById(item.id)
    }

    suspend fun exportMediaToSaf(item: MediaItemEntity, uri: Uri): Boolean =
        storageManager.exportToSafUri(item, uri)

    suspend fun moveMediaToSafTree(item: MediaItemEntity, treeUri: Uri): Boolean {
        val updated = storageManager.moveFileToSafTree(item, treeUri) ?: return false
        mediaDao.update(updated)
        return true
    }

    fun buildShareIntent(item: MediaItemEntity): Intent = storageManager.buildShareIntent(item)

    suspend fun updateMaxSimultaneous(value: Int) = settingsDataStore.updateMaxSimultaneous(value)
    suspend fun updateMaxConnections(value: Int) = settingsDataStore.updateMaxConnections(value)
    suspend fun updateSpeedLimitKbps(kbps: Int) = settingsDataStore.updateSpeedLimitKbps(kbps)
    suspend fun updateWifiOnly(enabled: Boolean) = settingsDataStore.updateWifiOnly(enabled)
    suspend fun updateMobileDataPreference(pref: MobileDataPreference) =
        settingsDataStore.updateMobileDataPreference(pref)
    suspend fun updateDefaultDirectory(uri: String?, label: String) =
        settingsDataStore.updateDefaultDirectory(uri, label)
    suspend fun updateNotificationsEnabled(enabled: Boolean) =
        settingsDataStore.updateNotificationsEnabled(enabled)
    suspend fun updateAutoRetry(enabled: Boolean) = settingsDataStore.updateAutoRetry(enabled)
    suspend fun updateOledBlack(enabled: Boolean) = settingsDataStore.updateOledBlack(enabled)
}
