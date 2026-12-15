package com.example.features.live

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.ai.LiveTranscriptTurn
import com.example.core.ai.LiveVoiceState
import com.example.features.common.HudCard
import com.example.features.common.HudSectionHeader
import com.example.features.common.HudStatusChip
import com.example.features.common.HudTopBar
import com.example.ui.theme.HudBorder
import com.example.ui.theme.HudBorderBright
import com.example.ui.theme.MidnightCard
import com.example.ui.theme.PureBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SilverAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun LiveVoiceScreen(
    state: LiveVoiceState,
    availableVoices: List<String>,
    onBack: () -> Unit,
    onSelectVoice: (String) -> Unit,
    onStartConversation: () -> Unit,
    onStopConversation: () -> Unit,
    onSendLiveText: (String) -> Unit,
) {
    val context = LocalContext.current
    var hasMicPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var permError by remember { mutableStateOf<String?>(null) }
    var liveTextDraft by remember { mutableStateOf("") }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPerm = granted
        if (granted) {
            permError = null
            onStartConversation()
        } else {
            permError = "Microphone permission is required for real-time voice conversations."
        }
    }

    val selectedVoice = when (state) {
        is LiveVoiceState.Idle -> state.selectedVoice
        is LiveVoiceState.Connecting -> state.selectedVoice
        is LiveVoiceState.Active -> state.selectedVoice
        is LiveVoiceState.Error -> state.selectedVoice
    }
    val isConnecting = state is LiveVoiceState.Connecting
    val isActive = state is LiveVoiceState.Active

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        HudTopBar(
            title = "Gemini Live Voice",
            subtitle = "gemini-4-live • Real-Time Audio Conversation",
            onBack = {
                if (isActive || isConnecting) onStopConversation()
                onBack()
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HudCard(borderColor = HudBorderBright) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HudSectionHeader("Voice Persona", modifier = Modifier.weight(1f))
                    HudStatusChip(
                        label = when (state) {
                            is LiveVoiceState.Idle -> "STANDBY"
                            is LiveVoiceState.Connecting -> "CONNECTING"
                            is LiveVoiceState.Active -> "LIVE AUDIO"
                            is LiveVoiceState.Error -> "ERROR"
                        },
                        accent = PureWhite,
                        pulsingDot = isActive,
                        inverted = isActive,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    availableVoices.forEach { voice ->
                        FilterChip(
                            selected = voice == selectedVoice,
                            enabled = !isActive && !isConnecting,
                            onClick = { onSelectVoice(voice) },
                            label = { Text(voice) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MidnightCard,
                                labelColor = TextSecondary,
                                selectedContainerColor = PureWhite,
                                selectedLabelColor = PureBlack,
                            ),
                            modifier = Modifier.testTag("live_voice_chip_${voice.lowercase()}"),
                        )
                    }
                }
            }

            // Monochrome live pulse indicator
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp),
                contentAlignment = Alignment.Center,
            ) {
                LiveAudioPulseRing(isActive = isActive, isConnecting = isConnecting)
            }

            if (!permError.isNullOrBlank() || state is LiveVoiceState.Error) {
                HudCard(borderColor = PureWhite) {
                    Text(
                        text = permError ?: (state as LiveVoiceState.Error).message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PureWhite,
                    )
                }
            }

            val statusBanner = when (state) {
                is LiveVoiceState.Idle -> state.statusNote
                is LiveVoiceState.Connecting -> "Opening real-time WebSocket stream to gemini-4-live ($selectedVoice)..."
                is LiveVoiceState.Active -> state.notice ?: "Listening & speaking in real time. Interrupt anytime."
                is LiveVoiceState.Error -> null
            }
            if (!statusBanner.isNullOrBlank()) {
                Text(
                    text = statusBanner,
                    style = MaterialTheme.typography.labelMedium,
                    color = SilverAccent,
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val active = state as? LiveVoiceState.Active
                val turns: List<LiveTranscriptTurn> = active?.turns.orEmpty()
                val liveIn = active?.liveInputBuffer.orEmpty()
                val liveOut = active?.liveOutputBuffer.orEmpty()

                if (turns.isEmpty() && liveIn.isBlank() && liveOut.isBlank()) {
                    item {
                        HudCard(borderColor = HudBorder) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = SilverAccent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Tap Start Live Voice to speak naturally with gemini-4-live. Real-time transcripts appear here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }

                items(turns, key = { it.id }) { turn ->
                    LiveTurnCard(speaker = turn.speaker, text = turn.text, isLive = false)
                }

                if (liveIn.isNotBlank()) {
                    item {
                        LiveTurnCard(speaker = "YOU (LIVE)", text = liveIn, isLive = true)
                    }
                }
                if (liveOut.isNotBlank()) {
                    item {
                        LiveTurnCard(speaker = "GEMINI LIVE (SPEAKING)", text = liveOut, isLive = true)
                    }
                }
            }

            if (isActive) {
                OutlinedTextField(
                    value = liveTextDraft,
                    onValueChange = { liveTextDraft = it },
                    placeholder = { Text("Send a text follow-up into Live session...", color = TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            val txt = liveTextDraft.trim()
                            if (txt.isNotEmpty()) {
                                liveTextDraft = ""
                                onSendLiveText(txt)
                            }
                        },
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PureWhite,
                        unfocusedBorderColor = HudBorderBright,
                        focusedTextColor = PureWhite,
                        unfocusedTextColor = PureWhite,
                        cursorColor = PureWhite,
                    ),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val txt = liveTextDraft.trim()
                                if (txt.isNotEmpty()) {
                                    liveTextDraft = ""
                                    onSendLiveText(txt)
                                }
                            },
                            enabled = liveTextDraft.isNotBlank(),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("live_text_send_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send text to Live session",
                                tint = if (liveTextDraft.isNotBlank()) PureWhite else TextMuted,
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_text_input"),
                )
            }

            Button(
                onClick = {
                    if (isActive || isConnecting) {
                        onStopConversation()
                    } else if (hasMicPerm) {
                        permError = null
                        onStartConversation()
                    } else {
                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PureWhite,
                    contentColor = PureBlack,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("live_voice_start_button"),
            ) {
                when {
                    isConnecting -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = PureBlack,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Connecting... (Tap to Cancel)", fontWeight = FontWeight.Bold)
                    }
                    isActive -> {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("End Live Conversation", fontWeight = FontWeight.Bold)
                    }
                    else -> {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Start Live Voice ($selectedVoice)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveTurnCard(speaker: String, text: String, isLive: Boolean) {
    val isModel = speaker.startsWith("GEMINI")
    HudCard(borderColor = if (isLive || isModel) HudBorderBright else HudBorder) {
        Text(
            text = speaker,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (isModel) PureWhite else SilverAccent,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary,
        )
    }
}

@Composable
private fun LiveAudioPulseRing(isActive: Boolean, isConnecting: Boolean) {
    val transition = rememberInfiniteTransition(label = "live_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 850 else 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    Canvas(modifier = Modifier.size(96.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = size.minDimension * 0.32f
        val ringRadius = baseRadius * (if (isActive || isConnecting) pulse * 1.25f else 1.0f)

        drawCircle(
            color = PureWhite.copy(alpha = if (isActive) 0.25f else 0.12f),
            radius = ringRadius * 1.15f,
            center = center,
            style = Stroke(width = 2.dp.toPx()),
        )
        drawCircle(
            color = PureWhite.copy(alpha = if (isActive) 0.9f else 0.4f),
            radius = baseRadius,
            center = center,
            style = Stroke(width = if (isActive) 3.dp.toPx() else 1.5.dp.toPx()),
        )
        drawCircle(
            color = if (isActive) PureWhite else MidnightCard,
            radius = baseRadius * 0.42f,
            center = center,
        )
    }
}
