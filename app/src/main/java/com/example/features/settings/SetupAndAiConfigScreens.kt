package com.example.features.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ai.AiEndpointResolver
import com.example.core.ai.ConnectionDiagnosticResult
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FirstLaunchSetupScreen(
    settings: MaxxenSettings,
    hasApiKey: Boolean,
    isTestingConnection: Boolean,
    diagnostic: ConnectionDiagnosticResult?,
    onTestConnection: (apiKey: String, baseUrl: String, modelId: String) -> Unit,
    onSaveAndContinue: (apiKey: String, baseUrl: String, modelId: String) -> Unit,
    onSkipToHud: () -> Unit,
) {
    var apiKeyInput by remember { mutableStateOf("") }
    var baseUrlInput by remember(settings.baseUrl) { mutableStateOf(settings.baseUrl) }
    var modelInput by remember(settings.modelId) { mutableStateOf(settings.modelId) }
    var showKey by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }

    val endpointCheck = remember(baseUrlInput) { AiEndpointResolver.resolve(baseUrlInput) }
    val requiresKey = endpointCheck.getOrNull()?.isDefaultBluesMinds ?: true
    val canProceed = endpointCheck.isSuccess &&
        modelInput.isNotBlank() &&
        (!requiresKey || apiKeyInput.isNotBlank() || hasApiKey)

    val grayscaleFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = PureWhite,
        unfocusedBorderColor = HudBorderBright,
        focusedLabelColor = PureWhite,
        unfocusedLabelColor = TextSecondary,
        focusedTextColor = PureWhite,
        unfocusedTextColor = PureWhite,
        cursorColor = PureWhite,
    )
    val chipColors = FilterChipDefaults.filterChipColors(
        containerColor = MidnightCard,
        labelColor = TextSecondary,
        selectedContainerColor = PureWhite,
        selectedLabelColor = PureBlack,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.maxxen_launcher_icon_1796986036840),
                    contentDescription = "MAXXENVOICE Emblem",
                    colorFilter = grayscaleFilter,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape),
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = "MAXXENVOICE",
                        style = MaterialTheme.typography.headlineMedium,
                        color = PureWhite,
                    )
                    Text(
                        text = "Your phone, controlled by intelligence.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
            }

            HudCard(borderColor = HudBorderBright) {
                HudSectionHeader("AI Provider Setup • OpenAI-Compatible")
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Connect BluesMinds (NVIDIA Nemotron 30B) or any custom OpenAI-compatible Base URL & Model. API keys are encrypted via Android Keystore (AES-256-GCM).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = {
                        Text(
                            when {
                                hasApiKey -> "Replace Saved API Key (optional)"
                                !requiresKey -> "API Key (optional for local endpoint)"
                                else -> "AI Provider API Key"
                            },
                        )
                    },
                    placeholder = { Text("Paste Bearer token...", color = TextMuted) },
                    leadingIcon = {
                        Icon(Icons.Default.Key, contentDescription = "API Key", tint = PureWhite)
                    },
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showKey) "Hide API Key" else "Show API Key",
                                tint = SilverAccent,
                            )
                        }
                    },
                    colors = fieldColors,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_api_key_input"),
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Model: ${modelInput.substringAfterLast('/')}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    TextButton(onClick = { showAdvanced = !showAdvanced }) {
                        Text(
                            text = if (showAdvanced) "Hide Custom URL" else "Custom URL & Model",
                            color = PureWhite,
                            maxLines = 1,
                        )
                    }
                }

                if (showAdvanced) {
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MaxxenSettings.PROVIDER_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = baseUrlInput.equals(preset.baseUrl, ignoreCase = true),
                                onClick = {
                                    baseUrlInput = preset.baseUrl
                                    modelInput = preset.defaultModel
                                },
                                label = { Text(preset.label) },
                                colors = chipColors,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = baseUrlInput,
                        onValueChange = { baseUrlInput = it },
                        label = { Text("Custom OpenAI-Compatible Base URL") },
                        supportingText = endpointCheck.exceptionOrNull()?.message?.let { err ->
                            { Text(err, color = SilverAccent) }
                        },
                        colors = fieldColors,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_base_url_input"),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = modelInput,
                        onValueChange = { modelInput = it },
                        label = { Text("Custom Model Identifier") },
                        colors = fieldColors,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_model_input"),
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedButton(
                    onClick = { onTestConnection(apiKeyInput, baseUrlInput, modelInput) },
                    enabled = !isTestingConnection && canProceed,
                    border = BorderStroke(1.dp, HudBorderBright),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("setup_test_connection_button"),
                ) {
                    if (isTestingConnection) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = PureWhite,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Probing Model & Capabilities...", color = PureWhite)
                    } else {
                        Icon(Icons.Default.NetworkCheck, contentDescription = "Test connection", tint = PureWhite)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Test Connection", color = PureWhite)
                    }
                }

                if (diagnostic != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    ConnectionDiagnosticBanner(diagnostic)
                }
            }

            HudCard(borderColor = HudBorder) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = "Security note", tint = SilverAccent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Direct Personal Mode Security Notice",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Requests go directly from your Android device to $baseUrlInput using your Keystore-encrypted key. You can switch Base URL, Model ID, and API settings anytime.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }

            Button(
                onClick = { onSaveAndContinue(apiKeyInput, baseUrlInput, modelInput) },
                enabled = canProceed,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("setup_save_continue_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PureWhite,
                    contentColor = PureBlack,
                    disabledContainerColor = ElevatedHudSurface,
                    disabledContentColor = TextMuted,
                ),
            ) {
                Text("Save Securely & Launch MAXXENVOICE", fontWeight = FontWeight.Bold)
            }

            TextButton(
                onClick = onSkipToHud,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .minimumInteractiveComponentSize()
                    .testTag("setup_skip_button"),
            ) {
                Text("Explore HUD First (Configure Key Later)", color = TextSecondary)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiConfigScreen(
    settings: MaxxenSettings,
    hasApiKey: Boolean,
    isTestingConnection: Boolean,
    diagnostic: ConnectionDiagnosticResult?,
    savedBanner: String?,
    onBack: () -> Unit,
    onSaveConfig: (
        apiKey: String?,
        baseUrl: String,
        modelId: String,
        streaming: Boolean,
        tools: Boolean,
        vision: Boolean,
        audio: Boolean,
        temperature: Float,
        maxTokens: Int,
        timeoutSeconds: Int,
        customSystemPrompt: String,
    ) -> Unit,
    onRemoveKey: () -> Unit,
    onTestConnection: (apiKey: String?, baseUrl: String, modelId: String) -> Unit,
) {
    var apiKeyInput by remember { mutableStateOf("") }
    var baseUrl by remember(settings.baseUrl) { mutableStateOf(settings.baseUrl) }
    var modelId by remember(settings.modelId) { mutableStateOf(settings.modelId) }
    var streaming by remember(settings.streamingEnabled) { mutableStateOf(settings.streamingEnabled) }
    var tools by remember(settings.toolsEnabled) { mutableStateOf(settings.toolsEnabled) }
    var vision by remember(settings.visionEnabled) { mutableStateOf(settings.visionEnabled) }
    var audio by remember(settings.audioInputEnabled) { mutableStateOf(settings.audioInputEnabled) }
    var temperature by remember(settings.temperature) { mutableFloatStateOf(settings.temperature) }
    var maxTokens by remember(settings.maxTokens) { mutableIntStateOf(settings.maxTokens) }
    var timeoutSeconds by remember(settings.requestTimeoutSeconds) { mutableIntStateOf(settings.requestTimeoutSeconds) }
    var customSystemPrompt by remember(settings.customSystemPrompt) { mutableStateOf(settings.customSystemPrompt) }
    var showKey by remember { mutableStateOf(false) }

    val endpointCheck = remember(baseUrl) { AiEndpointResolver.resolve(baseUrl) }
    val resolvedOk = endpointCheck.isSuccess
    val isDefaultEndpoint = endpointCheck.getOrNull()?.isDefaultBluesMinds ?: false

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = PureWhite,
        unfocusedBorderColor = HudBorderBright,
        focusedLabelColor = PureWhite,
        unfocusedLabelColor = TextSecondary,
        focusedTextColor = PureWhite,
        unfocusedTextColor = PureWhite,
        cursorColor = PureWhite,
    )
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
            .navigationBarsPadding()
            .imePadding(),
    ) {
        HudTopBar(
            title = "AI & API Configuration",
            subtitle = "Custom Base URL, Model & Engine Tuning",
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HudCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HudSectionHeader(
                        title = "API Credentials",
                        modifier = Modifier.weight(1f),
                    )
                    HudStatusChip(
                        label = when {
                            hasApiKey -> "KEYSTORED"
                            !isDefaultEndpoint -> "KEY OPTIONAL"
                            else -> "NO KEY"
                        },
                        accent = if (hasApiKey || !isDefaultEndpoint) PureWhite else TextMuted,
                        pulsingDot = hasApiKey,
                        inverted = hasApiKey,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = {
                        Text(
                            when {
                                hasApiKey -> "Enter New Key to Replace"
                                !isDefaultEndpoint -> "API Key (optional for key-free local gateways)"
                                else -> "Enter Provider API Key"
                            },
                        )
                    },
                    colors = fieldColors,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle key visibility",
                                tint = SilverAccent,
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_config_key_input"),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { onTestConnection(apiKeyInput.takeIf { it.isNotBlank() }, baseUrl, modelId) },
                        enabled = !isTestingConnection && resolvedOk && modelId.isNotBlank(),
                        border = BorderStroke(1.dp, HudBorderBright),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("ai_config_test_button"),
                    ) {
                        Text(if (isTestingConnection) "Testing..." else "Test Connection", color = PureWhite)
                    }
                    if (hasApiKey) {
                        OutlinedButton(
                            onClick = onRemoveKey,
                            border = BorderStroke(1.dp, HudBorderBright),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ai_config_remove_key_button"),
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove API Key", tint = SilverAccent)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Remove", color = SilverAccent)
                        }
                    }
                }
                if (diagnostic != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    ConnectionDiagnosticBanner(diagnostic)
                    if (diagnostic.discoveredModels.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Discovered Models on Endpoint (Tap to Select)",
                            style = MaterialTheme.typography.labelMedium,
                            color = SilverAccent,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            diagnostic.discoveredModels.take(10).forEach { mId ->
                                FilterChip(
                                    selected = modelId == mId,
                                    onClick = { modelId = mId },
                                    label = { Text(mId.substringAfterLast('/')) },
                                    colors = chipColors,
                                )
                            }
                        }
                    }
                }
            }

            HudCard {
                HudSectionHeader("Provider Presets & Custom Routing")
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MaxxenSettings.PROVIDER_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = baseUrl.equals(preset.baseUrl, ignoreCase = true),
                            onClick = {
                                baseUrl = preset.baseUrl
                                modelId = preset.defaultModel
                            },
                            label = { Text(preset.label) },
                            colors = chipColors,
                            modifier = Modifier.testTag("ai_preset_${preset.label.lowercase().replace(" ", "_")}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Custom Base URL (e.g. https://api.openai.com/v1)") },
                    supportingText = {
                        val err = endpointCheck.exceptionOrNull()?.message
                        if (err != null) {
                            Text(err, color = SilverAccent)
                        } else {
                            val resolved = endpointCheck.getOrNull()
                            Text(
                                text = "Chat target: ${resolved?.chatCompletionsUrl.orEmpty()}",
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    colors = fieldColors,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_config_base_url_input"),
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("Custom Model ID (Exact Model Name)") },
                    colors = fieldColors,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_config_model_input"),
                )
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        baseUrl = MaxxenSettings.DEFAULT_BASE_URL
                        modelId = MaxxenSettings.DEFAULT_MODEL_ID
                        temperature = 0.35f
                        maxTokens = 2048
                        timeoutSeconds = 60
                    },
                ) {
                    Text("Reset to BluesMinds Nemotron Defaults", color = PureWhite)
                }
            }

            HudCard {
                HudSectionHeader("Model Capability Switches")
                Spacer(modifier = Modifier.height(6.dp))
                CapabilityToggleRow("SSE Streaming Responses", streaming) { streaming = it }
                CapabilityToggleRow("Tool / Function Calling", tools) { tools = it }
                CapabilityToggleRow("Multimodal Screen Image Input", vision) { vision = it }
                CapabilityToggleRow("Audio Input Payload", audio) { audio = it }
            }

            HudCard {
                HudSectionHeader("Inference Parameters & System Prompt")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Temperature: ${"%.2f".format(temperature)}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
                Slider(
                    value = temperature,
                    onValueChange = { temperature = it },
                    valueRange = 0.0f..1.5f,
                    colors = sliderColors,
                )
                Text(
                    text = "Max Output Tokens: $maxTokens",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
                Slider(
                    value = maxTokens.toFloat(),
                    onValueChange = { maxTokens = (it.toInt() / 128) * 128 },
                    valueRange = 256f..4096f,
                    colors = sliderColors,
                )
                Text(
                    text = "Request Timeout: ${timeoutSeconds}s",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                )
                Slider(
                    value = timeoutSeconds.toFloat(),
                    onValueChange = { timeoutSeconds = it.toInt() },
                    valueRange = 15f..180f,
                    colors = sliderColors,
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = customSystemPrompt,
                    onValueChange = { customSystemPrompt = it },
                    label = { Text("Extra System Instructions (Optional)") },
                    placeholder = { Text("e.g. Always confirm before opening apps...", color = TextMuted) },
                    colors = fieldColors,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_config_system_prompt_input"),
                )
            }

            AnimatedVisibility(visible = !savedBanner.isNullOrBlank()) {
                HudCard(borderColor = PureWhite, containerColor = ElevatedHudSurface) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Saved", tint = PureWhite)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = savedBanner.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = PureWhite,
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onSaveConfig(
                        apiKeyInput.takeIf { it.isNotBlank() },
                        baseUrl,
                        modelId,
                        streaming,
                        tools,
                        vision,
                        audio,
                        temperature,
                        maxTokens,
                        timeoutSeconds,
                        customSystemPrompt,
                    )
                    apiKeyInput = ""
                },
                enabled = resolvedOk && modelId.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("ai_config_save_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PureWhite,
                    contentColor = PureBlack,
                    disabledContainerColor = ElevatedHudSurface,
                    disabledContentColor = TextMuted,
                ),
            ) {
                Text("Save AI Configuration", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CapabilityToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionDiagnosticBanner(result: ConnectionDiagnosticResult) {
    val ok = result.error == null && result.authOk && result.modelVerified
    val fg = if (ok) PureWhite else SilverAccent
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ElevatedHudSurface, MaterialTheme.shapes.small)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                contentDescription = "Diagnostic status",
                tint = fg,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = result.summary,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = fg,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HudStatusChip(
                label = if (result.authOk) "AUTH OK" else "AUTH FAIL",
                accent = if (result.authOk) PureWhite else TextMuted,
                inverted = result.authOk,
            )
            HudStatusChip(
                label = if (result.streamingSupported) "STREAM ON" else "STREAM OFF",
                accent = if (result.streamingSupported) PureWhite else TextMuted,
            )
            HudStatusChip(
                label = if (result.toolsSupported) "TOOLS ON" else "TOOLS OFF",
                accent = if (result.toolsSupported) PureWhite else TextMuted,
            )
        }
    }
}
