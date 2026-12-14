package com.voiceglass.app.core.speech

import com.voiceglass.app.core.model.SpeechLanguage
import com.voiceglass.app.core.model.TranscriptionMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class GeminiLiveClientTest {

    private lateinit var server: MockWebServer
    private lateinit var httpClient: OkHttpClient

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        httpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
    }

    @After
    fun tearDown() {
        httpClient.dispatcher.executorService.shutdownNow()
        httpClient.connectionPool.evictAll()
        runCatching { server.shutdown() }
    }

    @Test
    fun buffersAudioUntilSetupComplete_andReconnectsWithHandleOnGoAway() = runBlocking {
        val firstMessages = CopyOnWriteArrayList<String>()
        val secondMessages = CopyOnWriteArrayList<String>()
        val secondConnectedLatch = CountDownLatch(1)
        val secondAudioLatch = CountDownLatch(1)

        server.enqueue(
            MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    firstMessages.add(text)
                    if (text.contains("\"setup\"")) {
                        webSocket.send("""{"setupComplete":{}}""")
                        webSocket.send("""{"sessionResumptionUpdate":{"newHandle":"handle_v1","resumable":true}}""")
                        webSocket.send("""{"serverContent":{"interimInputTranscription":{"text":"হ্যালো"}}}""")
                        webSocket.send("""{"serverContent":{"inputTranscription":{"text":"হ্যালো VoiceGlass"},"turnComplete":true}}""")
                        webSocket.send("""{"goAway":{"timeLeft":"0.5s"}}""")
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }
            })
        )

        server.enqueue(
            MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    secondMessages.add(text)
                    if (text.contains("\"setup\"")) {
                        secondConnectedLatch.countDown()
                        webSocket.send("""{"setupComplete":{}}""")
                        webSocket.send("""{"serverContent":{"inputTranscription":{"text":"পুনঃসংযোগ সফল"},"turnComplete":true}}""")
                    } else if (text.contains("\"realtimeInput\"")) {
                        secondAudioLatch.countDown()
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }
            })
        )

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val client = GeminiLiveClient(
            okHttpClient = httpClient,
            endpointOverride = server.url("/ws").toString()
        )
        val collected = CopyOnWriteArrayList<GeminiLiveClient.ClientEvent>()
        val collectJob = scope.launch {
            client.events.collect { collected.add(it) }
        }

        val pcmChunk = ByteArray(3200) { 1 }
        client.startSession(
            coroutineScope = scope,
            apiKey = "test-key",
            language = SpeechLanguage.BENGALI_BD,
            mode = TranscriptionMode.LIVE_VERBATIM,
            customVocabulary = listOf("VoiceGlass")
        )
        client.sendPcmChunk(pcmChunk)

        assertTrue(secondConnectedLatch.await(8, TimeUnit.SECONDS))
        client.sendPcmChunk(pcmChunk)
        assertTrue(secondAudioLatch.await(5, TimeUnit.SECONDS))

        withTimeout(3000L) {
            while (collected.none { it is GeminiLiveClient.ClientEvent.FinalTranscript && it.text == "পুনঃসংযোগ সফল" }) {
                kotlinx.coroutines.delay(50)
            }
        }

        assertTrue(firstMessages.first().contains("\"setup\""))
        assertTrue(firstMessages.any { it.contains("audio/pcm;rate=16000") })
        assertTrue(secondMessages.first().contains("\"handle\":\"handle_v1\""))
        assertTrue(collected.any { it is GeminiLiveClient.ClientEvent.InterimTranscript && it.text == "হ্যালো" })
        assertTrue(collected.any { it is GeminiLiveClient.ClientEvent.FinalTranscript && it.text == "হ্যালো VoiceGlass" })

        client.stopSession()
        collectJob.cancel()
        scope.cancel()
    }

    @Test
    fun smartMode_sendsActivityStartAndActivityEndAroundAudio() = runBlocking {
        val messages = CopyOnWriteArrayList<String>()
        val activityEndLatch = CountDownLatch(1)

        server.enqueue(
            MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    messages.add(text)
                    when {
                        text.contains("\"setup\"") -> webSocket.send("""{"setupComplete":{}}""")
                        text.contains("\"activityEnd\"") -> {
                            webSocket.send("""{"serverContent":{"inputTranscription":{"text":"পরিষ্কার টেক্সট।"},"turnComplete":true}}""")
                            activityEndLatch.countDown()
                        }
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }
            })
        )

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val client = GeminiLiveClient(
            okHttpClient = httpClient,
            endpointOverride = server.url("/ws").toString()
        )
        val finals = CopyOnWriteArrayList<String>()
        val collectJob = scope.launch {
            client.events.collect {
                if (it is GeminiLiveClient.ClientEvent.FinalTranscript) finals.add(it.text)
            }
        }

        client.startSession(
            coroutineScope = scope,
            apiKey = "test-key",
            language = SpeechLanguage.AUTO,
            mode = TranscriptionMode.SMART,
            customVocabulary = emptyList()
        )

        withTimeout(3000L) {
            while (!client.isReady.value) {
                kotlinx.coroutines.delay(25)
            }
        }
        client.sendPcmChunk(ByteArray(3200) { 2 })
        client.finishSmartUtterance()

        assertTrue(activityEndLatch.await(5, TimeUnit.SECONDS))
        withTimeout(3000L) {
            while (finals.isEmpty()) kotlinx.coroutines.delay(25)
        }

        val startIdx = messages.indexOfFirst { it.contains("\"activityStart\"") }
        val audioIdx = messages.indexOfFirst { it.contains("audio/pcm;rate=16000") }
        val endIdx = messages.indexOfFirst { it.contains("\"activityEnd\"") }
        assertTrue(startIdx in 1 until audioIdx)
        assertTrue(audioIdx < endIdx)
        assertTrue(finals.contains("পরিষ্কার টেক্সট।"))

        client.stopSession()
        collectJob.cancel()
        scope.cancel()
    }
}
