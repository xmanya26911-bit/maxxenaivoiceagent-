package com.example.features.assistant

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.example.R
import com.example.core.automation.PendingConfirmationRequest
import com.example.core.settings.MaxxenSettings
import com.example.core.web.WebCitation
import com.example.features.common.HudCard
import com.example.features.common.HudStatusChip
import com.example.features.common.Level2ConfirmationCard
import com.example.ui.theme.CharcoalSurface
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
fun HudScreen(
    status: AssistantStatus,
    waveformEnergy: Float,
    settings: MaxxenSettings,
    hasApiKey: Boolean,
    isMicLive: Boolean,
    isWakeActive: Boolean,
    isDefaultAssistant: Boolean,
    hasUpdateReady: Boolean,
    workspaceConnected: Boolean,
    liveTimers: List<LiveTimerUi>,
    liveTranscript: String,
    streamingReply: String,
    citations: List<WebCitation>,
    lastError: String?,
    pendingConfirmation: PendingConfirmationRequest?,
    onMicOrbClick: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSubmitText: (String) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onToggleContinuousLoop: (Boolean) -> Unit,
    onScreenUnderstand: () -> Unit,
    onOpenVision: () -> Unit,
    onOpenInterpreter: () -> Unit,
    onOpenCitation: (WebCitation) -> Unit,
    onConfirmAction: (Boolean) -> Unit,
    onDismissError: () -> Unit,
    onRunMorningBriefing: () -> Unit,
    onOpenRoutines: () -> Unit,
    onOpenLiveVoice: () -> Unit,
    onOpenTranscribe: () -> Unit,
    onOpenDashboard: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var textCommand by remember { mutableStateOf("") }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .imePadding(),
    ) {
        val isLandscapeOrWide = maxWidth >= 600.dp || (maxWidth > maxHeight && maxHeight < 520.dp)
        val isCompactPhone = maxWidth < 380.dp || maxHeight < 680.dp
        val compactOrbSize = min(maxWidth * 0.56f, maxHeight * 0.30f).coerceIn(136.dp, 232.dp)
        val wideOrbSize = min(maxWidth * 0.36f, maxHeight * 0.52f).coerceIn(140.dp, 256.dp)

        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            HudMainHeader(
                hasApiKey = hasApiKey,
                isMicLive = isMicLive,
                isWakeActive = isWakeActive,
                isLoopActive = settings.continuousVoiceLoop,
                isDefaultAssistant = isDefaultAssistant,
                hasUpdateReady = hasUpdateReady,
                workspaceConnected = workspaceConnected,
                baseUrl = settings.baseUrl,
                modelId = settings.modelId,
                compact = isCompactPhone,
                onToggleWakeWord = { onToggleWakeWord(!isWakeActive) },
                onToggleContinuousLoop = { onToggleContinuousLoop(!settings.continuousVoiceLoop) },
                onOpenDashboard = onOpenDashboard,
            )

            if (isLandscapeOrWide) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.9f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        MaxxenWaveformOrb(
                            status = status,
                            energy = waveformEnergy,
                            orbSize = wideOrbSize,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    if (status == AssistantStatus.SPEAKING) onStopSpeaking() else onMicOrbClick()
                                }
                                .testTag("hud_waveform_orb"),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        HudTelemetryReadout(
                            liveTimers = liveTimers,
                            workspaceConnected = workspaceConnected,
                            liveTranscript = liveTranscript,
                            streamingReply = streamingReply,
                            citations = citations,
                            lastError = lastError,
                            pendingConfirmation = pendingConfirmation,
                            onConfirmAction = onConfirmAction,
                            onDismissError = onDismissError,
                            onRunMorningBriefing = onRunMorningBriefing,
                            onOpenRoutines = onOpenRoutines,
                            onOpenLiveVoice = onOpenLiveVoice,
                            onOpenTranscribe = onOpenTranscribe,
                            onOpenCitation = onOpenCitation,
                            onQuickCommand = onSubmitText,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (isCompactPhone) 12.dp else 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(if (isCompactPhone) 8.dp else 12.dp),
                ) {
                    Spacer(modifier = Modifier.height(if (isCompactPhone) 2.dp else 6.dp))
                    MaxxenWaveformOrb(
                        status = status,
                        energy = waveformEnergy,
                        orbSize = compactOrbSize,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                if (status == AssistantStatus.SPEAKING) onStopSpeaking() else onMicOrbClick()
                            }
                            .testTag("hud_waveform_orb"),
                    )
                    HudTelemetryReadout(
                        liveTimers = liveTimers,
                        workspaceConnected = workspaceConnected,
                        liveTranscript = liveTranscript,
                        streamingReply = streamingReply,
                        citations = citations,
                        lastError = lastError,
                        pendingConfirmation = pendingConfirmation,
                        onConfirmAction = onConfirmAction,
                        onDismissError = onDismissError,
                        onRunMorningBriefing = onRunMorningBriefing,
                        onOpenRoutines = onOpenRoutines,
                        onOpenLiveVoice = onOpenLiveVoice,
                        onOpenTranscribe = onOpenTranscribe,
                        onOpenCitation = onOpenCitation,
                        onQuickCommand = onSubmitText,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            HudBottomDock(
                status = status,
                compact = isCompactPhone,
                textCommand = textCommand,
                onTextChange = { textCommand = it },
                onSendText = {
                    val cmd = textCommand.trim()
                    if (cmd.isNotEmpty()) {
                        textCommand = ""
                        onSubmitText(cmd)
                    }
                },
                onMicClick = {
                    if (status == AssistantStatus.SPEAKING) onStopSpeaking() else onMicOrbClick()
                },
                onScreenUnderstand = onScreenUnderstand,
                onOpenVision = onOpenVision,
                onOpenInterpreter = onOpenInterpreter,
                onOpenSettings = onOpenSettings,
            )
        }
    }
}

