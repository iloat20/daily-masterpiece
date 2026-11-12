package com.dailymasterpiece.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailymasterpiece.app.data.repo.AppTheme
import com.dailymasterpiece.app.data.repo.Quality
import com.dailymasterpiece.app.data.repo.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val settings: SettingsRepository) : ViewModel() {
    val theme: StateFlow<AppTheme> = settings.themeFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppTheme.NOCTURNE)
    val pushEnabled: StateFlow<Boolean> = settings.pushEnabledFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    val pushTime: StateFlow<String> = settings.pushTimeFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "08:00")
    val quality: StateFlow<Quality> = settings.qualityFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Quality.ORIGINAL)

    fun setTheme(t: AppTheme) = viewModelScope.launch { settings.setTheme(t) }
    fun setPushEnabled(v: Boolean) = viewModelScope.launch { settings.setPushEnabled(v) }
    fun setPushTime(v: String) = viewModelScope.launch { settings.setPushTime(v) }
    fun setQuality(v: Quality) = viewModelScope.launch { settings.setQuality(v) }
}
