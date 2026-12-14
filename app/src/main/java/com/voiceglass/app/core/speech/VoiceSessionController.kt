package com.voiceglass.app.core.speech

import com.voiceglass.app.core.audio.PcmAudioCapturer
import com.voiceglass.app.core.data.HistoryRepository
import com.voiceglass.app.core.data.SettingsRepository
import com.voiceglass.app.core.model.TranscriptionMode
import com.voiceglass.app.core.model.VoiceUiState
import com.voiceglass.app.core.security.KeystoreApiKeyVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates microphone capture, GeminiLiveClient session, UI state transitions,
 * and final transcript emissions (both in-app and via AccessibilityService).
 */
class VoiceSessionController(
    private val settingsRepository: SettingsRepository,
    private val historyRepository: HistoryRepository,
    private val apiKeyVault: KeystoreApiKeyVault,
    private val liveClient: GeminiLiveClient = GeminiLiveClient(),
    private val audioCapturer: PcmAudioCapturer = PcmAudioCapturer()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow<VoiceUiState>(VoiceUiState.Idle)
    val uiState: StateFlow<VoiceUiState> = _uiState.asStateFlow()

    private val _committedTranscripts = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val committedTranscripts: SharedFlow<String> = _committedTranscripts.asSharedFlow()

    private val _overlayTranscripts = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val overlayTranscripts: SharedFlow<String> = _overlayTranscripts.asSharedFlow()

    private val _externalStartPending = MutableStateFlow(false)
    val externalStartPending: StateFlow<Boolean> = _externalStartPending.asStateFlow()

    private var activeMode: TranscriptionMode = TranscriptionMode.LIVE_VERBATIM
    private var activeLanguageId: String = "auto"
    private var historyEnabled: Boolean = false
    private var isPushToTalkSession: Boolean = false
    private var activeSessionIsOverlay: Boolean = false
    private var isCancelled: Boolean = false
    private var startJob: Job? = null
    private var finalizeTimeoutJob: Job? = null
    private var idleResetJob: Job? = null
    private var hasReceivedFinalInTurn: Boolean = false
    @Volatile private var stopRequestedWhileStarting: Boolean = false

    init {
        scope.launch {
            liveClient.events.collect { event ->
                handleClientEvent(event)
            }
        }
    }

    fun markExternalStartPending() {
        _externalStartPending.value = true
        stopRequestedWhileStarting = false
    }

    fun clearExternalStartPending() {
        _externalStartPending.value = false
        stopRequestedWhileStarting = false
    }

    fun startListening(pushToTalk: Boolean = false) {
        val wasExternal = _externalStartPending.value
        if (wasExternal && stopRequestedWhileStarting) {
            clearExternalStartPending()
            return
        }
        clearExternalStartPending()
        if (_uiState.value is VoiceUiState.Listening ||
            _uiState.value is VoiceUiState.Processing ||
            startJob?.isActive == true
        ) {
            return
        }
        finalizeTimeoutJob?.cancel()
        idleResetJob?.cancel()

        val key = apiKeyVault.getApiKey()
        if (key.isNullOrBlank()) {
            activeSessionIsOverlay = false
            _uiState.value = VoiceUiState.Error("সেটিংসে গিয়ে আগে Gemini API কী দিন।")
            scheduleAutoIdleReset(3200L)
            return
        }

        isPushToTalkSession = pushToTalk
        activeSessionIsOverlay = wasExternal
        isCancelled = false
        hasReceivedFinalInTurn = false

        _uiState.value = VoiceUiState.Listening(
            interimText = "",
            amplitude = 0f,
            isPushToTalk = pushToTalk,
            isReconnecting = false
        )

        startJob = scope.launch {
            val settings = settingsRepository.settings.first()
            if (!isActive || isCancelled || _uiState.value !is VoiceUiState.Listening) {
                return@launch
            }
            activeMode = settings.mode
            activeLanguageId = settings.language.id
            historyEnabled = settings.historyEnabled

            liveClient.startSession(
                coroutineScope = scope,
                apiKey = key,
                language = settings.language,
                mode = settings.mode,
                customVocabulary = settings.customVocabulary
            )

            audioCapturer.start(
                scope = scope,
                onChunk = { pcmBytes, amplitude ->
                    _uiState.update { current ->
                        if (current is VoiceUiState.Listening) {
                            current.copy(amplitude = amplitude)
                        } else {
                            current
                        }
                    }
                    liveClient.sendPcmChunk(pcmBytes)
                },
                onError = { err ->
                    scope.launch {
                        if (isCancelled) return@launch
                        finalizeTimeoutJob?.cancel()
                        audioCapturer.stop()
                        liveClient.stopSession(sendActivityEnd = false)
                        _uiState.value = VoiceUiState.Error(
                            err.message ?: "মাইক্রোফোন চালু করা যায়নি।"
                        )
                        scheduleAutoIdleReset(3500L)
                    }
                }
            )
        }
    }

    fun stopListening() {
        if (_externalStartPending.value) {
            stopRequestedWhileStarting = true
            return
        }
        startJob?.cancel()
        startJob = null
        val current = _uiState.value
        if (current !is VoiceUiState.Listening) return

        audioCapturer.stop()
        if (activeMode == TranscriptionMode.SMART) {
            _uiState.value = VoiceUiState.Processing(interimText = current.interimText)
            liveClient.finishSmartUtterance()
            finalizeTimeoutJob?.cancel()
            finalizeTimeoutJob = scope.launch {
                delay(6500L)
                if (_uiState.value is VoiceUiState.Processing) {
                    val fallbackText = (_uiState.value as? VoiceUiState.Processing)?.interimText?.trim().orEmpty()
                    if (fallbackText.isNotEmpty() && !hasReceivedFinalInTurn) {
                        emitFinal(fallbackText)
                    } else {
                        liveClient.stopSession(sendActivityEnd = false)
                        activeSessionIsOverlay = false
                        _uiState.value = VoiceUiState.Idle
                    }
                }
            }
        } else {
            // In Live mode, wait briefly for any trailing utterance flush, then settle.
            _uiState.value = VoiceUiState.Processing(interimText = current.interimText)
            finalizeTimeoutJob?.cancel()
            finalizeTimeoutJob = scope.launch {
                delay(1200L)
                liveClient.stopSession(sendActivityEnd = false)
                if (_uiState.value is VoiceUiState.Processing) {
                    activeSessionIsOverlay = false
                    _uiState.value = VoiceUiState.Idle
                }
            }
        }
    }

    fun cancelListening() {
        clearExternalStartPending()
        startJob?.cancel()
        startJob = null
        isCancelled = true
        activeSessionIsOverlay = false
        finalizeTimeoutJob?.cancel()
        idleResetJob?.cancel()
        audioCapturer.stop()
        liveClient.stopSession(sendActivityEnd = false)
        _uiState.value = VoiceUiState.Idle
    }

    fun toggleListening() {
        when (_uiState.value) {
            is VoiceUiState.Listening -> stopListening()
            is VoiceUiState.Processing -> cancelListening()
            else -> startListening(pushToTalk = false)
        }
    }

    fun reportExternalError(messageBn: String) {
        clearExternalStartPending()
        startJob?.cancel()
        startJob = null
        finalizeTimeoutJob?.cancel()
        activeSessionIsOverlay = false
        audioCapturer.stop()
        liveClient.stopSession(sendActivityEnd = false)
        _uiState.value = VoiceUiState.Error(messageBn)
        scheduleAutoIdleReset(3500L)
    }

    private fun handleClientEvent(event: GeminiLiveClient.ClientEvent) {
        if (isCancelled) return
        when (event) {
            GeminiLiveClient.ClientEvent.Connecting -> Unit

            GeminiLiveClient.ClientEvent.Ready -> {
                _uiState.update { cur ->
                    if (cur is VoiceUiState.Listening && cur.isReconnecting) {
                        cur.copy(isReconnecting = false)
                    } else {
                        cur
                    }
                }
            }

            is GeminiLiveClient.ClientEvent.Reconnecting -> {
                _uiState.update { cur ->
                    if (cur is VoiceUiState.Listening) cur.copy(isReconnecting = true) else cur
                }
            }

            is GeminiLiveClient.ClientEvent.InterimTranscript -> {
                _uiState.update { cur ->
                    when (cur) {
                        is VoiceUiState.Listening -> cur.copy(interimText = event.text)
                        is VoiceUiState.Processing -> cur.copy(interimText = event.text)
                        else -> cur
                    }
                }
            }

            is GeminiLiveClient.ClientEvent.FinalTranscript -> {
                hasReceivedFinalInTurn = true
                emitFinal(event.text)
            }

            GeminiLiveClient.ClientEvent.TurnFinished -> {
                if (_uiState.value is VoiceUiState.Processing) {
                    finalizeTimeoutJob?.cancel()
                    liveClient.stopSession(sendActivityEnd = false)
                    if (_uiState.value is VoiceUiState.Processing) {
                        activeSessionIsOverlay = false
                        _uiState.value = VoiceUiState.Idle
                    }
                }
            }

            is GeminiLiveClient.ClientEvent.Error -> {
                if (!event.recoverable) {
                    finalizeTimeoutJob?.cancel()
                    audioCapturer.stop()
                    activeSessionIsOverlay = false
                    _uiState.value = VoiceUiState.Error(event.messageBn)
                    scheduleAutoIdleReset(4000L)
                } else {
                    _uiState.update { cur ->
                        if (cur is VoiceUiState.Listening) cur.copy(isReconnecting = true) else cur
                    }
                }
            }

            GeminiLiveClient.ClientEvent.Disconnected -> {
                if (_uiState.value is VoiceUiState.Processing && hasReceivedFinalInTurn) {
                    activeSessionIsOverlay = false
                    _uiState.value = VoiceUiState.Idle
                }
            }
        }
    }

    private fun emitFinal(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return

        if (!_committedTranscripts.tryEmit(cleaned)) {
            scope.launch { _committedTranscripts.emit(cleaned) }
        }
        if (activeSessionIsOverlay && !_overlayTranscripts.tryEmit(cleaned)) {
            scope.launch { _overlayTranscripts.emit(cleaned) }
        }

        if (historyEnabled) {
            val langId = activeLanguageId
            val modeWire = activeMode.wireValue
            scope.launch {
                historyRepository.addEntry(
                    text = cleaned,
                    languageId = langId,
                    modeWire = modeWire
                )
            }
        }

        val cur = _uiState.value
        if (cur is VoiceUiState.Listening) {
            _uiState.update { state ->
                if (state is VoiceUiState.Listening) state.copy(interimText = "") else state
            }
        } else if (cur is VoiceUiState.Processing) {
            finalizeTimeoutJob?.cancel()
            liveClient.stopSession(sendActivityEnd = false)
            _uiState.value = VoiceUiState.Done(cleaned)
            scheduleAutoIdleReset(1300L)
        }
    }

    private fun scheduleAutoIdleReset(delayMs: Long) {
        idleResetJob?.cancel()
        idleResetJob = scope.launch {
            delay(delayMs)
            if (_uiState.value is VoiceUiState.Done || _uiState.value is VoiceUiState.Error) {
                activeSessionIsOverlay = false
                _uiState.value = VoiceUiState.Idle
            }
        }
    }
}
