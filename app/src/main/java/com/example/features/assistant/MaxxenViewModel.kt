package com.example.features.assistant

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ai.AiMessage
import com.example.core.ai.AiStreamEvent
import com.example.core.ai.AiToolCall
import com.example.core.ai.AudioTranscriptionUiState
import com.example.core.ai.BluesMindsClient
import com.example.core.ai.ConnectionDiagnosticResult
import com.example.core.ai.GeminiAudioTranscriber
import com.example.core.ai.GeminiLiveVoiceController
import com.example.core.ai.HindiHinglishNormalizer
import com.example.core.ai.LiveVoiceState
import com.example.core.audio.WavAudioRecorder
import com.example.core.automation.ActionSafetyLevel
import com.example.core.automation.ActionSafetyPolicy
import com.example.core.automation.AlarmTimerManager
import com.example.core.automation.AndroidToolRegistry
import com.example.core.automation.PendingConfirmationRequest
import com.example.core.automation.RoutineNotificationHelper
import com.example.core.automation.RoutineScheduler
import com.example.core.automation.RoutineStepCodec
import com.example.core.automation.RoutineStepSpec
import com.example.core.database.AppUsageEntity
import com.example.core.database.AssistantMemoryEntity
import com.example.core.database.AutomationAuditEntity
import com.example.core.database.ChatMessageEntity
import com.example.core.database.ConversationSessionEntity
import com.example.core.database.CountdownTimerEntity
import com.example.core.database.MaxxenDatabase
import com.example.core.database.MemoryRepository
import com.example.core.database.RoutineEntity
import com.example.core.permissions.PermissionSnapshot
import com.example.core.permissions.PermissionStatusManager
import com.example.core.security.KeystoreSecretVault
import com.example.core.security.SensitiveDataFilter
import com.example.core.settings.AppSettingsDataStore
import com.example.core.settings.MaxxenSettings
import com.example.core.settings.PersonalityTone
import com.example.core.settings.SttLanguageMode
import com.example.core.update.AppUpdateController
import com.example.core.update.AppUpdateState
import com.example.core.voice.MaxxenAudioFeedback
import com.example.core.voice.MaxxenSttManager
import com.example.core.voice.MaxxenTtsManager
import com.example.core.voice.TtsVoiceOption
import com.example.core.wakeword.WakePhrase
import com.example.core.wakeword.WakeWordEngine
import com.example.core.web.WebCitation
import com.example.core.workspace.GoogleWorkspaceClient
import com.example.core.workspace.WorkspaceAuthManager
import com.example.core.workspace.WorkspaceConnectionState
import com.example.features.interpreter.InterpreterTurnUi
import com.example.services.ScreenCaptureService
import com.example.services.VoiceForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

enum class AssistantStatus(val label: String) {
    STANDBY("STANDBY"),
    LISTENING("LISTENING"),
    PROCESSING("PROCESSING"),
    EXECUTING("EXECUTING"),
    SPEAKING("SPEAKING"),
    ERROR("ERROR"),
}

