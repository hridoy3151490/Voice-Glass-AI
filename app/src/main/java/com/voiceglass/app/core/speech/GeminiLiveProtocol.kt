package com.voiceglass.app.core.speech

import com.voiceglass.app.core.model.SpeechLanguage
import com.voiceglass.app.core.model.TranscriptionMode
import com.voiceglass.app.core.security.VocabularyValidator
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.Base64

object GeminiLiveProtocol {
    const val MODEL_NAME = "gemini-transcribe-live-1"
    const val MODEL_RESOURCE = "models/$MODEL_NAME"
    private const val BASE_WS_ENDPOINT =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    @OptIn(ExperimentalSerializationApi::class)
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun buildEndpointUrl(apiKey: String): String = "$BASE_WS_ENDPOINT?key=${apiKey.trim()}"

    fun redactedEndpointForLogs(): String = "$BASE_WS_ENDPOINT?key=***"

    fun buildSetupMessage(
        language: SpeechLanguage,
        mode: TranscriptionMode,
        customVocabulary: List<String>,
        resumptionHandle: String? = null
    ): String {
        val vocab = VocabularyValidator.sanitize(customVocabulary)
        val isSmart = mode == TranscriptionMode.SMART
        val payload = SetupEnvelope(
            setup = BidiGenerateContentSetup(
                model = MODEL_RESOURCE,
                generationConfig = GenerationConfig(
                    responseModalities = listOf("TEXT")
                ),
                inputAudioTranscription = InputAudioTranscriptionConfig(
                    mode = mode.wireValue,
                    languageCodes = language.bcp47Codes,
                    customVocabulary = vocab.takeIf { it.isNotEmpty() }
                ),
                realtimeInputConfig = RealtimeInputConfig(
                    automaticActivityDetection = if (isSmart) {
                        AutomaticActivityDetection(disabled = true)
                    } else {
                        AutomaticActivityDetection(
                            disabled = false,
                            prefixPaddingMs = 400,
                            silenceDurationMs = 1200
                        )
                    }
                ),
                sessionResumption = SessionResumptionConfig(
                    handle = resumptionHandle?.takeIf { it.isNotBlank() }
                )
            )
        )
        return json.encodeToString(payload)
    }

    fun buildAudioChunkMessage(pcm16Le16kHz: ByteArray): String {
        val encoded = Base64.getEncoder().encodeToString(pcm16Le16kHz)
        val payload = RealtimeInputEnvelope(
            realtimeInput = RealtimeInputPayload(
                audio = AudioBlob(
                    mimeType = "audio/pcm;rate=16000",
                    data = encoded
                )
            )
        )
        return json.encodeToString(payload)
    }

    fun buildActivityStartMessage(): String =
        json.encodeToString(
            RealtimeInputEnvelope(
                realtimeInput = RealtimeInputPayload(activityStart = EmptyMarker())
            )
        )

    fun buildActivityEndMessage(): String =
        json.encodeToString(
            RealtimeInputEnvelope(
                realtimeInput = RealtimeInputPayload(activityEnd = EmptyMarker())
            )
        )