@Composable
private fun HudMainHeader(
    hasApiKey: Boolean,
    isMicLive: Boolean,
    isWakeActive: Boolean,
    isLoopActive: Boolean,
    isDefaultAssistant: Boolean,
    hasUpdateReady: Boolean,
    workspaceConnected: Boolean,
    baseUrl: String,
    modelId: String,
    compact: Boolean,
    onToggleWakeWord: () -> Unit,
    onToggleContinuousLoop: () -> Unit,
    onOpenDashboard: () -> Unit,
) {
    val grayscaleFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }
    val endpointHost = remember(baseUrl) {
        baseUrl.removePrefix("https://").removePrefix("http://").substringBefore('/').ifBlank { "AI" }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(
                horizontal = if (compact) 12.dp else 16.dp,
                vertical = if (compact) 6.dp else 8.dp,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.maxxen_launcher_icon_1796986036840),
                    contentDescription = "MAXXENVOICE Logo",
                    colorFilter = grayscaleFilter,
                    modifier = Modifier
                        .size(if (compact) 32.dp else 36.dp)
                        .clip(CircleShape),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MAXXENVOICE",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${modelId.substringAfterLast('/')} • $endpointHost",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = onToggleWakeWord,
                    shape = RoundedCornerShape(50),
                    color = if (isWakeActive) PureWhite else MidnightCard,
                    border = BorderStroke(
                        1.dp,
                        if (isWakeActive) PureWhite else HudBorderBright,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("hud_wake_toggle"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = if (compact) 9.dp else 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Hearing,
                            contentDescription = "Toggle wake word standby",
                            tint = if (isWakeActive) PureBlack else TextMuted,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isWakeActive) "WAKE ON" else "WAKE OFF",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isWakeActive) PureBlack else TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
                IconButton(
                    onClick = onOpenDashboard,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("hud_dashboard_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Dashboard,
                        contentDescription = "Open Dashboard",
                        tint = PureWhite,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HudStatusChip(
                label = if (hasApiKey) "API KEY STORED" else if (!baseUrl.contains("bluesminds.com", true)) "CUSTOM URL" else "API KEY REQUIRED",
                accent = if (hasApiKey) PureWhite else SilverAccent,
                pulsingDot = hasApiKey,
                inverted = hasApiKey,
            )
            HudStatusChip(
                label = if (isMicLive) "MIC ACTIVE" else "MIC IDLE",
                accent = if (isMicLive) PureWhite else TextMuted,
                pulsingDot = isMicLive,
            )
            if (isDefaultAssistant) {
                HudStatusChip(
                    label = "SYSTEM ASSISTANT",
                    accent = PureWhite,
                )
            }
            if (workspaceConnected) {
                HudStatusChip(
                    label = "WORKSPACE LINKED",
                    accent = PureWhite,
                )
            }
            if (hasUpdateReady) {
                HudStatusChip(
                    label = "UPDATE READY",
                    accent = PureWhite,
                    inverted = true,
                )
            }
            HudStatusChip(
                label = if (isLoopActive) "LOOP ON" else "LOOP OFF",
                accent = if (isLoopActive) PureWhite else TextMuted,
                inverted = isLoopActive,
                modifier = Modifier
                    .clickable(onClick = onToggleContinuousLoop)
                    .testTag("hud_loop_chip"),
            )
            HudStatusChip(
                label = "WAKE: MAXXEN / HELLO AI",
                accent = if (isWakeActive) PureWhite else TextMuted,
            )
        }
    }
}

