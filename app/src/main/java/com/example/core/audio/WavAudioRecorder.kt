package com.example.core.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

class WavAudioRecorder(
    private val scope: CoroutineScope,
) {
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private var recordJob: Job? = null
    private var pcmBuffer = ByteArrayOutputStream()

    @SuppressLint("MissingPermission")
    fun startRecording(): Result<Unit> {
        if (_isRecording.value) return Result.success(Unit)
        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            return Result.failure(IllegalStateException("Device microphone buffer unavailable."))
        }

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf * 2, 4096),
            )
        }.getOrElse { err ->
            return Result.failure(err)
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return Result.failure(IllegalStateException("Unable to initialize microphone recorder."))
        }

        pcmBuffer = ByteArrayOutputStream()
        _elapsedMs.value = 0L
        _amplitude.value = 0f
        _isRecording.value = true

        recordJob = scope.launch(Dispatchers.IO) {
            val startedAt = System.currentTimeMillis()
            val readBuf = ByteArray(2048)
            try {
                recorder.startRecording()
                while (isActive && _isRecording.value) {
                    val read = recorder.read(readBuf, 0, readBuf.size)
                    if (read > 0) {
                        synchronized(pcmBuffer) {
                            // Cap raw PCM around 15 MB (~8 min mono 16kHz) so inline WAV stays under 20MB
                            if (pcmBuffer.size() + read <= 15 * 1024 * 1024) {
                                pcmBuffer.write(readBuf, 0, read)
                            } else {
                                _isRecording.value = false
                            }
                        }
                        _amplitude.value = computeNormalizedRms(readBuf, read)
                    }
                    _elapsedMs.value = System.currentTimeMillis() - startedAt
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                runCatching {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                }
                runCatching { recorder.release() }
                _isRecording.value = false
                _amplitude.value = 0f
            }
        }

        return Result.success(Unit)
    }

    suspend fun stopAndBuildWav(): ByteArray {
        _isRecording.value = false
        recordJob?.join()
        recordJob = null
        val pcmBytes = synchronized(pcmBuffer) { pcmBuffer.toByteArray() }
        return encodePcmToWav(pcmBytes, sampleRate = 16_000, channels = 1, bitsPerSample = 16)
    }

    fun cancelRecording() {
        _isRecording.value = false
        recordJob?.cancel()
        recordJob = null
        _amplitude.value = 0f
    }

    companion object {
        fun encodePcmToWav(
            pcmBytes: ByteArray,
            sampleRate: Int = 16_000,
            channels: Int = 1,
            bitsPerSample: Int = 16,
        ): ByteArray {
            val byteRate = sampleRate * channels * (bitsPerSample / 8)
            val blockAlign = channels * (bitsPerSample / 8)
            val totalDataLen = pcmBytes.size
            val totalChunkLen = 36 + totalDataLen

            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(totalChunkLen)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16) // PCM subchunk size
                putShort(1.toShort()) // AudioFormat = 1 (PCM)
                putShort(channels.toShort())
                putInt(sampleRate)
                putInt(byteRate)
                putShort(blockAlign.toShort())
                putShort(bitsPerSample.toShort())
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(totalDataLen)
            }.array()

            return ByteArray(44 + pcmBytes.size).also { out ->
                System.arraycopy(header, 0, out, 0, 44)
                System.arraycopy(pcmBytes, 0, out, 44, pcmBytes.size)
            }
        }

        private fun computeNormalizedRms(bytes: ByteArray, length: Int): Float {
            if (length < 2) return 0f
            var sumSq = 0.0
            var samples = 0
            var i = 0
            while (i + 1 < length) {
                val lo = bytes[i].toInt() and 0xFF
                val hi = bytes[i + 1].toInt()
                val sample = (hi shl 8) or lo
                sumSq += sample * sample.toDouble()
                samples++
                i += 2
            }
            if (samples == 0) return 0f
            val rms = sqrt(sumSq / samples)
            return (rms / 12_000.0).toFloat().coerceIn(0f, 1f)
        }
    }
}
