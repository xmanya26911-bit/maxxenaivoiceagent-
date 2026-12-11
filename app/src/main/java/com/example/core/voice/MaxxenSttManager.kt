package com.example.core.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.core.settings.SttLanguageMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages on-device/Android SpeechRecognizer sessions with RMS energy streaming
 * for the futuristic HUD waveform and Hindi/Hinglish/English locale selection.
 */
class MaxxenSttManager(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var timeoutRunnable: Runnable? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _rmsNormalized = MutableStateFlow(0f)
    val rmsNormalized: StateFlow<Float> = _rmsNormalized.asStateFlow()

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        languageMode: SttLanguageMode,
        timeoutSeconds: Int = 10,
        preferOffline: Boolean = false,
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        mainHandler.post {
            if (!isAvailable()) {
                onError("Speech recognition service is unavailable on this device. You can type commands below.")
                return@post
            }

            destroyRecognizerInternal()
            _partialText.value = ""
            _rmsNormalized.value = 0.08f
            _isListening.value = true

            var finished = false
            val watchdog = Runnable {
                if (!finished) {
                    finished = true
                    _isListening.value = false
                    _rmsNormalized.value = 0f
                    destroyRecognizerInternal()
                    onError("Listening timed out.")
                }
            }
            timeoutRunnable = watchdog
            mainHandler.postDelayed(watchdog, timeoutSeconds.coerceIn(3, 30) * 1000L)

            val sr = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    val norm = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                    _rmsNormalized.value = norm
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _isListening.value = false
                    _rmsNormalized.value = 0f
                }

                override fun onError(error: Int) {
                    if (finished) return
                    finished = true
                    clearTimeout()
                    _isListening.value = false
                    _rmsNormalized.value = 0f
                    val message = mapSpeechError(error)
                    destroyRecognizerInternal()
                    onError(message)
                }

                override fun onResults(results: Bundle?) {
                    if (finished) return
                    finished = true
                    clearTimeout()
                    _isListening.value = false
                    _rmsNormalized.value = 0f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val top = matches?.firstOrNull()?.trim().orEmpty()
                    destroyRecognizerInternal()
                    if (top.isNotEmpty()) {
                        onResult(top)
                    } else {
                        onError("No speech recognized. Please try again.")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        _partialText.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageMode.localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageMode.localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,
                    1500L,
                )
                putExtra(
                    RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,
                    2200L,
                )
                if (preferOffline) {
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                }
            }
            runCatching {
                sr.startListening(intent)
            }.onFailure { err ->
                if (!finished) {
                    finished = true
                    clearTimeout()
                    _isListening.value = false
                    _rmsNormalized.value = 0f
                    destroyRecognizerInternal()
                    onError(err.message ?: "Unable to start speech recognition.")
                }
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            clearTimeout()
            runCatching { recognizer?.stopListening() }
            _isListening.value = false
            _rmsNormalized.value = 0f
        }
    }

    fun cancel() {
        mainHandler.post {
            clearTimeout()
            _isListening.value = false
            _rmsNormalized.value = 0f
            destroyRecognizerInternal()
        }
    }

    private fun clearTimeout() {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
    }

    private fun destroyRecognizerInternal() {
        clearTimeout()
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun mapSpeechError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio capture error (microphone may be in use)."
        SpeechRecognizer.ERROR_CLIENT -> "Speech recognizer cancelled."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Speech recognition network error. Check connectivity or offline speech packs."
        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap mic or say MAXXEN again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out with no speech detected."
        else -> "Speech recognition error ($code)."
    }
}