@Composable
private fun HudTelemetryReadout(
    liveTimers: List<LiveTimerUi>,
    workspaceConnected: Boolean,
    liveTranscript: String,
    streamingReply: String,
    citations: List<WebCitation>,
    lastError: String?,
    pendingConfirmation: PendingConfirmationRequest?,
    onConfirmAction: (Boolean) -> Unit,
    onDismissError: () -> Unit,
    onRunMorningBriefing: () -> Unit,
    onOpenRoutines: () -> Unit,
    onOpenLiveVoice: () -> Unit,
    onOpenTranscribe: () -> Unit,
    onOpenCitation: (WebCitation) -> Unit,
    onQuickCommand: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AnimatedVisibility(visible = pendingConfirmation != null) {
            pendingConfirmation?.let { req ->
                Level2ConfirmationCard(
                    request = req,
                    onApprove = { onConfirmAction(true) },
                    onDeny = { onConfirmAction(false) },
                )
            }
        }

        AnimatedVisibility(visible = !lastError.isNullOrBlank()) {
            HudCard(
                borderColor = PureWhite,
                containerColor = ElevatedHudSurface,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = lastError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PureWhite,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    IconButton(
                        onClick = onDismissError,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss error", tint = PureWhite)
                    }
                }
            }
        }

        if (liveTranscript.isNotBlank() || streamingReply.isNotBlank()) {
            HudCard(borderColor = HudBorderBright) {
                if (liveTranscript.isNotBlank()) {
                    Text(
                        text = "YOU",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = liveTranscript,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
                if (streamingReply.isNotBlank()) {
                    if (liveTranscript.isNotBlank()) Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "MAXXENVOICE",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = PureWhite,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = streamingReply,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary,
                    )
                }
            }
        } else {
            HudCard {
                Text(
                    text = "Say \"MAXXEN\" or \"HELLO AI\", tap the orb, or enter a command in English, Hindi, or Hinglish.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
        }

        if (citations.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                citations.forEach { cite ->
                    AssistChip(
                        onClick = { onOpenCitation(cite) },
                        leadingIcon = {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                        },
                        label = {
                            Text(
                                text = cite.title,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MidnightCard,
                            labelColor = PureWhite,
                        ),
                        border = BorderStroke(1.dp, HudBorderBright),
                        modifier = Modifier.testTag("hud_citation_chip"),
                    )
                }
            }
        }

        if (liveTimers.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                liveTimers.forEach { timer ->
                    AssistChip(
                        onClick = onOpenRoutines,
                        leadingIcon = {
                            Icon(Icons.Default.Timer, contentDescription = null, tint = PureBlack, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(
                                "${timer.entity.label}: ${timer.formattedRemaining}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = PureWhite,
                            labelColor = PureBlack,
                        ),
                        border = BorderStroke(1.dp, PureWhite),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AssistChip(
                onClick = onOpenLiveVoice,
                leadingIcon = { Icon(Icons.Default.GraphicEq, contentDescription = null, tint = PureBlack, modifier = Modifier.size(16.dp)) },
                label = { Text("Live Voice", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = PureWhite,
                    labelColor = PureBlack,
                ),
                border = BorderStroke(1.dp, PureWhite),
                modifier = Modifier.testTag("hud_live_voice_chip"),
            )
            AssistChip(
                onClick = onOpenTranscribe,
                leadingIcon = { Icon(Icons.Default.Subtitles, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp)) },
                label = { Text("Transcribe", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MidnightCard,
                    labelColor = PureWhite,
                ),
                border = BorderStroke(1.dp, HudBorderBright),
                modifier = Modifier.testTag("hud_transcribe_chip"),
            )
            AssistChip(
                onClick = onRunMorningBriefing,
                leadingIcon = { Icon(Icons.Default.WbSunny, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp)) },
                label = { Text("Briefing", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MidnightCard,
                    labelColor = PureWhite,
                ),
                border = BorderStroke(1.dp, HudBorderBright),
                modifier = Modifier.testTag("hud_briefing_chip"),
            )
            AssistChip(
                onClick = onOpenRoutines,
                leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null, tint = PureWhite, modifier = Modifier.size(16.dp)) },
                label = { Text("Routines", style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = MidnightCard,
                    labelColor = PureWhite,
                ),
                border = BorderStroke(1.dp, HudBorder),
                modifier = Modifier.testTag("hud_routines_chip"),
            )
            val dynamicChips = buildList {
                if (workspaceConnected) {
                    add("Calendar" to "Show my upcoming Google Calendar events")
                    add("Unread Mail" to "Read my recent unread Gmail emails")
                }
                add("Weather" to "What is the current weather in New Delhi?")
                add("Web Search" to "Search the web for today's top technology headlines")
                add("Battery status" to "What is my battery percentage?")
                add("Flashlight on" to "Turn on the flashlight")
            }
            dynamicChips.forEach { (label, prompt) ->
                AssistChip(
                    onClick = { onQuickCommand(prompt) },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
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

@Composable
private fun HudBottomDock(
    status: AssistantStatus,
    compact: Boolean,
    textCommand: String,
    onTextChange: (String) -> Unit,
    onSendText: () -> Unit,
    onMicClick: () -> Unit,
    onScreenUnderstand: () -> Unit,
    onOpenVision: () -> Unit,
    onOpenInterpreter: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = CharcoalSurface,
        border = BorderStroke(1.dp, HudBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .padding(
                    horizontal = if (compact) 12.dp else 14.dp,
                    vertical = if (compact) 8.dp else 10.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
        ) {
            OutlinedTextField(
                value = textCommand,
                onValueChange = onTextChange,
                placeholder = {
                    Text(
                        text = "Command MAXXEN (EN / HI / Hinglish)...",
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSendText() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PureWhite,
                    unfocusedBorderColor = HudBorderBright,
                    focusedContainerColor = PureBlack,
                    unfocusedContainerColor = PureBlack,
                    focusedTextColor = PureWhite,
                    unfocusedTextColor = PureWhite,
                    cursorColor = PureWhite,
                ),
                trailingIcon = {
                    IconButton(
                        onClick = onSendText,
                        enabled = textCommand.isNotBlank(),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("hud_send_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send command",
                            tint = if (textCommand.isNotBlank()) PureWhite else TextMuted,
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hud_text_input"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onOpenVision,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("hud_vision_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Open Camera Vision & OCR",
                        tint = PureWhite,
                    )
                }

                IconButton(
                    onClick = onScreenUnderstand,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("hud_screen_understand_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.ScreenshotMonitor,
                        contentDescription = "Understand current screen",
                        tint = PureWhite,
                    )
                }

                FloatingActionButton(
                    onClick = onMicClick,
                    containerColor = when (status) {
                        AssistantStatus.SPEAKING -> SilverAccent
                        else -> PureWhite
                    },
                    contentColor = PureBlack,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(if (compact) 54.dp else 58.dp)
                        .testTag("hud_mic_fab"),
                ) {
                    Icon(
                        imageVector = when (status) {
                            AssistantStatus.LISTENING -> Icons.Default.MicOff
                            AssistantStatus.SPEAKING -> Icons.Default.Stop
                            else -> Icons.Default.Mic
                        },
                        contentDescription = when (status) {
                            AssistantStatus.LISTENING -> "Stop listening"
                            AssistantStatus.SPEAKING -> "Interrupt speaking"
                            else -> "Activate microphone"
                        },
                        modifier = Modifier.size(26.dp),
                    )
                }

                IconButton(
                    onClick = onOpenInterpreter,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("hud_interpreter_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Translate,
                        contentDescription = "Open Live Voice Interpreter",
                        tint = PureWhite,
                    )
                }

                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("hud_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Open AI Settings",
                        tint = PureWhite,
                    )
                }
            }
        }
    }
}
