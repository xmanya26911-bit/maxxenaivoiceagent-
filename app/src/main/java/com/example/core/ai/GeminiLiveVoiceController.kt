package com.example.core.ai

import android.annotation.SuppressLint
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveAudioConversationConfig
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private const val TAG = "GeminiLiveVoice"
private const val LIVE_MODEL_NAME = "gemini-4-live"

data class LiveTranscriptTurn(
    val id: String,
    val speaker: String, // "YOU" or "GEMINI LIVE"
    val text: String,
)

sealed interface LiveVoiceState {
    data class Idle(val selectedVoice: String = "Kore", val statusNote: String = "Ready for real-time voice conversation") : LiveVoiceState
    data class Connecting(val selectedVoice: String) : LiveVoiceState
    data class Active(
        val selectedVoice: String,
        val liveInputBuffer: String = "",
        val liveOutputBuffer: String = "",
        val turns: List<LiveTranscriptTurn> = emptyList(),
        val notice: String? = null,
    ) : LiveVoiceState

    data class Error(val selectedVoice: String, val message: String) : LiveVoiceState
}

@OptIn(PublicPreviewAPI::class)
class GeminiLiveVoiceController(
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<LiveVoiceState>(LiveVoiceState.Idle())
    val state: StateFlow<LiveVoiceState> = _state.asStateFlow()

    private val _selectedVoice = MutableStateFlow("Kore")
    val selectedVoice: StateFlow<String> = _selectedVoice.asStateFlow()

    private var activeSession: LiveSession? = null
    private var sessionJob: Job? = null
    private var turnCounter = 0

    val availableVoices = listOf("Kore", "Aoede", "Charon", "Fenrir", "Puck")

    fun selectVoice(voice: String) {
        if (voice !in availableVoices) return
        _selectedVoice.value = voice
        val current = _state.value
        if (current is LiveVoiceState.Idle) {
            _state.value = current.copy(selectedVoice = voice)
        } else if (current is LiveVoiceState.Error) {
            _state.value = LiveVoiceState.Idle(selectedVoice = voice)
        }
    }

    @SuppressLint("MissingPermission")
    fun startConversation() {
        val voice = _selectedVoice.value
        if (_state.value is LiveVoiceState.Connecting || _state.value is LiveVoiceState.Active) {
            return
        }

        sessionJob?.cancel()
        sessionJob = scope.launch {
            _state.value = LiveVoiceState.Connecting(voice)
            try {
                val config = liveGenerationConfig {
                    responseModality = ResponseModality.AUDIO
                    speechConfig = SpeechConfig(voice = Voice(voice))
                    inputAudioTranscription = AudioTranscriptionConfig()
                    outputAudioTranscription = AudioTranscriptionConfig()
                }
                val liveModel = Firebase.ai.liveModel(
                    modelName = LIVE_MODEL_NAME,
                    generationConfig = config,
                    systemInstruction = content {
                        text(
                            "You are MAXXENVOICE running on Gemini Live. Keep spoken responses natural, " +
                                "clear, concise, and helpful. Support English, Hindi, and Hinglish seamlessly.",
                        )
                    },
                )

                val session = liveModel.connect()
                activeSession = session

                _state.value = LiveVoiceState.Active(
                    selectedVoice = voice,
                    notice = "Connected to $LIVE_MODEL_NAME ($voice). Speak naturally.",
                )

                val audioConfig = liveAudioConversationConfig {
                    enableInterruptions = true
                    transcriptHandler = { inputTx, outputTx ->
                        updateTranscriptBuffers(
                            inputChunk = inputTx?.text,
                            outputChunk = outputTx?.text,
                        )
                    }
                    goAwayHandler = { _ ->
                        val curr = _state.value
                        if (curr is LiveVoiceState.Active) {
                            _state.value = curr.copy(notice = "Live session nearing server time limit; reconnect when ready.")
                        }
                    }
                }

                session.startAudioConversation(audioConfig)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini Live voice session failed", e)
                cleanupSessionQuietly()
                _state.value = LiveVoiceState.Error(
                    selectedVoice = voice,
                    message = e.localizedMessage ?: "Failed to connect to $LIVE_MODEL_NAME.",
                )
            }
        }
    }

    fun sendTextPrompt(text: String) {
        val clean = text.trim()
        val session = activeSession
        if (clean.isEmpty() || session == null) return

        scope.launch {
            try {
                appendCompletedTurn(speaker = "YOU", text = clean)
                session.send(clean)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to send live text turn", e)
                val curr = _state.value
                if (curr is LiveVoiceState.Active) {
                    _state.value = curr.copy(notice = e.localizedMessage ?: "Unable to send message.")
                }
            }
        }
    }

    fun stopConversation() {
        val voice = _selectedVoice.value
        sessionJob?.cancel()
        sessionJob = null
        scope.launch {
            cleanupSessionQuietly()
            _state.value = LiveVoiceState.Idle(
                selectedVoice = voice,
                statusNote = "Voice conversation ended.",
            )
        }
    }

    private suspend fun cleanupSessionQuietly() {
        val session = activeSession
        activeSession = null
        if (session != null) {
            runCatching { session.stopAudioConversation() }
            runCatching { session.close() }
        }
    }

    private fun updateTranscriptBuffers(inputChunk: String?, outputChunk: String?) {
        val curr = _state.value as? LiveVoiceState.Active ?: return
        var turns = curr.turns
        var inBuf = curr.liveInputBuffer
        var outBuf = curr.liveOutputBuffer

        if (!inputChunk.isNullOrEmpty()) {
            if (outBuf.isNotBlank()) {
                turns = turns + LiveTranscriptTurn("tx_${++turnCounter}", "GEMINI LIVE", outBuf.trim())
                outBuf = ""
            }
            inBuf += inputChunk
        }

        if (!outputChunk.isNullOrEmpty()) {
            if (inBuf.isNotBlank()) {
                turns = turns + LiveTranscriptTurn("tx_${++turnCounter}", "YOU", inBuf.trim())
                inBuf = ""
            }
            outBuf += outputChunk
        }

        _state.value = curr.copy(
            liveInputBuffer = inBuf,
            liveOutputBuffer = outBuf,
            turns = turns.takeLast(30),
        )
    }

    private fun appendCompletedTurn(speaker: String, text: String) {
        val curr = _state.value as? LiveVoiceState.Active ?: return
        val updated = (curr.turns + LiveTranscriptTurn("tx_${++turnCounter}", speaker, text)).takeLast(30)
        _state.value = curr.copy(turns = updated)
    }

    fun close() {
        sessionJob?.cancel()
        sessionJob = null
        val session = activeSession
        activeSession = null
        if (session != null) {
            runCatching { session.stopAudioConversation() }
        }
    }
}
