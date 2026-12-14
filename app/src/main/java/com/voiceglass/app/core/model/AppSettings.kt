package com.voiceglass.app.core.model

enum class ThemePreference(val id: String, val labelBn: String) {
    SYSTEM("system", "সিস্টেম"),
    LIGHT("light", "লাইট"),
    DARK("dark", "ডার্ক");

    companion object {
        fun fromId(id: String?): ThemePreference =
            entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

data class AppSettings(
    val language: SpeechLanguage = SpeechLanguage.AUTO,
    val mode: TranscriptionMode = TranscriptionMode.LIVE_VERBATIM,
    val customVocabulary: List<String> = emptyList(),
    val glassTransparency: Float = 0.35f, // 0f = Clear, 1f = Tinted
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val reducedMotion: Boolean = false,
    val reducedTransparency: Boolean = false,
    val historyEnabled: Boolean = false, // OFF by default
    val onboardingCompleted: Boolean = false,
    val overlayOffsetX: Int = -1, // -1 means default centered/anchored
    val overlayOffsetY: Int = -1
)
