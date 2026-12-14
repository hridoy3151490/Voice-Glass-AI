package com.voiceglass.app.core.model

enum class SpeechLanguage(
    val id: String,
    val labelBn: String,
    val labelEn: String,
    val bcp47Codes: List<String>
) {
    BENGALI_BD(
        id = "bn-BD",
        labelBn = "বাংলা (বাংলাদেশ)",
        labelEn = "Bengali (Bangladesh)",
        bcp47Codes = listOf("bn-BD")
    ),
    BENGALI_IN(
        id = "bn-IN",
        labelBn = "বাংলা (ভারত)",
        labelEn = "Bengali (India)",
        bcp47Codes = listOf("bn-IN")
    ),
    ENGLISH(
        id = "en-US",
        labelBn = "ইংরেজি",
        labelEn = "English",
        bcp47Codes = listOf("en-US")
    ),
    AUTO(
        id = "auto",
        labelBn = "স্বয়ংক্রিয় (বাংলা + ইংরেজি)",
        labelEn = "Auto",
        bcp47Codes = emptyList()
    );

    companion object {
        fun fromId(id: String?): SpeechLanguage =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}
