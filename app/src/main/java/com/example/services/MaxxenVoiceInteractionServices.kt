package com.example.services

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import com.example.MainActivity

/**
 * Registers MAXXENVOICE as an Android Digital Assistant Service (RoleManager.ROLE_ASSISTANT),
 * allowing system-level invocation via power button, corner swipe, or headset assist triggers.
 */
class MaxxenVoiceInteractionService : VoiceInteractionService()

class MaxxenVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return MaxxenVoiceInteractionSession(this)
    }
}

class MaxxenVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_ASSIST
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
            putExtra(MainActivity.EXTRA_START_LISTENING, true)
        }
        runCatching {
            startAssistantActivity(launchIntent)
        }.onFailure {
            runCatching { context.startActivity(launchIntent) }
        }
        finish()
    }
}

class MaxxenRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        // MAXXENVOICE routes active speech recognition directly via MaxxenSttManager on the HUD
        // to preserve explicit microphone indicators and Hindi/Hinglish normalization.
        listener?.error(SpeechRecognizer.ERROR_CLIENT)
    }

    override fun onCancel(listener: Callback?) {
        // No-op
    }

    override fun onStopListening(listener: Callback?) {
        // No-op
    }
}
