package com.voiceglass.app.core.model

enum class TranscriptionMode(
    val wireValue: String,
    val labelBn: String,
    val descriptionBn: String
) {
    LIVE_VERBATIM(
        wireValue = "VERBATIM",
        labelBn = "লাইভ (হুবহু)",
        descriptionBn = "স্বয়ংক্রিয় ভয়েস ডিটেকশন; দীর্ঘ ডিক্টেশন ও স্বাভাবিক বিরতির জন্য টিউন করা"
    ),
    SMART(
        wireValue = "SMART",
        labelBn = "স্মার্ট (পরিষ্কার টেক্সট)",
        descriptionBn = "মাইক বাটন দিয়ে শুরু/শেষ; অপ্রয়োজনীয় শব্দ বাদ দিয়ে ও ভুল সংশোধন করে লেখে"
    );

    companion object {
        fun fromWire(value: String?): TranscriptionMode =
            entries.firstOrNull { it.wireValue == value } ?: LIVE_VERBATIM
    }
}
