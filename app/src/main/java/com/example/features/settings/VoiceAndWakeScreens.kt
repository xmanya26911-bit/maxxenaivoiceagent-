package com.example.features.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.settings.MaxxenSettings
import com.example.core.settings.PersonalityTone
import com.example.core.settings.SttLanguageMode
import com.example.core.voice.TtsVoiceOption
import com.example.core.wakeword.WakePhrase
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceConfigScreen(
    settings: MaxxenSettings,
    availableVoices: List<TtsVoiceOption>,
    onBack: () -> Unit,
    onSaveVoice: (
        rate: Float,
        pitch: Float,
        voiceName: String,
        languageMode: SttLanguageMode,
        personalityTone: PersonalityTone,
        continuousVoiceLoop: Boolean,
    ) -> Unit,
    onTestVoice: () -> Unit,
) {
    var rate by remember(settings.ttsSpeechRate) { mutableFloatStateOf(settings.ttsSpeechRate) }
    var pitch by remember(settings.ttsPitch) { mutableFloatStateOf(settings.ttsPitch) }
    var selectedVoice by remember(settings.ttsVoiceName) { mutableStateOf(settings.ttsVoiceName) }
    var sttMode by remember(settings.sttLanguageMode) { mutableStateOf(settings.sttLanguageMode) }
    var tone by remember(settings.personalityTone) { mutableStateOf(settings.personalityTone) }
    var continuousLoop by remember(settings.continuousVoiceLoop) { mutableStateOf(settings.continuousVoiceLoop) }

    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = MidnightCard,
        labelColor = TextSecondary,
        selectedContainerColor = PureWhite,
        selectedLabelColor = PureBlack,
    )
    val sliderColors = SliderDefaults.colors(
        thumbColor = PureWhite,
        activeTrackColor = PureWhite,
        inactiveTrackColor = HudBorder,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .navigationBarsPadding(),
    ) {
        HudTopBar(
            title = "Voice & Language",
            subtitle = "Speech Recognition, Hindi/Hinglish & TTS",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .widthIn(max = 660.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HudCard {
                HudSectionHeader("Speech Recognition Language")
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Hindi and Hinglish commands are automatically normalized on-device before AI reasoning.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SttLanguageMode.entries.forEach { mode ->
                        FilterChip(
                            selected = sttMode == mode,
                            onClick = { sttMode = mode },
                            label = { Text(mode.label) },
                            colors = chipColors,
                        )
                    }
                }
            }

            HudCard(borderColor = HudBorderBright) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Continuous Hands-Free Loop",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                        )
                        Text(
                            text = "Automatically reopen the mic right after MAXXEN replies. Say \"stop\" or pause silently to exit.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                    Switch(
                        checked = continuousLoop,
                        onCheckedChange = {
                            continuousLoop = it
                            onSaveVoice(rate, pitch, selectedVoice, sttMode, tone, it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PureBlack,
                            checkedTrackColor = PureWhite,
                            uncheckedThumbColor = SilverAccent,
                            uncheckedTrackColor = MidnightCard,
                            uncheckedBorderColor = HudBorderBright,
                        ),
                        modifier = Modifier.testTag("voice_continuous_loop_switch"),
                    )
                }
            }

            HudCard {
                HudSectionHeader("Assistant Personality")
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PersonalityTone.entries.forEach { item ->
                        FilterChip(
                            selected = tone == item,
                            onClick = { tone = item },
                            label = { Text(item.label) },
                            colors = chipColors,
                        )
                    }
                }
            }

            HudCard {
                HudSectionHeader("Text-to-Speech Synthesis")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Speaking Speed: ${"%.2f".format(rate)}x",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
                Slider(
                    value = rate,
                    onValueChange = { rate = it },
                    valueRange = 0.6f..1.8f,
                    colors = sliderColors,
                )
                Text(
                    text = "Voice Pitch: ${"%.2f".format(pitch)}x",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
                Slider(
                    value = pitch,
                    onValueChange = { pitch = it },
                    valueRange = 0.7f..1.4f,
                    colors = sliderColors,
                )

                if (availableVoices.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "System Voices",
                        style = MaterialTheme.typography.labelMedium,
                        color = PureWhite,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = selectedVoice.isBlank(),
                            onClick = { selectedVoice = "" },
                            label = { Text("System Default") },
                            colors = chipColors,
                        )
                        availableVoices.take(8).forEach { v ->
                            FilterChip(
                                selected = selectedVoice == v.name,
                                onClick = { selectedVoice = v.name },
                                label = { Text(v.displayLabel) },
                                colors = chipColors,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        onSaveVoice(rate, pitch, selectedVoice, sttMode, tone, continuousLoop)
                        onTestVoice()
                    },
                    border = BorderStroke(1.dp, HudBorderBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("voice_test_button"),
                ) {
                    Icon(Icons.Default.VolumeUp, contentDescription = "Test voice", tint = PureWhite)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Test Assistant Voice", color = PureWhite)
                }
            }

            Button(
                onClick = { onSaveVoice(rate, pitch, selectedVoice, sttMode, tone, continuousLoop) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PureWhite,
                    contentColor = PureBlack,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("voice_save_button"),
            ) {
                Text("Save Voice Configuration", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
fun WakeWordSettingsScreen(
    settings: MaxxenSettings,
    isWakeServiceActive: Boolean,
    wakeStatusDetail: String,
    calibrationMessage: String?,
    onBack: () -> Unit,
    onUpdateWakeConfig: (enabled: Boolean, sensitivity: Float, timeoutSeconds: Int) -> Unit,
    onCalibratePhrase: (WakePhrase) -> Unit,
) {
    var enabled by remember(settings.wakeWordEnabled) { mutableStateOf(settings.wakeWordEnabled) }
    var sensitivity by remember(settings.wakeSensitivity) { mutableFloatStateOf(settings.wakeSensitivity) }
    var timeoutSeconds by remember(settings.wakeTimeoutSeconds) { mutableIntStateOf(settings.wakeTimeoutSeconds) }

    val sliderColors = SliderDefaults.colors(
        thumbColor = PureWhite,
        activeTrackColor = PureWhite,
        inactiveTrackColor = HudBorder,
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .navigationBarsPadding(),
    ) {
        HudTopBar(
            title = "Wake-Word Engine",
            subtitle = "MAXXEN & HELLO AI • Local VAD",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .widthIn(max = 660.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HudCard(borderColor = HudBorderBright) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Background Wake-Word Service",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                        )
                        Text(
                            text = wakeStatusDetail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = {
                            enabled = it
                            onUpdateWakeConfig(it, sensitivity, timeoutSeconds)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PureBlack,
                            checkedTrackColor = PureWhite,
                            uncheckedThumbColor = SilverAccent,
                            uncheckedTrackColor = MidnightCard,
                            uncheckedBorderColor = HudBorderBright,
                        ),
                        modifier = Modifier.testTag("wake_enable_switch"),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudStatusChip(
                        label = if (isWakeServiceActive) "FGS ACTIVE" else "FGS STOPPED",
                        accent = if (isWakeServiceActive) PureWhite else TextMuted,
                        pulsingDot = isWakeServiceActive,
                        inverted = isWakeServiceActive,
                    )
                    HudStatusChip(
                        label = "TTS ECHO GUARD ON",
                        accent = SilverAccent,
                    )
                }
            }

            HudCard {
                HudSectionHeader("Detection Tuning")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Microphone Sensitivity: ${(sensitivity * 100).toInt()}%",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
                Slider(
                    value = sensitivity,
                    onValueChange = { sensitivity = it },
                    valueRange = 0.2f..0.95f,
                    colors = sliderColors,
                )
                Text(
                    text = "Activation Timeout: ${timeoutSeconds}s",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
                Slider(
                    value = timeoutSeconds.toFloat(),
                    onValueChange = { timeoutSeconds = it.toInt() },
                    valueRange = 5f..30f,
                    colors = sliderColors,
                )
                Button(
                    onClick = { onUpdateWakeConfig(enabled, sensitivity, timeoutSeconds) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PureWhite,
                        contentColor = PureBlack,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("wake_apply_tuning_button"),
                ) {
                    Text("Apply Wake-Word Settings", fontWeight = FontWeight.Bold)
                }
            }

            HudCard {
                HudSectionHeader("Voice Calibration")
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Record a short 2-second sample for each wake phrase so local VAD adapts to your voice volume and room noise floor.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { onCalibratePhrase(WakePhrase.MAXXEN) },
                        border = BorderStroke(1.dp, HudBorderBright),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("calibrate_maxxen_button"),
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = PureWhite)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (settings.maxxenCalibrated) "Re-Calibrate \"MAXXEN\"" else "Calibrate \"MAXXEN\"",
                            color = PureWhite,
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = { onCalibratePhrase(WakePhrase.HELLO_AI) },
                        border = BorderStroke(1.dp, HudBorderBright),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("calibrate_hello_ai_button"),
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = PureWhite)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (settings.helloAiCalibrated) "Re-Calibrate \"HELLO AI\"" else "Calibrate \"HELLO AI\"",
                            color = PureWhite,
                            maxLines = 1,
                        )
                    }
                }
                if (!calibrationMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = calibrationMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PureWhite,
                    )
                }
            }

            HudCard(borderColor = HudBorder) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = "Platform limitations", tint = SilverAccent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Android Background & OEM Limitations",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Wake-word monitoring runs inside a visible Foreground Microphone Service. No background audio is uploaded. Note that Android 14+ restricts starting microphone foreground services silently from the background after a force-stop or reboot, and aggressive OEM battery savers may pause background services unless exempted in Android battery settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
