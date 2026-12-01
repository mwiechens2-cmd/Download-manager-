package com.example.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppSettings
import com.example.data.model.MobileDataPreference
import com.example.data.repository.DownloadXRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val repository: DownloadXRepository) : ViewModel() {

    val settingsState: StateFlow<AppSettings> = repository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    fun setMaxSimultaneous(value: Int) {
        viewModelScope.launch { repository.updateMaxSimultaneous(value) }
    }

    fun setMaxConnections(value: Int) {
        viewModelScope.launch { repository.updateMaxConnections(value) }
    }

    fun setSpeedLimitKbps(kbps: Int) {
        viewModelScope.launch { repository.updateSpeedLimitKbps(kbps) }
    }

    fun setWifiOnly(enabled: Boolean) {
        viewModelScope.launch { repository.updateWifiOnly(enabled) }
    }

    fun setMobileDataPreference(pref: MobileDataPreference) {
        viewModelScope.launch { repository.updateMobileDataPreference(pref) }
    }

    fun setDefaultDirectory(uri: String?, label: String) {
        viewModelScope.launch { repository.updateDefaultDirectory(uri, label) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.updateNotificationsEnabled(enabled) }
    }

    fun setAutoRetry(enabled: Boolean) {
        viewModelScope.launch { repository.updateAutoRetry(enabled) }
    }

    fun setOledBlack(enabled: Boolean) {
        viewModelScope.launch { repository.updateOledBlack(enabled) }
    }

    class Factory(private val repository: DownloadXRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(repository) as T
        }
    }
}
