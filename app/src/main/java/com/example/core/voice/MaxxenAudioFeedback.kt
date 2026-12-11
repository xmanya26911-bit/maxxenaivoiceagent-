package com.example.core.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/**
 * Generates crisp, low-latency synthesized HUD chimes via AudioTrack without relying
 * on external audio resources.
 */
object MaxxenAudioFeedback {

    suspend fun playActivationChime() = withContext(Dispatchers.IO) {
        playToneSequence(
            listOf(
                ToneSegment(freqHz = 740.0, durationMs = 70, gain = 0.28),
                ToneSegment(freqHz = 1108.73, durationMs = 110, gain = 0.30),
            ),
        )
    }

    suspend fun playConfirmChime() = withContext(Dispatchers.IO) {
        playToneSequence(
            listOf(
                ToneSegment(freqHz = 880.0, durationMs = 55, gain = 0.22),
            ),
        )
    }

    suspend fun playErrorChime() = withContext(Dispatchers.IO) {
        playToneSequence(
            listOf(
                ToneSegment(freqHz = 420.0, durationMs = 85, gain = 0.24),
                ToneSegment(freqHz = 310.0, durationMs = 110, gain = 0.24),
            ),
        )
    }

    private data class ToneSegment(val freqHz: Double, val durationMs: Int, val gain: Double)

    private fun playToneSequence(segments: List<ToneSegment>) {
        runCatching {
            val sampleRate = 22050
            val totalSamples = segments.sumOf { (sampleRate * it.durationMs) / 1000 }
            val pcm = ShortArray(totalSamples)
            var offset = 0
            for (seg in segments) {
                val count = (sampleRate * seg.durationMs) / 1000
                for (i in 0 until count) {
                    val env = when {
                        i < count * 0.12 -> i / (count * 0.12)
                        i > count * 0.75 -> (count - i) / (count * 0.25)
                        else -> 1.0
                    }.coerceIn(0.0, 1.0)
                    val angle = 2.0 * PI * seg.freqHz * i / sampleRate
                    val sample = (sin(angle) * seg.gain * env * Short.MAX_VALUE).toInt()
                    pcm[offset + i] = sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                offset += count
            }

            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            val track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            val totalMs = segments.sumOf { it.durationMs }.toLong() + 40L
            Thread.sleep(totalMs)
            track.stop()
            track.release()
        }
    }
}
