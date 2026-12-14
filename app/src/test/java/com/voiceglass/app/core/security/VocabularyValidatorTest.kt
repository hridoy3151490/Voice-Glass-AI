package com.voiceglass.app.core.security

import org.junit.Assert.assertEquals
import org.junit.Test

class VocabularyValidatorTest {

    @Test
    fun parseBulkInput_deduplicatesAndCapsAt1000Terms() {
        val existing = (1..995).map { "Term$it" }
        val raw = "term1, Term996\nTerm997; Term998, Term999, Term1000, Overflow1, Overflow2"
        val res = VocabularyValidator.parseBulkInput(raw, existing)

        assertEquals(1000, res.terms.size)
        assertEquals(2, res.truncatedCount)
        assertEquals("Term1000", res.terms.last())
    }
}
