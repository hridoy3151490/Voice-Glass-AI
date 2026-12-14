package com.voiceglass.app.core.insertion

import org.junit.Assert.assertEquals
import org.junit.Test

class TextMergeStrategyTest {

    @Test
    fun mergeAtCursor_replacesSelectionWithSmartSpacing_andHandlesMixedScript() {
        val result = TextMergeStrategy.mergeAtCursor(
            existingText = "আমি লিখছি এখন।",
            isShowingHint = false,
            selectionStart = 10,
            selectionEnd = 10,
            incomingText = "VoiceGlass দিয়ে"
        )
        assertEquals("আমি লিখছি VoiceGlass দিয়ে এখন।", result.mergedText)
        assertEquals(10 + "VoiceGlass দিয়ে".length, result.newCursorPosition)
    }

    @Test
    fun mergeAtCursor_ignoresHintTextWhenFieldShowsPlaceholder() {
        val result = TextMergeStrategy.mergeAtCursor(
            existingText = "Type a message",
            isShowingHint = true,
            selectionStart = 0,
            selectionEnd = 0,
            incomingText = "হ্যালো বন্ধু"
        )
        assertEquals("হ্যালো বন্ধু", result.mergedText)
        assertEquals("হ্যালো বন্ধু".length, result.newCursorPosition)
    }

    @Test
    fun mergeAtCursor_replacesSelectedRangeWithoutExtraSpaceOnPunctuation() {
        val result = TextMergeStrategy.mergeAtCursor(
            existingText = "Hello world",
            isShowingHint = false,
            selectionStart = 5,
            selectionEnd = 11,
            incomingText = "!"
        )
        assertEquals("Hello!", result.mergedText)
        assertEquals(6, result.newCursorPosition)
    }
}
