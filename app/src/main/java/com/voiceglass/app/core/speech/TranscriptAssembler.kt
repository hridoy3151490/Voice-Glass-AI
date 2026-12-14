package com.voiceglass.app.core.speech

import com.voiceglass.app.core.model.TranscriptionMode

/**
 * Coordinates interim preview replacement and single-commit final transcription
 * across VERBATIM and SMART modes, including session-resumption deduplication.
 */
class TranscriptAssembler(
    private var mode: TranscriptionMode = TranscriptionMode.LIVE_VERBATIM
) {
    private var currentInterim: String = ""
    private var cumulativeSmartCommitted: String = ""
    private var lastVerbatimCommitted: String = ""
    private var justResumedSession: Boolean = false

    data class UpdateResult(
        val interimPreview: String,
        val finalToCommit: String?
    )

    @Synchronized
    fun reset(newMode: TranscriptionMode = mode) {
        mode = newMode
        currentInterim = ""
        cumulativeSmartCommitted = ""
        lastVerbatimCommitted = ""
        justResumedSession = false
    }

    @Synchronized
    fun onSessionResumed() {
        justResumedSession = true
    }

    @Synchronized
    fun onInterim(text: String?): UpdateResult {
        val cleaned = text.orEmpty()
        currentInterim = cleaned
        return UpdateResult(interimPreview = currentInterim, finalToCommit = null)
    }

    @Synchronized
    fun onFinal(text: String?): UpdateResult {
        val incoming = text?.trim().orEmpty()
        currentInterim = ""
        if (incoming.isEmpty()) {
            return UpdateResult(interimPreview = "", finalToCommit = null)
        }

        val toCommit: String? = when (mode) {
            TranscriptionMode.LIVE_VERBATIM -> {
                if (justResumedSession && incoming == lastVerbatimCommitted) {
                    justResumedSession = false
                    null
                } else {
                    justResumedSession = false
                    lastVerbatimCommitted = incoming
                    incoming
                }
            }

            TranscriptionMode.SMART -> {
                justResumedSession = false
                if (cumulativeSmartCommitted.isEmpty()) {
                    cumulativeSmartCommitted = incoming
                    incoming
                } else if (incoming == cumulativeSmartCommitted) {
                    null
                } else if (incoming.startsWith(cumulativeSmartCommitted)) {
                    val delta = incoming.removePrefix(cumulativeSmartCommitted).trimStart()
                    cumulativeSmartCommitted = incoming
                    delta.takeIf { it.isNotEmpty() }
                } else {
                    // Server started a new Smart turn or reformatted past boundary.
                    val commonPrefix = commonWordPrefixLength(cumulativeSmartCommitted, incoming)
                    val delta = if (commonPrefix > 0 && commonPrefix == cumulativeSmartCommitted.length) {
                        incoming.substring(commonPrefix).trimStart()
                    } else {
                        incoming
                    }
                    cumulativeSmartCommitted = incoming
                    delta.takeIf { it.isNotEmpty() }
                }
            }
        }

        return UpdateResult(interimPreview = "", finalToCommit = toCommit)
    }

    @Synchronized
    fun currentInterimPreview(): String = currentInterim

    private fun commonWordPrefixLength(a: String, b: String): Int {
        val max = minOf(a.length, b.length)
        var i = 0
        while (i < max && a[i] == b[i]) {
            i++
        }
        return i
    }
}