    fun parseServerMessage(rawJson: String): ServerEvent {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return ServerEvent.Unknown(rawJson)

        val events = mutableListOf<ServerEvent>()

        if (root.containsKey("setupComplete")) {
            events += ServerEvent.SetupComplete
        }

        root["error"]?.let { errElem ->
            val msg = (errElem as? JsonObject)?.get("message")?.jsonPrimitive?.contentOrNull
                ?: errElem.toString()
            val code = (errElem as? JsonObject)?.get("code")?.jsonPrimitive?.longOrNull?.toInt()
            events += ServerEvent.Error(code = code, message = msg)
        }

        root["sessionResumptionUpdate"]?.let { upd ->
            val obj = upd as? JsonObject
            if (obj != null) {
                val newHandle = obj["newHandle"]?.jsonPrimitive?.contentOrNull
                val resumable = obj["resumable"]?.jsonPrimitive?.booleanOrNull ?: false
                events += ServerEvent.SessionResumptionUpdate(
                    newHandle = newHandle,
                    resumable = resumable
                )
            }
        }

        root["goAway"]?.let { goAwayElem ->
            val obj = goAwayElem as? JsonObject
            val timeLeftStr = obj?.get("timeLeft")?.jsonPrimitive?.contentOrNull
            events += ServerEvent.GoAway(timeLeftMs = parseDurationMs(timeLeftStr))
        }

        root["serverContent"]?.let { contentElem ->
            val obj = contentElem as? JsonObject
            if (obj != null) {
                val interim = obj["interimInputTranscription"]
                    ?.let { it as? JsonObject }
                    ?.get("text")
                    ?.jsonPrimitive
                    ?.contentOrNull
                val finalText = obj["inputTranscription"]
                    ?.let { it as? JsonObject }
                    ?.get("text")
                    ?.jsonPrimitive
                    ?.contentOrNull
                val turnComplete = obj["turnComplete"]?.jsonPrimitive?.booleanOrNull ?: false
                val interrupted = obj["interrupted"]?.jsonPrimitive?.booleanOrNull ?: false

                events += ServerEvent.ServerContent(
                    interimText = interim,
                    finalText = finalText,
                    turnComplete = turnComplete,
                    interrupted = interrupted
                )
            }
        }

        return when (events.size) {
            0 -> ServerEvent.Unknown(rawJson)
            1 -> events[0]
            else -> ServerEvent.Composite(events)
        }
    }

    fun parseDurationMs(duration: String?): Long? {
        if (duration.isNullOrBlank()) return null
        val trimmed = duration.trim()
        if (!trimmed.endsWith("s")) return null
        val seconds = trimmed.dropLast(1).toDoubleOrNull() ?: return null
        return (seconds * 1000.0).toLong().coerceAtLeast(0L)
    }

    @Serializable
    private data class SetupEnvelope(
        val setup: BidiGenerateContentSetup
    )

    @Serializable
    private data class BidiGenerateContentSetup(
        val model: String,
        val generationConfig: GenerationConfig,
        val inputAudioTranscription: InputAudioTranscriptionConfig,
        val realtimeInputConfig: RealtimeInputConfig,
        val sessionResumption: SessionResumptionConfig
    )

    @Serializable
    private data class GenerationConfig(
        val responseModalities: List<String>
    )

    @Serializable
    private data class InputAudioTranscriptionConfig(
        val mode: String,
        val languageCodes: List<String>,
        val customVocabulary: List<String>? = null
    )

    @Serializable
    private data class RealtimeInputConfig(
        val automaticActivityDetection: AutomaticActivityDetection
    )

    @Serializable
    private data class AutomaticActivityDetection(
        val disabled: Boolean,
        val prefixPaddingMs: Int? = null,
        val silenceDurationMs: Int? = null
    )

    @Serializable
    private data class SessionResumptionConfig(
        val handle: String? = null
    )

    @Serializable
    private data class RealtimeInputEnvelope(
        val realtimeInput: RealtimeInputPayload
    )

    @Serializable
    private data class RealtimeInputPayload(
        val audio: AudioBlob? = null,
        val activityStart: EmptyMarker? = null,
        val activityEnd: EmptyMarker? = null
    )

    @Serializable
    private data class AudioBlob(
        val mimeType: String,
        val data: String
    )

    @Serializable
    private class EmptyMarker

    sealed interface ServerEvent {
        data object SetupComplete : ServerEvent
        data class ServerContent(
            val interimText: String?,
            val finalText: String?,
            val turnComplete: Boolean,
            val interrupted: Boolean
        ) : ServerEvent

        data class SessionResumptionUpdate(
            val newHandle: String?,
            val resumable: Boolean
        ) : ServerEvent

        data class GoAway(val timeLeftMs: Long?) : ServerEvent
        data class Error(val code: Int?, val message: String) : ServerEvent
        data class Composite(val events: List<ServerEvent>) : ServerEvent
        data class Unknown(val raw: String) : ServerEvent
    }
}
