package com.trackly.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackly.app.core.data.SettingsRepository
import com.trackly.app.core.model.AppSettings
import com.trackly.app.feature.lock.AppLockManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

sealed interface MainUiState {
    data object Loading : MainUiState
    data class Ready(val settings: AppSettings, val locked: Boolean) : MainUiState
}

class MainViewModel(
    settingsRepository: SettingsRepository,
    lockManager: AppLockManager,
) : ViewModel() {
    val uiState: StateFlow<MainUiState> = combine(settingsRepository.settings, lockManager.locked) { settings, locked ->
        if (locked == null) MainUiState.Loading else MainUiState.Ready(settings, locked)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUiState.Loading)
}
