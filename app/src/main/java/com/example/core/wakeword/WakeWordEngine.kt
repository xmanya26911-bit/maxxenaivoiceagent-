package com.example.core.wakeword

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.core.settings.SttLanguageMode
import com.example.core.voice.MaxxenSttManager
import com.example.core.voice.MaxxenTtsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Local low-CPU AudioRecord VAD loop that monitors microphone energy on-device and triggers
 * a short offline speech-burst verification pass only when speech activity crosses the calibrated
 * threshold. Never uploads continuous background audio.
 */
class WakeWordEngine(
    private val context: Context,
    private val sttManager: MaxxenSttManager,
    private val ttsManager: MaxxenTtsManager,
    private val scope: CoroutineScope,
) {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _isMicActive = MutableStateFlow(false)
    val isMicActive: StateFlow<Boolean> = _isMicActive.asStateFlow()

    private val _ambientRms = MutableStateFlow(0f)
    val ambientRms: StateFlow<Float> = _ambientRms.asStateFlow()

    private val _statusDetail = MutableStateFlow("Wake-word standby off")
    val statusDetail: StateFlow<String> = _statusDetail.asStateFlow()

    private var monitorJob: Job? = null

    @Volatile
    var pausedForActiveCommand: Boolean = false

    @Volatile
    var sensitivity: Float = 0.62f

    @Volatile
    var calibratedThreshold: Float = 0.045f

    fun start(
        sensitivityValue: Float,
        thresholdValue: Float,
        onWakeDetected: (WakeMatchResult) -> Unit,
    ) {
        sensitivity = sensitivityValue.coerceIn(0.2f, 0.95f)
        calibratedThreshold = thresholdValue.coerceIn(0.015f, 0.18f)

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            _statusDetail.value = "Microphone permission required for wake-word detection."
            _isRunning.value = false
            return
        }

        if (monitorJob?.isActive == true) return
        _isRunning.value = true
        _statusDetail.value = "Listening locally for MAXXEN / HELLO AI"

        monitorJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(3200)

            var recorder: AudioRecord? = createAudioRecord(sampleRate, minBuf)

            try {
                if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                    _statusDetail.value = "AudioRecord unavailable (microphone conflict)."
                    _isRunning.value = false
                    return@launch
                }

                recorder.startRecording()
                _isMicActive.value = true
                val frame = ShortArray(1600) // 100ms frame @ 16kHz -> low CPU wakeup rate
                var consecutiveSpeechFrames = 0
                var lastVerifyAt = 0L

                while (isActive) {
                    if (pausedForActiveCommand || ttsManager.isWithinEchoSuppressionWindow(1100L)) {
                        _ambientRms.value = 0f
                        consecutiveSpeechFrames = 0
                        delay(150L)
                        continue
                    }

                    val activeRecorder = recorder
                    val read = activeRecorder?.read(frame, 0, frame.size) ?: -1
                    if (read <= 0) {
                        _isMicActive.value = false
                        _statusDetail.value = "Microphone preempted by another app; retrying..."
                        runCatching {
                            activeRecorder?.stop()
                            activeRecorder?.release()
                        }
                        delay(1200L)
                        recorder = createAudioRecord(sampleRate, minBuf)
                        if (recorder?.state == AudioRecord.STATE_INITIALIZED) {
                            runCatching { recorder?.startRecording() }
                        }
                        continue
                    }

                    _isMicActive.value = true
                    val rms = WakeWordMatcher.computeNormalizedRms(frame, read)
                    val zcr = WakeWordMatcher.computeZeroCrossingRate(frame, read)
                    _ambientRms.value = rms

                    val sensitivityFactor = 1.45f - sensitivity
                    val effectiveThreshold = (calibratedThreshold * sensitivityFactor).coerceIn(0.015f, 0.22f)

                    if (WakeWordMatcher.isSpeechLikeFrame(rms, zcr, effectiveThreshold)) {
                        consecutiveSpeechFrames++
                    } else {
                        consecutiveSpeechFrames = 0
                    }

                    val now = System.currentTimeMillis()
                    if (consecutiveSpeechFrames >= 2 && (now - lastVerifyAt) > 2500L) {
                        lastVerifyAt = now
                        consecutiveSpeechFrames = 0

                        // Release AudioRecord before offline SpeechRecognizer burst to avoid mic lock conflict
                        runCatching {
                            activeRecorder?.stop()
                            activeRecorder?.release()
                        }
                        recorder = null
                        _isMicActive.value = false

                        val transcript = withTimeoutOrNull(5500L) {
                            runLocalBurstVerification()
                        }
                        if (!transcript.isNullOrBlank()) {
                            val match = WakeWordMatcher.matchTranscript(transcript)
                            if (match.detected) {
                                _statusDetail.value = "Wake phrase detected: ${match.phrase?.displayName}"
                                pausedForActiveCommand = true
                                onWakeDetected(match)
                                while (isActive && pausedForActiveCommand) {
                                    delay(200L)
                                }
                            }
                        }

                        if (isActive) {
                            delay(150L)
                            recorder = createAudioRecord(sampleRate, minBuf)
                            if (recorder?.state == AudioRecord.STATE_INITIALIZED) {
                                runCatching { recorder?.startRecording() }
                                _statusDetail.value = "Listening locally for MAXXEN / HELLO AI"
                            } else {
                                _statusDetail.value = "Waiting to reacquire microphone..."
                            }
                        }
                    }
                }
            } catch (_: SecurityException) {
                _statusDetail.value = "Microphone permission revoked."
            } catch (t: Throwable) {
                _statusDetail.value = "Wake engine paused: ${t.message ?: "Audio error"}"
            } finally {
                _isMicActive.value = false
                _ambientRms.value = 0f
                _isRunning.value = false
                runCatching {
                    recorder?.stop()
                    recorder?.release()
                }
            }
        }
    }

    private fun createAudioRecord(sampleRate: Int, minBuf: Int): AudioRecord? {
        return runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
        }.getOrNull()
    }

    private suspend fun runLocalBurstVerification(): String? =
        suspendCancellableCoroutine { cont ->
            sttManager.startListening(
                languageMode = SttLanguageMode.AUTO,
                timeoutSeconds = 4,
                preferOffline = true,
                onResult = { text ->
                    if (cont.isActive) cont.resume(text)
                },
                onError = {
                    if (cont.isActive) cont.resume(null)
                },
            )
            cont.invokeOnCancellation {
                sttManager.cancel()
            }
        }

    suspend fun recordCalibrationSample(durationMs: Long = 2200L): Result<Float> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.failure(SecurityException("Microphone permission required for calibration."))
        }
        val wasRunning = monitorJob?.isActive == true
        stop()
        delay(150L)

        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(3200)
            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf,
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    return@withContext Result.failure(IllegalStateException("AudioRecord failed to initialize."))
                }
                recorder.startRecording()
                val frames = mutableListOf<Float>()
                val buf = ShortArray(1600)
                val endAt = System.currentTimeMillis() + durationMs
                while (System.currentTimeMillis() < endAt) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        val rms = WakeWordMatcher.computeNormalizedRms(buf, read)
                        _ambientRms.value = rms
                        frames.add(rms)
                    }
                }
                _ambientRms.value = 0f
                val threshold = WakeWordMatcher.suggestCalibratedThreshold(frames)
                Result.success(threshold)
            } catch (t: Throwable) {
                Result.failure(t)
            } finally {
                runCatching {
                    recorder?.stop()
                    recorder?.release()
                }
                if (wasRunning) {
                    _statusDetail.value = "Calibration updated. Re-enable wake standby if paused."
                }
            }
        }
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
        _isRunning.value = false
        _isMicActive.value = false
        _ambientRms.value = 0f
        _statusDetail.value = "Wake-word standby off"
    }
}
