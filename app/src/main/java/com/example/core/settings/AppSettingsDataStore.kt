package com.example.core.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "maxxen_app_settings")

enum class SttLanguageMode(val label: String, val localeTag: String) {
    AUTO("Auto (EN / HI / Hinglish)", "en-IN"),
    ENGLISH("English", "en-US"),
    HINDI("Hindi (Devanagari)", "hi-IN"),
    HINGLISH("Hinglish (Bilingual)", "en-IN"),
}

enum class PersonalityTone(val label: String, val systemDirective: String) {
    JARVIS_CONCISE(
        "Jarvis Concise",
        "Respond like a sharp, calm, Jarvis-inspired tactical assistant. Keep spoken replies brief, natural, and direct.",
    ),
    FRIENDLY(
        "Warm & Helpful",
        "Respond naturally, warmly, and clearly while keeping spoken replies crisp.",
    ),
    TECHNICAL(
        "Systems Precision",
        "Provide crisp technical precision and explicit status readouts.",
    ),
}

data class MaxxenSettings(
    val baseUrl: String = DEFAULT_BASE_URL,
    val modelId: String = DEFAULT_MODEL_ID,
    val streamingEnabled: Boolean = true,
    val toolsEnabled: Boolean = true,
    val visionEnabled: Boolean = false,
    val audioInputEnabled: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val wakeSensitivity: Float = 0.62f,
    val wakeTimeoutSeconds: Int = 10,
    val maxxenEnergyThreshold: Float = 0.045f,
    val helloAiEnergyThreshold: Float = 0.045f,
    val maxxenCalibrated: Boolean = false,
    val helloAiCalibrated: Boolean = false,
    val ttsSpeechRate: Float = 1.05f,
    val ttsPitch: Float = 1.0f,
    val ttsVoiceName: String = "",
    val sttLanguageMode: SttLanguageMode = SttLanguageMode.AUTO,
    val personalityTone: PersonalityTone = PersonalityTone.JARVIS_CONCISE,
    val saveConversationHistory: Boolean = true,
    val saveAutomationLogs: Boolean = true,
    val hasCompletedSetup: Boolean = false,
    val lastTestedStatus: String = "Untested",
    val activeSessionId: String = "",
) {
    companion object {
        const val DEFAULT_BASE_URL = "https://api.bluesminds.com/v1"
        const val DEFAULT_MODEL_ID = "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning"
    }
}

class AppSettingsDataStore(private val context: Context) {

    private object Keys {
        val BASE_URL = stringPreferencesKey("base_url")
        val MODEL_ID = stringPreferencesKey("model_id")
        val STREAMING = booleanPreferencesKey("streaming_enabled")
        val TOOLS = booleanPreferencesKey("tools_enabled")
        val VISION = booleanPreferencesKey("vision_enabled")
        val AUDIO_INPUT = booleanPreferencesKey("audio_input_enabled")
        val WAKE_WORD = booleanPreferencesKey("wake_word_enabled")
        val WAKE_SENSITIVITY = floatPreferencesKey("wake_sensitivity")
        val WAKE_TIMEOUT = intPreferencesKey("wake_timeout_seconds")
        val MAXXEN_ENERGY = floatPreferencesKey("maxxen_energy_threshold")
        val HELLO_AI_ENERGY = floatPreferencesKey("hello_ai_energy_threshold")
        val MAXXEN_CALIBRATED = booleanPreferencesKey("maxxen_calibrated")
        val HELLO_AI_CALIBRATED = booleanPreferencesKey("hello_ai_calibrated")
        val TTS_RATE = floatPreferencesKey("tts_speech_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val TTS_VOICE = stringPreferencesKey("tts_voice_name")
        val STT_LANG = stringPreferencesKey("stt_language_mode")
        val PERSONALITY = stringPreferencesKey("personality_tone")
        val SAVE_HISTORY = booleanPreferencesKey("save_conversation_history")
        val SAVE_AUDIT = booleanPreferencesKey("save_automation_logs")
        val SETUP_DONE = booleanPreferencesKey("has_completed_setup")
        val LAST_STATUS = stringPreferencesKey("last_tested_status")
        val ACTIVE_SESSION_ID = stringPreferencesKey("active_session_id")
    }

