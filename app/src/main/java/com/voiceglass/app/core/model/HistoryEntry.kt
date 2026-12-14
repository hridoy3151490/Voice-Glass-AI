package com.voiceglass.app.core.model

import kotlinx.serialization.Serializable

@Serializable
data class HistoryEntry(
    val id: String,
    val text: String,
    val languageId: String,
    val modeWire: String,
    val timestampMs: Long
)
