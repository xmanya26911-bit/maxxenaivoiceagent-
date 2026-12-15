package com.example.features.transcribe

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.ai.AudioTranscriptionUiState
import com.example.core.ai.StructuredAudioTranscript
import com.example.core.firebase.CloudTranscriptDoc
import com.example.core.firebase.UiState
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
fun AudioTranscribeScreen(
    uiState: AudioTranscriptionUiState,
    isRecording: Boolean,
    elapsedMs: Long,
    amplitude: Float,
    cloudTranscriptsState: UiState<List<CloudTranscriptDoc>> = UiState.Success(emptyList()),
    isSavingToCloud: Boolean = false,
    cloudStatusNotice: String? = null,
    onBack: () -> Unit,
    onStartRecording: () -> Unit,
    onStopAndTranscribe: (includeTimestamps: Boolean) -> Unit,
    onTranscribePickedUri: (uri: Uri, includeTimestamps: Boolean) -> Unit,
    onReadAloud: (String) -> Unit,
    onSendToAssistant: (String) -> Unit,
    onSaveToCloud: (StructuredAudioTranscript) -> Unit = {},
    onDeleteCloudTranscript: (String) -> Unit = {},
    onClearResult: () -> Unit,
) {
    val context = LocalContext.current
    var includeTimestamps by remember { mutableStateOf(true) }
    var permissionNotice by remember { mutableStateOf<String?>(null) }
    var clipboardNotice by remember { mutableStateOf<String?>(null) }

    var hasMicPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPerm = granted
        if (granted) {
            permissionNotice = null
            onStartRecording()
        } else {
            permissionNotice = "Microphone permission denied. You can still pick an audio file below."
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            clipboardNotice = null
            onTranscribePickedUri(uri, includeTimestamps)
        }
    }

    val isBusy = uiState is AudioTranscriptionUiState.Loading || uiState is AudioTranscriptionUiState.Streaming

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .navigationBarsPadding(),
    ) {
        HudTopBar(
            title = "Audio Transcriber",
            subtitle = "Voice Notes & Audio Files • Gemini AI Logic",
            onBack = onBack,
            trailingAction = {
                if (uiState !is AudioTranscriptionUiState.Idle) {
                    IconButton(
                        onClick = {
                            clipboardNotice = null
                            onClearResult()
                        },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear transcript", tint = PureWhite)
                    }
                }
            },
        )

        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HudCard(borderColor = HudBorderBright) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        HudSectionHeader("Record & Transcribe")
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isRecording) {
                                "Recording 16kHz PCM audio • ${formatDurationMs(elapsedMs)}"
                            } else {
                                "Record any voice memo, lecture, or meeting note and transcribe it with summary & action items."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isRecording) PureWhite else TextSecondary,
                        )
                    }
                    HudStatusChip(
                        label = if (isRecording) "REC" else "READY",
                        accent = PureWhite,
                        pulsingDot = isRecording,
                        inverted = isRecording,
                    )
                }

                if (isRecording) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(MidnightCard),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(amplitude.coerceIn(0.06f, 1f))
                                .height(8.dp)
                                .background(PureWhite),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Include Timestamps & Speaker Labels",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    Switch(
                        checked = includeTimestamps,
                        onCheckedChange = { includeTimestamps = it },
                        enabled = !isRecording && !isBusy,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PureBlack,
                            checkedTrackColor = PureWhite,
                            uncheckedThumbColor = SilverAccent,
                            uncheckedTrackColor = MidnightCard,
                            uncheckedBorderColor = HudBorderBright,
                        ),
                        modifier = Modifier.testTag("transcribe_timestamps_switch"),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        clipboardNotice = null
                        if (isRecording) {
                            onStopAndTranscribe(includeTimestamps)
                        } else if (hasMicPerm) {
                            permissionNotice = null
                            onStartRecording()
                        } else {
                            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = PureBlack),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("transcribe_record_button"),
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isRecording) "Stop & Transcribe (${formatDurationMs(elapsedMs)})" else "Record Audio Note",
                        fontWeight = FontWeight.Bold,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                    enabled = !isRecording && !isBusy,
                    border = BorderStroke(1.dp, HudBorderBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("transcribe_pick_file_button"),
                ) {
                    Icon(Icons.Default.AudioFile, contentDescription = null, tint = PureWhite)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pick Audio File (MP3 / WAV / M4A)", color = PureWhite, fontWeight = FontWeight.SemiBold)
                }
            }

            if (!permissionNotice.isNullOrBlank()) {
                HudCard(borderColor = PureWhite) {
                    Text(permissionNotice.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                }
            }

            when (uiState) {
                AudioTranscriptionUiState.Idle -> Unit
                is AudioTranscriptionUiState.Loading -> {
                    HudCard(borderColor = HudBorderBright) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = PureWhite,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Transcribing ${uiState.sourceLabel} via Gemini AI Logic...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PureWhite,
                            )
                        }
                    }
                }
                is AudioTranscriptionUiState.Streaming -> {
                    HudCard(borderColor = HudBorderBright) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HudSectionHeader("Streaming Transcript", modifier = Modifier.weight(1f))
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = PureWhite,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = uiState.partialText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
                is AudioTranscriptionUiState.Error -> {
                    HudCard(borderColor = PureWhite) {
                        HudSectionHeader("Transcription Error")
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = uiState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = PureWhite,
                        )
                    }
                }
                is AudioTranscriptionUiState.Success -> {
                    val res = uiState.result
                    HudCard(borderColor = HudBorderBright) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HudSectionHeader(res.sourceLabel, modifier = Modifier.weight(1f))
                            HudStatusChip(
                                label = res.detectedLanguage.uppercase(),
                                accent = PureWhite,
                                inverted = true,
                            )
                        }

                        if (res.summary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("SUMMARY", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(res.summary, style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text("TRANSCRIPT", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = res.verbatimTranscript.ifBlank { "(No speech detected in audio)" },
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary,
                        )

                        if (res.segments.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("TIMESTAMPED SEGMENTS", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Spacer(modifier = Modifier.height(4.dp))
                            res.segments.forEach { seg ->
                                Text("• $seg", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }

                        if (res.actionItems.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("ACTION ITEMS", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Spacer(modifier = Modifier.height(4.dp))
                            res.actionItems.forEach { item ->
                                Text("• $item", style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("MAXXEN Transcript", res.verbatimTranscript))
                                    clipboardNotice = "Transcript copied to clipboard."
                                },
                                border = BorderStroke(1.dp, HudBorderBright),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy", color = PureWhite)
                            }
                            OutlinedButton(
                                onClick = { onReadAloud(res.verbatimTranscript.ifBlank { res.summary }) },
                                border = BorderStroke(1.dp, HudBorderBright),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Speak", color = PureWhite)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val textForAssistant = buildString {
                                    append("Here is an audio transcript (${res.sourceLabel}):\n")
                                    append(res.verbatimTranscript.ifBlank { res.summary })
                                }
                                onSendToAssistant(textForAssistant)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = PureBlack),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("transcribe_send_assistant_button"),
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ask MAXXEN About This Transcript", fontWeight = FontWeight.Bold)
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onSaveToCloud(res) },
                            enabled = !isSavingToCloud,
                            border = BorderStroke(1.dp, HudBorderBright),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("transcribe_save_cloud_button"),
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isSavingToCloud) "Saving to Firebase Cloud..." else "Save Transcript to Firebase Cloud",
                                color = PureWhite,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        if (!clipboardNotice.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(clipboardNotice.orEmpty(), style = MaterialTheme.typography.labelMedium, color = SilverAccent)
                        }
                        if (!cloudStatusNotice.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(cloudStatusNotice, style = MaterialTheme.typography.labelMedium, color = PureWhite)
                        }
                    }
                }
            }

            when (cloudTranscriptsState) {
                UiState.Loading -> Unit
                is UiState.Error -> {
                    HudCard(borderColor = HudBorder) {
                        HudSectionHeader("Cloud Transcripts")
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(cloudTranscriptsState.message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
                is UiState.Success -> {
                    if (cloudTranscriptsState.data.isNotEmpty()) {
                        HudCard(borderColor = HudBorderBright) {
                            HudSectionHeader("Saved Cloud Transcripts (${cloudTranscriptsState.data.size})")
                            Spacer(modifier = Modifier.height(8.dp))
                            cloudTranscriptsState.data.take(10).forEach { saved ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${saved.sourceLabel} • ${saved.detectedLanguage}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = PureWhite,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = saved.summary.ifBlank { saved.verbatimTranscript }.take(140),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteCloudTranscript(saved.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Delete ${saved.sourceLabel}",
                                            tint = TextMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60
    val secs = totalSec % 60
    return "%02d:%02d".format(mins, secs)
}