data class LiveTimerUi(
    val entity: CountdownTimerEntity,
    val remainingSeconds: Long,
    val formattedRemaining: String,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MaxxenViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val secretVault = KeystoreSecretVault(appContext)
    private val settingsStore = AppSettingsDataStore(appContext)
    private val database = MaxxenDatabase.getInstance(appContext)
    private val memoryRepository = MemoryRepository(database.maxxenDao())
    val permissionManager = PermissionStatusManager(appContext)
    private val alarmTimerManager = AlarmTimerManager(appContext, memoryRepository)
    private val routineScheduler = RoutineScheduler(appContext)
    val workspaceAuthManager = WorkspaceAuthManager(appContext)
    private val workspaceClient = GoogleWorkspaceClient(workspaceAuthManager)
    private val toolRegistry = AndroidToolRegistry(
        context = appContext,
        permissionManager = permissionManager,
        memoryRepository = memoryRepository,
        alarmTimerManager = alarmTimerManager,
        routineScheduler = routineScheduler,
        workspaceAuthManager = workspaceAuthManager,
        workspaceClient = workspaceClient,
    )
    private val aiClient = BluesMindsClient(secretVault)
    private val liveVoiceController = GeminiLiveVoiceController(viewModelScope)
    private val wavAudioRecorder = WavAudioRecorder(viewModelScope)
    private val audioTranscriber = GeminiAudioTranscriber(appContext)
    val appUpdateController = AppUpdateController(appContext)
    private val ttsManager = MaxxenTtsManager(appContext)
    private val sttManager = MaxxenSttManager(appContext)
    private val wakeWordEngine = WakeWordEngine(appContext, sttManager, ttsManager, viewModelScope)

    val settings: StateFlow<MaxxenSettings> = settingsStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MaxxenSettings(),
    )

    val hasApiKey: StateFlow<Boolean> = secretVault.hasApiKeyFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = false,
    )

    val sessions: StateFlow<List<ConversationSessionEntity>> = memoryRepository.sessions.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val memories: StateFlow<List<AssistantMemoryEntity>> = memoryRepository.memories.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val topApps: StateFlow<List<AppUsageEntity>> = memoryRepository.topApps.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val auditLogs: StateFlow<List<AutomationAuditEntity>> = memoryRepository.auditLogs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val routines: StateFlow<List<RoutineEntity>> = memoryRepository.routines.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val workspaceState: StateFlow<WorkspaceConnectionState> = workspaceAuthManager.connectionState

    private val tickerFlow = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000L)
        }
    }

    val liveTimers: StateFlow<List<LiveTimerUi>> = memoryRepository.timers
        .flatMapLatest { timers ->
            if (timers.isEmpty()) {
                flowOf(emptyList())
            } else {
                tickerFlow.combine(flowOf(timers)) { now, list ->
                    list.map { t ->
                        val remMs = if (t.isRunning) {
                            (t.targetEndEpochMs - now).coerceAtLeast(0L)
                        } else {
                            t.remainingMillis.coerceAtLeast(0L)
                        }
                        val remSec = (remMs / 1000L).coerceAtLeast(0L)
                        val hrs = remSec / 3600
                        val mins = (remSec % 3600) / 60
                        val secs = remSec % 60
                        val formatted = if (hrs > 0) {
                            "%d:%02d:%02d".format(hrs, mins, secs)
                        } else {
                            "%02d:%02d".format(mins, secs)
                        }
                        LiveTimerUi(entity = t, remainingSeconds = remSec, formattedRemaining = formatted)
                    }
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    val availableVoices: StateFlow<List<TtsVoiceOption>> = ttsManager.availableVoices

    private val _activeSessionId = MutableStateFlow("")
    val activeSessionId: StateFlow<String> = _activeSessionId.asStateFlow()

    val currentMessages: StateFlow<List<ChatMessageEntity>> = _activeSessionId
        .flatMapLatest { id ->
            if (id.isBlank()) flowOf(emptyList()) else memoryRepository.observeMessages(id)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )

    private val _assistantStatus = MutableStateFlow(AssistantStatus.STANDBY)
    val assistantStatus: StateFlow<AssistantStatus> = _assistantStatus.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _liveTranscript = MutableStateFlow("")
    val liveTranscript: StateFlow<String> = _liveTranscript.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmationRequest?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmationRequest?> = _pendingConfirmation.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _permissionSnapshot = MutableStateFlow(permissionManager.snapshot())
    val permissionSnapshot: StateFlow<PermissionSnapshot> = _permissionSnapshot.asStateFlow()

    private val _connectionDiagnostic = MutableStateFlow<ConnectionDiagnosticResult?>(null)
    val connectionDiagnostic: StateFlow<ConnectionDiagnosticResult?> = _connectionDiagnostic.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _aiConfigSavedBanner = MutableStateFlow<String?>(null)
    val aiConfigSavedBanner: StateFlow<String?> = _aiConfigSavedBanner.asStateFlow()

    val updateState: StateFlow<AppUpdateState> = appUpdateController.state

    private val _calibrationMessage = MutableStateFlow<String?>(null)
    val calibrationMessage: StateFlow<String?> = _calibrationMessage.asStateFlow()

    private val _deviceQuickTelemetry = MutableStateFlow("Battery & Network ready")
    val deviceQuickTelemetry: StateFlow<String> = _deviceQuickTelemetry.asStateFlow()

    private val _pendingAssistListenLaunch = MutableStateFlow(false)
    val pendingAssistListenLaunch: StateFlow<Boolean> = _pendingAssistListenLaunch.asStateFlow()

    private val _pendingBriefingLaunch = MutableStateFlow(false)
    val pendingBriefingLaunch: StateFlow<Boolean> = _pendingBriefingLaunch.asStateFlow()

    private val _pendingSharedText = MutableStateFlow<String?>(null)
    val pendingSharedText: StateFlow<String?> = _pendingSharedText.asStateFlow()

    private val _activeCitations = MutableStateFlow<List<WebCitation>>(emptyList())
    val activeCitations: StateFlow<List<WebCitation>> = _activeCitations.asStateFlow()

    private val _interpreterTurns = MutableStateFlow<List<InterpreterTurnUi>>(emptyList())
    val interpreterTurns: StateFlow<List<InterpreterTurnUi>> = _interpreterTurns.asStateFlow()

    private val _isInterpreterBusy = MutableStateFlow(false)
    val isInterpreterBusy: StateFlow<Boolean> = _isInterpreterBusy.asStateFlow()

    val liveVoiceState: StateFlow<LiveVoiceState> = liveVoiceController.state
    val liveVoiceOptions: List<String> get() = liveVoiceController.availableVoices

    private val _transcribeUiState = MutableStateFlow<AudioTranscriptionUiState>(AudioTranscriptionUiState.Idle)
    val transcribeUiState: StateFlow<AudioTranscriptionUiState> = _transcribeUiState.asStateFlow()
    val isRecordingAudio: StateFlow<Boolean> = wavAudioRecorder.isRecording
    val recorderElapsedMs: StateFlow<Long> = wavAudioRecorder.elapsedMs
    val recorderAmplitude: StateFlow<Float> = wavAudioRecorder.amplitude

    @Volatile
    private var cancelLoopRequested: Boolean = false

    val isWakeServiceActive: StateFlow<Boolean> = VoiceForegroundService.serviceActive
    val wakeStatusDetail: StateFlow<String> = wakeWordEngine.statusDetail

    val isMicLive: StateFlow<Boolean> = combine(
        sttManager.isListening,
        wakeWordEngine.isMicActive,
    ) { sttOn, wakeOn -> sttOn || wakeOn }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false,
    )

    val waveformEnergy: StateFlow<Float> = combine(
        sttManager.rmsNormalized,
        wakeWordEngine.ambientRms,
        ttsManager.isSpeaking,
        _assistantStatus,
    ) { sttRms, wakeRms, speaking, status ->
        when {
            sttRms > 0.02f -> sttRms
            speaking -> 0.58f
            status == AssistantStatus.PROCESSING -> 0.42f
            status == AssistantStatus.EXECUTING -> 0.65f
            else -> wakeRms
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0f,
    )

    private var activeCommandJob: Job? = null
    private var mediaProjectionResultCode: Int? = null
    private var mediaProjectionDataIntent: Intent? = null
    private var screenCaptureRequestLauncher: (() -> Unit)? = null
    private var pendingScreenUnderstandAfterConsent: Boolean = false

    private val _isInitialLoadReady = MutableStateFlow(false)
    val isInitialLoadReady: StateFlow<Boolean> = _isInitialLoadReady.asStateFlow()

    init {
        VoiceForegroundService.sharedWakeEngine = wakeWordEngine

        viewModelScope.launch {
            val loadedSettings = settingsStore.settingsFlow.first()
            secretVault.hasApiKeyFlow.first()
            _isInitialLoadReady.value = true

            // Keep background wake-word standby active automatically when re-entering app
            if (loadedSettings.wakeWordEnabled &&
                permissionManager.hasPermission(android.Manifest.permission.RECORD_AUDIO) &&
                !VoiceForegroundService.serviceActive.value
            ) {
                val threshold = minOf(loadedSettings.maxxenEnergyThreshold, loadedSettings.helloAiEnergyThreshold)
                runCatching {
                    VoiceForegroundService.startService(appContext, loadedSettings.wakeSensitivity, threshold)
                }
            }

            if (loadedSettings.autoUpdateEnabled) {
                appUpdateController.checkForUpdates(loadedSettings.updateManifestUrl)
            }
        }

        viewModelScope.launch {
            RoutineNotificationHelper.ensureChannel(appContext)
            memoryRepository.seedDefaultRoutinesIfEmpty()
            memoryRepository.getAllRoutines().forEach { routineScheduler.syncSchedule(it) }
            val session = memoryRepository.getOrCreateActiveSession()
            _activeSessionId.value = session.id
            settingsStore.setActiveSessionId(session.id)
        }

        viewModelScope.launch {
            settings.collect { s ->
                ttsManager.applyConfiguration(s.ttsSpeechRate, s.ttsPitch, s.ttsVoiceName)
                wakeWordEngine.sensitivity = s.wakeSensitivity
                wakeWordEngine.calibratedThreshold = minOf(s.maxxenEnergyThreshold, s.helloAiEnergyThreshold)
            }
        }

        viewModelScope.launch {
            sttManager.partialText.collect { partial ->
                if (partial.isNotBlank()) {
                    _liveTranscript.value = partial
                }
            }
        }

        viewModelScope.launch {
            ttsManager.isSpeaking.collect { speaking ->
                if (!speaking && _assistantStatus.value == AssistantStatus.SPEAKING) {
                    _assistantStatus.value = AssistantStatus.STANDBY
                    wakeWordEngine.pausedForActiveCommand = false
                }
            }
        }

        viewModelScope.launch {
            VoiceForegroundService.wakeTriggers.collect { match ->
                handleWakeWordTriggered(match.phrase, match.trailingCommand)
            }
        }

        refreshPermissionsAndTelemetry()
    }

    fun registerScreenCaptureLauncher(launcher: () -> Unit) {
        screenCaptureRequestLauncher = launcher
    }

    fun onMediaProjectionResult(resultCode: Int, data: Intent?) {
        if (resultCode == android.app.Activity.RESULT_OK && data != null) {
            mediaProjectionResultCode = resultCode
            mediaProjectionDataIntent = data
            refreshPermissionsAndTelemetry()
            if (pendingScreenUnderstandAfterConsent) {
                pendingScreenUnderstandAfterConsent = false
                submitUserCommand("Inspect my screen and tell me what is visible.", speakReply = true)
            }
        } else {
            pendingScreenUnderstandAfterConsent = false
        }
    }

    fun refreshPermissionsAndTelemetry() {
        _permissionSnapshot.value = permissionManager.snapshot(
            screenCaptureReady = mediaProjectionDataIntent != null,
        )
        viewModelScope.launch {
            val bat = toolRegistry.evaluateAndExecute(
                toolName = "get_battery_status",
                argumentsJson = "{}",
                userConfirmed = true,
                persistAuditLogs = false,
            )
            val net = toolRegistry.evaluateAndExecute(
                toolName = "get_connectivity_status",
                argumentsJson = "{}",
                userConfirmed = true,
                persistAuditLogs = false,
            )
            _deviceQuickTelemetry.value = "${bat.resultMessage} ${net.resultMessage}"
        }
    }

    fun toggleWakeWordService(enable: Boolean) {
        val current = settings.value
        viewModelScope.launch {
            settingsStore.updateWakeWordSettings(
                enabled = enable,
                sensitivity = current.wakeSensitivity,
                timeoutSeconds = current.wakeTimeoutSeconds,
            )
            if (enable) {
                val threshold = minOf(current.maxxenEnergyThreshold, current.helloAiEnergyThreshold)
                VoiceForegroundService.startService(appContext, current.wakeSensitivity, threshold)
            } else {
                VoiceForegroundService.stopService(appContext)
            }
        }
    }

    fun updateWakeWordConfig(enabled: Boolean, sensitivity: Float, timeoutSeconds: Int) {
        viewModelScope.launch {
            settingsStore.updateWakeWordSettings(enabled, sensitivity, timeoutSeconds)
            if (enabled) {
                val threshold = minOf(settings.value.maxxenEnergyThreshold, settings.value.helloAiEnergyThreshold)
                VoiceForegroundService.startService(appContext, sensitivity, threshold)
            } else {
                VoiceForegroundService.stopService(appContext)
            }
        }
    }

    fun calibrateWakePhrase(phrase: WakePhrase) {
        viewModelScope.launch {
            _calibrationMessage.value = "Listening... Say \"${phrase.displayName}\" clearly now."
            val result = wakeWordEngine.recordCalibrationSample()
            result.fold(
                onSuccess = { threshold ->
                    settingsStore.saveWakeCalibration(phrase.displayName, threshold)
                    _calibrationMessage.value =
                        "Calibrated ${phrase.displayName} (threshold ${"%.3f".format(threshold)})."
                    if (settings.value.wakeWordEnabled) {
                        VoiceForegroundService.startService(
                            appContext,
                            settings.value.wakeSensitivity,
                            threshold,
                        )
                    }
                },
                onFailure = { err ->
                    _calibrationMessage.value = "Calibration failed: ${err.message}"
                },
            )
        }
    }

    fun saveApiSetupAndEnter(
        apiKey: String,
        baseUrl: String,
        modelId: String,
        onComplete: () -> Unit,
    ) {
        viewModelScope.launch {
            if (apiKey.isNotBlank()) {
                secretVault.saveApiKey(apiKey)
            }
            val current = settings.value
            settingsStore.updateAiConfig(
                baseUrl = baseUrl,
                modelId = modelId,
                streamingEnabled = current.streamingEnabled,
                toolsEnabled = current.toolsEnabled,
                visionEnabled = current.visionEnabled,
                audioInputEnabled = current.audioInputEnabled,
                temperature = current.temperature,
                maxTokens = current.maxTokens,
                requestTimeoutSeconds = current.requestTimeoutSeconds,
                customSystemPrompt = current.customSystemPrompt,
            )
            settingsStore.setHasCompletedSetup(true)
            onComplete()
        }
    }

    fun updateAiAdvancedConfig(
        apiKeyInput: String?,
        baseUrl: String,
        modelId: String,
        streamingEnabled: Boolean,
        toolsEnabled: Boolean,
        visionEnabled: Boolean,
        audioInputEnabled: Boolean,
        temperature: Float,
        maxTokens: Int,
        requestTimeoutSeconds: Int,
        customSystemPrompt: String,
    ) {
        viewModelScope.launch {
            if (!apiKeyInput.isNullOrBlank()) {
                secretVault.saveApiKey(apiKeyInput)
            }
            settingsStore.updateAiConfig(
                baseUrl = baseUrl,
                modelId = modelId,
                streamingEnabled = streamingEnabled,
                toolsEnabled = toolsEnabled,
                visionEnabled = visionEnabled,
                audioInputEnabled = audioInputEnabled,
                temperature = temperature,
                maxTokens = maxTokens,
                requestTimeoutSeconds = requestTimeoutSeconds,
                customSystemPrompt = customSystemPrompt,
            )
            _aiConfigSavedBanner.value = "Saved • Active on ${baseUrl.trim().removePrefix("https://").removePrefix("http://").substringBefore('/')} ($modelId)"
            delay(3500L)
            _aiConfigSavedBanner.value = null
        }
    }

    fun removeStoredApiKey() {
        viewModelScope.launch {
            secretVault.clearApiKey()
            settingsStore.setLastTestedStatus("API Key Removed")
            _connectionDiagnostic.value = null
        }
    }

    fun testConnection(apiKeyOverride: String? = null, baseUrlOverride: String? = null, modelOverride: String? = null) {
        viewModelScope.launch {
            _isTestingConnection.value = true
            val current = settings.value
            val result = aiClient.testConnectionAndCapabilities(
                baseUrl = baseUrlOverride ?: current.baseUrl,
                modelId = modelOverride ?: current.modelId,
                apiKeyOverride = apiKeyOverride?.takeIf { it.isNotBlank() },
            )
            _connectionDiagnostic.value = result
            settingsStore.setLastTestedStatus(result.summary)
            _isTestingConnection.value = false
        }
    }

    fun checkForUpdates(customFeedUrl: String = settings.value.updateManifestUrl) {
        viewModelScope.launch {
            if (customFeedUrl.trim() != settings.value.updateManifestUrl) {
                settingsStore.updateAutoUpdateSettings(settings.value.autoUpdateEnabled, customFeedUrl)
            }
            appUpdateController.checkForUpdates(customFeedUrl)
        }
    }

    fun updateAutoUpdatePreferences(enabled: Boolean, customFeedUrl: String) {
        viewModelScope.launch {
            settingsStore.updateAutoUpdateSettings(enabled, customFeedUrl)
        }
    }

    fun handleSystemAssistantIntent(
        startListening: Boolean,
        resumeWake: Boolean,
        runBriefing: Boolean = false,
        sharedText: String? = null,
    ) {
        if (resumeWake && permissionManager.hasPermission(android.Manifest.permission.RECORD_AUDIO)) {
            toggleWakeWordService(true)
        }
        if (startListening) {
            _pendingAssistListenLaunch.value = true
        }
        if (runBriefing) {
            _pendingBriefingLaunch.value = true
        }
        if (!sharedText.isNullOrBlank()) {
            _pendingSharedText.value = sharedText
        }
    }

    fun consumePendingAssistLaunch() {
        _pendingAssistListenLaunch.value = false
    }

    fun consumePendingBriefingLaunch() {
        _pendingBriefingLaunch.value = false
    }

    fun consumePendingSharedText() {
        _pendingSharedText.value = null
    }

    fun toggleContinuousVoiceLoop(enabled: Boolean) {
        if (!enabled) cancelLoopRequested = true else cancelLoopRequested = false
        viewModelScope.launch {
            settingsStore.setContinuousVoiceLoop(enabled)
        }
    }

    fun connectGoogleWorkspace(activity: Activity?, launchConsent: (IntentSenderRequest) -> Unit) {
        workspaceAuthManager.beginAuthorization(activity, launchConsent)
    }

    fun onWorkspaceConsentResult(data: Intent?) {
        workspaceAuthManager.handleConsentActivityResult(data)
        viewModelScope.launch {
            workspaceAuthManager.refreshAccountProfile()
        }
    }

    fun disconnectGoogleWorkspace() {
        workspaceAuthManager.disconnect()
    }

    fun runRoutine(routineId: String, speakReply: Boolean = false) {
        viewModelScope.launch {
            val routine = memoryRepository.getRoutineById(routineId) ?: return@launch
            _assistantStatus.value = AssistantStatus.EXECUTING
            _liveTranscript.value = "Routine: ${routine.name}"
            _streamingReply.value = "Running ${routine.name}..."
            val outcome = toolRegistry.evaluateAndExecute(
                toolName = "run_routine",
                argumentsJson = """{"name":"${routine.id}"}""",
                userConfirmed = true,
                persistAuditLogs = settings.value.saveAutomationLogs,
            )
            _streamingReply.value = outcome.resultMessage
            finishWithResponse(outcome.resultMessage, speakReply)
        }
    }

    fun toggleRoutineEnabled(
        routine: RoutineEntity,
        enabled: Boolean,
        onUpdated: (RoutineEntity) -> Unit = {},
    ) {
        viewModelScope.launch {
            val updated = routine.copy(enabled = enabled)
            memoryRepository.upsertRoutine(updated)
            routineScheduler.syncSchedule(updated)
            onUpdated(updated)
        }
    }

    fun createCustomRoutine(
        name: String,
        voicePhrase: String,
        triggerType: String,
        scheduleHour: Int,
        scheduleMinute: Int,
        steps: List<RoutineStepSpec>,
        onCreated: (RoutineEntity) -> Unit = {},
    ) {
        viewModelScope.launch {
            val entity = RoutineEntity(
                id = "routine_${UUID.randomUUID().toString().take(8)}",
                name = name.trim(),
                description = steps.joinToString(" -> ") { it.label },
                triggerType = triggerType,
                voicePhrase = voicePhrase.trim(),
                scheduleHour = scheduleHour,
                scheduleMinute = scheduleMinute,
                stepsJson = RoutineStepCodec.encode(steps),
                enabled = true,
                isBuiltIn = false,
            )
            memoryRepository.upsertRoutine(entity)
            routineScheduler.syncSchedule(entity)
            onCreated(entity)
        }
    }

    fun deleteRoutine(routineId: String, onDeleted: (String) -> Unit = {}) {
        viewModelScope.launch {
            routineScheduler.cancelSchedule(routineId)
            memoryRepository.deleteRoutine(routineId)
            onDeleted(routineId)
        }
    }

    fun importCloudRoutines(cloudRoutines: List<RoutineEntity>) {
        if (cloudRoutines.isEmpty()) return
        viewModelScope.launch {
            val existingById = memoryRepository.getAllRoutines().associateBy { it.id }
            cloudRoutines.forEach { remote ->
                val local = existingById[remote.id]
                if (local == null || local.name != remote.name || local.enabled != remote.enabled || local.stepsJson != remote.stepsJson) {
                    memoryRepository.upsertRoutine(remote)
                    routineScheduler.syncSchedule(remote)
                }
            }
        }
    }

    fun importCloudMemories(cloudMemories: List<AssistantMemoryEntity>) {
        if (cloudMemories.isEmpty()) return
        viewModelScope.launch {
            val existingByKey = memoryRepository.getAllMemoryFacts().associateBy { it.memoryKey }
            cloudMemories.forEach { remote ->
                val local = existingByKey[remote.memoryKey]
                if (local == null || remote.updatedAt > local.updatedAt) {
                    memoryRepository.rememberFact(remote.memoryKey, remote.memoryValue, remote.category)
                }
            }
        }
    }

    fun startQuickTimer(minutes: Int, label: String) {
        viewModelScope.launch {
            alarmTimerManager.startTimer(minutes * 60, label)
        }
    }

    fun pauseOrResumeTimer(timer: CountdownTimerEntity) {
        viewModelScope.launch {
            alarmTimerManager.pauseOrResumeTimer(timer)
        }
    }

    fun cancelTimer(timerId: String) {
        viewModelScope.launch {
            alarmTimerManager.cancelTimer(timerId)
        }
    }

    fun triggerMorningBriefing(speakReply: Boolean = false) {
        viewModelScope.launch {
            _assistantStatus.value = AssistantStatus.EXECUTING
            _liveTranscript.value = "Morning Briefing"
            _streamingReply.value = "Preparing your briefing..."
            val outcome = toolRegistry.evaluateAndExecute(
                toolName = "generate_morning_briefing",
                argumentsJson = "{}",
                userConfirmed = true,
                persistAuditLogs = settings.value.saveAutomationLogs,
            )
            _streamingReply.value = outcome.resultMessage
            finishWithResponse(outcome.resultMessage, speakReply)
        }
    }

    fun updateVoiceSettings(
        speechRate: Float,
        pitch: Float,
        voiceName: String,
        languageMode: SttLanguageMode,
        personalityTone: PersonalityTone,
        continuousVoiceLoop: Boolean = settings.value.continuousVoiceLoop,
    ) {
        if (!continuousVoiceLoop) cancelLoopRequested = true
        viewModelScope.launch {
            settingsStore.updateVoiceSettings(
                speechRate = speechRate,
                pitch = pitch,
                voiceName = voiceName,
                languageMode = languageMode,
                personalityTone = personalityTone,
                continuousVoiceLoop = continuousVoiceLoop,
            )
        }
    }

    fun speakTestSample() {
        ttsManager.speak("MAXXENVOICE online. Ready for your command.")
    }

    fun startOrInterruptVoiceInput() {
        // Interruptible speech (barge-in)
        if (ttsManager.isSpeaking.value) {
            cancelLoopRequested = true
            ttsManager.stop()
        }
        if (sttManager.isListening.value) {
            cancelLoopRequested = true
            sttManager.stopListening()
            _assistantStatus.value = AssistantStatus.STANDBY
            wakeWordEngine.pausedForActiveCommand = false
            return
        }

        if (!permissionManager.hasPermission(android.Manifest.permission.RECORD_AUDIO)) {
            _lastError.value = "Microphone permission is required for voice commands."
            _assistantStatus.value = AssistantStatus.ERROR
            return
        }

        cancelLoopRequested = false
        wakeWordEngine.pausedForActiveCommand = true
        _lastError.value = null
        _liveTranscript.value = ""
        _assistantStatus.value = AssistantStatus.LISTENING

        viewModelScope.launch {
            MaxxenAudioFeedback.playActivationChime()
            sttManager.startListening(
                languageMode = settings.value.sttLanguageMode,
                timeoutSeconds = settings.value.wakeTimeoutSeconds,
                preferOffline = false,
                onResult = { spoken ->
                    _liveTranscript.value = spoken
                    handleSpokenOrTextResult(spoken, speakReply = true)
                },
                onError = { errMsg ->
                    _lastError.value = errMsg
                    _assistantStatus.value = AssistantStatus.ERROR
                    wakeWordEngine.pausedForActiveCommand = false
                },
            )
        }
    }

    private fun startFollowUpListeningInternal() {
        if (cancelLoopRequested || !settings.value.continuousVoiceLoop) return
        if (!permissionManager.hasPermission(android.Manifest.permission.RECORD_AUDIO)) return
        if (sttManager.isListening.value || ttsManager.isSpeaking.value) return

        wakeWordEngine.pausedForActiveCommand = true
        _assistantStatus.value = AssistantStatus.LISTENING
        viewModelScope.launch {
            MaxxenAudioFeedback.playActivationChime()
            sttManager.startListening(
                languageMode = settings.value.sttLanguageMode,
                timeoutSeconds = settings.value.wakeTimeoutSeconds,
                preferOffline = false,
                onResult = { spoken ->
                    _liveTranscript.value = spoken
                    handleSpokenOrTextResult(spoken, speakReply = true)
                },
                onError = {
                    // On follow-up silence or timeout, exit continuous loop silently back to standby
                    _assistantStatus.value = AssistantStatus.STANDBY
                    wakeWordEngine.pausedForActiveCommand = false
                },
            )
        }
    }

    private fun handleWakeWordTriggered(phrase: WakePhrase?, trailingCommand: String) {
        viewModelScope.launch {
            if (ttsManager.isSpeaking.value) ttsManager.stop()
            MaxxenAudioFeedback.playActivationChime()
            if (trailingCommand.isNotBlank()) {
                _liveTranscript.value = trailingCommand
                submitUserCommand(trailingCommand, speakReply = true)
            } else {
                _assistantStatus.value = AssistantStatus.LISTENING
                val greeting = if (phrase == WakePhrase.HELLO_AI) "I'm listening." else "Yes?"
                ttsManager.speak(greeting) {
                    viewModelScope.launch {
                        delay(180L)
                        sttManager.startListening(
                            languageMode = settings.value.sttLanguageMode,
                            timeoutSeconds = settings.value.wakeTimeoutSeconds,
                            preferOffline = false,
                            onResult = { spoken ->
                                _liveTranscript.value = spoken
                                handleSpokenOrTextResult(spoken, speakReply = true)
                            },
                            onError = { err ->
                                _lastError.value = err
                                _assistantStatus.value = AssistantStatus.STANDBY
                                wakeWordEngine.pausedForActiveCommand = false
                            },
                        )
                    }
                }
            }
        }
    }

    private fun handleSpokenOrTextResult(rawText: String, speakReply: Boolean) {
        // Check if waiting on Level 2 voice confirmation
        val pending = _pendingConfirmation.value
        if (pending != null) {
            val lower = rawText.trim().lowercase()
            if (lower in setOf("yes", "confirm", "approve", "ok", "okay", "haan", "ha", "karo")) {
                resolvePendingConfirmation(approved = true)
                return
            } else if (lower in setOf("no", "cancel", "deny", "stop", "nahi", "mat karo")) {
                resolvePendingConfirmation(approved = false)
                return
            }
        }
        submitUserCommand(rawText, speakReply)
    }

    fun submitUserCommand(rawInput: String, speakReply: Boolean = false) {
        val clean = rawInput.trim()
        if (clean.isEmpty()) return

        if (isExitVoiceCommand(clean)) {
            cancelLoopRequested = true
            _liveTranscript.value = clean
            val bye = "Hands-free loop paused."
            _streamingReply.value = bye
            finishWithResponse(bye, speakReply = speakReply, allowContinuousFollowUp = false)
            return
        }

        activeCommandJob?.cancel()
        activeCommandJob = viewModelScope.launch {
            cancelLoopRequested = false
            _lastError.value = null
            _streamingReply.value = ""
            _activeCitations.value = emptyList()
            _liveTranscript.value = clean

            val sessionId = _activeSessionId.value.ifBlank {
                memoryRepository.getOrCreateActiveSession().id.also { _activeSessionId.value = it }
            }
            val currentSettings = settings.value

            // Level 3 hard safety policy gate before AI invocation
            val restrictedReason = ActionSafetyPolicy.isRestrictedIntent(clean)
            if (restrictedReason != null) {
                memoryRepository.recordAudit(
                    toolName = "policy_guard",
                    rawArgs = clean,
                    safetyLevel = ActionSafetyLevel.LEVEL_3_RESTRICTED.name,
                    decisionStatus = "BLOCKED_POLICY",
                    success = false,
                    resultSummary = restrictedReason,
                    persistLogs = currentSettings.saveAutomationLogs,
                )
                _streamingReply.value = restrictedReason
                MaxxenAudioFeedback.playErrorChime()
                finishWithResponse(restrictedReason, speakReply, allowContinuousFollowUp = false)
                return@launch
            }

            // Hindi / Hinglish normalization pre-processor
            val normalized = HindiHinglishNormalizer.normalize(clean)

            memoryRepository.saveMessage(
                sessionId = sessionId,
                role = "user",
                rawText = clean,
                normalizedText = normalized.normalizedText,
                detectedLanguage = normalized.detectedLanguage,
                persistHistory = currentSettings.saveConversationHistory,
            )

            // Persist explicit user preference cues safely
            if (clean.startsWith("remember that ", ignoreCase = true) ||
                clean.startsWith("remember ", ignoreCase = true)
            ) {
                val fact = clean.replaceFirst(Regex("^remember(?:\\s+that)?\\s+", RegexOption.IGNORE_CASE), "")
                memoryRepository.rememberFact(
                    key = "user_note_${System.currentTimeMillis() % 10000}",
                    value = fact,
                    category = "PREFERENCE",
                )
            }

            _assistantStatus.value = AssistantStatus.PROCESSING

            val memoryFacts = memoryRepository.getAllMemoryFacts()
            val recentMsgs = memoryRepository.getRecentContextMessages(sessionId, limit = 10)
            val historyMsgs = if (
                currentSettings.saveConversationHistory &&
                recentMsgs.lastOrNull()?.role == "user" &&
                recentMsgs.lastOrNull()?.rawText == clean
            ) {
                recentMsgs.dropLast(1)
            } else {
                recentMsgs
            }
            val systemPrompt = buildSystemPrompt(currentSettings, memoryFacts)

            val aiMessages = mutableListOf(AiMessage(role = "system", content = systemPrompt))
            for (msg in historyMsgs) {
                if (msg.role == "user" || msg.role == "assistant") {
                    aiMessages.add(
                        AiMessage(
                            role = msg.role,
                            content = msg.normalizedText.ifBlank { msg.rawText },
                        ),
                    )
                }
            }
            val promptContent = if (normalized.wasNormalized) {
                "${normalized.normalizedText}\n(Original ${normalized.detectedLanguage} input: \"${normalized.rawText}\")"
            } else {
                normalized.normalizedText
            }
            aiMessages.add(AiMessage(role = "user", content = promptContent))

            val tools = toolRegistry.getToolDefinitions()
            runAiTurn(
                sessionId = sessionId,
                messages = aiMessages,
                tools = tools,
                currentSettings = currentSettings,
                speakReply = speakReply,
                depth = 0,
            )
        }
    }

    fun submitVisionQuery(base64Jpeg: String, ocrText: String, question: String) {
        val cleanQuestion = question.trim().ifBlank { "Describe what is in this photo and summarize extracted text." }
        activeCommandJob?.cancel()
        activeCommandJob = viewModelScope.launch {
            cancelLoopRequested = false
            _lastError.value = null
            _streamingReply.value = ""
            _activeCitations.value = emptyList()
            _liveTranscript.value = "[Vision] $cleanQuestion"

            val sessionId = _activeSessionId.value.ifBlank {
                memoryRepository.getOrCreateActiveSession().id.also { _activeSessionId.value = it }
            }
            val currentSettings = settings.value

            memoryRepository.saveMessage(
                sessionId = sessionId,
                role = "user",
                rawText = "[Vision Query] $cleanQuestion",
                normalizedText = cleanQuestion,
                detectedLanguage = "en",
                persistHistory = currentSettings.saveConversationHistory,
            )

            _assistantStatus.value = AssistantStatus.PROCESSING
            val memoryFacts = memoryRepository.getAllMemoryFacts()
            val systemPrompt = buildSystemPrompt(currentSettings, memoryFacts)
            val combinedUserPrompt = buildString {
                appendLine(cleanQuestion)
                if (ocrText.isNotBlank()) {
                    appendLine("\nOn-device ML Kit OCR extracted text:")
                    appendLine(ocrText)
                } else if (!currentSettings.visionEnabled) {
                    appendLine("\nNote: Vision image encoding is disabled in AI Config and no OCR text was detected in the frame.")
                }
            }.trim()

            val aiMessages = mutableListOf(
                AiMessage(role = "system", content = systemPrompt),
                AiMessage(
                    role = "user",
                    content = combinedUserPrompt,
                    imageBase64Jpeg = if (currentSettings.visionEnabled) base64Jpeg else null,
                ),
            )
            runAiTurn(
                sessionId = sessionId,
                messages = aiMessages,
                tools = toolRegistry.getToolDefinitions(),
                currentSettings = currentSettings,
                speakReply = true,
                depth = 0,
            )
        }
    }

    fun readOcrTextAloud(ocrText: String) {
        val clean = ocrText.trim()
        if (clean.isEmpty()) return
        _liveTranscript.value = "[Offline OCR Scan]"
        _streamingReply.value = clean
        finishWithResponse(clean, speakReply = true, allowContinuousFollowUp = false)
    }

    private fun isExitVoiceCommand(text: String): Boolean {
        val lower = text.trim().lowercase()
        return lower in setOf(
            "stop", "stop listening", "exit", "cancel", "goodbye", "bye",
            "band karo", "bas karo", "chup", "ruk jao",
        )
    }

    private suspend fun runAiTurn(
        sessionId: String,
        messages: MutableList<AiMessage>,
        tools: List<com.example.core.ai.AiToolDefinition>,
        currentSettings: MaxxenSettings,
        speakReply: Boolean,
        depth: Int,
        collectedCitations: MutableList<WebCitation> = mutableListOf(),
    ) {
        if (depth > 3) {
            _activeCitations.value = collectedCitations.distinctBy { it.url }
            finishWithResponse("Completed automation steps.", speakReply)
            return
        }

        var completedEvent: AiStreamEvent.Completed? = null
        var failedEvent: AiStreamEvent.Failed? = null

        aiClient.streamChatCompletion(
            baseUrl = currentSettings.baseUrl,
            modelId = currentSettings.modelId,
            messages = messages,
            tools = tools,
            useStreaming = currentSettings.streamingEnabled,
            useTools = currentSettings.toolsEnabled,
            allowVision = currentSettings.visionEnabled,
            allowAudio = currentSettings.audioInputEnabled,
            temperature = currentSettings.temperature.toDouble(),
            maxTokens = currentSettings.maxTokens,
            timeoutSeconds = currentSettings.requestTimeoutSeconds,
        ).collect { ev ->
            when (ev) {
                is AiStreamEvent.ContentDelta -> {
                    _streamingReply.value += ev.delta
                }
                is AiStreamEvent.ReasoningDelta -> {
                    // Reasoning tokens kept internal so spoken/UI output remains concise
                }
                is AiStreamEvent.Completed -> completedEvent = ev
                is AiStreamEvent.Failed -> failedEvent = ev
            }
        }

        val err = failedEvent
        if (err != null) {
            // If gateway rejected tool_calling parameter, retry cleanly without tools
            if (err.error is com.example.core.ai.AiError.GatewayRejectedFeature && currentSettings.toolsEnabled) {
                settingsStore.updateAiConfig(
                    baseUrl = currentSettings.baseUrl,
                    modelId = currentSettings.modelId,
                    streamingEnabled = currentSettings.streamingEnabled,
                    toolsEnabled = false,
                    visionEnabled = currentSettings.visionEnabled,
                    audioInputEnabled = currentSettings.audioInputEnabled,
                    temperature = currentSettings.temperature,
                    maxTokens = currentSettings.maxTokens,
                    requestTimeoutSeconds = currentSettings.requestTimeoutSeconds,
                    customSystemPrompt = currentSettings.customSystemPrompt,
                )
                _streamingReply.value = ""
                runAiTurn(
                    sessionId = sessionId,
                    messages = messages,
                    tools = emptyList(),
                    currentSettings = currentSettings.copy(toolsEnabled = false),
                    speakReply = speakReply,
                    depth = depth + 1,
                    collectedCitations = collectedCitations,
                )
                return
            }

            _lastError.value = err.error.userMessage
            _assistantStatus.value = AssistantStatus.ERROR
            MaxxenAudioFeedback.playErrorChime()
            wakeWordEngine.pausedForActiveCommand = false
            return
        }

        val done = completedEvent ?: return
        if (done.toolCalls.isEmpty()) {
            val reply = done.fullText.ifBlank { "Done." }
            _streamingReply.value = reply
            _activeCitations.value = collectedCitations.distinctBy { it.url }
            memoryRepository.saveMessage(
                sessionId = sessionId,
                role = "assistant",
                rawText = reply,
                latencyMs = done.latencyMs,
                persistHistory = currentSettings.saveConversationHistory,
            )
            memoryRepository.updateSessionSummary(sessionId, summary = reply.take(100))
            finishWithResponse(reply, speakReply)
            return
        }

        // Execute validated tool calls
        _assistantStatus.value = AssistantStatus.EXECUTING
        messages.add(
            AiMessage(
                role = "assistant",
                content = done.fullText.ifBlank { null },
                toolCalls = done.toolCalls,
            ),
        )

        for (tc: AiToolCall in done.toolCalls) {
            val outcome = toolRegistry.evaluateAndExecute(
                toolName = tc.name,
                argumentsJson = tc.argumentsJson,
                userConfirmed = false,
                persistAuditLogs = currentSettings.saveAutomationLogs,
                screenCaptureProvider = { captureScreenSingleFrame() },
            )

            if (outcome.citations.isNotEmpty()) {
                collectedCitations.addAll(outcome.citations)
                _activeCitations.value = collectedCitations.distinctBy { it.url }
            }

            if (outcome.requiresConfirmation && outcome.pendingRequest != null) {
                _pendingConfirmation.value = outcome.pendingRequest
                _streamingReply.value = outcome.resultMessage
                finishWithResponse(outcome.spokenResponseHint, speakReply = true, allowContinuousFollowUp = false)
                return
            }

            memoryRepository.saveMessage(
                sessionId = sessionId,
                role = "tool",
                rawText = outcome.resultMessage,
                toolName = tc.name,
                toolArgs = SensitiveDataFilter.redact(tc.argumentsJson),
                persistHistory = currentSettings.saveConversationHistory,
            )

            messages.add(
                AiMessage(
                    role = "tool",
                    toolCallId = tc.id,
                    content = outcome.resultMessage,
                ),
            )

            if (outcome.capturedImageBase64 != null && currentSettings.visionEnabled) {
                messages.add(
                    AiMessage(
                        role = "user",
                        content = "Analyze this captured Android screen and answer the user's request concisely.",
                        imageBase64Jpeg = outcome.capturedImageBase64,
                    ),
                )
            }
        }

        _streamingReply.value = ""
        _assistantStatus.value = AssistantStatus.PROCESSING
        runAiTurn(
            sessionId = sessionId,
            messages = messages,
            tools = tools,
            currentSettings = currentSettings,
            speakReply = speakReply,
            depth = depth + 1,
            collectedCitations = collectedCitations,
        )
    }

    fun resolvePendingConfirmation(approved: Boolean) {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        val currentSettings = settings.value
        val sessionId = _activeSessionId.value

        viewModelScope.launch {
            if (!approved) {
                memoryRepository.recordAudit(
                    toolName = pending.toolName,
                    rawArgs = pending.sanitizedArgs,
                    safetyLevel = ActionSafetyLevel.LEVEL_2_CONFIRM.name,
                    decisionStatus = "USER_DENIED",
                    success = false,
                    resultSummary = "Cancelled by user.",
                    persistLogs = currentSettings.saveAutomationLogs,
                )
                val msg = "Action cancelled."
                _streamingReply.value = msg
                finishWithResponse(msg, speakReply = true)
                return@launch
            }

            _assistantStatus.value = AssistantStatus.EXECUTING
            MaxxenAudioFeedback.playConfirmChime()
            val outcome = toolRegistry.evaluateAndExecute(
                toolName = pending.toolName,
                argumentsJson = pending.argumentsJson,
                userConfirmed = true,
                persistAuditLogs = currentSettings.saveAutomationLogs,
                screenCaptureProvider = { captureScreenSingleFrame() },
            )

            if (sessionId.isNotBlank()) {
                memoryRepository.saveMessage(
                    sessionId = sessionId,
                    role = "assistant",
                    rawText = outcome.resultMessage,
                    toolName = pending.toolName,
                    persistHistory = currentSettings.saveConversationHistory,
                )
            }

            if (outcome.capturedImageBase64 != null && currentSettings.visionEnabled) {
                val visionMsgs = mutableListOf(
                    AiMessage(role = "system", content = currentSettings.personalityTone.systemDirective),
                    AiMessage(
                        role = "user",
                        content = "Explain what is visible on this Android screen concisely and suggest safe next actions.",
                        imageBase64Jpeg = outcome.capturedImageBase64,
                    ),
                )
                _streamingReply.value = ""
                _assistantStatus.value = AssistantStatus.PROCESSING
                runAiTurn(
                    sessionId = sessionId,
                    messages = visionMsgs,
                    tools = emptyList(),
                    currentSettings = currentSettings,
                    speakReply = true,
                    depth = 1,
                )
            } else {
                _streamingReply.value = outcome.resultMessage
                finishWithResponse(outcome.spokenResponseHint, speakReply = true)
            }
        }
    }

    fun requestScreenUnderstandingNow() {
        if (mediaProjectionDataIntent == null) {
            pendingScreenUnderstandAfterConsent = true
            screenCaptureRequestLauncher?.invoke()
            return
        }
        submitUserCommand("Inspect my screen and tell me what is visible.", speakReply = true)
    }

    private suspend fun captureScreenSingleFrame(): Result<String> {
        val code = mediaProjectionResultCode
        val data = mediaProjectionDataIntent
        if (code == null || data == null) {
            return Result.failure(IllegalStateException("MediaProjection screen capture consent has not been granted yet."))
        }
        // Android 14+ treats MediaProjection consent Intent tokens as single-use
        mediaProjectionResultCode = null
        mediaProjectionDataIntent = null
        _permissionSnapshot.value = permissionManager.snapshot(screenCaptureReady = false)

        val deferred = CompletableDeferred<Result<String>>()
        ScreenCaptureService.pendingCaptureDeferred = deferred
        val intent = Intent(appContext, ScreenCaptureService::class.java).apply {
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, code)
            putExtra(ScreenCaptureService.EXTRA_DATA, data)
        }
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                appContext.startForegroundService(intent)
            } else {
                appContext.startService(intent)
            }
        }.onFailure { err ->
            ScreenCaptureService.pendingCaptureDeferred = null
            return Result.failure(err)
        }
        return withTimeoutOrNull(6000L) {
            deferred.await()
        } ?: run {
            ScreenCaptureService.pendingCaptureDeferred = null
            Result.failure(IllegalStateException("Screen capture timed out."))
        }
    }

    private fun finishWithResponse(
        text: String,
        speakReply: Boolean,
        allowContinuousFollowUp: Boolean = true,
    ) {
        if (speakReply) {
            _assistantStatus.value = AssistantStatus.SPEAKING
            ttsManager.speak(text) {
                if (_assistantStatus.value == AssistantStatus.SPEAKING) {
                    _assistantStatus.value = AssistantStatus.STANDBY
                }
                wakeWordEngine.pausedForActiveCommand = false
                if (allowContinuousFollowUp &&
                    settings.value.continuousVoiceLoop &&
                    !cancelLoopRequested &&
                    _pendingConfirmation.value == null
                ) {
                    viewModelScope.launch {
                        delay(350L)
                        startFollowUpListeningInternal()
                    }
                }
            }
        } else {
            _assistantStatus.value = AssistantStatus.STANDBY
            wakeWordEngine.pausedForActiveCommand = false
        }
    }

    fun stopSpeaking() {
        cancelLoopRequested = true
        ttsManager.stop()
        _assistantStatus.value = AssistantStatus.STANDBY
        wakeWordEngine.pausedForActiveCommand = false
    }

    fun setInterpreterTargetLanguage(language: String) {
        viewModelScope.launch {
            settingsStore.setInterpreterTargetLanguage(language)
        }
    }

    fun startInterpreterListening() {
        if (ttsManager.isSpeaking.value) ttsManager.stop()
        if (sttManager.isListening.value) {
            sttManager.stopListening()
            return
        }
        if (!permissionManager.hasPermission(android.Manifest.permission.RECORD_AUDIO)) {
            _lastError.value = "Microphone permission is required for Live Interpreter."
            return
        }
        _lastError.value = null
        wakeWordEngine.pausedForActiveCommand = true
        sttManager.startListening(
            languageMode = settings.value.sttLanguageMode,
            timeoutSeconds = settings.value.wakeTimeoutSeconds,
            preferOffline = false,
            onResult = { spoken ->
                wakeWordEngine.pausedForActiveCommand = false
                translateInterpreterText(spoken, speakTranslation = true)
            },
            onError = { errMsg ->
                wakeWordEngine.pausedForActiveCommand = false
                _lastError.value = errMsg
            },
        )
    }

    fun translateInterpreterText(sourceText: String, speakTranslation: Boolean = true) {
        val clean = sourceText.trim()
        if (clean.isEmpty() || _isInterpreterBusy.value) return
        val currentSettings = settings.value
        val targetLang = currentSettings.interpreterTargetLanguage.ifBlank { "Hindi" }

        viewModelScope.launch {
            _isInterpreterBusy.value = true
            _lastError.value = null
            val translatorSystem = buildString {
                appendLine("You are a real-time speech interpreter.")
                appendLine("Translate the user's utterance naturally and accurately into $targetLang.")
                appendLine("If the utterance is already predominantly in $targetLang, translate it into natural English instead.")
                appendLine("Output ONLY the translated text without quotes, explanations, or extra commentary.")
            }
            val msgs = listOf(
                AiMessage(role = "system", content = translatorSystem),
                AiMessage(role = "user", content = clean),
            )
            var resultText = ""
            var failReason: String? = null
            aiClient.streamChatCompletion(
                baseUrl = currentSettings.baseUrl,
                modelId = currentSettings.modelId,
                messages = msgs,
                tools = emptyList(),
                useStreaming = false,
                useTools = false,
                allowVision = false,
                allowAudio = false,
                temperature = 0.2,
                maxTokens = 512,
                timeoutSeconds = currentSettings.requestTimeoutSeconds,
            ).collect { ev ->
                when (ev) {
                    is AiStreamEvent.Completed -> resultText = ev.fullText.trim()
                    is AiStreamEvent.Failed -> failReason = ev.error.userMessage
                    else -> Unit
                }
            }
            _isInterpreterBusy.value = false
            if (failReason != null) {
                _lastError.value = failReason
                return@launch
            }
            if (resultText.isNotBlank()) {
                val turn = InterpreterTurnUi(
                    id = UUID.randomUUID().toString(),
                    sourceText = clean,
                    translatedText = resultText,
                    targetLanguage = targetLang,
                )
                _interpreterTurns.value = listOf(turn) + _interpreterTurns.value
                if (speakTranslation) {
                    ttsManager.speak(resultText)
                }
            }
        }
    }

    fun replayInterpreterTurn(text: String) {
        if (text.isNotBlank()) {
            ttsManager.speak(text)
        }
    }

    fun clearInterpreterTurns() {
        _interpreterTurns.value = emptyList()
    }

    fun startNewSession() {
        viewModelScope.launch {
            val created = memoryRepository.createNewSession("Session ${sessions.value.size + 1}")
            _activeSessionId.value = created.id
            settingsStore.setActiveSessionId(created.id)
            _streamingReply.value = ""
            _liveTranscript.value = ""
            _activeCitations.value = emptyList()
        }
    }

    fun selectSession(sessionId: String) {
        viewModelScope.launch {
            _activeSessionId.value = sessionId
            settingsStore.setActiveSessionId(sessionId)
        }
    }

    fun updatePrivacyToggles(saveHistory: Boolean, saveAudit: Boolean) {
        viewModelScope.launch {
            settingsStore.updatePrivacySettings(saveHistory, saveAudit)
        }
    }

    fun deleteMemoryFact(key: String, onDeleted: (String) -> Unit = {}) {
        viewModelScope.launch {
            memoryRepository.forgetFact(key)
            onDeleted(key)
        }
    }

    fun clearConversationHistory() {
        viewModelScope.launch {
            memoryRepository.clearConversationHistory()
            val fresh = memoryRepository.getOrCreateActiveSession()
            _activeSessionId.value = fresh.id
            _streamingReply.value = ""
            _activeCitations.value = emptyList()
        }
    }

    fun clearAuditLogs() {
        viewModelScope.launch {
            memoryRepository.clearAuditHistory()
        }
    }

    fun wipeAllLocalData() {
        viewModelScope.launch {
            memoryRepository.wipeAllData()
            secretVault.clearApiKey()
            val fresh = memoryRepository.getOrCreateActiveSession()
            _activeSessionId.value = fresh.id
            _streamingReply.value = ""
            _activeCitations.value = emptyList()
            _connectionDiagnostic.value = null
        }
    }

    fun dismissError() {
        _lastError.value = null
        if (_assistantStatus.value == AssistantStatus.ERROR) {
            _assistantStatus.value = AssistantStatus.STANDBY
        }
    }

    private fun buildSystemPrompt(
        settings: MaxxenSettings,
        memoryFacts: List<AssistantMemoryEntity>,
    ): String = buildString {
        appendLine("You are MAXXENVOICE — 'Your phone, controlled by intelligence.'")
        appendLine(settings.personalityTone.systemDirective)
        if (settings.customSystemPrompt.isNotBlank()) {
            appendLine(settings.customSystemPrompt)
        }
        appendLine("You control an Android phone through validated tools. Use the right tool rather than guessing for: apps, device settings, battery, time, flashlight, volume, media playback, notifications, screen context, calls, messages, alarms, timers, multi-step routines, Google Calendar, Gmail, Google Tasks, Morning Briefing, live web_search, read_webpage, get_weather_forecast, navigate_maps, calculate_expression, and set_dnd_mode.")
        appendLine("When answering from web_search or read_webpage, summarize facts concisely; source links are shown automatically in the UI.")
        appendLine("Never claim you executed an action unless a tool actually returned success.")
        appendLine("Never ask for or store passwords, OTPs, PINs, or financial details.")
        val ws = workspaceState.value
        appendLine("Google Workspace status: ${if (ws.isConnected) "Connected (${ws.accountEmail ?: "authorized"})" else "Disconnected"}.")
        val routineNames = routines.value.filter { it.enabled }.joinToString(", ") { it.name }
        if (routineNames.isNotBlank()) {
            appendLine("Active user routines: $routineNames.")
        }
        if (memoryFacts.isNotEmpty()) {
            appendLine("\nRemembered user preferences:")
            memoryFacts.take(10).forEach { fact ->
                appendLine("- ${fact.memoryKey}: ${fact.memoryValue}")
            }
        }
    }

    fun selectLiveVoice(voice: String) {
        liveVoiceController.selectVoice(voice)
    }

    fun startLiveVoiceConversation() {
        ttsManager.stop()
        sttManager.stopListening()
        wakeWordEngine.pausedForActiveCommand = true
        liveVoiceController.startConversation()
    }

    fun stopLiveVoiceConversation() {
        liveVoiceController.stopConversation()
        wakeWordEngine.pausedForActiveCommand = false
    }

    fun sendLiveVoiceText(text: String) {
        liveVoiceController.sendTextPrompt(text)
    }

    fun startAudioRecordingForTranscription() {
        ttsManager.stop()
        sttManager.stopListening()
        wavAudioRecorder.startRecording().onFailure { err ->
            _transcribeUiState.value = AudioTranscriptionUiState.Error(
                err.localizedMessage ?: "Unable to start microphone recording.",
            )
        }
    }

    fun stopRecordingAndTranscribe(includeTimestamps: Boolean) {
        viewModelScope.launch {
            _transcribeUiState.value = AudioTranscriptionUiState.Loading("Recorded Voice Note")
            try {
                val wavBytes = wavAudioRecorder.stopAndBuildWav()
                val res = audioTranscriber.transcribeAudioBytes(
                    audioBytes = wavBytes,
                    mimeType = "audio/wav",
                    sourceLabel = "Recorded Voice Note",
                    includeTimestamps = includeTimestamps,
                    onStreamingChunk = { partial ->
                        _transcribeUiState.value = AudioTranscriptionUiState.Streaming("Recorded Voice Note", partial)
                    },
                )
                _transcribeUiState.value = AudioTranscriptionUiState.Success(res)
            } catch (e: TimeoutCancellationException) {
                Log.e("MaxxenViewModel", "Audio recording transcription timed out", e)
                _transcribeUiState.value = AudioTranscriptionUiState.Error("Transcription timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MaxxenViewModel", "Audio recording transcription failed", e)
                _transcribeUiState.value = AudioTranscriptionUiState.Error(
                    e.localizedMessage ?: "Audio transcription failed.",
                )
            }
        }
    }

    fun transcribePickedAudioUri(uri: Uri, includeTimestamps: Boolean) {
        viewModelScope.launch {
            _transcribeUiState.value = AudioTranscriptionUiState.Loading("Selected Audio File")
            try {
                val (bytes, mime, label) = audioTranscriber.readAudioUri(uri)
                val res = audioTranscriber.transcribeAudioBytes(
                    audioBytes = bytes,
                    mimeType = mime,
                    sourceLabel = label,
                    includeTimestamps = includeTimestamps,
                    onStreamingChunk = { partial ->
                        _transcribeUiState.value = AudioTranscriptionUiState.Streaming(label, partial)
                    },
                )
                _transcribeUiState.value = AudioTranscriptionUiState.Success(res)
            } catch (e: TimeoutCancellationException) {
                Log.e("MaxxenViewModel", "Audio file transcription timed out", e)
                _transcribeUiState.value = AudioTranscriptionUiState.Error("Transcription timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MaxxenViewModel", "Audio file transcription failed", e)
                _transcribeUiState.value = AudioTranscriptionUiState.Error(
                    e.localizedMessage ?: "Unable to transcribe selected audio file.",
                )
            }
        }
    }

    fun clearTranscriptionState() {
        wavAudioRecorder.cancelRecording()
        _transcribeUiState.value = AudioTranscriptionUiState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        liveVoiceController.close()
        wavAudioRecorder.cancelRecording()
        appUpdateController.release()
        sttManager.cancel()
        ttsManager.release()
    }
}
