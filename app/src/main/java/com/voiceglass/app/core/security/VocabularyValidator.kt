package com.voiceglass.app.core.security

object VocabularyValidator {
    const val MAX_TERMS = 1000
    const val MAX_TERM_LENGTH = 80

    data class ParseResult(
        val terms: List<String>,
        val truncatedCount: Int
    )

    fun parseBulkInput(raw: String, existing: List<String> = emptyList()): ParseResult {
        val tokens = raw
            .split(',', '\n', '\r', ';')
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { if (it.length > MAX_TERM_LENGTH) it.take(MAX_TERM_LENGTH) else it }
            .toList()

        return mergeTerms(existing = existing, additions = tokens)
    }

    fun mergeTerms(existing: List<String>, additions: List<String>): ParseResult {
        val seen = LinkedHashMap<String, String>()
        for (item in existing) {
            val cleaned = item.trim()
            if (cleaned.isNotEmpty()) {
                seen.putIfAbsent(cleaned.lowercase(), cleaned)
            }
        }
        var dropped = 0
        for (item in additions) {
            val cleaned = item.trim()
            if (cleaned.isEmpty()) continue
            val normalized = cleaned.lowercase()
            if (seen.containsKey(normalized)) continue
            if (seen.size >= MAX_TERMS) {
                dropped++
            } else {
                seen[normalized] = cleaned
            }
        }
        return ParseResult(terms = seen.values.toList(), truncatedCount = dropped)
    }

    fun sanitize(terms: List<String>): List<String> =
        mergeTerms(existing = emptyList(), additions = terms).terms
}
