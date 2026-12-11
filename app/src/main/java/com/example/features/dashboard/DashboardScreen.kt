package com.example.features.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.database.AppUsageEntity
import com.example.core.database.AutomationAuditEntity
import com.example.core.permissions.PermissionSnapshot
import com.example.core.settings.MaxxenSettings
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
fun DashboardScreen(
    settings: MaxxenSettings,
    hasApiKey: Boolean,
    isWakeActive: Boolean,
    telemetrySummary: String,
    permissionSnapshot: PermissionSnapshot,
    topApps: List<AppUsageEntity>,
    recentAudits: List<AutomationAuditEntity>,
    onBack: () -> Unit,
    onRunQuickCommand: (String) -> Unit,
    onNavigateConversationHistory: () -> Unit,
    onNavigatePermissions: () -> Unit,
    onNavigateAiConfig: () -> Unit,
    onNavigateVoiceConfig: () -> Unit,
    onNavigateWakeSettings: () -> Unit,
    onNavigateAutomationHistory: () -> Unit,
    onNavigatePrivacy: () -> Unit,
) {
    val grantedCount = listOf(
        permissionSnapshot.recordAudioGranted,
        permissionSnapshot.notificationsGranted,
        permissionSnapshot.contactsGranted,
        permissionSnapshot.callPhoneGranted,
        permissionSnapshot.accessibilityEnabled,
        permissionSnapshot.notificationListenerEnabled,
        permissionSnapshot.writeSettingsGranted,
        permissionSnapshot.screenCaptureConsentReady,
    ).count { it }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .navigationBarsPadding(),
    ) {
        HudTopBar(
            title = "Command Dashboard",
            subtitle = "System Status & Operational Consoles",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HudCard(borderColor = HudBorderBright) {
                HudSectionHeader("System Telemetry")
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = telemetrySummary,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HudStatusChip(
                        label = if (hasApiKey) "AI LINKED" else "AI UNCONFIGURED",
                        accent = if (hasApiKey) PureWhite else SilverAccent,
                        pulsingDot = hasApiKey,
                        inverted = hasApiKey,
                    )
                    HudStatusChip(
                        label = if (isWakeActive) "WAKE READY" else "WAKE OFF",
                        accent = if (isWakeActive) PureWhite else TextMuted,
                        pulsingDot = isWakeActive,
                    )
                    HudStatusChip(
                        label = "PERMISSIONS $grantedCount/8",
                        accent = SilverAccent,
                    )
                }
            }

            HudCard {
                HudSectionHeader("Instant Phone Controls")
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AssistChip(
                        onClick = { onRunQuickCommand("Turn on the flashlight") },
                        leadingIcon = { Icon(Icons.Default.FlashlightOn, contentDescription = null, tint = PureWhite) },
                        label = { Text("Flashlight On") },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MidnightCard,
                            labelColor = PureWhite,
                        ),
                        border = BorderStroke(1.dp, HudBorderBright),
                    )
                    AssistChip(
                        onClick = { onRunQuickCommand("Turn off the flashlight") },
                        label = { Text("Flashlight Off") },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MidnightCard,
                            labelColor = TextSecondary,
                        ),
                        border = BorderStroke(1.dp, HudBorder),
                    )
                    AssistChip(
                        onClick = { onRunQuickCommand("Open Settings") },
                        label = { Text("Android Settings") },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MidnightCard,
                            labelColor = PureWhite,
                        ),
                        border = BorderStroke(1.dp, HudBorder),
                    )
                    AssistChip(
                        onClick = { onRunQuickCommand("What is my current battery percentage?") },
                        label = { Text("Battery Check") },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MidnightCard,
                            labelColor = PureWhite,
                        ),
                        border = BorderStroke(1.dp, HudBorder),
                    )
                }
            }

            if (topApps.isNotEmpty()) {
                HudCard {
                    HudSectionHeader("Frequently Used Apps")
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        topApps.forEach { app ->
                            AssistChip(
                                onClick = { onRunQuickCommand("Open ${app.appLabel}") },
                                leadingIcon = {
                                    Icon(Icons.Default.Apps, contentDescription = null, tint = SilverAccent)
                                },
                                label = { Text("${app.appLabel} (${app.launchCount})") },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MidnightCard,
                                    labelColor = PureWhite,
                                ),
                                border = BorderStroke(1.dp, HudBorder),
                            )
                        }
                    }
                }
            }

            HudSectionHeader("MAXXENVOICE Consoles")
            ConsoleNavTile(
                icon = Icons.Default.History,
                title = "Conversation History",
                subtitle = "Sessions, multilingual transcripts & context restore",
                testTag = "nav_conversation_history",
                onClick = onNavigateConversationHistory,
            )
            ConsoleNavTile(
                icon = Icons.Default.Security,
                title = "Permissions Manager",
                subtitle = "$grantedCount of 8 capabilities enabled (Mic, Accessibility, Notifications, Screen)",
                testTag = "nav_permissions",
                onClick = onNavigatePermissions,
            )
            ConsoleNavTile(
                icon = Icons.Default.Memory,
                title = "AI Configuration",
                subtitle = "BluesMinds key, ${settings.modelId.substringAfterLast('/')}, diagnostics",
                testTag = "nav_ai_config",
                onClick = onNavigateAiConfig,
            )
            ConsoleNavTile(
                icon = Icons.Default.RecordVoiceOver,
                title = "Voice & Language",
                subtitle = "${settings.sttLanguageMode.label} • Rate ${"%.2f".format(settings.ttsSpeechRate)}x",
                testTag = "nav_voice_config",
                onClick = onNavigateVoiceConfig,
            )
            ConsoleNavTile(
                icon = Icons.Default.Hearing,
                title = "Wake-Word Settings",
                subtitle = "MAXXEN & HELLO AI • Sensitivity ${(settings.wakeSensitivity * 100).toInt()}%",
                testTag = "nav_wake_settings",
                onClick = onNavigateWakeSettings,
            )
            ConsoleNavTile(
                icon = Icons.Default.Terminal,
                title = "Automation History",
                subtitle = "${recentAudits.size} logged tool executions & safety policy checks",
                testTag = "nav_automation_history",
                onClick = onNavigateAutomationHistory,
            )
            ConsoleNavTile(
                icon = Icons.Default.Lock,
                title = "Privacy & Memory Controls",
                subtitle = "Manage stored preferences, clear history, Keystore wipe",
                testTag = "nav_privacy",
                onClick = onNavigatePrivacy,
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ConsoleNavTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = MidnightCard,
        border = BorderStroke(1.dp, HudBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = PureWhite,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open $title",
                tint = TextSecondary,
            )
        }
    }
}
