package com.voiceglass.app.core.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.voiceglass.app.core.model.AppSettings
import com.voiceglass.app.core.model.SpeechLanguage
import com.voiceglass.app.core.model.ThemePreference
import com.voiceglass.app.core.model.TranscriptionMode
import com.voiceglass.app.core.security.VocabularyValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.settingsDataStore by preferencesDataStore(name = "voiceglass_settings")

class SettingsRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        val vocabJson = prefs[KEY_VOCABULARY]
        val vocabList = if (vocabJson.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<String>>(vocabJson) }.getOrDefault(emptyList())
        }
        AppSettings(
            language = SpeechLanguage.fromId(prefs[KEY_LANGUAGE]),
            mode = TranscriptionMode.fromWire(prefs[KEY_MODE]),
            customVocabulary = VocabularyValidator.sanitize(vocabList),
            glassTransparency = (prefs[KEY_TRANSPARENCY] ?: 0.35f).coerceIn(0f, 1f),
            themePreference = ThemePreference.fromId(prefs[KEY_THEME]),
            reducedMotion = prefs[KEY_REDUCED_MOTION] ?: false,
            reducedTransparency = prefs[KEY_REDUCED_TRANSPARENCY] ?: false,
            historyEnabled = prefs[KEY_HISTORY_ENABLED] ?: false,
            onboardingCompleted = prefs[KEY_ONBOARDING_DONE] ?: false,
            overlayOffsetX = prefs[KEY_OVERLAY_X] ?: -1,
            overlayOffsetY = prefs[KEY_OVERLAY_Y] ?: -1
        )
    }

    suspend fun setLanguage(language: SpeechLanguage) {
        context.settingsDataStore.edit { it[KEY_LANGUAGE] = language.id }
    }

    suspend fun setMode(mode: TranscriptionMode) {
        context.settingsDataStore.edit { it[KEY_MODE] = mode.wireValue }
    }

    suspend fun setVocabulary(terms: List<String>) {
        val sanitized = VocabularyValidator.sanitize(terms)
        context.settingsDataStore.edit { it[KEY_VOCABULARY] = json.encodeToString(sanitized) }
    }

    suspend fun setGlassTransparency(value: Float) {
        context.settingsDataStore.edit { it[KEY_TRANSPARENCY] = value.coerceIn(0f, 1f) }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.settingsDataStore.edit { it[KEY_THEME] = theme.id }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_REDUCED_MOTION] = enabled }
    }

    suspend fun setReducedTransparency(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_REDUCED_TRANSPARENCY] = enabled }
    }

    suspend fun setHistoryEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_HISTORY_ENABLED] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.settingsDataStore.edit { it[KEY_ONBOARDING_DONE] = completed }
    }

    suspend fun setOverlayPosition(x: Int, y: Int) {
        context.settingsDataStore.edit {
            it[KEY_OVERLAY_X] = x
            it[KEY_OVERLAY_Y] = y
        }
    }

    companion object {
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_MODE = stringPreferencesKey("mode")
        private val KEY_VOCABULARY = stringPreferencesKey("custom_vocabulary")
        private val KEY_TRANSPARENCY = floatPreferencesKey("glass_transparency")
        private val KEY_THEME = stringPreferencesKey("theme")
        private val KEY_REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        private val KEY_REDUCED_TRANSPARENCY = booleanPreferencesKey("reduced_transparency")
        private val KEY_HISTORY_ENABLED = booleanPreferencesKey("history_enabled")
        private val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        private val KEY_OVERLAY_X = intPreferencesKey("overlay_x")
        private val KEY_OVERLAY_Y = intPreferencesKey("overlay_y")
    }
}
