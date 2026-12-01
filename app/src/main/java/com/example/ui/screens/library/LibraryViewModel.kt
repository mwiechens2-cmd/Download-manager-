package com.example.ui.screens.library

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.DownloadCategory
import com.example.data.model.MediaItemEntity
import com.example.data.repository.DownloadXRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MediaSortOption(val label: String) {
    NEWEST("Newest"),
    NAME("Name A-Z"),
    LARGEST("Largest"),
    TYPE("Type")
}

data class CategoryStats(
    val category: DownloadCategory,
    val count: Int,
    val totalBytes: Long
)

data class LibraryUiState(
    val selectedCategory: DownloadCategory? = null,
    val searchQuery: String = "",
    val sortOption: MediaSortOption = MediaSortOption.NEWEST,
    val categoryStats: List<CategoryStats> = emptyList(),
    val filteredItems: List<MediaItemEntity> = emptyList(),
    val totalItemsCount: Int = 0,
    val totalStorageBytes: Long = 0L,
    val statusMessage: String? = null
)

class LibraryViewModel(private val repository: DownloadXRepository) : ViewModel() {

    private val selectedCategory = MutableStateFlow<DownloadCategory?>(null)
    private val searchQuery = MutableStateFlow("")
    private val sortOption = MutableStateFlow(MediaSortOption.NEWEST)
    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<LibraryUiState> = combine(
        repository.allMediaItems,
        selectedCategory,
        searchQuery,
        sortOption,
        statusMessage
    ) { items, cat, query, sort, msg ->
        val stats = listOf(
            DownloadCategory.VIDEO,
            DownloadCategory.MUSIC,
            DownloadCategory.IMAGE,
            DownloadCategory.DOCUMENT,
            DownloadCategory.APK,
            DownloadCategory.ARCHIVE
        ).map { category ->
            val matching = items.filter { it.category == category }
            CategoryStats(
                category = category,
                count = matching.size,
                totalBytes = matching.sumOf { it.sizeBytes }
            )
        }

        val filtered = items
            .asSequence()
            .filter { cat == null || it.category == cat }
            .filter { query.isBlank() || it.title.contains(query, ignoreCase = true) }
            .let { seq ->
                when (sort) {
                    MediaSortOption.NEWEST -> seq.sortedByDescending { it.addedAtMillis }
                    MediaSortOption.NAME -> seq.sortedBy { it.title.lowercase() }
                    MediaSortOption.LARGEST -> seq.sortedByDescending { it.sizeBytes }
                    MediaSortOption.TYPE -> seq.sortedBy { it.category.name }
                }
            }
            .toList()

        LibraryUiState(
            selectedCategory = cat,
            searchQuery = query,
            sortOption = sort,
            categoryStats = stats,
            filteredItems = filtered,
            totalItemsCount = items.size,
            totalStorageBytes = items.sumOf { it.sizeBytes },
            statusMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    fun selectCategory(category: DownloadCategory?) {
        selectedCategory.value = if (selectedCategory.value == category) null else category
    }

    fun updateSearch(query: String) {
        searchQuery.value = query
    }

    fun updateSort(option: MediaSortOption) {
        sortOption.value = option
    }

    fun clearMessage() {
        statusMessage.value = null
    }

    fun renameItem(item: MediaItemEntity, newName: String) {
        viewModelScope.launch {
            val ok = repository.renameMedia(item, newName)
            statusMessage.value = if (ok) "Renamed to $newName" else "Unable to rename file"
        }
    }

    fun deleteItem(item: MediaItemEntity) {
        viewModelScope.launch {
            repository.deleteMedia(item)
            statusMessage.value = "Deleted ${item.title}"
        }
    }

    fun moveItemToSafTree(item: MediaItemEntity, treeUri: Uri) {
        viewModelScope.launch {
            val ok = repository.moveMediaToSafTree(item, treeUri)
            statusMessage.value = if (ok) "Copied ${item.title} to selected folder" else "Move failed"
        }
    }

    fun buildShareIntent(item: MediaItemEntity): Intent = repository.buildShareIntent(item)

    class Factory(private val repository: DownloadXRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(repository) as T
        }
    }
}