    val settingsFlow: Flow<MaxxenSettings> = context.settingsDataStore.data.map { prefs ->
        MaxxenSettings(
            baseUrl = prefs[Keys.BASE_URL]?.ifBlank { MaxxenSettings.DEFAULT_BASE_URL }
                ?: MaxxenSettings.DEFAULT_BASE_URL,
            modelId = prefs[Keys.MODEL_ID]?.ifBlank { MaxxenSettings.DEFAULT_MODEL_ID }
                ?: MaxxenSettings.DEFAULT_MODEL_ID,
            streamingEnabled = prefs[Keys.STREAMING] ?: true,
            toolsEnabled = prefs[Keys.TOOLS] ?: true,
            visionEnabled = prefs[Keys.VISION] ?: false,
            audioInputEnabled = prefs[Keys.AUDIO_INPUT] ?: false,
            wakeWordEnabled = prefs[Keys.WAKE_WORD] ?: false,
            wakeSensitivity = prefs[Keys.WAKE_SENSITIVITY] ?: 0.62f,
            wakeTimeoutSeconds = prefs[Keys.WAKE_TIMEOUT] ?: 10,
            maxxenEnergyThreshold = prefs[Keys.MAXXEN_ENERGY] ?: 0.045f,
            helloAiEnergyThreshold = prefs[Keys.HELLO_AI_ENERGY] ?: 0.045f,
            maxxenCalibrated = prefs[Keys.MAXXEN_CALIBRATED] ?: false,
            helloAiCalibrated = prefs[Keys.HELLO_AI_CALIBRATED] ?: false,
            ttsSpeechRate = prefs[Keys.TTS_RATE] ?: 1.05f,
            ttsPitch = prefs[Keys.TTS_PITCH] ?: 1.0f,
            ttsVoiceName = prefs[Keys.TTS_VOICE] ?: "",
            sttLanguageMode = prefs[Keys.STT_LANG]?.let { name ->
                SttLanguageMode.entries.firstOrNull { it.name == name }
            } ?: SttLanguageMode.AUTO,
            personalityTone = prefs[Keys.PERSONALITY]?.let { name ->
                PersonalityTone.entries.firstOrNull { it.name == name }
            } ?: PersonalityTone.JARVIS_CONCISE,
            saveConversationHistory = prefs[Keys.SAVE_HISTORY] ?: true,
            saveAutomationLogs = prefs[Keys.SAVE_AUDIT] ?: true,
            hasCompletedSetup = prefs[Keys.SETUP_DONE] ?: false,
            lastTestedStatus = prefs[Keys.LAST_STATUS] ?: "Untested",
            activeSessionId = prefs[Keys.ACTIVE_SESSION_ID] ?: "",
        )
    }

    suspend fun updateAiConfig(
        baseUrl: String,
        modelId: String,
        streamingEnabled: Boolean,
        toolsEnabled: Boolean,
        visionEnabled: Boolean,
        audioInputEnabled: Boolean,
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.BASE_URL] = baseUrl.trim().trimEnd('/')
            prefs[Keys.MODEL_ID] = modelId.trim()
            prefs[Keys.STREAMING] = streamingEnabled
            prefs[Keys.TOOLS] = toolsEnabled
            prefs[Keys.VISION] = visionEnabled
            prefs[Keys.AUDIO_INPUT] = audioInputEnabled
        }
    }

    suspend fun setLastTestedStatus(status: String) {
        context.settingsDataStore.edit { it[Keys.LAST_STATUS] = status }
    }

    suspend fun setHasCompletedSetup(done: Boolean) {
        context.settingsDataStore.edit { it[Keys.SETUP_DONE] = done }
    }

    suspend fun setActiveSessionId(sessionId: String) {
        context.settingsDataStore.edit { it[Keys.ACTIVE_SESSION_ID] = sessionId }
    }

    suspend fun updateWakeWordSettings(
        enabled: Boolean,
        sensitivity: Float,
        timeoutSeconds: Int,
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.WAKE_WORD] = enabled
            prefs[Keys.WAKE_SENSITIVITY] = sensitivity.coerceIn(0.2f, 0.95f)
            prefs[Keys.WAKE_TIMEOUT] = timeoutSeconds.coerceIn(5, 30)
        }
    }

    suspend fun saveWakeCalibration(phrase: String, threshold: Float) {
        context.settingsDataStore.edit { prefs ->
            if (phrase.equals("MAXXEN", ignoreCase = true)) {
                prefs[Keys.MAXXEN_ENERGY] = threshold
                prefs[Keys.MAXXEN_CALIBRATED] = true
            } else {
                prefs[Keys.HELLO_AI_ENERGY] = threshold
                prefs[Keys.HELLO_AI_CALIBRATED] = true
            }
        }
    }

    suspend fun updateVoiceSettings(
        speechRate: Float,
        pitch: Float,
        voiceName: String,
        languageMode: SttLanguageMode,
        personalityTone: PersonalityTone,
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.TTS_RATE] = speechRate.coerceIn(0.6f, 1.8f)
            prefs[Keys.TTS_PITCH] = pitch.coerceIn(0.7f, 1.4f)
            prefs[Keys.TTS_VOICE] = voiceName
            prefs[Keys.STT_LANG] = languageMode.name
            prefs[Keys.PERSONALITY] = personalityTone.name
        }
    }

    suspend fun updatePrivacySettings(saveHistory: Boolean, saveAudit: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SAVE_HISTORY] = saveHistory
            prefs[Keys.SAVE_AUDIT] = saveAudit
        }
    }
}
