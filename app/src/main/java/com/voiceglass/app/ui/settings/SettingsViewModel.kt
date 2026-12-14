package com.voiceglass.app.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voiceglass.app.VoiceGlassApp
import com.voiceglass.app.core.model.AppSettings
import com.voiceglass.app.core.model.SpeechLanguage
import com.voiceglass.app.core.model.ThemePreference
import com.voiceglass.app.core.model.TranscriptionMode
import com.voiceglass.app.core.security.VocabularyValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as VoiceGlassApp
    private val settingsRepo = app.settingsRepository
    private val vault = app.apiKeyVault

    val settings: StateFlow<AppSettings> = settingsRepo.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings()
    )

    private val _apiKeyMasked = MutableStateFlow(vault.getMaskedHint())
    val apiKeyMasked: StateFlow<String> = _apiKeyMasked.asStateFlow()

    private val _hasApiKey = MutableStateFlow(vault.hasApiKey())
    val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    private val _vocabStatusMessage = MutableStateFlow<String?>(null)
    val vocabStatusMessage: StateFlow<String?> = _vocabStatusMessage.asStateFlow()

    fun saveApiKey(rawKey: String) {
        vault.saveApiKey(rawKey)
        _hasApiKey.value = vault.hasApiKey()
        _apiKeyMasked.value = vault.getMaskedHint()
    }

    fun clearApiKey() {
        vault.clearApiKey()
        _hasApiKey.value = false
        _apiKeyMasked.value = ""
    }

    fun setLanguage(language: SpeechLanguage) {
        viewModelScope.launch { settingsRepo.setLanguage(language) }
    }

    fun setMode(mode: TranscriptionMode) {
        viewModelScope.launch { settingsRepo.setMode(mode) }
    }

    fun addVocabularyTerms(rawInput: String) {
        viewModelScope.launch {
            val current = settingsRepo.settings.first().customVocabulary
            val result = VocabularyValidator.parseBulkInput(rawInput, current)
            settingsRepo.setVocabulary(result.terms)
            _vocabStatusMessage.value = if (result.truncatedCount > 0) {
                "সর্বোচ্চ ১,০০০ শব্দ সীমা পূর্ণ হয়েছে; ${result.truncatedCount}টি বাদ দেওয়া হয়েছে।"
            } else {
                "মোট ${result.terms.size} / ১,০০০ শব্দ সংরক্ষিত।"
            }
        }
    }

    fun removeVocabularyTerm(term: String) {
        viewModelScope.launch {
            val current = settingsRepo.settings.first().customVocabulary
            settingsRepo.setVocabulary(current.filterNot { it == term })
        }
    }

    fun clearVocabulary() {
        viewModelScope.launch {
            settingsRepo.setVocabulary(emptyList())
            _vocabStatusMessage.value = "সব কাস্টম শব্দ মুছে ফেলা হয়েছে।"
        }
    }

    fun setGlassTransparency(value: Float) {
        viewModelScope.launch { settingsRepo.setGlassTransparency(value) }
    }

    fun setThemePreference(theme: ThemePreference) {
        viewModelScope.launch { settingsRepo.setThemePreference(theme) }
    }

    fun setReducedMotion(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setReducedMotion(enabled) }
    }

    fun setReducedTransparency(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setReducedTransparency(enabled) }
    }
}
