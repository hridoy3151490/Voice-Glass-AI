package com.voiceglass.app.core.speech

import com.voiceglass.app.core.model.SpeechLanguage
import com.voiceglass.app.core.model.TranscriptionMode
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiLiveProtocolTest {

    @Test
    fun buildSetupMessage_verbatimBnBd_matchesOfficialSchema() {
        val raw = GeminiLiveProtocol.buildSetupMessage(
            language = SpeechLanguage.BENGALI_BD,
            mode = TranscriptionMode.LIVE_VERBATIM,
            customVocabulary = listOf("VoiceGlass", "Gboard", "রফিক"),
            resumptionHandle = null
        )
        val root = GeminiLiveProtocol.json.parseToJsonElement(raw).jsonObject
        val setup = root["setup"]!!.jsonObject
        assertEquals("models/gemini-transcribe-live-1", setup["model"]!!.jsonPrimitive.content)

        val modalities = setup["generationConfig"]!!.jsonObject["responseModalities"]!!.jsonArray
        assertEquals(listOf("TEXT"), modalities.map { it.jsonPrimitive.content })

        val transcription = setup["inputAudioTranscription"]!!.jsonObject
        assertEquals("VERBATIM", transcription["mode"]!!.jsonPrimitive.content)
        assertEquals(
            listOf("bn-BD"),
            transcription["languageCodes"]!!.jsonArray.map { it.jsonPrimitive.content }
        )
        assertEquals(
            listOf("VoiceGlass", "Gboard", "রফিক"),
            transcription["customVocabulary"]!!.jsonArray.map { it.jsonPrimitive.content }
        )

        val vad = setup["realtimeInputConfig"]!!.jsonObject["automaticActivityDetection"]!!.jsonObject
        assertFalse(vad["disabled"]!!.jsonPrimitive.boolean)
        assertNotNull(vad["silenceDurationMs"])
    }

    @Test
    fun buildSetupMessage_smartAutoWithResumption_disablesAutoVadAndSetsHandle() {
        val raw = GeminiLiveProtocol.buildSetupMessage(
            language = SpeechLanguage.AUTO,
            mode = TranscriptionMode.SMART,
            customVocabulary = emptyList(),
            resumptionHandle = "ses_handle_123"
        )
        val setup = GeminiLiveProtocol.json.parseToJsonElement(raw).jsonObject["setup"]!!.jsonObject
        val transcription = setup["inputAudioTranscription"]!!.jsonObject
        assertEquals("SMART", transcription["mode"]!!.jsonPrimitive.content)
        assertTrue(transcription["languageCodes"]!!.jsonArray.isEmpty())
        assertNull(transcription["customVocabulary"])

        val vad = setup["realtimeInputConfig"]!!.jsonObject["automaticActivityDetection"]!!.jsonObject
        assertTrue(vad["disabled"]!!.jsonPrimitive.boolean)

        val resumption = setup["sessionResumption"]!!.jsonObject
        assertEquals("ses_handle_123", resumption["handle"]!!.jsonPrimitive.content)
    }

    @Test
    fun parseServerMessage_handlesSetupInterimFinalGoAwayAndResumption() {
        assertTrue(
            GeminiLiveProtocol.parseServerMessage("""{"setupComplete":{}}""")
                is GeminiLiveProtocol.ServerEvent.SetupComplete
        )

        val contentEvent = GeminiLiveProtocol.parseServerMessage(
            """{"serverContent":{"interimInputTranscription":{"text":"আমি আজকে"},"turnComplete":false}}"""
        ) as GeminiLiveProtocol.ServerEvent.ServerContent
        assertEquals("আমি আজকে", contentEvent.interimText)
        assertNull(contentEvent.finalText)

        val finalEvent = GeminiLiveProtocol.parseServerMessage(
            """{"serverContent":{"inputTranscription":{"text":"আমি আজকে office-এ যাচ্ছি।"},"turnComplete":true}}"""
        ) as GeminiLiveProtocol.ServerEvent.ServerContent
        assertEquals("আমি আজকে office-এ যাচ্ছি।", finalEvent.finalText)
        assertTrue(finalEvent.turnComplete)

        val goAway = GeminiLiveProtocol.parseServerMessage(
            """{"goAway":{"timeLeft":"12.5s"}}"""
        ) as GeminiLiveProtocol.ServerEvent.GoAway
        assertEquals(12_500L, goAway.timeLeftMs)

        val resumption = GeminiLiveProtocol.parseServerMessage(
            """{"sessionResumptionUpdate":{"newHandle":"ses_abc","resumable":true}}"""
        ) as GeminiLiveProtocol.ServerEvent.SessionResumptionUpdate
        assertEquals("ses_abc", resumption.newHandle)
        assertTrue(resumption.resumable)
    }

    @Test
    fun redactedEndpoint_neverExposesApiKey() {
        val redacted = GeminiLiveProtocol.redactedEndpointForLogs()
        assertTrue(redacted.endsWith("?key=***"))
    }
}
