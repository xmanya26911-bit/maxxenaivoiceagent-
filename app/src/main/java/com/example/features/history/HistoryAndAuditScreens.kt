package com.example.features.history

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.database.AutomationAuditEntity
import com.example.core.database.ChatMessageEntity
import com.example.core.database.ConversationSessionEntity
import com.example.features.common.HudCard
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConversationHistoryScreen(
    sessions: List<ConversationSessionEntity>,
    activeSessionId: String,
    messages: List<ChatMessageEntity>,
    onBack: () -> Unit,
    onSelectSession: (String) -> Unit,
    onNewSession: () -> Unit,
    onClearHistory: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .navigationBarsPadding(),
    ) {
        HudTopBar(
            title = "Conversation History",
            subtitle = "${sessions.size} local sessions stored",
            onBack = onBack,
            trailingAction = {
                Row {
                    IconButton(
                        onClick = onNewSession,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("history_new_session_button"),
                    ) {
                        Icon(Icons.Default.AddComment, contentDescription = "New session", tint = PureWhite)
                    }
                    IconButton(
                        onClick = onClearHistory,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("history_clear_button"),
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear history", tint = SilverAccent)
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
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (sessions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sessions.forEach { session ->
                        FilterChip(
                            selected = session.id == activeSessionId,
                            onClick = { onSelectSession(session.id) },
                            label = { Text(session.title) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MidnightCard,
                                labelColor = TextSecondary,
                                selectedContainerColor = PureWhite,
                                selectedLabelColor = PureBlack,
                            ),
                        )
                    }
                }
            }

            if (messages.isEmpty()) {
                HudCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.History, contentDescription = null, tint = PureWhite)
                        Spacer(modifier = Modifier.padding(horizontal = 6.dp))
                        Text(
                            text = "No messages in this session yet. Speak or type a command from the HUD to begin.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(messages, key = { it.id }) { msg ->
                        val isAssistant = msg.role == "assistant"
                        val border = if (isAssistant) HudBorderBright else HudBorder
                        HudCard(borderColor = border) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                FlowRow(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    HudStatusChip(
                                        label = msg.role.uppercase(),
                                        accent = PureWhite,
                                        inverted = isAssistant,
                                    )
                                    if (msg.detectedLanguage != "en" && msg.role == "user") {
                                        HudStatusChip(
                                            label = msg.detectedLanguage.uppercase(),
                                            accent = SilverAccent,
                                        )
                                    }
                                    msg.toolName?.let { tool ->
                                        HudStatusChip(label = tool, accent = TextSecondary)
                                    }
                                }
                                Text(
                                    text = formatTime(msg.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = msg.rawText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary,
                            )
                            if (msg.normalizedText.isNotBlank() &&
                                !msg.normalizedText.equals(msg.rawText, ignoreCase = true)
                            ) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Normalized: ${msg.normalizedText}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SilverAccent,
                                )
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(14.dp)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationHistoryScreen(
    auditLogs: List<AutomationAuditEntity>,
    onBack: () -> Unit,
    onClearLogs: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .navigationBarsPadding(),
    ) {
        HudTopBar(
            title = "Automation History",
            subtitle = "Validated Android Tool Audit Log",
            onBack = onBack,
            trailingAction = {
                IconButton(
                    onClick = onClearLogs,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("audit_clear_button"),
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear audit logs", tint = SilverAccent)
                }
            },
        )

        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (auditLogs.isEmpty()) {
                HudCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Terminal, contentDescription = null, tint = PureWhite)
                        Spacer(modifier = Modifier.padding(horizontal = 6.dp))
                        Text(
                            text = "No device automation events logged yet. Every tool invocation and safety gate decision appears here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(auditLogs, key = { it.id }) { entry ->
                        val isHighTier = entry.safetyLevel.contains("LEVEL_3") || entry.safetyLevel.contains("LEVEL_2")
                        HudCard(borderColor = if (isHighTier) HudBorderBright else HudBorder) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = entry.toolName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                )
                                Text(
                                    text = formatTime(entry.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                HudStatusChip(
                                    label = entry.safetyLevel.replace("_", " "),
                                    accent = PureWhite,
                                    inverted = entry.safetyLevel.contains("LEVEL_3"),
                                )
                                HudStatusChip(
                                    label = entry.decisionStatus.replace("_", " "),
                                    accent = if (entry.success) PureWhite else TextSecondary,
                                    inverted = entry.success,
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = entry.resultSummary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                            )
                            if (entry.sanitizedArgs != "{}") {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Args: ${entry.sanitizedArgs}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                )
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(14.dp)) }
                }
            }
        }
    }
}

private fun formatTime(millis: Long): String {
    return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(millis))
}
