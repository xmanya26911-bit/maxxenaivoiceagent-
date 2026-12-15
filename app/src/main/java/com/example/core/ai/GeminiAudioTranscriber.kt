package com.example.core.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

private const val TAG = "GeminiAudioTranscriber"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_AUDIO_BYTES = 20 * 1024 * 1024

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class StructuredAudioTranscript(
    val sourceLabel: String,
    val detectedLanguage: String,
    val summary: String,
    val verbatimTranscript: String,
    val segments: List<String>,
    val actionItems: List<String>,
)

sealed interface AudioTranscriptionUiState {
    data object Idle : AudioTranscriptionUiState
    data class Loading(val sourceLabel: String) : AudioTranscriptionUiState
    data class Streaming(val sourceLabel: String, val partialText: String) : AudioTranscriptionUiState
    data class Success(val result: StructuredAudioTranscript) : AudioTranscriptionUiState
    data class Error(val message: String) : AudioTranscriptionUiState
}

class GeminiAudioTranscriber(private val context: Context) {

    private val transcriptionSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.string(description = "Primary language(s) spoken in the audio"),
            "summary" to Schema.string(description = "Concise 1-2 sentence summary of the audio"),
            "verbatimTranscript" to Schema.string(description = "Accurate, punctuated transcript of everything spoken"),
            "segments" to Schema.array(
                items = Schema.string(),
                description = "Speaker or timestamped transcript lines if identifiable",
            ),
            "actionItems" to Schema.array(
                items = Schema.string(),
                description = "Any clear follow-up tasks or reminders mentioned in the audio",
            ),
        ),
        optionalProperties = listOf("segments", "actionItems"),
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = transcriptionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
        )
    }

    suspend fun transcribeAudioBytes(
        audioBytes: ByteArray,
        mimeType: String,
        sourceLabel: String,
        includeTimestamps: Boolean,
        onStreamingChunk: (String) -> Unit,
    ): StructuredAudioTranscript {
        if (audioBytes.isEmpty()) {
            throw IllegalArgumentException("Audio clip is empty.")
        }
        if (audioBytes.size > MAX_INLINE_AUDIO_BYTES) {
            throw IllegalArgumentException("Audio file exceeds the 20 MB inline limit (${audioBytes.size / (1024 * 1024)} MB).")
        }

        val instruction = buildString {
            append("Transcribe this audio accurately in its original spoken language(s) (including English, Hindi, or Hinglish). ")
            append("Produce a concise summary, clean verbatim transcript, ")
            if (includeTimestamps) {
                append("timestamped speaker segments (e.g. [00:04] Speaker: ...), ")
            } else {
                append("optional key segments, ")
            }
            append("and any actionable follow-up items.")
        }

        val prompt = content {
            inlineData(audioBytes, mimeType)
            text(instruction)
        }

        val jsonPayload = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onStreamingChunk(buffer.toString())
                }
            }
            buffer.toString()
        }

        if (jsonPayload.isBlank()) {
            throw IllegalStateException("Transcription model returned an empty response.")
        }
        return parseTranscriptionJson(sourceLabel, jsonPayload)
    }

    suspend fun readAudioUri(uri: Uri): Triple<ByteArray, String, String> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val displayName = resolveDisplayName(uri) ?: "Picked Audio"
        val mime = inferAudioMimeType(resolver.getType(uri), displayName)

        val bytes = resolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > MAX_INLINE_AUDIO_BYTES) {
                    throw IllegalArgumentException("Selected audio file exceeds 20 MB inline limit.")
                }
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: throw IllegalStateException("Unable to open selected audio file.")

        Triple(bytes, mime, displayName)
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary transcription model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary transcription model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    companion object {
        fun parseTranscriptionJson(sourceLabel: String, rawJson: String): StructuredAudioTranscript {
            val obj = JSONObject(rawJson)
            val segmentsArr = obj.optJSONArray("segments")
            val segments = if (segmentsArr != null) {
                (0 until segmentsArr.length()).mapNotNull { i -> segmentsArr.optString(i).takeIf { it.isNotBlank() } }
            } else emptyList()

            val actionArr = obj.optJSONArray("actionItems")
            val actions = if (actionArr != null) {
                (0 until actionArr.length()).mapNotNull { i -> actionArr.optString(i).takeIf { it.isNotBlank() } }
            } else emptyList()

            return StructuredAudioTranscript(
                sourceLabel = sourceLabel,
                detectedLanguage = obj.optString("detectedLanguage", "Auto").ifBlank { "Auto" },
                summary = obj.optString("summary", "").trim(),
                verbatimTranscript = obj.optString("verbatimTranscript", "").trim(),
                segments = segments,
                actionItems = actions,
            )
        }

        fun inferAudioMimeType(reportedMime: String?, fileName: String?): String {
            val cleanMime = reportedMime?.lowercase(Locale.US)?.trim()
            if (!cleanMime.isNullOrBlank() && cleanMime.startsWith("audio/") && cleanMime != "audio/*") {
                return cleanMime
            }
            val lowerName = fileName?.lowercase(Locale.US).orEmpty()
            return when {
                lowerName.endsWith(".mp3") -> "audio/mpeg"
                lowerName.endsWith(".wav") -> "audio/wav"
                lowerName.endsWith(".m4a") || lowerName.endsWith(".mp4") -> "audio/mp4"
                lowerName.endsWith(".aac") -> "audio/aac"
                lowerName.endsWith(".ogg") || lowerName.endsWith(".opus") -> "audio/ogg"
                lowerName.endsWith(".flac") -> "audio/flac"
                lowerName.endsWith(".webm") -> "audio/webm"
                else -> "audio/wav"
            }
        }
    }
}
