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
import androidx.compose.material.icons.filled.Assistant
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.database.AppUsageEntity
import com.example.core.database.AutomationAuditEntity
import com.example.core.firebase.CloudMemoryDoc
import com.example.core.firebase.CloudRoutineDoc
import com.example.core.firebase.CloudTranscriptDoc
import com.example.core.firebase.UiState
import com.example.core.permissions.PermissionSnapshot
import com.example.core.settings.MaxxenSettings
import com.example.core.update.AppUpdateState
import com.example.core.workspace.WorkspaceConnectionState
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
    updateState: AppUpdateState,
    workspaceState: WorkspaceConnectionState,
    cloudAccountLabel: String? = null,
    cloudMemoriesState: UiState<List<CloudMemoryDoc>> = UiState.Loading,
    cloudRoutinesState: UiState<List<CloudRoutineDoc>> = UiState.Loading,
    cloudTranscriptsState: UiState<List<CloudTranscriptDoc>> = UiState.Loading,
    isCloudSyncing: Boolean = false,
    cloudSyncMessage: String? = null,
    onSyncNow: () -> Unit = {},
    onSignOut: () -> Unit = {},
    routineCount: Int,
    activeTimerCount: Int,
    topApps: List<AppUsageEntity>,
    recentAudits: List<AutomationAuditEntity>,
    onBack: () -> Unit,
    onRunQuickCommand: (String) -> Unit,
    onRunMorningBriefing: () -> Unit,
    onConnectGoogleWorkspace: () -> Unit,
    onDisconnectGoogleWorkspace: () -> Unit,
    onRequestDefaultAssistantRole: () -> Unit,
    onCheckForUpdates: (customFeedUrl: String) -> Unit,
    onToggleAutoUpdate: (enabled: Boolean, customFeedUrl: String) -> Unit,
    onStartPlayUpdate: () -> Unit,
    onCompletePlayUpdate: () -> Unit,
    onOpenExternalUpdateUrl: (String?) -> Unit,
    onNavigateRoutines: () -> Unit,
    onNavigateLiveVoice: () -> Unit,
    onNavigateTranscribe: () -> Unit,
    onNavigateVision: () -> Unit,
    onNavigateInterpreter: () -> Unit,
    onRequestPinQuickSettingsTile: (() -> Unit)? = null,
    onNavigateConversationHistory: () -> Unit,
    onNavigatePermissions: () -> Unit,
    onNavigateAiConfig: () -> Unit,
    onNavigateVoiceConfig: () -> Unit,
    onNavigateWakeSettings: () -> Unit,
    onNavigateAutomationHistory: () -> Unit,
    onNavigatePrivacy: () -> Unit,
) {
    val grantedCount = permissionSnapshot.grantedCount
    val totalCount = permissionSnapshot.totalCount
    var autoUpdateEnabled by remember(settings.autoUpdateEnabled) { mutableStateOf(settings.autoUpdateEnabled) }
    var feedUrlInput by remember(settings.updateManifestUrl) { mutableStateOf(settings.updateManifestUrl) }
    var showFeedEditor by remember { mutableStateOf(false) }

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
                        label = if (hasApiKey) "AI LINKED" else "CUSTOM / KEYLESS",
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
                        label = if (permissionSnapshot.isDefaultAssistant) "DEFAULT ASSISTANT" else "ASSISTANT UNSET",
                        accent = if (permissionSnapshot.isDefaultAssistant) PureWhite else SilverAccent,
                    )
                    HudStatusChip(
                        label = "PERMISSIONS $grantedCount/$totalCount",
                        accent = SilverAccent,
                    )
                }
            }

            // Google Workspace (Calendar, Gmail, Tasks) OAuth Card
            HudCard(
                borderColor = HudBorderBright,
                modifier = Modifier.testTag("dashboard_workspace_card"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HudSectionHeader("Google Workspace")
                    HudStatusChip(
                        label = if (workspaceState.isConnected) "CONNECTED" else "OFFLINE",
                        accent = PureWhite,
                        inverted = workspaceState.isConnected,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = workspaceState.accountEmail?.let { "Account: $it • Calendar, Gmail & Tasks active" }
                        ?: workspaceState.statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (workspaceState.isConnected) TextPrimary else TextSecondary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (workspaceState.isConnected) {
                        Button(
                            onClick = onRunMorningBriefing,
                            colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = PureBlack),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("dashboard_morning_briefing_button"),
                        ) {
                            Icon(Icons.Default.WbSunny, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Briefing", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onDisconnectGoogleWorkspace,
                            border = BorderStroke(1.dp, HudBorderBright),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dashboard_workspace_disconnect_button"),
                        ) {
                            Text("Disconnect", color = TextSecondary)
                        }
                    } else {
                        Button(
                            onClick = onConnectGoogleWorkspace,
                            enabled = !workspaceState.isAuthorizing,
                            colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = PureBlack),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("dashboard_workspace_connect_button"),
                        ) {
                            Text(
                                text = if (workspaceState.isAuthorizing) "Connecting..." else "Connect Google Workspace",
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        OutlinedButton(
                            onClick = onRunMorningBriefing,
                            border = BorderStroke(1.dp, HudBorderBright),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dashboard_morning_briefing_button"),
                        ) {
                            Text("Briefing", color = PureWhite)
                        }
                    }
                }
            }

            if (cloudAccountLabel != null) {
                val syncedMemCount = (cloudMemoriesState as? UiState.Success)?.data?.size ?: 0
                val syncedRoutineCount = (cloudRoutinesState as? UiState.Success)?.data?.size ?: 0
                val syncedTranscriptCount = (cloudTranscriptsState as? UiState.Success)?.data?.size ?: 0
                val cloudError = (cloudRoutinesState as? UiState.Error)?.message
                    ?: (cloudMemoriesState as? UiState.Error)?.message
                    ?: (cloudTranscriptsState as? UiState.Error)?.message
                val chipLabel = when {
                    isCloudSyncing -> "SYNCING"
                    cloudError != null -> "SYNC ERROR"
                    cloudRoutinesState is UiState.Success -> "LIVE SYNC"
                    else -> "CONNECTING"
                }

                HudCard(
                    borderColor = HudBorderBright,
                    modifier = Modifier.testTag("dashboard_firebase_card"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HudSectionHeader("Firebase Cloud Sync")
                        HudStatusChip(
                            label = chipLabel,
                            accent = PureWhite,
                            pulsingDot = isCloudSyncing,
                            inverted = cloudError == null && cloudRoutinesState is UiState.Success,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = cloudError
                            ?: "Signed in: $cloudAccountLabel • $syncedRoutineCount routines, $syncedMemCount memories, $syncedTranscriptCount transcripts",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (cloudError != null) PureWhite else TextPrimary,
                    )
                    if (!cloudSyncMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = cloudSyncMessage,
                            style = MaterialTheme.typography.labelMedium,
                            color = SilverAccent,
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSyncNow,
                            enabled = !isCloudSyncing,
                            colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = PureBlack),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("dashboard_cloud_sync_button"),
                        ) {
                            Text(
                                text = if (isCloudSyncing) "Syncing..." else "Sync Now",
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            border = BorderStroke(1.dp, HudBorderBright),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("dashboard_sign_out_button"),
                        ) {
                            Text("Sign Out", color = TextSecondary)
                        }
                    }
                }
            }

            // Auto-Update & App Releases Card
            HudCard(
                borderColor = HudBorderBright,
                modifier = Modifier.testTag("dashboard_update_card"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        HudSectionHeader("Auto-Update & App Version")
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Installed: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                        )
                    }
                    Switch(
                        checked = autoUpdateEnabled,
                        onCheckedChange = {
                            autoUpdateEnabled = it
                            onToggleAutoUpdate(it, feedUrlInput)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PureBlack,
                            checkedTrackColor = PureWhite,
                            uncheckedThumbColor = SilverAccent,
                            uncheckedTrackColor = MidnightCard,
                            uncheckedBorderColor = HudBorderBright,
                        ),
                        modifier = Modifier.testTag("dashboard_auto_update_switch"),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when (updateState) {
                        AppUpdateState.Idle -> "Auto-check on launch is ${if (autoUpdateEnabled) "enabled" else "paused"}. Tap Auto Update to verify Google Play or HTTPS release feeds."
                        AppUpdateState.Checking -> "Checking Google Play & release manifest for updates..."
                        is AppUpdateState.UpToDate -> updateState.detail
                        is AppUpdateState.PlayUpdateAvailable -> "Google Play update available (Build ${updateState.availableVersionCode})."
                        is AppUpdateState.PlayUpdateDownloading -> "Downloading Play Store update (${updateState.progressPercent}%)..."
                        AppUpdateState.PlayUpdateDownloaded -> "Update downloaded and ready to restart & apply."
                        is AppUpdateState.ReleaseFeedUpdateAvailable -> "New release v${updateState.latestVersionName} (#${updateState.latestVersionCode}): ${updateState.releaseNotes}"
                        is AppUpdateState.Error -> updateState.message
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (updateState is AppUpdateState.PlayUpdateAvailable ||
                        updateState is AppUpdateState.PlayUpdateDownloaded ||
                        updateState is AppUpdateState.ReleaseFeedUpdateAvailable
                    ) {
                        PureWhite
                    } else {
                        TextSecondary
                    },
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onCheckForUpdates(feedUrlInput) },
                        enabled = updateState !is AppUpdateState.Checking,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PureWhite,
                            contentColor = PureBlack,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("dashboard_auto_update_button"),
                    ) {
                        if (updateState is AppUpdateState.Checking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = PureBlack,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Checking...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Auto Update", fontWeight = FontWeight.Bold)
                        }
                    }

                    when (updateState) {
                        is AppUpdateState.PlayUpdateAvailable -> {
                            OutlinedButton(
                                onClick = onStartPlayUpdate,
                                border = BorderStroke(1.dp, PureWhite),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_install_play_update_button"),
                            ) {
                                Text("Install", color = PureWhite)
                            }
                        }
                        AppUpdateState.PlayUpdateDownloaded -> {
                            OutlinedButton(
                                onClick = onCompletePlayUpdate,
                                border = BorderStroke(1.dp, PureWhite),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_restart_update_button"),
                            ) {
                                Text("Restart & Apply", color = PureWhite)
                            }
                        }
                        is AppUpdateState.ReleaseFeedUpdateAvailable -> {
                            OutlinedButton(
                                onClick = { onOpenExternalUpdateUrl(updateState.releaseUrl) },
                                border = BorderStroke(1.dp, PureWhite),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("dashboard_open_release_button"),
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Open Release", color = PureWhite)
                            }
                        }
                        else -> Unit
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { showFeedEditor = !showFeedEditor }) {
                        Text(
                            text = if (showFeedEditor) "Hide Release Feed URL" else "Custom HTTPS Release Feed",
                            color = SilverAccent,
                        )
                    }
                    TextButton(onClick = { onOpenExternalUpdateUrl(null) }) {
                        Text("Store Page", color = PureWhite)
                    }
                }

                if (showFeedEditor) {
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = feedUrlInput,
                        onValueChange = { feedUrlInput = it },
                        label = { Text("HTTPS JSON Manifest / GitHub Releases URL") },
                        placeholder = { Text("https://example.com/maxxenvoice/latest.json", color = TextMuted) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PureWhite,
                            unfocusedBorderColor = HudBorderBright,
                            focusedLabelColor = PureWhite,
                            unfocusedLabelColor = TextSecondary,
                            focusedTextColor = PureWhite,
                            unfocusedTextColor = PureWhite,
                            cursorColor = PureWhite,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_update_feed_input"),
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
                    if (!permissionSnapshot.isDefaultAssistant) {
                        AssistChip(
                            onClick = onRequestDefaultAssistantRole,
                            leadingIcon = { Icon(Icons.Default.Assistant, contentDescription = null, tint = PureWhite) },
                            label = { Text("Set Default Assistant") },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MidnightCard,
                                labelColor = PureWhite,
                            ),
                            border = BorderStroke(1.dp, PureWhite),
                        )
                    }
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
                    AssistChip(
                        onClick = { onRunQuickCommand("Turn on Do Not Disturb mode") },
                        label = { Text("DND On") },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MidnightCard,
                            labelColor = PureWhite,
                        ),
                        border = BorderStroke(1.dp, HudBorder),
                    )
                    AssistChip(
                        onClick = { onRunQuickCommand("Turn off Do Not Disturb mode") },
                        label = { Text("DND Off") },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MidnightCard,
                            labelColor = TextSecondary,
                        ),
                        border = BorderStroke(1.dp, HudBorder),
                    )
                    if (onRequestPinQuickSettingsTile != null) {
                        AssistChip(
                            onClick = onRequestPinQuickSettingsTile,
                            label = { Text("Pin Quick Tile") },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MidnightCard,
                                labelColor = PureWhite,
                            ),
                            border = BorderStroke(1.dp, HudBorderBright),
                            modifier = Modifier.testTag("dashboard_pin_tile_chip"),
                        )
                    }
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
                icon = Icons.Default.GraphicEq,
                title = "Gemini Live Voice",
                subtitle = "Real-time bidirectional voice conversation (gemini-4-live)",
                testTag = "nav_live_voice",
                onClick = onNavigateLiveVoice,
            )
            ConsoleNavTile(
                icon = Icons.Default.Subtitles,
                title = "Audio Transcriber",
                subtitle = "Record voice notes or pick audio files for AI transcription",
                testTag = "nav_transcribe",
                onClick = onNavigateTranscribe,
            )
            ConsoleNavTile(
                icon = Icons.Default.CameraAlt,
                title = "Camera Vision & OCR Studio",
                subtitle = "Live CameraX capture, Photo Picker Q&A & offline ML Kit OCR",
                testTag = "nav_vision",
                onClick = onNavigateVision,
            )
            ConsoleNavTile(
                icon = Icons.Default.Translate,
                title = "Live Voice Interpreter",
                subtitle = "Real-time bilingual speech translator (${settings.interpreterTargetLanguage})",
                testTag = "nav_interpreter",
                onClick = onNavigateInterpreter,
            )
            ConsoleNavTile(
                icon = Icons.Default.Schedule,
                title = "Routines & Live Timers",
                subtitle = "$routineCount saved routines • $activeTimerCount active countdown(s)",
                testTag = "nav_routines",
                onClick = onNavigateRoutines,
            )
            ConsoleNavTile(
                icon = Icons.Default.History,
                title = "Conversation History",
                subtitle = "Sessions, multilingual transcripts & context restore",
                testTag = "nav_conversation_history",
                onClick = onNavigateConversationHistory,
            )
            ConsoleNavTile(
                icon = Icons.Default.Security,
                title = "Permissions & Assistant Role",
                subtitle = "$grantedCount of $totalCount active (Default Assistant, Mic, Battery, Access)",
                testTag = "nav_permissions",
                onClick = onNavigatePermissions,
            )
            ConsoleNavTile(
                icon = Icons.Default.Memory,
                title = "AI & API Configuration",
                subtitle = "${settings.baseUrl.removePrefix("https://").removePrefix("http://").substringBefore('/')} • ${settings.modelId.substringAfterLast('/')}",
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
