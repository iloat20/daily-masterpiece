package com.dailymasterpiece.app.ui.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.repo.AppTheme
import com.dailymasterpiece.app.data.repo.Quality
import com.dailymasterpiece.app.data.repo.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val settings: SettingsRepository) : ViewModel() {
    val theme: StateFlow<AppTheme> = settings.themeFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppTheme.NOCTURNE)
    val pushEnabled: StateFlow<Boolean> = settings.pushEnabledFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val pushTime: StateFlow<String> = settings.pushTimeFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "08:00")
    val quality: StateFlow<Quality> = settings.qualityFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Quality.ORIGINAL)

    /** A DataStore write can fail on a full disk; that must not kill the app. */
    private fun write(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "settings write failed", e)
        }
    }

    fun setTheme(t: AppTheme) = write { settings.setTheme(t) }
    fun setPushEnabled(v: Boolean) = write { settings.setPushEnabled(v) }
    fun setPushTime(v: String) = write { settings.setPushTime(v) }
    fun setQuality(v: Quality) = write { settings.setQuality(v) }

    private companion object {
        const val TAG = "SettingsViewModel"
    }
}
