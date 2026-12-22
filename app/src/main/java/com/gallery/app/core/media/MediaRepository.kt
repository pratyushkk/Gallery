package com.gallery.app.core.media

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.gallery.app.core.model.MediaItem
import com.gallery.app.core.model.Album
import com.gallery.app.core.model.SortOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.withContext

class MediaRepository(private val context: Context) {

    private val contentResolver: ContentResolver = context.contentResolver
    
    private val _mediaChanges = MutableSharedFlow<Unit>(
        replay = 1,
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val mediaChanges: SharedFlow<Unit> = _mediaChanges

    private val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            _mediaChanges.tryEmit(Unit)
        }
    }

    init {
        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, contentObserver
        )
        contentResolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, contentObserver
        )
    }

    private val imageProjection: Array<String> = buildList {
        add(MediaStore.Images.Media._ID)
        add(MediaStore.Images.Media.DISPLAY_NAME)
        add(MediaStore.Images.Media.MIME_TYPE)
        add(MediaStore.Images.Media.WIDTH)
        add(MediaStore.Images.Media.HEIGHT)
        add(MediaStore.Images.Media.SIZE)
        add(MediaStore.Images.Media.DATE_ADDED)
        add(MediaStore.Images.Media.DATE_MODIFIED)
        add(MediaStore.Images.Media.DATE_TAKEN)
        add(MediaStore.Images.Media.BUCKET_ID)
        add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(MediaStore.Images.Media.RELATIVE_PATH)
        }
        add(MediaStore.Images.Media.ORIENTATION)
    }.toTypedArray()

    private val videoProjection: Array<String> = buildList {
        add(MediaStore.Video.Media._ID)
        add(MediaStore.Video.Media.DISPLAY_NAME)
        add(MediaStore.Video.Media.MIME_TYPE)
        add(MediaStore.Video.Media.WIDTH)
        add(MediaStore.Video.Media.HEIGHT)
        add(MediaStore.Video.Media.SIZE)
        add(MediaStore.Video.Media.DATE_ADDED)
        add(MediaStore.Video.Media.DATE_MODIFIED)
        add(MediaStore.Video.Media.DATE_TAKEN)
        add(MediaStore.Video.Media.DURATION)
        add(MediaStore.Video.Media.BUCKET_ID)
        add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            add(MediaStore.Video.Media.RELATIVE_PATH)
        }
    }.toTypedArray()

    private fun buildVisibilitySelection(extraSelection: String? = null): String? {
        val clauses = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            clauses.add("${MediaStore.MediaColumns.IS_PENDING} = 0")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            clauses.add("${MediaStore.MediaColumns.IS_TRASHED} = 0")
        }
        if (!extraSelection.isNullOrBlank()) {
            clauses.add("($extraSelection)")
        }
        return if (clauses.isEmpty()) null else clauses.joinToString(" AND ")
    }

    suspend fun getAllMedia(sortOrder: SortOrder = SortOrder.DATE_DESC): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        items.addAll(queryImages(sortOrder))
        items.addAll(queryVideos(sortOrder))
        sortItems(items, sortOrder)
        items
    }

    private fun sortItems(items: MutableList<MediaItem>, sortOrder: SortOrder) {
        when (sortOrder) {
            SortOrder.DATE_DESC -> items.sortByDescending { it.dateTaken.takeIf { t -> t > 0 } ?: it.dateAdded }
            SortOrder.DATE_ASC -> items.sortBy { it.dateTaken.takeIf { t -> t > 0 } ?: it.dateAdded }
            SortOrder.NAME_ASC -> items.sortBy { it.displayName.lowercase() }
            SortOrder.NAME_DESC -> items.sortByDescending { it.displayName.lowercase() }
            SortOrder.SIZE_DESC -> items.sortByDescending { it.size }
            SortOrder.SIZE_ASC -> items.sortBy { it.size }
        }
    }

    fun observeAllMedia(sortOrder: SortOrder = SortOrder.DATE_DESC): Flow<List<MediaItem>> = flow {
        emit(getAllMedia(sortOrder))
        mediaChanges.debounce(300).collect {
            emit(getAllMedia(sortOrder))
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun queryImages(
        sortOrder: SortOrder,
        extraSelection: String? = null,
        selectionArgs: Array<String>? = null
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        val sort = getSortString(sortOrder, isVideo = false)
        val selection = buildVisibilitySelection(extraSelection)
        
        try {
            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                imageProjection,
                selection,
                selectionArgs,
                sort
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val dateModCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
                val dateTakenCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                } else -1
                val orientCol = cursor.getColumnIndex(MediaStore.Images.Media.ORIENTATION)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    items.add(
                        MediaItem(
                            id = id,
                            uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                            displayName = cursor.getString(nameCol) ?: "Unknown",
                            mimeType = cursor.getString(mimeCol) ?: "image/*",
                            width = cursor.getInt(widthCol),
                            height = cursor.getInt(heightCol),
                            size = cursor.getLong(sizeCol),
                            dateAdded = cursor.getLong(dateAddedCol) * 1000,
                            dateModified = cursor.getLong(dateModCol) * 1000,
                            dateTaken = if (dateTakenCol >= 0) cursor.getLong(dateTakenCol) else 0L,
                            bucketId = cursor.getLong(bucketIdCol),
                            bucketName = cursor.getString(bucketNameCol) ?: "",
                            relativePath = if (relPathCol >= 0) cursor.getString(relPathCol) ?: "" else "",
                            orientation = if (orientCol >= 0) cursor.getInt(orientCol) else 0
                        )
                    )
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("MediaRepository", "Error querying images", e)
        }
        items
    }

    private suspend fun queryVideos(
        sortOrder: SortOrder,
        extraSelection: String? = null,
        selectionArgs: Array<String>? = null
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        val sort = getSortString(sortOrder, isVideo = true)
        val selection = buildVisibilitySelection(extraSelection)
        
        try {
            contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                videoProjection,
                selection,
                selectionArgs,
                sort
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val dateModCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val dateTakenCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_TAKEN)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    items.add(
                        MediaItem(
                            id = id,
                            uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id),
                            displayName = cursor.getString(nameCol) ?: "Unknown",
                            mimeType = cursor.getString(mimeCol) ?: "video/*",
                            width = cursor.getInt(widthCol),
                            height = cursor.getInt(heightCol),
                            size = cursor.getLong(sizeCol),
                            dateAdded = cursor.getLong(dateAddedCol) * 1000,
                            dateModified = cursor.getLong(dateModCol) * 1000,
                            dateTaken = if (dateTakenCol >= 0) cursor.getLong(dateTakenCol) else 0L,
                            duration = if (durationCol >= 0) cursor.getLong(durationCol) else 0L,
                            bucketId = cursor.getLong(bucketIdCol),
                            bucketName = cursor.getString(bucketNameCol) ?: "",
                            relativePath = if (relPathCol >= 0) cursor.getString(relPathCol) ?: "" else ""
                        )
                    )
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("MediaRepository", "Error querying videos", e)
        }
        items
    }

    suspend fun getMediaById(id: Long): MediaItem? = withContext(Dispatchers.IO) {
        val idArg = arrayOf(id.toString())
        queryImages(SortOrder.DATE_DESC, "${MediaStore.Images.Media._ID} = ?", idArg).firstOrNull()
            ?: queryVideos(SortOrder.DATE_DESC, "${MediaStore.Video.Media._ID} = ?", idArg).firstOrNull()
    }

    suspend fun getSystemAlbums(): List<Album> = withContext(Dispatchers.IO) {
        val allMedia = getAllMedia()
        val bucketMap = allMedia.groupBy { it.bucketId }
        
        bucketMap.map { (bucketId, items) ->
            val firstItem = items.first()
            Album(
                id = "bucket_$bucketId",
                name = firstItem.bucketName.ifEmpty { "Unknown" },
                coverUri = items.maxByOrNull { it.dateTaken.takeIf { t -> t > 0 } ?: it.dateAdded }?.uri,
                mediaCount = items.size,
                isSystem = true
            )
        }.sortedByDescending { it.mediaCount }
    }

    suspend fun getMediaForBucket(bucketId: Long): List<MediaItem> = withContext(Dispatchers.IO) {
        val bucketArg = arrayOf(bucketId.toString())
        val items = mutableListOf<MediaItem>()
        items.addAll(queryImages(SortOrder.DATE_DESC, "${MediaStore.Images.Media.BUCKET_ID} = ?", bucketArg))
        items.addAll(queryVideos(SortOrder.DATE_DESC, "${MediaStore.Video.Media.BUCKET_ID} = ?", bucketArg))
        sortItems(items, SortOrder.DATE_DESC)
        items
    }

    suspend fun deleteMedia(mediaItem: MediaItem): Boolean = withContext(Dispatchers.IO) {
        try {
            val rows = contentResolver.delete(mediaItem.uri, null, null)
            rows > 0
        } catch (e: SecurityException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("MediaRepository", "Error deleting media", e)
            false
        }
    }
    
    fun createDeleteRequest(items: List<MediaItem>): android.content.IntentSender? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val uris = items.map { it.uri }
            return MediaStore.createDeleteRequest(contentResolver, uris).intentSender
        }
        return null
    }

    private fun getSortString(sortOrder: SortOrder, isVideo: Boolean): String {
        val dateCol = if (isVideo) MediaStore.Video.Media.DATE_TAKEN else MediaStore.Images.Media.DATE_TAKEN
        val nameCol = if (isVideo) MediaStore.Video.Media.DISPLAY_NAME else MediaStore.Images.Media.DISPLAY_NAME
        val sizeCol = if (isVideo) MediaStore.Video.Media.SIZE else MediaStore.Images.Media.SIZE
        return when (sortOrder) {
            SortOrder.DATE_DESC -> "$dateCol DESC"
            SortOrder.DATE_ASC -> "$dateCol ASC"
            SortOrder.NAME_ASC -> "$nameCol ASC"
            SortOrder.NAME_DESC -> "$nameCol DESC"
            SortOrder.SIZE_DESC -> "$sizeCol DESC"
            SortOrder.SIZE_ASC -> "$sizeCol ASC"
        }
    }

    fun cleanup() {
        contentResolver.unregisterContentObserver(contentObserver)
    }
}
