package com.example.securedialer.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.securedialer.blocking.BlockedNumbersRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val settingsRepo = SettingsRepository(app)
    private val blocklist = BlockedNumbersRepository(app)

    val settings: StateFlow<RecordingSettings> =
        settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, RecordingSettings())

    val blocked: StateFlow<List<String>> =
        blocklist.blocked.map { it.sorted() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setAutoRecord(on: Boolean) = viewModelScope.launch { settingsRepo.setAutoRecord(on) }

    fun setMode(mode: StorageMode) = viewModelScope.launch { settingsRepo.setMode(mode) }

    fun setSdTree(uri: String) = viewModelScope.launch {
        settingsRepo.setSdTree(uri)
        settingsRepo.setMode(StorageMode.SD_CARD)
    }

    fun block(raw: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch { onResult(blocklist.block(raw)) }
    }

    fun unblock(number: String) = viewModelScope.launch { blocklist.unblock(number) }
}
