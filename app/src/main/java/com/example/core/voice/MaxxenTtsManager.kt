package com.example.core.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class TtsVoiceOption(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
)

class MaxxenTtsManager(context: Context) {

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<TtsVoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<TtsVoiceOption>> = _availableVoices.asStateFlow()

    @Volatile
    var lastSpeechEndedAtMs: Long = 0L
        private set

    @Volatile
    private var isInitialized = false

    private var tts: TextToSpeech? = null
    private var speechRate: Float = 1.05f
    private var pitch: Float = 1.0f
    private var preferredVoiceName: String = ""

    @Volatile
    private var onUtteranceDoneCallback: (() -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isInitialized = true
                tts?.language = Locale.US
                loadVoices()
                applyConfiguration(speechRate, pitch, preferredVoiceName)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        lastSpeechEndedAtMs = System.currentTimeMillis()
                        val cb = onUtteranceDoneCallback
                        onUtteranceDoneCallback = null
                        cb?.invoke()
                    }

                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        _isSpeaking.value = false
                        lastSpeechEndedAtMs = System.currentTimeMillis()
                        onUtteranceDoneCallback = null
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        lastSpeechEndedAtMs = System.currentTimeMillis()
                        onUtteranceDoneCallback = null
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _isSpeaking.value = false
                        lastSpeechEndedAtMs = System.currentTimeMillis()
                        onUtteranceDoneCallback = null
                    }
                })
            }
        }
    }

    private fun loadVoices() {
        val voices = runCatching { tts?.voices }.getOrNull().orEmpty()
        _availableVoices.value = voices
            .filter { it.locale.language == "en" || it.locale.language == "hi" }
            .sortedBy { it.name }
            .take(25)
            .map { v: Voice ->
                TtsVoiceOption(
                    name = v.name,
                    displayLabel = "${v.locale.displayLanguage} (${v.locale.country.ifBlank { "GEN" }}) • ${v.name.takeLast(14)}",
                    localeTag = v.locale.toLanguageTag(),
                )
            }
    }

    fun applyConfiguration(rate: Float, pitchValue: Float, voiceName: String) {
        speechRate = rate.coerceIn(0.6f, 1.8f)
        pitch = pitchValue.coerceIn(0.7f, 1.4f)
        preferredVoiceName = voiceName
        if (!isInitialized) return
        tts?.setSpeechRate(speechRate)
        tts?.setPitch(pitch)
        if (voiceName.isNotBlank()) {
            val match = runCatching { tts?.voices?.firstOrNull { it.name == voiceName } }.getOrNull()
            if (match != null) {
                tts?.voice = match
            }
        }
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        val clean = text.trim()
        if (!isInitialized || clean.isEmpty()) {
            _isSpeaking.value = false
            onDone?.invoke()
            return
        }
        onUtteranceDoneCallback = onDone
        val utteranceId = UUID.randomUUID().toString()
        val params = Bundle()
        _isSpeaking.value = true
        val res = runCatching {
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        }.getOrDefault(TextToSpeech.ERROR)
        if (res != TextToSpeech.SUCCESS) {
            _isSpeaking.value = false
            val cb = onUtteranceDoneCallback
            onUtteranceDoneCallback = null
            cb?.invoke()
        }
    }

    fun stop() {
        onUtteranceDoneCallback = null
        if (_isSpeaking.value) {
            tts?.stop()
            _isSpeaking.value = false
            lastSpeechEndedAtMs = System.currentTimeMillis()
        }
    }

    /**
     * Prevents wake-word engine from triggering on MAXXENVOICE's own TTS audio.
     */
    fun isWithinEchoSuppressionWindow(cooldownMs: Long = 1000L): Boolean {
        if (_isSpeaking.value) return true
        return (System.currentTimeMillis() - lastSpeechEndedAtMs) < cooldownMs
    }

    fun release() {
        onUtteranceDoneCallback = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isInitialized = false
        _isSpeaking.value = false
    }
}
