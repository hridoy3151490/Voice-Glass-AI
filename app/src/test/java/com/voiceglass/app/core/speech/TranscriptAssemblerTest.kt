package com.voiceglass.app.core.speech

import com.voiceglass.app.core.model.TranscriptionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TranscriptAssemblerTest {

    @Test
    fun interimUpdates_replacePreviewAndNeverCommit() {
        val assembler = TranscriptAssembler(TranscriptionMode.LIVE_VERBATIM)
        val r1 = assembler.onInterim("আমি")
        assertEquals("আমি", r1.interimPreview)
        assertNull(r1.finalToCommit)

        val r2 = assembler.onInterim("আমি বাংলায়")
        assertEquals("আমি বাংলায়", r2.interimPreview)
        assertNull(r2.finalToCommit)

        val rFinal = assembler.onFinal("আমি বাংলায় কথা বলছি।")
        assertEquals("", rFinal.interimPreview)
        assertEquals("আমি বাংলায় কথা বলছি।", rFinal.finalToCommit)
    }

    @Test
    fun verbatimMode_deduplicatesImmediateReplayAcrossReconnect() {
        val assembler = TranscriptAssembler(TranscriptionMode.LIVE_VERBATIM)
        assertEquals("hello world", assembler.onFinal("hello world").finalToCommit)

        assembler.onSessionResumed()
        assertNull(assembler.onFinal("hello world").finalToCommit)

        // Subsequent distinct utterance commits normally.
        assertEquals("next sentence", assembler.onFinal("next sentence").finalToCommit)
    }

    @Test
    fun smartMode_extractsDeltaFromCumulativeUpdates_noDuplication() {
        val assembler = TranscriptAssembler(TranscriptionMode.SMART)
        val first = assembler.onFinal("আজকের মিটিংয়ে আমরা Compose নিয়ে কথা বলব।")
        assertEquals("আজকের মিটিংয়ে আমরা Compose নিয়ে কথা বলব।", first.finalToCommit)

        val second = assembler.onFinal(
            "আজকের মিটিংয়ে আমরা Compose নিয়ে কথা বলব। এবং তারপর WebSocket টেস্ট করব।"
        )
        assertEquals("এবং তারপর WebSocket টেস্ট করব।", second.finalToCommit)

        val duplicate = assembler.onFinal(
            "আজকের মিটিংয়ে আমরা Compose নিয়ে কথা বলব। এবং তারপর WebSocket টেস্ট করব।"
        )
        assertNull(duplicate.finalToCommit)
    }

    @Test
    fun mixedBengaliEnglish_verbatimAndSmart_preservesBilingualTokensWithoutLoss() {
        val verbatim = TranscriptAssembler(TranscriptionMode.LIVE_VERBATIM)
        val seg1 = verbatim.onFinal("আমি আজকে Android Studio-তে Jetpack Compose বিল্ড করছি।")
        val seg2 = verbatim.onFinal("তারপর WhatsApp আর Chrome-এ VoiceGlass টেস্ট করব।")
        assertEquals("আমি আজকে Android Studio-তে Jetpack Compose বিল্ড করছি।", seg1.finalToCommit)
        assertEquals("তারপর WhatsApp আর Chrome-এ VoiceGlass টেস্ট করব।", seg2.finalToCommit)
    }
}
