package com.example.ui.screens.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadWithSegments
import com.example.data.repository.DownloadXRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DownloadsFilterTab(val label: String) {
    ACTIVE("Active"),
    SCHEDULED("Scheduled"),
    HISTORY("History")
}

data class DownloadsUiState(
    val selectedTab: DownloadsFilterTab = DownloadsFilterTab.ACTIVE,
    val selectedTaskId: Long? = null,
    val activeItems: List<DownloadWithSegments> = emptyList(),
    val scheduledItems: List<DownloadWithSegments> = emptyList(),
    val historyItems: List<DownloadWithSegments> = emptyList(),
    val focusedItem: DownloadWithSegments? = null,
    val totalSpeed: Long = 0L
)

class DownloadsViewModel(private val repository: DownloadXRepository) : ViewModel() {

    private val selectedTab = MutableStateFlow(DownloadsFilterTab.ACTIVE)
    private val selectedTaskId = MutableStateFlow<Long?>(null)

    val uiState: StateFlow<DownloadsUiState> = combine(
        repository.allDownloads,
        selectedTab,
        selectedTaskId
    ) { all, tab, pickedId ->
        val active = all.filter {
            it.task.status == DownloadStatus.DOWNLOADING ||
                it.task.status == DownloadStatus.PROBING ||
                it.task.status == DownloadStatus.MERGING ||
                it.task.status == DownloadStatus.QUEUED ||
                it.task.status == DownloadStatus.PAUSED
        }
        val scheduled = all.filter { it.task.status == DownloadStatus.SCHEDULED }
        val history = all.filter {
            it.task.status == DownloadStatus.COMPLETED ||
                it.task.status == DownloadStatus.FAILED ||
                it.task.status == DownloadStatus.CANCELLED
        }

        val focused = all.firstOrNull { it.task.id == pickedId }
            ?: active.firstOrNull()
            ?: scheduled.firstOrNull()
            ?: history.firstOrNull()

        DownloadsUiState(
            selectedTab = tab,
            selectedTaskId = focused?.task?.id,
            activeItems = active,
            scheduledItems = scheduled,
            historyItems = history,
            focusedItem = focused,
            totalSpeed = active.filter { it.task.status == DownloadStatus.DOWNLOADING }
                .sumOf { it.task.speedBytesPerSec }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DownloadsUiState()
    )

    fun selectTab(tab: DownloadsFilterTab) {
        selectedTab.value = tab
    }

    fun focusTask(taskId: Long) {
        selectedTaskId.value = taskId
    }

    fun pause(taskId: Long) = repository.pauseDownload(taskId)
    fun resume(taskId: Long) = repository.resumeDownload(taskId)
    fun retry(taskId: Long) = repository.retryDownload(taskId)
    fun cancel(taskId: Long, deleteRecord: Boolean = false) =
        repository.cancelDownload(taskId, deleteRecord)
    fun schedule(taskId: Long, delayMinutes: Long) = repository.scheduleDownload(taskId, delayMinutes)
    fun pauseAll() = repository.pauseAll()
    fun resumeAll() = repository.resumeAll()

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearFinishedHistory()
        }
    }

    class Factory(private val repository: DownloadXRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DownloadsViewModel(repository) as T
        }
    }
}
