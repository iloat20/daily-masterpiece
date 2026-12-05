package com.dailymasterpiece.app.ui.settings
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.cache.ImageCacheStore
import com.dailymasterpiece.app.data.repo.Quality
import com.dailymasterpiece.app.data.repo.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
class SettingsViewModel(
    private val settings: SettingsRepository,
    private val imageCache: ImageCacheStore? = null
) : ViewModel() {
    val pushEnabled: StateFlow<Boolean> = settings.pushEnabledFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val pushTime: StateFlow<String> = settings.pushTimeFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "08:00")
    val quality: StateFlow<Quality> = settings.qualityFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Quality.ORIGINAL)
    private val _storage = MutableStateFlow(ImageCacheStore.Usage())
    val storage: StateFlow<ImageCacheStore.Usage> = _storage.asStateFlow()
    private val _cacheClearing = MutableStateFlow(false)
    val cacheClearing: StateFlow<Boolean> = _cacheClearing.asStateFlow()
    private val _lastFreed = MutableStateFlow<Long?>(null)
    val lastFreed: StateFlow<Long?> = _lastFreed.asStateFlow()
    init { refreshStorage() }
    fun refreshStorage() {
        val store = imageCache ?: return
        viewModelScope.launch {
            try {
                _storage.value = store.usage()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "cache usage failed", e) } } }
    fun clearImageCache() {
        val store = imageCache ?: return
        if (_cacheClearing.value) return
        _cacheClearing.value = true
        _lastFreed.value = null
        viewModelScope.launch {
            try {
                _lastFreed.value = store.clearDisposable()
                _storage.value = store.usage()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "cache clear failed", e)
            } finally {
                _cacheClearing.value = false } } }
    private fun write(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "settings write failed", e) } }
    fun setPushEnabled(v: Boolean) = write { settings.setPushEnabled(v) }
    fun setPushTime(v: String) = write { settings.setPushTime(v) }
    fun setQuality(v: Quality) = write { settings.setQuality(v) }
    private companion object {
        const val TAG = "SettingsViewModel" } }
