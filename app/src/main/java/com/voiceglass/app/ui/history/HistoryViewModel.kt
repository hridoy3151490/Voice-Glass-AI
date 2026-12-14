package com.voiceglass.app.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voiceglass.app.VoiceGlassApp
import com.voiceglass.app.core.model.HistoryEntry
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HistoryViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VoiceGlassApp

    val historyEnabled: StateFlow<Boolean> = app.settingsRepository.settings
        .map { it.historyEnabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val entries: StateFlow<List<HistoryEntry>> = app.historyRepository.entries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setHistoryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            app.settingsRepository.setHistoryEnabled(enabled)
        }
    }

    fun deleteAllHistory() {
        viewModelScope.launch {
            app.historyRepository.deleteAll()
        }
    }
}
