package com.gallery.app.feature.albums

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gallery.app.core.database.GalleryDatabase
import com.gallery.app.core.database.entity.AlbumEntity
import com.gallery.app.core.media.MediaRepository
import com.gallery.app.core.model.Album
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

sealed class AlbumsUiState {
    data object Loading : AlbumsUiState()
    data class Success(
        val systemAlbums: List<Album>,
        val userAlbums: List<Album>,
        val lockerCount: Int,
        val recycleBinCount: Int
    ) : AlbumsUiState()
}

enum class AlbumSortOrder { DEFAULT, NAME, COUNT }

class AlbumsViewModel(application: Application) : AndroidViewModel(application) {
    private val mediaRepository = MediaRepository(application)
    private val database = GalleryDatabase.getInstance(application)
    private val albumDao = database.albumDao()
    private val favoriteDao = database.favoriteDao()
    private val lockerDao = database.lockerDao()
    private val recycleBinDao = database.recycleBinDao()

    private val _sortOrder = MutableStateFlow(AlbumSortOrder.DEFAULT)
    val sortOrder: StateFlow<AlbumSortOrder> = _sortOrder.asStateFlow()

    fun setSortOrder(order: AlbumSortOrder) {
        _sortOrder.value = order
    }

    val uiState: StateFlow<AlbumsUiState> = combine(
        combine(
            mediaRepository.observeAllMedia(),
            albumDao.getAllAlbums(),
            favoriteDao.getAllFavoriteIds()
        ) { allMedia, userAlbumEntities, favIds ->
            Triple(allMedia, userAlbumEntities, favIds.toSet())
        },
        combine(
            lockerDao.getLockerItemCount(),
            recycleBinDao.getRecycleBinCount(),
            _sortOrder
        ) { lockerCount, binCount, sort ->
            Triple(lockerCount, binCount, sort)
        }
    ) { (allMedia, userAlbumEntities, favIdSet), (lockerCount, binCount, sort) ->
        val systemAlbums = mutableListOf<Album>()
        val categorizedIds = HashSet<Long>()

        // Camera
        val cameraItems = allMedia.filter { it.isCamera }
        if (cameraItems.isNotEmpty()) {
            cameraItems.forEach { categorizedIds.add(it.id) }
            systemAlbums.add(
                Album(
                    id = "camera",
                    name = "Camera",
                    coverUri = cameraItems.firstOrNull()?.uri,
                    mediaCount = cameraItems.size,
                    isSystem = true
                )
            )
        }

        // Screenshots
        val screenshots = allMedia.filter { it.isScreenshot }
        if (screenshots.isNotEmpty()) {
            screenshots.forEach { categorizedIds.add(it.id) }
            systemAlbums.add(
                Album(
                    id = "screenshots",
                    name = "Screenshots",
                    coverUri = screenshots.firstOrNull()?.uri,
                    mediaCount = screenshots.size,
                    isSystem = true
                )
            )
        }

        // Downloads
        val downloads = allMedia.filter { it.isDownload }
        if (downloads.isNotEmpty()) {
            downloads.forEach { categorizedIds.add(it.id) }
            systemAlbums.add(
                Album(
                    id = "downloads",
                    name = "Downloads",
                    coverUri = downloads.firstOrNull()?.uri,
                    mediaCount = downloads.size,
                    isSystem = true
                )
            )
        }

        // Favorites
        val favoriteItems = allMedia.filter { it.id in favIdSet }
        if (favoriteItems.isNotEmpty()) {
            systemAlbums.add(
                Album(
                    id = "favorites",
                    name = "Favorites",
                    coverUri = favoriteItems.firstOrNull()?.uri,
                    mediaCount = favoriteItems.size,
                    isSystem = true
                )
            )
        }

        // Videos
        val videos = allMedia.filter { it.isVideo }
        if (videos.isNotEmpty()) {
            systemAlbums.add(
                Album(
                    id = "videos",
                    name = "Videos",
                    coverUri = videos.firstOrNull()?.uri,
                    mediaCount = videos.size,
                    isSystem = true
                )
            )
        }

        // Other bucket albums containing uncategorized media
        allMedia
            .filter { it.id !in categorizedIds }
            .groupBy { it.bucketId }
            .forEach { (bucketId, items) ->
                systemAlbums.add(
                    Album(
                        id = "bucket_$bucketId",
                        name = items.first().bucketName.ifEmpty { "Unknown" },
                        coverUri = items.firstOrNull()?.uri,
                        mediaCount = items.size,
                        isSystem = true
                    )
                )
            }

        val mediaById = allMedia.associateBy { it.id }
        val userAlbums = userAlbumEntities.map { entity ->
            val albumMediaIds = albumDao.getMediaIdsForAlbum(entity.id).first()
            val coverUri = entity.coverMediaId?.let { mediaById[it]?.uri }
                ?: albumMediaIds.firstOrNull()?.let { mediaById[it]?.uri }
            Album(
                id = "user_${entity.id}",
                name = entity.name,
                coverUri = coverUri,
                mediaCount = albumMediaIds.size,
                isUserCreated = true,
                dbId = entity.id
            )
        }

        val sortedSystemAlbums = when (sort) {
            AlbumSortOrder.DEFAULT -> systemAlbums
            AlbumSortOrder.NAME -> systemAlbums.sortedBy { it.name.lowercase() }
            AlbumSortOrder.COUNT -> systemAlbums.sortedByDescending { it.mediaCount }
        }

        val sortedUserAlbums = when (sort) {
            AlbumSortOrder.DEFAULT -> userAlbums
            AlbumSortOrder.NAME -> userAlbums.sortedBy { it.name.lowercase() }
            AlbumSortOrder.COUNT -> userAlbums.sortedByDescending { it.mediaCount }
        }

        AlbumsUiState.Success(
            systemAlbums = sortedSystemAlbums,
            userAlbums = sortedUserAlbums,
            lockerCount = lockerCount,
            recycleBinCount = binCount
        )
    }.flowOn(kotlinx.coroutines.Dispatchers.Default)
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AlbumsUiState.Loading
    )

    fun createAlbum(name: String) {
        viewModelScope.launch {
            albumDao.insertAlbum(AlbumEntity(name = name))
        }
    }

    override fun onCleared() {
        super.onCleared()
        mediaRepository.cleanup()
    }

    companion object {
        val Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: androidx.lifecycle.viewmodel.CreationExtras): T {
                val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]!!
                @Suppress("UNCHECKED_CAST")
                return AlbumsViewModel(app) as T
            }
        }
    }
}
