package com.voiceglass.app.core.model

sealed interface VoiceUiState {
    data object Idle : VoiceUiState
    data class Listening(
        val interimText: String = "",
        val amplitude: Float = 0f,
        val isPushToTalk: Boolean = false,
        val isReconnecting: Boolean = false
    ) : VoiceUiState

    data class Processing(val interimText: String = "") : VoiceUiState
    data class Done(val committedText: String) : VoiceUiState
    data class Error(val messageBn: String) : VoiceUiState
}
