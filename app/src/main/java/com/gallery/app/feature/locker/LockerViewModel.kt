package com.gallery.app.feature.locker

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gallery.app.core.database.GalleryDatabase
import com.gallery.app.core.database.entity.LockerItemEntity
import com.gallery.app.core.security.LockerManager
import com.gallery.app.core.security.PinHasher
import com.gallery.app.core.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class LockerViewModel(application: Application) : AndroidViewModel(application) {
    private val database = GalleryDatabase.getInstance(application)
    private val lockerDao = database.lockerDao()
    private val lockerManager = LockerManager(application)
    private val appSettings = AppSettings(application)
    
    private val _isAuthenticated = MutableStateFlow(false)
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    val hasPin: StateFlow<Boolean> = appSettings.lockerPinHash
        .map { !it.isNullOrEmpty() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    private val _isSelectionMode = MutableStateFlow(false)
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode.asStateFlow()
    
    val lockerItems: StateFlow<List<LockerItemEntity>> = _isAuthenticated
        .flatMapLatest { authenticated ->
            if (authenticated) lockerDao.getAllLockerItems() else flowOf(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
    
    fun authenticate() {
        _isAuthenticated.value = true
    }

    fun setPin(pin: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val hash = withContext(Dispatchers.Default) { PinHasher.hashPin(pin) }
            appSettings.setSetting(AppSettings.LOCKER_PIN_HASH, hash)
            _isAuthenticated.value = true
            onComplete()
        }
    }

    fun verifyPin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val storedHash = appSettings.lockerPinHash.first()
            val valid = if (storedHash.isNullOrEmpty()) {
                false
            } else {
                withContext(Dispatchers.Default) { PinHasher.verifyPin(pin, storedHash) }
            }
            if (valid) {
                _isAuthenticated.value = true
            }
            onResult(valid)
        }
    }
    
    fun lock() {
        _isAuthenticated.value = false
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            lockerManager.cleanupTempFiles()
        }
    }

    suspend fun getDecryptedFile(item: LockerItemEntity): File? = withContext(Dispatchers.IO) {
        try {
            lockerManager.getDecryptedTempFile(item.encryptedFileName)
        } catch (e: Exception) {
            android.util.Log.e("LockerViewModel", "Error decrypting locker item ${item.id}", e)
            null
        }
    }

    fun restoreLockerItem(item: LockerItemEntity, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val restoredUri = lockerManager.restoreToGallery(item)
            if (restoredUri != null) {
                lockerDao.deleteLockerItem(item)
            }
            withContext(Dispatchers.Main) {
                onComplete(restoredUri != null)
            }
        }
    }
    
    fun deleteLockerItem(item: LockerItemEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            lockerManager.deleteEncryptedFile(item.encryptedFileName)
            item.encryptedThumbnailName?.let { lockerManager.deleteThumbnailFile(it) }
            lockerDao.deleteLockerItem(item)
        }
    }

    fun enterSelectionMode() {
        _isSelectionMode.value = true
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
        _isSelectionMode.value = false
    }

    fun toggleSelection(id: Long) {
        val current = _selectedIds.value
        val newSet = if (id in current) current - id else current + id
        _selectedIds.value = newSet
        if (newSet.isEmpty()) {
            _isSelectionMode.value = false
        }
    }

    fun selectAll() {
        _selectedIds.value = lockerItems.value.map { it.id }.toSet()
    }

    fun restoreSelected(onComplete: (Int) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val items = lockerItems.value.filter { it.id in _selectedIds.value }
            var count = 0
            items.forEach { item ->
                val uri = lockerManager.restoreToGallery(item)
                if (uri != null) {
                    lockerDao.deleteLockerItem(item)
                    count++
                }
            }
            clearSelection()
            withContext(Dispatchers.Main) {
                onComplete(count)
            }
        }
    }

    fun deleteSelected() {
        viewModelScope.launch(Dispatchers.IO) {
            val items = lockerItems.value.filter { it.id in _selectedIds.value }
            items.forEach { item ->
                lockerManager.deleteEncryptedFile(item.encryptedFileName)
                item.encryptedThumbnailName?.let { lockerManager.deleteThumbnailFile(it) }
                lockerDao.deleteLockerItem(item)
            }
            clearSelection()
        }
    }
    
    override fun onCleared() {
        super.onCleared()
        lockerManager.cleanupTempFiles()
    }
    
    companion object {
        val Factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: androidx.lifecycle.viewmodel.CreationExtras): T {
                val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]!!
                @Suppress("UNCHECKED_CAST")
                return LockerViewModel(app) as T
            }
        }
    }
}
