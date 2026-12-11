package com.example.features.routines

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.automation.RoutineStepCodec
import com.example.core.automation.RoutineStepSpec
import com.example.core.database.CountdownTimerEntity
import com.example.core.database.RoutineEntity
import com.example.features.assistant.LiveTimerUi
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

private val presetStepCatalog: List<RoutineStepSpec> = listOf(
    RoutineStepSpec("Morning Briefing", "generate_morning_briefing", "{}"),
    RoutineStepSpec("Battery Status", "get_battery_status", "{}"),
    RoutineStepSpec("Connectivity Check", "get_connectivity_status", "{}"),
    RoutineStepSpec("Calendar Agenda", "get_calendar_events", """{"hours_ahead":24,"max_results":5}"""),
    RoutineStepSpec("Unread Emails", "read_unread_emails", """{"max_results":5}"""),
    RoutineStepSpec("Open Tasks", "list_google_tasks", """{"max_results":8}"""),
    RoutineStepSpec("10m Timer", "set_timer", """{"duration_seconds":600,"label":"Routine Timer"}"""),
    RoutineStepSpec("Mute Volume", "set_media_volume", """{"level":0}"""),
    RoutineStepSpec("Volume 50%", "set_media_volume", """{"level":50}"""),
    RoutineStepSpec("Flashlight On", "set_flashlight", """{"enabled":true}"""),
    RoutineStepSpec("Flashlight Off", "set_flashlight", """{"enabled":false}"""),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutinesScreen(
    routines: List<RoutineEntity>,
    liveTimers: List<LiveTimerUi>,
    onBack: () -> Unit,
    onRunRoutine: (String) -> Unit,
    onToggleRoutine: (RoutineEntity, Boolean) -> Unit,
    onCreateRoutine: (name: String, voicePhrase: String, triggerType: String, hour: Int, minute: Int, steps: List<RoutineStepSpec>) -> Unit,
    onDeleteRoutine: (String) -> Unit,
    onStartQuickTimer: (minutes: Int, label: String) -> Unit,
    onPauseOrResumeTimer: (CountdownTimerEntity) -> Unit,
    onCancelTimer: (String) -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .navigationBarsPadding(),
    ) {
        HudTopBar(
            title = "Routines & Timers",
            subtitle = "Multi-Step Agentic Workflows & Live Countdowns",
            onBack = onBack,
            trailingAction = {
                IconButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("routines_create_icon_button"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Create Routine", tint = PureWhite)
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
            // Live Countdown Timers Card
            HudCard(borderColor = HudBorderBright) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HudSectionHeader("Live Timers")
                    Icon(Icons.Default.Timer, contentDescription = null, tint = PureWhite, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (liveTimers.isEmpty()) {
                    Text(
                        text = "No active timers. Start one quickly below or say \"Start a 10 minute timer\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        liveTimers.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PureBlack, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.entity.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextPrimary,
                                    )
                                    Text(
                                        text = "${item.formattedRemaining} • ${if (item.entity.isRunning) "RUNNING" else "PAUSED"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (item.entity.isRunning) PureWhite else SilverAccent,
                                    )
                                }
                                IconButton(
                                    onClick = { onPauseOrResumeTimer(item.entity) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(
                                        imageVector = if (item.entity.isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                        contentDescription = if (item.entity.isRunning) "Pause timer" else "Resume timer",
                                        tint = PureWhite,
                                    )
                                }
                                IconButton(
                                    onClick = { onCancelTimer(item.entity.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Cancel timer",
                                        tint = SilverAccent,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        5 to "5m Break",
                        15 to "15m Sprint",
                        25 to "25m Focus",
                    ).forEach { (mins, label) ->
                        AssistChip(
                            onClick = { onStartQuickTimer(mins, label) },
                            label = { Text("+ $label") },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MidnightCard,
                                labelColor = PureWhite,
                            ),
                            border = BorderStroke(1.dp, HudBorderBright),
                        )
                    }
                }
            }

            // Create Routine Primary CTA / Inline Builder
            Button(
                onClick = { showCreateDialog = !showCreateDialog },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PureWhite,
                    contentColor = PureBlack,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("routines_create_button"),
            ) {
                Icon(
                    imageVector = if (showCreateDialog) Icons.Default.Close else Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (showCreateDialog) "Close Routine Builder" else "Create Custom Routine",
                    fontWeight = FontWeight.Bold,
                )
            }

            if (showCreateDialog) {
                CreateRoutineCard(
                    onDismiss = { showCreateDialog = false },
                    onSave = { name, voicePhrase, scheduled, hour, min, steps ->
                        onCreateRoutine(
                            name,
                            voicePhrase,
                            if (scheduled) "SCHEDULED" else if (voicePhrase.isNotBlank()) "VOICE_PHRASE" else "MANUAL",
                            if (scheduled) hour else -1,
                            min,
                            steps,
                        )
                        showCreateDialog = false
                    },
                )
            }

            HudSectionHeader("Saved Routines (${routines.size})")

            routines.forEach { routine ->
                val steps = remember(routine.stepsJson) { RoutineStepCodec.decode(routine.stepsJson) }
                HudCard(
                    borderColor = if (routine.enabled) HudBorderBright else HudBorder,
                    modifier = Modifier.testTag("routine_card_${routine.id}"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = routine.name,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary,
                            )
                            Text(
                                text = routine.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                        Switch(
                            checked = routine.enabled,
                            onCheckedChange = { onToggleRoutine(routine, it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = PureBlack,
                                checkedTrackColor = PureWhite,
                                uncheckedThumbColor = SilverAccent,
                                uncheckedTrackColor = MidnightCard,
                                uncheckedBorderColor = HudBorderBright,
                            ),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val triggerBadge = when {
                            routine.triggerType == "SCHEDULED" && routine.scheduleHour in 0..23 ->
                                "DAILY %02d:%02d".format(routine.scheduleHour, routine.scheduleMinute)
                            routine.voicePhrase.isNotBlank() ->
                                "VOICE: \"${routine.voicePhrase}\""
                            else -> "MANUAL"
                        }
                        HudStatusChip(
                            label = triggerBadge,
                            accent = PureWhite,
                            inverted = routine.enabled,
                        )
                        steps.forEach { step ->
                            HudStatusChip(label = step.label, accent = SilverAccent)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = { onRunRoutine(routine.id) },
                            border = BorderStroke(1.dp, PureWhite),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("routine_run_${routine.id}"),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = PureWhite, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Run Now", color = PureWhite, fontWeight = FontWeight.SemiBold)
                        }
                        if (!routine.isBuiltIn) {
                            IconButton(
                                onClick = { onDeleteRoutine(routine.id) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete routine",
                                    tint = SilverAccent,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CreateRoutineCard(
    onDismiss: () -> Unit,
    onSave: (name: String, voicePhrase: String, scheduled: Boolean, hour: Int, minute: Int, steps: List<RoutineStepSpec>) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var voicePhrase by remember { mutableStateOf("") }
    var isScheduled by remember { mutableStateOf(false) }
    var hourInput by remember { mutableIntStateOf(8) }
    var minuteInput by remember { mutableIntStateOf(0) }
    val selectedSteps = remember { mutableStateListOf(presetStepCatalog.first()) }

    HudCard(
        borderColor = PureWhite,
        modifier = Modifier.testTag("routines_create_card"),
    ) {
        HudSectionHeader("New Custom Routine")
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Routine Name") },
            placeholder = { Text("e.g., Commute Prep", color = TextMuted) },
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
                .testTag("routine_name_input"),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = voicePhrase,
            onValueChange = { voicePhrase = it },
            label = { Text("Voice Trigger (optional)") },
            placeholder = { Text("e.g., start commute", color = TextMuted) },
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
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Schedule, contentDescription = null, tint = PureWhite, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Daily Schedule", color = PureWhite)
            }
            Switch(
                checked = isScheduled,
                onCheckedChange = { isScheduled = it },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = PureBlack,
                    checkedTrackColor = PureWhite,
                    uncheckedThumbColor = SilverAccent,
                    uncheckedTrackColor = PureBlack,
                ),
            )
        }

        if (isScheduled) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { hourInput = (hourInput + 1) % 24 },
                    border = BorderStroke(1.dp, HudBorderBright),
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                ) {
                    Text("Hour: %02d".format(hourInput), color = PureWhite)
                }
                OutlinedButton(
                    onClick = { minuteInput = (minuteInput + 15) % 60 },
                    border = BorderStroke(1.dp, HudBorderBright),
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                ) {
                    Text("Min: %02d".format(minuteInput), color = PureWhite)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Select Steps (${selectedSteps.size} chosen)",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = PureWhite,
        )
        presetStepCatalog.forEach { step ->
            val checked = selectedSteps.any { it.label == step.label }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (checked) {
                            if (selectedSteps.size > 1) selectedSteps.removeAll { it.label == step.label }
                        } else {
                            selectedSteps.add(step)
                        }
                    }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = {
                        if (checked) {
                            if (selectedSteps.size > 1) selectedSteps.removeAll { it.label == step.label }
                        } else {
                            selectedSteps.add(step)
                        }
                    },
                    colors = CheckboxDefaults.colors(
                        checkedColor = PureWhite,
                        checkmarkColor = PureBlack,
                        uncheckedColor = SilverAccent,
                    ),
                )
                Text(text = step.label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, HudBorderBright),
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
            ) {
                Text("Cancel", color = TextSecondary)
            }
            Button(
                onClick = {
                    val finalName = name.trim().ifBlank { "Custom Routine" }
                    onSave(finalName, voicePhrase.trim(), isScheduled, hourInput, minuteInput, selectedSteps.toList())
                },
                colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = PureBlack),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("routine_save_button"),
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        }
    }
}
