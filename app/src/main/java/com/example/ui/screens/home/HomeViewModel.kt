package com.example.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppSettings
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadTaskEntity
import com.example.data.model.DownloadWithSegments
import com.example.data.repository.DownloadXRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val totalSpeedBytesPerSec: Long = 0L,
    val totalLifetimeBytes: Long = 0L,
    val activeTasks: List<DownloadWithSegments> = emptyList(),
    val recentCompleted: List<DownloadTaskEntity> = emptyList(),
    val completedCount: Int = 0,
    val queuedCount: Int = 0,
    val failedCount: Int = 0,
    val networkWarning: String? = null,
    val settings: AppSettings = AppSettings()
)

class HomeViewModel(private val repository: DownloadXRepository) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        repository.allDownloads,
        repository.settingsFlow,
        repository.networkWarning
    ) { allDownloads, settings, warning ->
        val active = allDownloads.filter {
            it.task.status == DownloadStatus.DOWNLOADING ||
                it.task.status == DownloadStatus.PROBING ||
                it.task.status == DownloadStatus.MERGING ||
                it.task.status == DownloadStatus.QUEUED ||
                it.task.status == DownloadStatus.PAUSED
        }
        val runningSpeed = active
            .filter { it.task.status == DownloadStatus.DOWNLOADING }
            .sumOf { it.task.speedBytesPerSec }
        val completed = allDownloads
            .map { it.task }
            .filter { it.status == DownloadStatus.COMPLETED }
        val failed = allDownloads.count { it.task.status == DownloadStatus.FAILED }
        val queued = allDownloads.count {
            it.task.status == DownloadStatus.QUEUED || it.task.status == DownloadStatus.SCHEDULED
        }

        HomeUiState(
            totalSpeedBytesPerSec = runningSpeed,
            totalLifetimeBytes = settings.totalLifetimeDownloadedBytes,
            activeTasks = active,
            recentCompleted = completed.take(4),
            completedCount = completed.size,
            queuedCount = queued,
            failedCount = failed,
            networkWarning = warning,
            settings = settings
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    fun startQuickDownload(url: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            repository.startDirectUrl(url)
        }
    }

    fun pauseTask(taskId: Long) = repository.pauseDownload(taskId)
    fun resumeTask(taskId: Long) = repository.resumeDownload(taskId)
    fun cancelTask(taskId: Long) = repository.cancelDownload(taskId)

    class Factory(private val repository: DownloadXRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(repository) as T
        }
    }
}
