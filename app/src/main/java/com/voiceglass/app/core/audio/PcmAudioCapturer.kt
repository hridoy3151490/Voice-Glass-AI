package com.voiceglass.app.core.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Captures 16 kHz mono 16-bit PCM audio in exact 100 ms chunks (3,200 bytes).
 * Audio stays strictly in memory and is never persisted to disk.
 */
class PcmAudioCapturer {
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        onChunk: (pcm16Le: ByteArray, amplitude: Float) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        stop()

        val minBufferBytes = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBufferBytes <= 0) {
            onError(IllegalStateException("অডিও রেকর্ড বাফার তৈরি করা যায়নি ($minBufferBytes)"))
            return
        }

        val bufferSize = maxOf(minBufferBytes, CHUNK_BYTES * 4)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        } catch (t: Throwable) {
            onError(t)
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            onError(IllegalStateException("মাইক্রোফোন চালু করা যায়নি (STATE_UNINITIALIZED)"))
            return
        }

        audioRecord = recorder
        captureJob = scope.launch(Dispatchers.IO) {
            val shortBuf = ShortArray(SAMPLES_PER_CHUNK)
            try {
                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    onError(IllegalStateException("মাইক্রোফোন রেকর্ডিং শুরু হয়নি"))
                    return@launch
                }

                while (currentCoroutineContext().isActive) {
                    var filled = 0
                    while (filled < SAMPLES_PER_CHUNK && currentCoroutineContext().isActive) {
                        val read = recorder.read(
                            shortBuf,
                            filled,
                            SAMPLES_PER_CHUNK - filled,
                            AudioRecord.READ_BLOCKING
                        )
                        if (read < 0) {
                            throw IllegalStateException("AudioRecord read ত্রুটি: $read")
                        }
                        if (read == 0) break
                        filled += read
                    }

                    if (filled > 0) {
                        val pcmBytes = shortsToLittleEndianBytes(shortBuf, filled)
                        val amplitude = computeNormalizedRms(shortBuf, filled)
                        onChunk(pcmBytes, amplitude)
                    }
                }
            } catch (t: Throwable) {
                if (currentCoroutineContext().isActive) {
                    onError(t)
                }
            } finally {
                runCatching {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                }
                runCatching { recorder.release() }
                if (audioRecord === recorder) {
                    audioRecord = null
                }
            }
        }
    }

    fun stop() {
        captureJob?.cancel()
        captureJob = null
        val rec = audioRecord
        audioRecord = null
        if (rec != null) {
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
            }
            runCatching { rec.release() }
        }
    }

    companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val CHUNK_MS = 100
        const val SAMPLES_PER_CHUNK = SAMPLE_RATE_HZ * CHUNK_MS / 1000 // 1600 samples
        const val CHUNK_BYTES = SAMPLES_PER_CHUNK * 2 // 3200 bytes (16-bit PCM)

        fun shortsToLittleEndianBytes(samples: ShortArray, count: Int): ByteArray {
            val out = ByteArray(count * 2)
            for (i in 0 until count) {
                val sample = samples[i].toInt()
                out[i * 2] = (sample and 0xFF).toByte()
                out[i * 2 + 1] = ((sample ushr 8) and 0xFF).toByte()
            }
            return out
        }

        fun computeNormalizedRms(samples: ShortArray, count: Int): Float {
            if (count <= 0) return 0f
            var sumSq = 0.0
            for (i in 0 until count) {
                val norm = samples[i] / 32768.0
                sumSq += norm * norm
            }
            val rms = sqrt(sumSq / count)
            return (rms * 4.5).toFloat().coerceIn(0f, 1f)
        }
    }
}
