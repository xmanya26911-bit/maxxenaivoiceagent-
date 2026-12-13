package com.example.features.interpreter

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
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

data class InterpreterTurnUi(
    val id: String,
    val sourceText: String,
    val translatedText: String,
    val targetLanguage: String,
)

private val interpreterLanguages = listOf(
    "Hindi",
    "Hinglish",
    "English",
    "Spanish",
    "French",
    "Japanese",
    "German",
)

@Composable
fun InterpreterScreen(
    targetLanguage: String,
    turns: List<InterpreterTurnUi>,
    isListening: Boolean,
    isTranslating: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onSelectLanguage: (String) -> Unit,
    onListenAndTranslate: () -> Unit,
    onStopAudio: () -> Unit,
    onTranslateText: (String) -> Unit,
    onReplayTranslation: (String) -> Unit,
    onClearHistory: () -> Unit,
) {
    var manualInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        HudTopBar(
            title = "Live Interpreter",
            subtitle = "Real-Time Bilingual Voice Translator",
            onBack = onBack,
            trailingAction = {
                if (turns.isNotEmpty()) {
                    IconButton(
                        onClick = onClearHistory,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear history", tint = PureWhite)
                    }
                }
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
                    HudSectionHeader("Target Language", modifier = Modifier.weight(1f))
                    HudStatusChip(
                        label = "AUTO -> ${targetLanguage.uppercase()}",
                        accent = PureWhite,
                        inverted = true,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    interpreterLanguages.forEach { lang ->
                        FilterChip(
                            selected = targetLanguage.equals(lang, ignoreCase = true),
                            onClick = { onSelectLanguage(lang) },
                            label = { Text(lang) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MidnightCard,
                                labelColor = TextSecondary,
                                selectedContainerColor = PureWhite,
                                selectedLabelColor = PureBlack,
                            ),
                            modifier = Modifier.testTag("interpreter_lang_${lang.lowercase()}"),
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                HudCard(borderColor = PureWhite) {
                    Text(errorMessage, style = MaterialTheme.typography.bodyMedium, color = PureWhite)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (turns.isEmpty()) {
                    item {
                        HudCard(borderColor = HudBorder) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Translate, contentDescription = null, tint = SilverAccent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Speak or type below in any language. MAXXENVOICE will translate it to $targetLanguage and speak it aloud.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }
                items(turns, key = { it.id }) { turn ->
                    HudCard(borderColor = HudBorderBright) {
                        Text(
                            text = "SPOKEN / SOURCE",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = turn.sourceText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = turn.targetLanguage.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = PureWhite,
                            )
                            IconButton(
                                onClick = { onReplayTranslation(turn.translatedText) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VolumeUp,
                                    contentDescription = "Speak translation",
                                    tint = PureWhite,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Text(
                            text = turn.translatedText,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onListenAndTranslate,
                    enabled = !isTranslating,
                    colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = PureBlack),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("interpreter_listen_button"),
                ) {
                    if (isTranslating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = PureBlack,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Translating...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = null,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isListening) "Listening..." else "Speak to Translate",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onStopAudio,
                    border = BorderStroke(1.dp, HudBorderBright),
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text("Stop", color = PureWhite)
                }
            }

            OutlinedTextField(
                value = manualInput,
                onValueChange = { manualInput = it },
                placeholder = { Text("Type phrase to translate...", color = TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        val txt = manualInput.trim()
                        if (txt.isNotEmpty()) {
                            manualInput = ""
                            onTranslateText(txt)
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
                            val txt = manualInput.trim()
                            if (txt.isNotEmpty()) {
                                manualInput = ""
                                onTranslateText(txt)
                            }
                        },
                        enabled = manualInput.isNotBlank() && !isTranslating,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("interpreter_send_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Translate phrase",
                            tint = if (manualInput.isNotBlank()) PureWhite else TextMuted,
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("interpreter_text_input"),
            )
        }
    }
}
