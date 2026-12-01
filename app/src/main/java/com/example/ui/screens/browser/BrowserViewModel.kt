package com.example.ui.screens.browser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.BookmarkEntity
import com.example.data.model.DownloadKind
import com.example.data.repository.DownloadXRepository
import com.example.engine.Formatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class DetectedMediaCandidate(
    val url: String,
    val title: String,
    val kind: DownloadKind,
    val mimeHint: String? = null
)

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Speed Dial",
    val url: String = DEFAULT_HOME_URL,
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val detectedMedia: List<DetectedMediaCandidate> = emptyList()
) {
    companion object {
        const val SPEED_DIAL_URL = "downloadx://home"
        const val DEFAULT_HOME_URL = SPEED_DIAL_URL
    }
}

data class BrowserUiState(
    val tabs: List<BrowserTab> = listOf(BrowserTab()),
    val activeTabId: String = "",
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val activeTab: BrowserTab = BrowserTab(),
    val isCurrentBookmarked: Boolean = false
)

class BrowserViewModel(private val repository: DownloadXRepository) : ViewModel() {

    private val tabsFlow = MutableStateFlow(listOf(BrowserTab()))
    private val activeTabIdFlow = MutableStateFlow(tabsFlow.value.first().id)

    val uiState: StateFlow<BrowserUiState> = combine(
        tabsFlow,
        activeTabIdFlow,
        repository.allBookmarks
    ) { tabs, activeId, bookmarks ->
        val active = tabs.firstOrNull { it.id == activeId } ?: tabs.first()
        val bookmarked = bookmarks.any { it.url == active.url }
        BrowserUiState(
            tabs = tabs,
            activeTabId = active.id,
            bookmarks = bookmarks,
            activeTab = active,
            isCurrentBookmarked = bookmarked
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BrowserUiState(
            tabs = tabsFlow.value,
            activeTabId = activeTabIdFlow.value,
            activeTab = tabsFlow.value.first()
        )
    )

    fun createNewTab(initialUrl: String = BrowserTab.DEFAULT_HOME_URL) {
        val tab = BrowserTab(url = initialUrl)
        tabsFlow.update { it + tab }
        activeTabIdFlow.value = tab.id
    }

    fun selectTab(tabId: String) {
        if (tabsFlow.value.any { it.id == tabId }) {
            activeTabIdFlow.value = tabId
        }
    }

    fun closeTab(tabId: String) {
        tabsFlow.update { list ->
            val filtered = list.filterNot { it.id == tabId }
            val result = filtered.ifEmpty { listOf(BrowserTab()) }
            if (activeTabIdFlow.value == tabId) {
                activeTabIdFlow.value = result.last().id
            }
            result
        }
    }

    fun resolveInputUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return BrowserTab.SPEED_DIAL_URL
        if (trimmed == BrowserTab.SPEED_DIAL_URL) return BrowserTab.SPEED_DIAL_URL
        val hasScheme = trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)
        if (hasScheme) return trimmed
        return if (trimmed.contains('.') && !trimmed.contains(' ')) {
            "https://$trimmed"
        } else {
            "https://duckduckgo.com/?q=${java.net.URLEncoder.encode(trimmed, "UTF-8")}"
        }
    }

    fun openSpeedDial(tabId: String) {
        tabsFlow.update { list ->
            list.map { tab ->
                if (tab.id != tabId) tab
                else tab.copy(
                    url = BrowserTab.SPEED_DIAL_URL,
                    title = "Speed Dial",
                    progress = 0,
                    isLoading = false,
                    detectedMedia = emptyList()
                )
            }
        }
    }

    fun prepareNavigation(tabId: String, targetUrl: String) {
        if (targetUrl == BrowserTab.SPEED_DIAL_URL) {
            openSpeedDial(tabId)
            return
        }
        tabsFlow.update { list ->
            list.map { tab ->
                if (tab.id != tabId) tab
                else tab.copy(
                    url = targetUrl,
                    isLoading = true,
                    progress = 10,
                    detectedMedia = emptyList()
                )
            }
        }
    }

    fun updateTabNavigation(
        tabId: String,
        url: String? = null,
        title: String? = null,
        progress: Int? = null,
        isLoading: Boolean? = null,
        canGoBack: Boolean? = null,
        canGoForward: Boolean? = null
    ) {
        tabsFlow.update { list ->
            list.map { tab ->
                if (tab.id != tabId) tab
                else tab.copy(
                    url = url ?: tab.url,
                    title = title?.takeIf { it.isNotBlank() } ?: tab.title,
                    progress = progress ?: tab.progress,
                    isLoading = isLoading ?: tab.isLoading,
                    canGoBack = canGoBack ?: tab.canGoBack,
                    canGoForward = canGoForward ?: tab.canGoForward
                )
            }
        }
    }

    fun clearDetectedMedia(tabId: String) {
        tabsFlow.update { list ->
            list.map { if (it.id == tabId) it.copy(detectedMedia = emptyList()) else it }
        }
    }

    fun reportDetectedMedia(tabId: String, candidateUrl: String, titleHint: String?, mimeHint: String?) {
        if (!Formatters.isValidHttpUrl(candidateUrl)) return
        val kind = Formatters.detectKind(candidateUrl, mimeHint)
        val label = titleHint?.takeIf { it.isNotBlank() }
            ?: Formatters.sanitizeFileName(candidateUrl)
        val candidate = DetectedMediaCandidate(
            url = candidateUrl,
            title = label,
            kind = kind,
            mimeHint = mimeHint
        )
        tabsFlow.update { list ->
            list.map { tab ->
                if (tab.id != tabId) tab
                else if (tab.detectedMedia.any { it.url == candidateUrl }) tab
                else tab.copy(detectedMedia = (listOf(candidate) + tab.detectedMedia).take(25))
            }
        }
    }

    fun toggleCurrentBookmark() {
        val active = uiState.value.activeTab
        if (active.url == BrowserTab.SPEED_DIAL_URL) return
        val isSaved = uiState.value.isCurrentBookmarked
        viewModelScope.launch {
            repository.toggleBookmark(active.title, active.url, isSaved)
        }
    }

    fun removeBookmark(url: String) {
        viewModelScope.launch {
            repository.removeBookmark(url)
        }
    }

    class Factory(private val repository: DownloadXRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BrowserViewModel(repository) as T
        }
    }
}
