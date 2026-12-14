package com.voiceglass.app.core.speech

import com.voiceglass.app.core.audio.AudioChunkBuffer
import com.voiceglass.app.core.model.SpeechLanguage
import com.voiceglass.app.core.model.TranscriptionMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.random.Random

/**
 * Manages the Gemini Live WebSocket lifecycle for gemini-transcribe-live-1:
 * - Waits for setupComplete before sending audio (buffering chunks meanwhile)
 * - Handles sessionResumptionUpdate & goAway (< 10 min session cap)
 * - Reconnects with exponential backoff while buffering audio
 * - Supports LIVE_VERBATIM (auto VAD) and SMART (manual activityStart/activityEnd)
 */
class GeminiLiveClient(
    private val okHttpClient: OkHttpClient = defaultOkHttpClient(),
    private val endpointOverride: String? = null,
    private val proactiveRotateMs: Long = DEFAULT_PROACTIVE_ROTATE_MS
) {
    sealed interface ClientEvent {
        data object Connecting : ClientEvent
        data object Ready : ClientEvent
        data class Reconnecting(val attempt: Int) : ClientEvent
        data class InterimTranscript(val text: String) : ClientEvent
        data class FinalTranscript(val text: String) : ClientEvent
        data object TurnFinished : ClientEvent
        data class Error(val messageBn: String, val recoverable: Boolean) : ClientEvent
        data object Disconnected : ClientEvent
    }

    private val _events = MutableSharedFlow<ClientEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<ClientEvent> = _events.asSharedFlow()

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val audioBuffer = AudioChunkBuffer()
    private val assembler = TranscriptAssembler()

    private var scope: CoroutineScope? = null
    private var activeWebSocket: WebSocket? = null
    private var apiKey: String = ""
    private var language: SpeechLanguage = SpeechLanguage.AUTO
    private var mode: TranscriptionMode = TranscriptionMode.LIVE_VERBATIM
    private var customVocabulary: List<String> = emptyList()

    @Volatile
    private var desiredConnected = false

    @Volatile
    private var setupCompleted = false

    @Volatile
    private var activityActive = false

    @Volatile
    private var latestResumptionHandle: String? = null

    @Volatile
    private var latestResumable = false

    private var reconnectAttempt = 0
    private var reconnectJob: Job? = null
    private var proactiveRotateJob: Job? = null
    private var sessionToken = 0L

    fun startSession(
        coroutineScope: CoroutineScope,
        apiKey: String,
        language: SpeechLanguage,
        mode: TranscriptionMode,
        customVocabulary: List<String>
    ) {
        stopSession(sendActivityEnd = false)

        this.scope = coroutineScope
        this.apiKey = apiKey.trim()
        this.language = language
        this.mode = mode
        this.customVocabulary = customVocabulary
        this.desiredConnected = true
        this.setupCompleted = false
        this.activityActive = mode == TranscriptionMode.SMART
        this.latestResumptionHandle = null
        this.latestResumable = false
        this.reconnectAttempt = 0
        this.audioBuffer.clear()
        this.assembler.reset(mode)

        openSocket(isReconnect = false)
    }

    fun sendPcmChunk(pcm16Le16kHz: ByteArray) {
        if (!desiredConnected) return
        val ws = activeWebSocket
        if (!setupCompleted || ws == null) {
            audioBuffer.enqueue(pcm16Le16kHz)
            return
        }
        val payload = GeminiLiveProtocol.buildAudioChunkMessage(pcm16Le16kHz)
        val sent = ws.send(payload)
        if (!sent) {
            audioBuffer.enqueue(pcm16Le16kHz)
        }
    }

    fun finishSmartUtterance() {
        if (mode != TranscriptionMode.SMART) return
        activityActive = false
        val ws = activeWebSocket
        if (setupCompleted && ws != null) {
            ws.send(GeminiLiveProtocol.buildActivityEndMessage())
        }
    }

    fun stopSession(sendActivityEnd: Boolean = true) {
        if (sendActivityEnd && mode == TranscriptionMode.SMART && activityActive) {
            activeWebSocket?.takeIf { setupCompleted }?.send(GeminiLiveProtocol.buildActivityEndMessage())
        }
        desiredConnected = false
        setupCompleted = false
        activityActive = false
        _isReady.value = false
        reconnectJob?.cancel()
        reconnectJob = null
        proactiveRotateJob?.cancel()
        proactiveRotateJob = null
        audioBuffer.clear()
        sessionToken++

        val ws = activeWebSocket
        activeWebSocket = null
        ws?.close(1000, "User stopped listening")
        _events.tryEmit(ClientEvent.Disconnected)
    }

    private fun openSocket(isReconnect: Boolean) {
        if (!desiredConnected) return
        val currentToken = ++sessionToken
        setupCompleted = false
        _isReady.value = false

        if (isReconnect) {
            _events.tryEmit(ClientEvent.Reconnecting(reconnectAttempt))
        } else {
            _events.tryEmit(ClientEvent.Connecting)
        }

        val url = endpointOverride ?: GeminiLiveProtocol.buildEndpointUrl(apiKey)
        val request = Request.Builder().url(url).build()

        val ws = okHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (currentToken != sessionToken || !desiredConnected) {
                        webSocket.close(1000, "Stale session")
                        return
                    }
                    val handleToUse = if (latestResumable) latestResumptionHandle else null
                    val setupJson = GeminiLiveProtocol.buildSetupMessage(
                        language = language,
                        mode = mode,
                        customVocabulary = customVocabulary,
                        resumptionHandle = handleToUse
                    )
                    webSocket.send(setupJson)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (currentToken != sessionToken) return
                    handleServerPayload(webSocket, text)
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    if (currentToken != sessionToken) return
                    handleServerPayload(webSocket, bytes.utf8())
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    if (currentToken != sessionToken) return
                    webSocket.close(code, reason)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (currentToken != sessionToken) return
                    handleDisconnect(code = code, reason = reason, isFailure = false)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (currentToken != sessionToken) return
                    val httpCode = response?.code
                    if (httpCode == 401 || httpCode == 403) {
                        desiredConnected = false
                        _isReady.value = false
                        _events.tryEmit(
                            ClientEvent.Error(
                                messageBn = "API কী সঠিক নয় বা অনুমতি নেই (HTTP $httpCode)",
                                recoverable = false
                            )
                        )
                        return
                    }
                    handleDisconnect(
                        code = httpCode ?: -1,
                        reason = t.message ?: "নেটওয়ার্ক সংযোগ বিচ্ছিন্ন",
                        isFailure = true
                    )
                }
            }
        )
        activeWebSocket = ws
    }

    private fun handleServerPayload(webSocket: WebSocket, rawJson: String) {
        when (val event = GeminiLiveProtocol.parseServerMessage(rawJson)) {
            is GeminiLiveProtocol.ServerEvent.Composite -> {
                event.events.forEach { dispatchServerEvent(webSocket, it) }
            }
            else -> dispatchServerEvent(webSocket, event)
        }
    }

    private fun dispatchServerEvent(webSocket: WebSocket, event: GeminiLiveProtocol.ServerEvent) {
        when (event) {
            GeminiLiveProtocol.ServerEvent.SetupComplete -> {
                val wasReconnect = reconnectAttempt > 0 || latestResumptionHandle != null
                setupCompleted = true
                reconnectAttempt = 0
                _isReady.value = true
                if (wasReconnect) {
                    assembler.onSessionResumed()
                }
                if (mode == TranscriptionMode.SMART && activityActive) {
                    webSocket.send(GeminiLiveProtocol.buildActivityStartMessage())
                }
                flushBufferedAudio(webSocket)
                scheduleProactiveRotation()
                _events.tryEmit(ClientEvent.Ready)
            }

            is GeminiLiveProtocol.ServerEvent.SessionResumptionUpdate -> {
                if (!event.newHandle.isNullOrBlank()) {
                    latestResumptionHandle = event.newHandle
                    latestResumable = event.resumable
                }
            }

            is GeminiLiveProtocol.ServerEvent.GoAway -> {
                val leadMs = ((event.timeLeftMs ?: 10_000L) - 2_500L).coerceIn(250L, 20_000L)
                scheduleReconnectAfter(delayMs = leadMs, closeCurrent = true)
            }

            is GeminiLiveProtocol.ServerEvent.ServerContent -> {
                if (!event.interimText.isNullOrBlank()) {
                    val res = assembler.onInterim(event.interimText)
                    _events.tryEmit(ClientEvent.InterimTranscript(res.interimPreview))
                }
                if (!event.finalText.isNullOrBlank()) {
                    val res = assembler.onFinal(event.finalText)
                    res.finalToCommit?.let { finalStr ->
                        _events.tryEmit(ClientEvent.FinalTranscript(finalStr))
                    }
                }
                if (event.turnComplete) {
                    _events.tryEmit(ClientEvent.TurnFinished)
                }
            }

            is GeminiLiveProtocol.ServerEvent.Error -> {
                val isAuthError = event.code == 401 || event.code == 403 ||
                    event.message.contains("API key", ignoreCase = true)
                if (isAuthError) {
                    desiredConnected = false
                    _events.tryEmit(
                        ClientEvent.Error(
                            messageBn = "API কী যাচাই করা যায়নি: ${event.message}",
                            recoverable = false
                        )
                    )
                    stopSession(sendActivityEnd = false)
                } else {
                    _events.tryEmit(
                        ClientEvent.Error(
                            messageBn = "সার্ভার ত্রুটি: ${event.message}",
                            recoverable = true
                        )
                    )
                }
            }

            is GeminiLiveProtocol.ServerEvent.Composite -> {
                event.events.forEach { dispatchServerEvent(webSocket, it) }
            }

            is GeminiLiveProtocol.ServerEvent.Unknown -> Unit
        }
    }

    private fun flushBufferedAudio(webSocket: WebSocket) {
        val buffered = audioBuffer.drainAll()
        for (chunk in buffered) {
            if (!setupCompleted || !desiredConnected) {
                audioBuffer.enqueue(chunk)
                break
            }
            val ok = webSocket.send(GeminiLiveProtocol.buildAudioChunkMessage(chunk))
            if (!ok) {
                audioBuffer.enqueue(chunk)
                break
            }
        }
    }

    private fun scheduleProactiveRotation() {
        proactiveRotateJob?.cancel()
        val s = scope ?: return
        proactiveRotateJob = s.launch(Dispatchers.IO) {
            delay(proactiveRotateMs)
            if (desiredConnected) {
                scheduleReconnectAfter(delayMs = 0L, closeCurrent = true)
            }
        }
    }

    private fun handleDisconnect(code: Int, reason: String, isFailure: Boolean) {
        setupCompleted = false
        _isReady.value = false
        proactiveRotateJob?.cancel()
        if (!desiredConnected) return

        // Policy/auth close codes should not infinite-loop.
        if (code == 1008 || code == 4001 || code == 4003) {
            desiredConnected = false
            _events.tryEmit(
                ClientEvent.Error(
                    messageBn = "সংযোগ প্রত্যাখ্যাত হয়েছে ($code): $reason",
                    recoverable = false
                )
            )
            return
        }

        val baseDelay = if (!isFailure && code == 1000) 200L else computeBackoffMs(reconnectAttempt)
        reconnectAttempt++
        scheduleReconnectAfter(delayMs = baseDelay, closeCurrent = false)
    }

    private fun scheduleReconnectAfter(delayMs: Long, closeCurrent: Boolean) {
        if (!desiredConnected) return
        reconnectJob?.cancel()
        val s = scope ?: return
        reconnectJob = s.launch(Dispatchers.IO) {
            if (delayMs > 0) delay(delayMs)
            if (!desiredConnected) return@launch
            if (closeCurrent) {
                setupCompleted = false
                _isReady.value = false
                val old = activeWebSocket
                activeWebSocket = null
                sessionToken++
                old?.close(1000, "Session rotation")
            }
            openSocket(isReconnect = true)
        }
    }

    companion object {
        // Rotate before Gemini Live's 10-minute WebSocket ceiling.
        const val DEFAULT_PROACTIVE_ROTATE_MS = 9L * 60L * 1000L + 15_000L

        fun computeBackoffMs(attempt: Int): Long {
            val exp = 500L shl min(attempt, 5)
            val capped = min(exp, 15_000L)
            val jitter = Random.nextLong(0L, 250L)
            return capped + jitter
        }

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }
}
