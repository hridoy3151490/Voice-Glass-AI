package com.voiceglass.app.core.audio

/**
 * Thread-safe bounded ring buffer for 100 ms PCM audio chunks while waiting for
 * setupComplete or reconnecting across Gemini Live API 10-minute session resets.
 */
class AudioChunkBuffer(
    private val maxChunks: Int = DEFAULT_MAX_CHUNKS
) {
    private val queue = ArrayDeque<ByteArray>()

    @Synchronized
    fun enqueue(chunk: ByteArray) {
        if (chunk.isEmpty()) return
        if (queue.size >= maxChunks) {
            queue.removeFirst()
        }
        queue.addLast(chunk.copyOf())
    }

    @Synchronized
    fun drainAll(): List<ByteArray> {
        if (queue.isEmpty()) return emptyList()
        val drained = ArrayList<ByteArray>(queue.size)
        while (queue.isNotEmpty()) {
            drained.add(queue.removeFirst())
        }
        return drained
    }

    @Synchronized
    fun clear() {
        queue.clear()
    }

    @Synchronized
    fun size(): Int = queue.size

    companion object {
        // 300 * 100 ms = 30 seconds max buffered audio in memory.
        const val DEFAULT_MAX_CHUNKS = 300
    }
}
