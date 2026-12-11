package com.example.core.wakeword

import kotlin.math.abs
import kotlin.math.sqrt

enum class WakePhrase(val displayName: String) {
    MAXXEN("MAXXEN"),
    HELLO_AI("HELLO AI"),
}

data class WakeMatchResult(
    val detected: Boolean,
    val phrase: WakePhrase? = null,
    val trailingCommand: String = "",
)

/**
 * Pure Kotlin acoustic VAD feature extractor + local phonetic wake-phrase matcher
 * for MAXXEN and HELLO AI.
 */
object WakeWordMatcher {

    private val maxxenVariants = listOf(
        "maxxen", "maxen", "maxon", "maxon", "max in", "max and", "max an", "maxwell",
        "maksen", "maxon", "macsen", "max's", "मैक्सन", "मैक्सिम", "मक्सन",
    )

    private val helloAiVariants = listOf(
        "hello ai", "hello a i", "hello a.i", "halo ai", "hello ayi",
        "हेलो एआई", "हेलो ए आई", "हेल्लो एआई",
    )

    fun computeNormalizedRms(pcmSamples: ShortArray, length: Int = pcmSamples.size): Float {
        if (length <= 0) return 0f
        var sumSq = 0.0
        for (i in 0 until length) {
            val norm = pcmSamples[i] / 32768.0
            sumSq += norm * norm
        }
        return sqrt(sumSq / length).toFloat().coerceIn(0f, 1f)
    }

    fun computeZeroCrossingRate(pcmSamples: ShortArray, length: Int = pcmSamples.size): Float {
        if (length <= 1) return 0f
        var crossings = 0
        for (i in 1 until length) {
            val prev = pcmSamples[i - 1]
            val curr = pcmSamples[i]
            if ((prev >= 0 && curr < 0) || (prev < 0 && curr >= 0)) {
                crossings++
            }
        }
        return crossings.toFloat() / (length - 1).toFloat()
    }

    /**
     * Checks whether the short frame contains speech-like VAD activity (energy above noise floor
     * and non-DC/non-pure-hum zero-crossing characteristics).
     */
    fun isSpeechLikeFrame(
        rms: Float,
        zcr: Float,
        threshold: Float,
    ): Boolean {
        return rms >= threshold && zcr in 0.02f..0.48f
    }

    fun suggestCalibratedThreshold(recordedFrameRms: List<Float>): Float {
        if (recordedFrameRms.isEmpty()) return 0.045f
        val sorted = recordedFrameRms.sorted()
        val p75 = sorted[(sorted.size * 3 / 4).coerceIn(0, sorted.lastIndex)]
        return (p75 * 0.55f).coerceIn(0.02f, 0.18f)
    }

    fun matchTranscript(transcript: String): WakeMatchResult {
        val clean = transcript.trim()
        if (clean.isEmpty()) return WakeMatchResult(detected = false)
        val lower = clean.lowercase()

        for (variant in helloAiVariants) {
            val idx = lower.indexOf(variant)
            if (idx >= 0) {
                val trailing = clean.substring(idx + variant.length)
                    .trimStart(',', '.', ' ', ':', '-')
                    .trim()
                return WakeMatchResult(
                    detected = true,
                    phrase = WakePhrase.HELLO_AI,
                    trailingCommand = trailing,
                )
            }
        }

        for (variant in maxxenVariants) {
            val idx = lower.indexOf(variant)
            if (idx >= 0) {
                val trailing = clean.substring(idx + variant.length)
                    .trimStart(',', '.', ' ', ':', '-')
                    .trim()
                return WakeMatchResult(
                    detected = true,
                    phrase = WakePhrase.MAXXEN,
                    trailingCommand = trailing,
                )
            }
        }

        // Fuzzy Levenshtein check on individual words against "maxxen"
        val words = lower.split(Regex("""\s+"""))
        for ((index, rawWord) in words.withIndex()) {
            val word = rawWord.trim(',', '.', '?', '!')
            if (word.length in 5..8 && levenshtein(word, "maxxen") <= 2) {
                val trailing = words.drop(index + 1).joinToString(" ").trim()
                return WakeMatchResult(
                    detected = true,
                    phrase = WakePhrase.MAXXEN,
                    trailingCommand = trailing,
                )
            }
        }

        return WakeMatchResult(detected = false)
    }

    private fun levenshtein(a: String, b: String): Int {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,
                    dp[i][j - 1] + 1,
                    dp[i - 1][j - 1] + cost,
                )
            }
        }
        return abs(dp[a.length][b.length])
    }
}
