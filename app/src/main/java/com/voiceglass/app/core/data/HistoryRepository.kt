package com.voiceglass.app.core.data

import android.content.Context
import com.voiceglass.app.core.model.HistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Local-only dictation history stored inside private app storage.
 * Disabled by default; records nothing unless the user explicitly opts in.
 */
class HistoryRepository(context: Context) {
    private val file = File(context.applicationContext.filesDir, "voiceglass_history.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val _entries = MutableStateFlow(loadSync())
    val entries: Flow<List<HistoryEntry>> = _entries.asStateFlow()

    suspend fun addEntry(text: String, languageId: String, modeWire: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        mutex.withLock {
            val updated = listOf(
                HistoryEntry(
                    id = UUID.randomUUID().toString(),
                    text = cleaned,
                    languageId = languageId,
                    modeWire = modeWire,
                    timestampMs = System.currentTimeMillis()
                )
            ) + _entries.value
            val capped = updated.take(MAX_ENTRIES)
            _entries.value = capped
            saveSync(capped)
        }
    }

    suspend fun deleteAll() {
        mutex.withLock {
            _entries.value = emptyList()
            if (file.exists()) {
                file.delete()
            }
        }
    }

    private fun loadSync(): List<HistoryEntry> {
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<HistoryEntry>>(file.readText())
        }.getOrDefault(emptyList())
    }

    private fun saveSync(items: List<HistoryEntry>) {
        runCatching {
            file.writeText(json.encodeToString(items))
        }
    }

    companion object {
        private const val MAX_ENTRIES = 200
    }
}
