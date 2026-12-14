package com.voiceglass.app.core.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioChunkBufferTest {

    @Test
    fun boundedRingBuffer_dropsOldestWhenFullAndDrainsInOrder() {
        val buffer = AudioChunkBuffer(maxChunks = 3)
        buffer.enqueue(byteArrayOf(1))
        buffer.enqueue(byteArrayOf(2))
        buffer.enqueue(byteArrayOf(3))
        buffer.enqueue(byteArrayOf(4))

        assertEquals(3, buffer.size())
        val drained = buffer.drainAll()
        assertEquals(3, drained.size)
        assertArrayEquals(byteArrayOf(2), drained[0])
        assertArrayEquals(byteArrayOf(3), drained[1])
        assertArrayEquals(byteArrayOf(4), drained[2])
        assertEquals(0, buffer.size())
    }
}
