package com.example.features.settings

import android.Manifest
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Assistant
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.database.AssistantMemoryEntity
import com.example.core.permissions.PermissionSnapshot
import com.example.core.settings.MaxxenSettings
import com.example.features.common.HudCard
import com.example.features.common.HudSectionHeader
import com.example.features.common.HudStatusChip
import com.example.features.common.HudTopBar
import com.example.ui.theme.ElevatedHudSurface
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
fun PermissionsManagerScreen(
    snapshot: PermissionSnapshot,
    hasMissingRuntimePermissions: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onGrantAllRuntimePermissions: () -> Unit,
    onRequestRuntimePermission: (String) -> Unit,
    onRequestDefaultAssistantRole: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onOpenDndPolicySettings: () -> Unit,
    onOpenWriteSettings: () -> Unit,
    onRequestScreenCapture: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .navigationBarsPadding(),
    ) {
        HudTopBar(
            title = "Permissions & Assistant Role",
            subtitle = "${snapshot.grantedCount} of ${snapshot.totalCount} Capabilities Active",
            onBack = onBack,
            trailingAction = {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("permissions_refresh_button"),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh status", tint = PureWhite)
                }
            },
        )

        Column(
            modifier = Modifier
                .widthIn(max = 660.dp)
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
                    HudSectionHeader("All Permissions Setup", modifier = Modifier.weight(1f))
                    HudStatusChip(
                        label = "${snapshot.grantedCount}/${snapshot.totalCount} READY",
                        accent = PureWhite,
                        inverted = snapshot.grantedCount == snapshot.totalCount,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Grant all standard Android runtime permissions in one flow, then set MAXXENVOICE as your Default Digital Assistant & exempt battery saver for full background operation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onGrantAllRuntimePermissions,
                    enabled = hasMissingRuntimePermissions,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PureWhite,
                        contentColor = PureBlack,
                        disabledContainerColor = ElevatedHudSurface,
                        disabledContentColor = TextMuted,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("grant_all_permissions_button"),
                ) {
                    Icon(Icons.Default.DoneAll, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (hasMissingRuntimePermissions) {
                            "Grant All Runtime Permissions"
                        } else {
                            "All Runtime Permissions Granted"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            HudSectionHeader("System Assistant & Background Mode")

            PermissionRowCard(
                icon = Icons.Default.Assistant,
                title = "Default Digital Assistant App",
                description = "Lets Android launch MAXXENVOICE automatically on corner swipe, headset assist, or power-button hold—just like Google Assistant.",
                granted = snapshot.isDefaultAssistant,
                actionLabel = if (snapshot.isDefaultAssistant) "Assistant Settings" else "Set as Default Assistant",
                testTag = "set_default_assistant_button",
                onAction = onRequestDefaultAssistantRole,
            )

            PermissionRowCard(
                icon = Icons.Default.BatteryChargingFull,
                title = "Unrestricted Background Battery",
                description = "Recommended so Android battery savers do not kill background wake-word listening (MAXXEN / HELLO AI).",
                granted = snapshot.batteryOptimizationIgnored,
                actionLabel = if (snapshot.batteryOptimizationIgnored) "Manage Battery" else "Allow Unrestricted Battery",
                testTag = "battery_optimization_button",
                onAction = onOpenBatteryOptimizationSettings,
            )

            HudSectionHeader("Runtime Android Permissions")

            PermissionRowCard(
                icon = Icons.Default.Mic,
                title = "Microphone (RECORD_AUDIO)",
                description = "Required for voice commands and local wake-word detection (MAXXEN / HELLO AI).",
                granted = snapshot.recordAudioGranted,
                actionLabel = if (snapshot.recordAudioGranted) "Manage" else "Grant Mic",
                onAction = {
                    if (snapshot.recordAudioGranted) onOpenAppSettings()
                    else onRequestRuntimePermission(Manifest.permission.RECORD_AUDIO)
                },
            )

            PermissionRowCard(
                icon = Icons.Default.CameraAlt,
                title = "Camera Vision (CAMERA)",
                description = "Allows live CameraX capture and offline ML Kit OCR reading inside the Vision tab.",
                granted = snapshot.cameraGranted,
                actionLabel = if (snapshot.cameraGranted) "Manage" else "Grant Camera",
                onAction = {
                    if (snapshot.cameraGranted) onOpenAppSettings()
                    else onRequestRuntimePermission(Manifest.permission.CAMERA)
                },
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionRowCard(
                    icon = Icons.Default.Notifications,
                    title = "Notifications (POST_NOTIFICATIONS)",
                    description = "Required on Android 13+ to display active background microphone status and boot resume notices.",
                    granted = snapshot.notificationsGranted,
                    actionLabel = if (snapshot.notificationsGranted) "Manage" else "Allow Notice",
                    onAction = {
                        if (snapshot.notificationsGranted) onOpenAppSettings()
                        else onRequestRuntimePermission(Manifest.permission.POST_NOTIFICATIONS)
                    },
                )
            }

            PermissionRowCard(
                icon = Icons.Default.Contacts,
                title = "Contacts Search (READ_CONTACTS)",
                description = "Allows looking up recipient numbers before opening SMS, WhatsApp, or phone calls.",
                granted = snapshot.contactsGranted,
                actionLabel = if (snapshot.contactsGranted) "Manage" else "Grant Contacts",
                onAction = {
                    if (snapshot.contactsGranted) onOpenAppSettings()
                    else onRequestRuntimePermission(Manifest.permission.READ_CONTACTS)
                },
            )

            PermissionRowCard(
                icon = Icons.Default.Call,
                title = "Direct Calling (CALL_PHONE)",
                description = "Optional permission for placing confirmed calls directly; otherwise opens the dialer safely.",
                granted = snapshot.callPhoneGranted,
                actionLabel = if (snapshot.callPhoneGranted) "Manage" else "Grant Calling",
                onAction = {
                    if (snapshot.callPhoneGranted) onOpenAppSettings()
                    else onRequestRuntimePermission(Manifest.permission.CALL_PHONE)
                },
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PermissionRowCard(
                    icon = Icons.Default.Bluetooth,
                    title = "Bluetooth Status (BLUETOOTH_CONNECT)",
                    description = "Allows reading Bluetooth adapter and connected audio state cleanly on Android 12+.",
                    granted = snapshot.bluetoothGranted,
                    actionLabel = if (snapshot.bluetoothGranted) "Manage" else "Grant Bluetooth",
                    onAction = {
                        if (snapshot.bluetoothGranted) onOpenAppSettings()
                        else onRequestRuntimePermission(Manifest.permission.BLUETOOTH_CONNECT)
                    },
                )
            }

            HudSectionHeader("Advanced Device & Screen Access")

            PermissionRowCard(
                icon = Icons.Default.AccessibilityNew,
                title = "Accessibility UI Assistant",
                description = "Optional system service to read non-sensitive screen controls, click, scroll, and fill ordinary fields.",
                granted = snapshot.accessibilityEnabled,
                actionLabel = "Open Accessibility Settings",
                onAction = onOpenAccessibilitySettings,
            )

            PermissionRowCard(
                icon = Icons.Default.NotificationsActive,
                title = "Notification Reader Access",
                description = "Optional listener to read incoming non-sensitive notifications aloud. OTPs and passwords are dropped.",
                granted = snapshot.notificationListenerEnabled,
                actionLabel = "Open Notification Access",
                onAction = onOpenNotificationListenerSettings,
            )

            PermissionRowCard(
                icon = Icons.Default.DoNotDisturbOn,
                title = "Do Not Disturb Focus Policy",
                description = "Allows MAXXENVOICE voice commands and Focus routines to toggle Android Do Not Disturb.",
                granted = snapshot.dndPolicyGranted,
                actionLabel = if (snapshot.dndPolicyGranted) "Manage DND Policy" else "Allow DND Control",
                testTag = "dnd_policy_button",
                onAction = onOpenDndPolicySettings,
            )

            PermissionRowCard(
                icon = Icons.Default.Tune,
                title = "Modify System Settings (Brightness)",
                description = "Allows direct screen brightness adjustment instead of opening Display Settings.",
                granted = snapshot.writeSettingsGranted,
                actionLabel = "Open System Write Settings",
                onAction = onOpenWriteSettings,
            )

            PermissionRowCard(
                icon = Icons.Default.ScreenshotMonitor,
                title = "On-Demand Screen Capture (MediaProjection)",
                description = "Grants single-frame screen capture consent for multimodal Screen Understanding when you request it.",
                granted = snapshot.screenCaptureConsentReady,
                actionLabel = if (snapshot.screenCaptureConsentReady) "Consent Ready" else "Grant Session Consent",
                onAction = onRequestScreenCapture,
            )

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
private fun PermissionRowCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String,
    testTag: String? = null,
    onAction: () -> Unit,
) {
    HudCard(borderColor = if (granted) HudBorderBright else HudBorder) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (granted) PureWhite else TextSecondary,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            HudStatusChip(
                label = if (granted) "ENABLED" else "OFF",
                accent = if (granted) PureWhite else TextMuted,
                inverted = granted,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onAction,
            border = BorderStroke(1.dp, HudBorderBright),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .let { mod -> if (testTag != null) mod.testTag(testTag) else mod },
        ) {
            Text(actionLabel, color = PureWhite)
        }
    }
}

@Composable
fun PrivacySettingsScreen(
    settings: MaxxenSettings,
    memories: List<AssistantMemoryEntity>,
    onBack: () -> Unit,
    onToggleSaveHistory: (Boolean) -> Unit,
    onToggleSaveAudit: (Boolean) -> Unit,
    onDeleteMemoryFact: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClearAuditLogs: () -> Unit,
    onWipeAllData: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .navigationBarsPadding(),
    ) {
        HudTopBar(
            title = "Privacy & Memory",
            subtitle = "Strictly Device-Local Controls",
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
                HudSectionHeader("Storage & Retention Policy")
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "All conversations, preferences, and audit logs remain strictly inside your device's local Room database. Passwords, OTPs, and Bearer tokens are filtered automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Save Conversation History",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                    )
                    Switch(
                        checked = settings.saveConversationHistory,
                        onCheckedChange = onToggleSaveHistory,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PureBlack,
                            checkedTrackColor = PureWhite,
                            uncheckedThumbColor = SilverAccent,
                            uncheckedTrackColor = MidnightCard,
                            uncheckedBorderColor = HudBorderBright,
                        ),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Save Automation Audit Logs",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                    )
                    Switch(
                        checked = settings.saveAutomationLogs,
                        onCheckedChange = onToggleSaveAudit,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PureBlack,
                            checkedTrackColor = PureWhite,
                            uncheckedThumbColor = SilverAccent,
                            uncheckedTrackColor = MidnightCard,
                            uncheckedBorderColor = HudBorderBright,
                        ),
                    )
                }
            }

            HudCard {
                HudSectionHeader("Remembered User Preferences (${memories.size})")
                Spacer(modifier = Modifier.height(8.dp))
                if (memories.isEmpty()) {
                    Text(
                        text = "No persistent user preferences saved yet. Say \"Remember that ...\" to store a preference.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                } else {
                    memories.forEach { fact ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(fact.memoryKey, style = MaterialTheme.typography.labelSmall, color = SilverAccent)
                                Text(fact.memoryValue, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            }
                            IconButton(
                                onClick = { onDeleteMemoryFact(fact.memoryKey) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete memory", tint = PureWhite)
                            }
                        }
                    }
                }
            }

            HudCard(borderColor = HudBorderBright) {
                HudSectionHeader("Data Deletion Controls")
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onClearHistory,
                    border = BorderStroke(1.dp, HudBorderBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("privacy_clear_history_button"),
                ) {
                    Text("Clear Conversation History", color = PureWhite)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onClearAuditLogs,
                    border = BorderStroke(1.dp, HudBorderBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("privacy_clear_audit_button"),
                ) {
                    Text("Clear Automation Audit Logs", color = PureWhite)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onWipeAllData,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PureWhite,
                        contentColor = PureBlack,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("privacy_wipe_all_button"),
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = "Wipe all data")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Wipe All Local Data & API Key", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
