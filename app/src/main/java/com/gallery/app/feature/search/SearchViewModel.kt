package com.gallery.app.feature.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gallery.app.core.database.GalleryDatabase
import com.gallery.app.core.database.entity.SearchHistoryEntity
import com.gallery.app.core.media.MediaRepository
import com.gallery.app.core.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(application: Application) : AndroidViewModel(application) {
    private val mediaRepository = MediaRepository(application)
    private val database = GalleryDatabase.getInstance(application)
    private val searchHistoryDao = database.searchHistoryDao()
    
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    
    private val _results = MutableStateFlow<List<MediaItem>>(emptyList())
    val results: StateFlow<List<MediaItem>> = _results.asStateFlow()
    
    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    val recentSearches: StateFlow<List<String>> = searchHistoryDao.getRecentSearches()
        .map { list -> list.map { it.query }.distinct() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
    
    private val cachedMedia: StateFlow<List<MediaItem>> = mediaRepository.observeAllMedia()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val favoriteIds: StateFlow<Set<Long>> = database.favoriteDao().getAllFavoriteIds()
        .map { it.toSet() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet()
        )
    
    init {
        viewModelScope.launch {
            _query
                .debounce(250)
                .collectLatest { q ->
                    if (q.isNotBlank()) {
                        performSearch(q)
                    } else {
                        _results.value = emptyList()
                        _isSearching.value = false
                    }
                }
        }
        // Refresh active results whenever underlying media or favorites update
        viewModelScope.launch {
            combine(cachedMedia, favoriteIds) { media, favs -> media to favs }
                .collect {
                    if (_query.value.isNotBlank()) {
                        performSearch(_query.value)
                    }
                }
        }
    }
    
    fun updateQuery(newQuery: String) {
        _query.value = newQuery
    }
    
    fun clearQuery() {
        _query.value = ""
        _results.value = emptyList()
        _isSearching.value = false
    }
    
    fun search(saveToHistory: Boolean = true) {
        val currentQuery = _query.value.trim()
        if (currentQuery.isEmpty()) {
            _results.value = emptyList()
            return
        }
        viewModelScope.launch {
            if (saveToHistory) {
                searchHistoryDao.insertSearch(SearchHistoryEntity(query = currentQuery))
            }
            performSearch(currentQuery)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            searchHistoryDao.clearHistory()
        }
    }
    
    private suspend fun performSearch(query: String) {
        _isSearching.value = true
        try {
            val allMedia = cachedMedia.value.ifEmpty { mediaRepository.getAllMedia() }
            val favIds = favoriteIds.value.ifEmpty { database.favoriteDao().getAllFavoriteIds().first().toSet() }
            val q = query.lowercase(Locale.getDefault()).trim()

            val filtered = withContext(Dispatchers.Default) {
                val monthNum = if (isMonthQuery(q)) getMonthNumber(q) else -1
                val dateFormats = listOf(
                    SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()),
                    SimpleDateFormat("yyyy", Locale.getDefault()),
                    SimpleDateFormat("MMMM", Locale.getDefault()),
                    SimpleDateFormat("MMMM yyyy", Locale.getDefault()),
                    SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
                )
                val cal = Calendar.getInstance()

                allMedia.filter { item ->
                    when {
                        // Type filters
                        q == "screenshots" || q == "screenshot" -> item.isScreenshot
                        q == "videos" || q == "video" -> item.isVideo
                        q == "photos" || q == "photo" || q == "images" || q == "image" -> item.isImage
                        q == "favorites" || q == "favourite" || q == "favorited" -> item.id in favIds
                        q == "downloads" || q == "download" || q == "downloaded" -> item.isDownload
                        q == "documents" || q == "document" -> {
                            item.bucketName.contains("document", ignoreCase = true) ||
                                item.relativePath.contains("document", ignoreCase = true) ||
                                item.displayName.contains("scan", ignoreCase = true) ||
                                item.displayName.contains("doc", ignoreCase = true)
                        }
                        monthNum >= 0 -> {
                            val timestamp = item.dateTaken.takeIf { it > 0 } ?: item.dateAdded
                            cal.timeInMillis = timestamp
                            cal.get(Calendar.MONTH) == monthNum
                        }
                        else -> {
                            item.displayName.lowercase(Locale.getDefault()).contains(q) ||
                                item.bucketName.lowercase(Locale.getDefault()).contains(q) ||
                                item.mimeType.lowercase(Locale.getDefault()).contains(q) ||
                                matchesDate(item, q, dateFormats)
                        }
                    }
                }
            }
            _results.value = filtered
        } catch (_: Exception) {
            _results.value = emptyList()
        } finally {
            _isSearching.value = false
        }
    }
    
    private fun matchesDate(item: MediaItem, query: String, formats: List<SimpleDateFormat>): Boolean {
        val timestamp = item.dateTaken.takeIf { it > 0 } ?: item.dateAdded
        val date = Date(timestamp)
        return formats.any { fmt ->
            fmt.format(date).lowercase(Locale.getDefault()).contains(query)
        }
    }
    
    override fun onCleared() {
        super.onCleared()
        mediaRepository.cleanup()
    }
    
    companion object {
        private val monthMap = mapOf(
            "january" to 0, "jan" to 0, "february" to 1, "feb" to 1,
            "march" to 2, "mar" to 2, "april" to 3, "apr" to 3,
            "may" to 4, "june" to 5, "jun" to 5, "july" to 6, "jul" to 6,
            "august" to 7, "aug" to 7, "september" to 8, "sept" to 8, "sep" to 8,
            "october" to 9, "oct" to 9, "november" to 10, "nov" to 10,
            "december" to 11, "dec" to 11
        )

        internal fun isMonthQuery(q: String): Boolean {
            return q.lowercase(Locale.US).trim() in monthMap
        }

        internal fun getMonthNumber(q: String): Int {
            return monthMap[q.lowercase(Locale.US).trim()] ?: -1
        }

        val Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: androidx.lifecycle.viewmodel.CreationExtras): T {
                val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]!!
                @Suppress("UNCHECKED_CAST")
                return SearchViewModel(app) as T
            }
        }
    }
}
