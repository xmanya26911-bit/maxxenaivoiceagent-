package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.features.assistant.MaxxenViewModel
import com.example.ui.theme.MaxxenTheme

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_START_LISTENING = "com.example.extra.START_LISTENING"
        const val EXTRA_RESUME_WAKE = "com.example.extra.RESUME_WAKE"
        const val EXTRA_RUN_BRIEFING = "com.example.extra.RUN_BRIEFING"
    }

    private val viewModel: MaxxenViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        dispatchAssistantIntent(intent)
        setContent {
            MaxxenTheme {
                MaxxenNavGraph(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchAssistantIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissionsAndTelemetry()
    }

    private fun dispatchAssistantIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        val startListening = action == Intent.ACTION_ASSIST ||
            action == Intent.ACTION_VOICE_COMMAND ||
            intent.getBooleanExtra(EXTRA_START_LISTENING, false)
        val resumeWake = intent.getBooleanExtra(EXTRA_RESUME_WAKE, false)
        val runBriefing = intent.getBooleanExtra(EXTRA_RUN_BRIEFING, false)
        val sharedText = if (action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
        } else {
            null
        }
        if (startListening || resumeWake || runBriefing || !sharedText.isNullOrBlank()) {
            viewModel.handleSystemAssistantIntent(
                startListening = startListening,
                resumeWake = resumeWake,
                runBriefing = runBriefing,
                sharedText = sharedText,
            )
        }
    }
}
