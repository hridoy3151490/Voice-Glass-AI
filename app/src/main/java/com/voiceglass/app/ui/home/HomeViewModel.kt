package com.voiceglass.app.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voiceglass.app.VoiceGlassApp
import com.voiceglass.app.core.model.AppSettings
import com.voiceglass.app.core.model.VoiceUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VoiceGlassApp
    private val controller = app.voiceSessionController

    val settings: StateFlow<AppSettings> = app.settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings()
    )

    val voiceState: StateFlow<VoiceUiState> = controller.uiState

    private val _testBoxText = MutableStateFlow("")
    val testBoxText: StateFlow<String> = _testBoxText.asStateFlow()

    private val _hasApiKey = MutableStateFlow(app.apiKeyVault.hasApiKey())
    val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    init {
        viewModelScope.launch {
            controller.committedTranscripts.collect { segment ->
                val current = _testBoxText.value
                _testBoxText.value = if (current.isBlank()) {
                    segment
                } else if (current.endsWith(" ") || current.endsWith("\n")) {
                    current + segment
                } else {
                    "$current $segment"
                }
            }
        }
    }

    fun refreshApiKeyStatus() {
        _hasApiKey.value = app.apiKeyVault.hasApiKey()
    }

    fun onTestBoxChange(newValue: String) {
        _testBoxText.value = newValue
    }

    fun clearTestBox() {
        _testBoxText.value = ""
    }

    fun toggleInAppMic() {
        controller.toggleListening()
    }

    fun startPushToTalk() {
        controller.startListening(pushToTalk = true)
    }

    fun stopListening() {
        controller.stopListening()
    }

    fun cancelListening() {
        controller.cancelListening()
    }
}
