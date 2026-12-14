package com.voiceglass.app.core.insertion

object TextMergeStrategy {

    data class MergeResult(
        val mergedText: String,
        val newCursorPosition: Int,
        val insertedTextFormatted: String
    )

    private val NO_LEADING_SPACE_PUNCTUATION = setOf('.', ',', '!', '?', ';', ':', ')', ']', '}', '।', '॥')

    fun formatInsertionPrefix(beforeChar: Char?, incoming: String): String {
        val trimmed = incoming.trim()
        if (trimmed.isEmpty()) return ""
        if (beforeChar == null || beforeChar.isWhitespace() || beforeChar in setOf('(', '[', '{', '"', '\'')) {
            return trimmed
        }
        val firstChar = trimmed.first()
        return if (firstChar in NO_LEADING_SPACE_PUNCTUATION) {
            trimmed
        } else {
            " $trimmed"
        }
    }

    fun mergeAtCursor(
        existingText: String,
        isShowingHint: Boolean,
        selectionStart: Int,
        selectionEnd: Int,
        incomingText: String
    ): MergeResult {
        val base = if (isShowingHint) "" else existingText
        val cleanIncoming = incomingText.trim()
        if (cleanIncoming.isEmpty()) {
            val clampedEnd = selectionEnd.coerceIn(0, base.length)
            return MergeResult(base, clampedEnd, "")
        }

        val start = if (selectionStart < 0 || selectionEnd < 0) {
            base.length
        } else {
            minOf(selectionStart, selectionEnd).coerceIn(0, base.length)
        }
        val end = if (selectionStart < 0 || selectionEnd < 0) {
            base.length
        } else {
            maxOf(selectionStart, selectionEnd).coerceIn(0, base.length)
        }

        val prefix = base.substring(0, start)
        val suffix = base.substring(end)
        val charBefore = prefix.lastOrNull()
        val formattedInsert = formatInsertionPrefix(charBefore, cleanIncoming)

        val needTrailingSpace = suffix.isNotEmpty() &&
            !suffix.first().isWhitespace() &&
            suffix.first() !in NO_LEADING_SPACE_PUNCTUATION &&
            !formattedInsert.endsWith(" ")

        val insertWithSuffixSpacing = if (needTrailingSpace) "$formattedInsert " else formattedInsert
        val merged = prefix + insertWithSuffixSpacing + suffix
        val cursorPos = (prefix.length + formattedInsert.length).coerceIn(0, merged.length)

        return MergeResult(
            mergedText = merged,
            newCursorPosition = cursorPos,
            insertedTextFormatted = formattedInsert
        )
    }
}
