package com.example

import android.Manifest
import android.app.Activity
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.core.firebase.CloudSyncViewModel
import com.example.core.firebase.UiState
import com.example.core.update.AppUpdateState
import com.example.features.assistant.HudScreen
import com.example.features.assistant.MaxxenViewModel
import com.example.features.dashboard.DashboardScreen
import com.example.features.history.AutomationHistoryScreen
import com.example.features.history.ConversationHistoryScreen
import com.example.features.interpreter.InterpreterScreen
import com.example.features.live.LiveVoiceScreen
import com.example.features.routines.RoutinesScreen
import com.example.features.settings.AiConfigScreen
import com.example.features.settings.FirstLaunchSetupScreen
import com.example.features.settings.PermissionsManagerScreen
import com.example.features.settings.PrivacySettingsScreen
import com.example.features.settings.VoiceConfigScreen
import com.example.features.settings.WakeWordSettingsScreen
import com.example.features.transcribe.AudioTranscribeScreen
import com.example.features.vision.VisionScreen
import com.example.services.MaxxenQuickSettingsTileService
import com.example.ui.theme.PureBlack

object MaxxenRoutes {
    const val SETUP = "setup"
    const val HUD = "hud"
    const val DASHBOARD = "dashboard"
    const val VISION = "vision"
    const val INTERPRETER = "interpreter"
    const val LIVE_VOICE = "live_voice"
    const val TRANSCRIBE = "transcribe"
    const val ROUTINES = "routines"
    const val CONVERSATION_HISTORY = "conversation_history"
    const val PERMISSIONS = "permissions"
    const val AI_CONFIG = "ai_config"
    const val VOICE_CONFIG = "voice_config"
    const val WAKE_SETTINGS = "wake_settings"
    const val AUTOMATION_HISTORY = "automation_history"
    const val PRIVACY = "privacy"
}

@Composable
fun MaxxenNavGraph(
    viewModel: MaxxenViewModel,
    cloudSyncViewModel: CloudSyncViewModel? = null,
    cloudAccountLabel: String? = null,
    onSignOut: () -> Unit = {},
) {
    val context = LocalContext.current
    val navController = rememberNavController()

    val isInitialLoadReady by viewModel.isInitialLoadReady.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hasApiKey by viewModel.hasApiKey.collectAsStateWithLifecycle()
    val status by viewModel.assistantStatus.collectAsStateWithLifecycle()
    val energy by viewModel.waveformEnergy.collectAsStateWithLifecycle()
    val isMicLive by viewModel.isMicLive.collectAsStateWithLifecycle()
    val isWakeActive by viewModel.isWakeServiceActive.collectAsStateWithLifecycle()
    val wakeDetail by viewModel.wakeStatusDetail.collectAsStateWithLifecycle()
    val liveTranscript by viewModel.liveTranscript.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val lastError by viewModel.lastError.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val permissionSnapshot by viewModel.permissionSnapshot.collectAsStateWithLifecycle()
    val diagnostic by viewModel.connectionDiagnostic.collectAsStateWithLifecycle()
    val isTestingConnection by viewModel.isTestingConnection.collectAsStateWithLifecycle()
    val aiConfigSavedBanner by viewModel.aiConfigSavedBanner.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val pendingAssistListenLaunch by viewModel.pendingAssistListenLaunch.collectAsStateWithLifecycle()
    val calibrationMessage by viewModel.calibrationMessage.collectAsStateWithLifecycle()
    val telemetrySummary by viewModel.deviceQuickTelemetry.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val currentMessages by viewModel.currentMessages.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val topApps by viewModel.topApps.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val routines by viewModel.routines.collectAsStateWithLifecycle()
    val liveTimers by viewModel.liveTimers.collectAsStateWithLifecycle()
    val workspaceState by viewModel.workspaceState.collectAsStateWithLifecycle()
    val activeCitations by viewModel.activeCitations.collectAsStateWithLifecycle()
    val interpreterTurns by viewModel.interpreterTurns.collectAsStateWithLifecycle()
    val isInterpreterBusy by viewModel.isInterpreterBusy.collectAsStateWithLifecycle()
    val pendingBriefingLaunch by viewModel.pendingBriefingLaunch.collectAsStateWithLifecycle()
    val pendingSharedText by viewModel.pendingSharedText.collectAsStateWithLifecycle()
    val liveVoiceState by viewModel.liveVoiceState.collectAsStateWithLifecycle()
    val transcribeUiState by viewModel.transcribeUiState.collectAsStateWithLifecycle()
    val isRecordingAudio by viewModel.isRecordingAudio.collectAsStateWithLifecycle()
    val recorderElapsedMs by viewModel.recorderElapsedMs.collectAsStateWithLifecycle()
    val recorderAmplitude by viewModel.recorderAmplitude.collectAsStateWithLifecycle()
    val cloudMemoriesState = cloudSyncViewModel?.memoriesState?.collectAsStateWithLifecycle()?.value
        ?: UiState.Success(emptyList())
    val cloudRoutinesState = cloudSyncViewModel?.routinesState?.collectAsStateWithLifecycle()?.value
        ?: UiState.Success(emptyList())
    val cloudTranscriptsState = cloudSyncViewModel?.transcriptsState?.collectAsStateWithLifecycle()?.value
        ?: UiState.Success(emptyList())
    val isCloudSyncing = cloudSyncViewModel?.isSyncing?.collectAsStateWithLifecycle()?.value ?: false
    val cloudSyncMessage = cloudSyncViewModel?.syncMessage?.collectAsStateWithLifecycle()?.value

    val runtimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.refreshPermissionsAndTelemetry()
    }

    val multiPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        viewModel.refreshPermissionsAndTelemetry()
    }

    val wakePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        viewModel.refreshPermissionsAndTelemetry()
        if (grants[Manifest.permission.RECORD_AUDIO] == true) {
            viewModel.toggleWakeWordService(true)
        }
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        viewModel.onMediaProjectionResult(res.resultCode, res.data)
    }

    val assistantRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { _ ->
        viewModel.refreshPermissionsAndTelemetry()
    }

    val playUpdateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { _ ->
        viewModel.checkForUpdates()
    }

    val workspaceConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { res ->
        viewModel.onWorkspaceConsentResult(res.data)
    }

    val launchDefaultAssistantSetup: () -> Unit = {
        val roleIntent = viewModel.permissionManager.createSetDefaultAssistantIntent()
        if (roleIntent != null) {
            runCatching { assistantRoleLauncher.launch(roleIntent) }
                .onFailure {
                    runCatching { context.startActivity(viewModel.permissionManager.openVoiceAssistantSettingsIntent()) }
                }
        } else {
            runCatching { context.startActivity(viewModel.permissionManager.openVoiceAssistantSettingsIntent()) }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.registerScreenCaptureLauncher {
            runCatching {
                val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                screenCaptureLauncher.launch(mgr.createScreenCaptureIntent())
            }
        }
    }

    LaunchedEffect(isInitialLoadReady, pendingAssistListenLaunch) {
        if (isInitialLoadReady && pendingAssistListenLaunch) {
            viewModel.consumePendingAssistLaunch()
            navController.navigate(MaxxenRoutes.HUD) {
                launchSingleTop = true
            }
            if (viewModel.permissionManager.hasPermission(Manifest.permission.RECORD_AUDIO)) {
                viewModel.startOrInterruptVoiceInput()
            } else {
                runtimePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    LaunchedEffect(isInitialLoadReady, pendingBriefingLaunch) {
        if (isInitialLoadReady && pendingBriefingLaunch) {
            viewModel.consumePendingBriefingLaunch()
            navController.navigate(MaxxenRoutes.HUD) { launchSingleTop = true }
            viewModel.triggerMorningBriefing(speakReply = true)
        }
    }

    LaunchedEffect(isInitialLoadReady, pendingSharedText) {
        val shared = pendingSharedText
        if (isInitialLoadReady && !shared.isNullOrBlank()) {
            viewModel.consumePendingSharedText()
            navController.navigate(MaxxenRoutes.HUD) { launchSingleTop = true }
            val prompt = if (shared.startsWith("https://")) {
                "Read and summarize this shared webpage URL concisely: $shared"
            } else {
                "Summarize or act on this shared text concisely: $shared"
            }
            viewModel.submitUserCommand(prompt, speakReply = true)
        }
    }

    if (!isInitialLoadReady) {
        Box(modifier = Modifier.fillMaxSize().background(PureBlack))
        return
    }

    val startDest = if (settings.hasCompletedSetup || hasApiKey) MaxxenRoutes.HUD else MaxxenRoutes.SETUP
    val hasUpdateReady = updateState is AppUpdateState.PlayUpdateAvailable ||
        updateState is AppUpdateState.PlayUpdateDownloaded ||
        updateState is AppUpdateState.ReleaseFeedUpdateAvailable

    NavHost(
        navController = navController,
        startDestination = startDest,
    ) {
        composable(MaxxenRoutes.SETUP) {
            FirstLaunchSetupScreen(
                settings = settings,
                hasApiKey = hasApiKey,
                isTestingConnection = isTestingConnection,
                diagnostic = diagnostic,
                onTestConnection = { key, url, model ->
                    viewModel.testConnection(key, url, model)
                },
                onSaveAndContinue = { key, url, model ->
                    viewModel.saveApiSetupAndEnter(key, url, model) {
                        navController.navigate(MaxxenRoutes.HUD) {
                            popUpTo(MaxxenRoutes.SETUP) { inclusive = true }
                        }
                    }
                },
                onSkipToHud = {
                    viewModel.saveApiSetupAndEnter("", settings.baseUrl, settings.modelId) {
                        navController.navigate(MaxxenRoutes.HUD) {
                            popUpTo(MaxxenRoutes.SETUP) { inclusive = true }
                        }
                    }
                },
            )
        }

        composable(MaxxenRoutes.HUD) {
            HudScreen(
                status = status,
                waveformEnergy = energy,
                settings = settings,
                hasApiKey = hasApiKey,
                isMicLive = isMicLive,
                isWakeActive = isWakeActive,
                isDefaultAssistant = permissionSnapshot.isDefaultAssistant,
                hasUpdateReady = hasUpdateReady,
                workspaceConnected = workspaceState.isConnected,
                liveTimers = liveTimers,
                liveTranscript = liveTranscript,
                streamingReply = streamingReply,
                citations = activeCitations,
                lastError = lastError,
                pendingConfirmation = pendingConfirmation,
                onMicOrbClick = {
                    if (!viewModel.permissionManager.hasPermission(Manifest.permission.RECORD_AUDIO)) {
                        runtimePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        viewModel.startOrInterruptVoiceInput()
                    }
                },
                onStopSpeaking = { viewModel.stopSpeaking() },
                onSubmitText = { cmd -> viewModel.submitUserCommand(cmd, speakReply = false) },
                onToggleWakeWord = { enable ->
                    if (enable && !viewModel.permissionManager.hasPermission(Manifest.permission.RECORD_AUDIO)) {
                        val perms = buildList {
                            add(Manifest.permission.RECORD_AUDIO)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }.toTypedArray()
                        wakePermLauncher.launch(perms)
                    } else {
                        viewModel.toggleWakeWordService(enable)
                    }
                },
                onToggleContinuousLoop = { enable -> viewModel.toggleContinuousVoiceLoop(enable) },
                onScreenUnderstand = { viewModel.requestScreenUnderstandingNow() },
                onOpenVision = {
                    navController.navigate(MaxxenRoutes.VISION) { launchSingleTop = true }
                },
                onOpenInterpreter = {
                    navController.navigate(MaxxenRoutes.INTERPRETER) { launchSingleTop = true }
                },
                onOpenCitation = { cite ->
                    if (cite.url.startsWith("https://")) {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(cite.url))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }
                },
                onConfirmAction = { approved -> viewModel.resolvePendingConfirmation(approved) },
                onDismissError = { viewModel.dismissError() },
                onRunMorningBriefing = { viewModel.triggerMorningBriefing(speakReply = false) },
                onOpenRoutines = {
                    navController.navigate(MaxxenRoutes.ROUTINES) { launchSingleTop = true }
                },
                onOpenLiveVoice = {
                    navController.navigate(MaxxenRoutes.LIVE_VOICE) { launchSingleTop = true }
                },
                onOpenTranscribe = {
                    navController.navigate(MaxxenRoutes.TRANSCRIBE) { launchSingleTop = true }
                },
                onOpenDashboard = {
                    viewModel.refreshPermissionsAndTelemetry()
                    navController.navigate(MaxxenRoutes.DASHBOARD) { launchSingleTop = true }
                },
                onOpenSettings = {
                    viewModel.refreshPermissionsAndTelemetry()
                    navController.navigate(MaxxenRoutes.AI_CONFIG) { launchSingleTop = true }
                },
            )
        }

        composable(MaxxenRoutes.DASHBOARD) {
            val pinTileAction: (() -> Unit)? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                {
                    runCatching {
                        val sbm = context.getSystemService(StatusBarManager::class.java)
                        sbm?.requestAddTileService(
                            ComponentName(context, MaxxenQuickSettingsTileService::class.java),
                            context.getString(R.string.qs_tile_label),
                            Icon.createWithResource(context, R.drawable.ic_qs_maxxen),
                            context.mainExecutor,
                        ) {}
                    }
                }
            } else {
                null
            }
            DashboardScreen(
                settings = settings,
                hasApiKey = hasApiKey,
                isWakeActive = isWakeActive,
                telemetrySummary = telemetrySummary,
                permissionSnapshot = permissionSnapshot,
                updateState = updateState,
                workspaceState = workspaceState,
                cloudAccountLabel = cloudAccountLabel,
                cloudMemoriesState = cloudMemoriesState,
                cloudRoutinesState = cloudRoutinesState,
                cloudTranscriptsState = cloudTranscriptsState,
                isCloudSyncing = isCloudSyncing,
                cloudSyncMessage = cloudSyncMessage,
                onSyncNow = {
                    cloudSyncViewModel?.syncLocalSnapshotNow(memories, routines)
                },
                onSignOut = onSignOut,
                routineCount = routines.size,
                activeTimerCount = liveTimers.size,
                topApps = topApps,
                recentAudits = auditLogs,
                onBack = { navController.popBackStack() },
                onRunQuickCommand = { cmd ->
                    navController.popBackStack()
                    viewModel.submitUserCommand(cmd, speakReply = false)
                },
                onRunMorningBriefing = {
                    navController.popBackStack()
                    viewModel.triggerMorningBriefing(speakReply = false)
                },
                onConnectGoogleWorkspace = {
                    viewModel.connectGoogleWorkspace(context as? Activity) { req ->
                        workspaceConsentLauncher.launch(req)
                    }
                },
                onDisconnectGoogleWorkspace = {
                    viewModel.disconnectGoogleWorkspace()
                },
                onRequestDefaultAssistantRole = launchDefaultAssistantSetup,
                onCheckForUpdates = { feedUrl -> viewModel.checkForUpdates(feedUrl) },
                onToggleAutoUpdate = { enabled, feedUrl -> viewModel.updateAutoUpdatePreferences(enabled, feedUrl) },
                onStartPlayUpdate = {
                    viewModel.appUpdateController.startPlayUpdateFlow(playUpdateLauncher)
                },
                onCompletePlayUpdate = {
                    viewModel.appUpdateController.completePlayUpdate()
                },
                onOpenExternalUpdateUrl = { url ->
                    runCatching {
                        context.startActivity(viewModel.appUpdateController.openExternalReleaseOrStoreIntent(url))
                    }
                },
                onNavigateRoutines = {
                    navController.navigate(MaxxenRoutes.ROUTINES) { launchSingleTop = true }
                },
                onNavigateLiveVoice = {
                    navController.navigate(MaxxenRoutes.LIVE_VOICE) { launchSingleTop = true }
                },
                onNavigateTranscribe = {
                    navController.navigate(MaxxenRoutes.TRANSCRIBE) { launchSingleTop = true }
                },
                onNavigateVision = {
                    navController.navigate(MaxxenRoutes.VISION) { launchSingleTop = true }
                },
                onNavigateInterpreter = {
                    navController.navigate(MaxxenRoutes.INTERPRETER) { launchSingleTop = true }
                },
                onRequestPinQuickSettingsTile = pinTileAction,
                onNavigateConversationHistory = {
                    navController.navigate(MaxxenRoutes.CONVERSATION_HISTORY) { launchSingleTop = true }
                },
                onNavigatePermissions = {
                    viewModel.refreshPermissionsAndTelemetry()
                    navController.navigate(MaxxenRoutes.PERMISSIONS) { launchSingleTop = true }
                },
                onNavigateAiConfig = {
                    navController.navigate(MaxxenRoutes.AI_CONFIG) { launchSingleTop = true }
                },
                onNavigateVoiceConfig = {
                    navController.navigate(MaxxenRoutes.VOICE_CONFIG) { launchSingleTop = true }
                },
                onNavigateWakeSettings = {
                    navController.navigate(MaxxenRoutes.WAKE_SETTINGS) { launchSingleTop = true }
                },
                onNavigateAutomationHistory = {
                    navController.navigate(MaxxenRoutes.AUTOMATION_HISTORY) { launchSingleTop = true }
                },
                onNavigatePrivacy = {
                    navController.navigate(MaxxenRoutes.PRIVACY) { launchSingleTop = true }
                },
            )
        }

        composable(MaxxenRoutes.VISION) {
            VisionScreen(
                visionEnabled = settings.visionEnabled,
                onBack = { navController.popBackStack() },
                onSubmitVisionQuery = { base64, ocr, question ->
                    navController.navigate(MaxxenRoutes.HUD) {
                        popUpTo(MaxxenRoutes.HUD) { inclusive = false }
                        launchSingleTop = true
                    }
                    viewModel.submitVisionQuery(base64, ocr, question)
                },
                onReadOcrAloud = { ocr ->
                    navController.navigate(MaxxenRoutes.HUD) {
                        popUpTo(MaxxenRoutes.HUD) { inclusive = false }
                        launchSingleTop = true
                    }
                    viewModel.readOcrTextAloud(ocr)
                },
            )
        }

        composable(MaxxenRoutes.INTERPRETER) {
            InterpreterScreen(
                targetLanguage = settings.interpreterTargetLanguage,
                turns = interpreterTurns,
                isListening = isMicLive,
                isTranslating = isInterpreterBusy,
                errorMessage = lastError,
                onBack = { navController.popBackStack() },
                onSelectLanguage = { lang -> viewModel.setInterpreterTargetLanguage(lang) },
                onListenAndTranslate = {
                    if (!viewModel.permissionManager.hasPermission(Manifest.permission.RECORD_AUDIO)) {
                        runtimePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        viewModel.startInterpreterListening()
                    }
                },
                onStopAudio = { viewModel.stopSpeaking() },
                onTranslateText = { txt -> viewModel.translateInterpreterText(txt, speakTranslation = true) },
                onReplayTranslation = { txt -> viewModel.replayInterpreterTurn(txt) },
                onClearHistory = { viewModel.clearInterpreterTurns() },
            )
        }

        composable(MaxxenRoutes.LIVE_VOICE) {
            LiveVoiceScreen(
                state = liveVoiceState,
                availableVoices = viewModel.liveVoiceOptions,
                onBack = { navController.popBackStack() },
                onSelectVoice = { viewModel.selectLiveVoice(it) },
                onStartConversation = { viewModel.startLiveVoiceConversation() },
                onStopConversation = { viewModel.stopLiveVoiceConversation() },
                onSendLiveText = { viewModel.sendLiveVoiceText(it) },
            )
        }

        composable(MaxxenRoutes.TRANSCRIBE) {
            AudioTranscribeScreen(
                uiState = transcribeUiState,
                isRecording = isRecordingAudio,
                elapsedMs = recorderElapsedMs,
                amplitude = recorderAmplitude,
                cloudTranscriptsState = cloudTranscriptsState,
                isSavingToCloud = isCloudSyncing,
                cloudStatusNotice = cloudSyncMessage,
                onBack = { navController.popBackStack() },
                onStartRecording = { viewModel.startAudioRecordingForTranscription() },
                onStopAndTranscribe = { includeTimestamps -> viewModel.stopRecordingAndTranscribe(includeTimestamps) },
                onTranscribePickedUri = { uri, includeTimestamps -> viewModel.transcribePickedAudioUri(uri, includeTimestamps) },
                onReadAloud = { text -> viewModel.replayInterpreterTurn(text) },
                onSendToAssistant = { prompt ->
                    navController.navigate(MaxxenRoutes.HUD) {
                        popUpTo(MaxxenRoutes.HUD) { inclusive = false }
                        launchSingleTop = true
                    }
                    viewModel.submitUserCommand(prompt, speakReply = false)
                },
                onSaveToCloud = { res -> cloudSyncViewModel?.saveTranscript(res) },
                onDeleteCloudTranscript = { id -> cloudSyncViewModel?.deleteTranscript(id) },
                onClearResult = { viewModel.clearTranscriptionState() },
            )
        }

        composable(MaxxenRoutes.ROUTINES) {
            RoutinesScreen(
                routines = routines,
                liveTimers = liveTimers,
                onBack = { navController.popBackStack() },
                onRunRoutine = { routineId ->
                    navController.navigate(MaxxenRoutes.HUD) {
                        popUpTo(MaxxenRoutes.HUD) { inclusive = false }
                        launchSingleTop = true
                    }
                    viewModel.runRoutine(routineId, speakReply = false)
                },
                onToggleRoutine = { routine, enabled ->
                    viewModel.toggleRoutineEnabled(routine, enabled) { updated ->
                        cloudSyncViewModel?.pushRoutine(updated)
                    }
                },
                onCreateRoutine = { name, voicePhrase, triggerType, hour, min, steps ->
                    viewModel.createCustomRoutine(name, voicePhrase, triggerType, hour, min, steps) { created ->
                        cloudSyncViewModel?.pushRoutine(created)
                    }
                },
                onDeleteRoutine = { routineId ->
                    viewModel.deleteRoutine(routineId) { deletedId ->
                        cloudSyncViewModel?.deleteRoutine(deletedId)
                    }
                },
                onStartQuickTimer = { mins, label ->
                    viewModel.startQuickTimer(mins, label)
                },
                onPauseOrResumeTimer = { timer ->
                    viewModel.pauseOrResumeTimer(timer)
                },
                onCancelTimer = { id ->
                    viewModel.cancelTimer(id)
                },
            )
        }

        composable(MaxxenRoutes.CONVERSATION_HISTORY) {
            ConversationHistoryScreen(
                sessions = sessions,
                activeSessionId = activeSessionId,
                messages = currentMessages,
                onBack = { navController.popBackStack() },
                onSelectSession = { viewModel.selectSession(it) },
                onNewSession = { viewModel.startNewSession() },
                onClearHistory = { viewModel.clearConversationHistory() },
            )
        }

        composable(MaxxenRoutes.PERMISSIONS) {
            val missingRuntime = viewModel.permissionManager.missingRuntimePermissions()
            PermissionsManagerScreen(
                snapshot = permissionSnapshot,
                hasMissingRuntimePermissions = missingRuntime.isNotEmpty(),
                onBack = { navController.popBackStack() },
                onRefresh = { viewModel.refreshPermissionsAndTelemetry() },
                onGrantAllRuntimePermissions = {
                    val toRequest = viewModel.permissionManager.missingRuntimePermissions()
                    if (toRequest.isNotEmpty()) {
                        multiPermLauncher.launch(toRequest)
                    }
                },
                onRequestRuntimePermission = { perm -> runtimePermLauncher.launch(perm) },
                onRequestDefaultAssistantRole = launchDefaultAssistantSetup,
                onOpenBatteryOptimizationSettings = {
                    runCatching {
                        context.startActivity(viewModel.permissionManager.openBatteryOptimizationSettingsIntent())
                    }
                },
                onOpenAccessibilitySettings = {
                    runCatching { context.startActivity(viewModel.permissionManager.openAccessibilitySettingsIntent()) }
                },
                onOpenNotificationListenerSettings = {
                    runCatching { context.startActivity(viewModel.permissionManager.openNotificationListenerSettingsIntent()) }
                },
                onOpenDndPolicySettings = {
                    runCatching { context.startActivity(viewModel.permissionManager.openNotificationPolicySettingsIntent()) }
                },
                onOpenWriteSettings = {
                    runCatching { context.startActivity(viewModel.permissionManager.openWriteSettingsIntent()) }
                },
                onRequestScreenCapture = {
                    runCatching {
                        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        screenCaptureLauncher.launch(mgr.createScreenCaptureIntent())
                    }
                },
                onOpenAppSettings = {
                    runCatching { context.startActivity(viewModel.permissionManager.openAppDetailsIntent()) }
                },
            )
        }

        composable(MaxxenRoutes.AI_CONFIG) {
            AiConfigScreen(
                settings = settings,
                hasApiKey = hasApiKey,
                isTestingConnection = isTestingConnection,
                diagnostic = diagnostic,
                savedBanner = aiConfigSavedBanner,
                onBack = { navController.popBackStack() },
                onSaveConfig = { key, url, model, stream, tools, vision, audio, temp, maxTok, timeout, customSys ->
                    viewModel.updateAiAdvancedConfig(
                        apiKeyInput = key,
                        baseUrl = url,
                        modelId = model,
                        streamingEnabled = stream,
                        toolsEnabled = tools,
                        visionEnabled = vision,
                        audioInputEnabled = audio,
                        temperature = temp,
                        maxTokens = maxTok,
                        requestTimeoutSeconds = timeout,
                        customSystemPrompt = customSys,
                    )
                },
                onRemoveKey = { viewModel.removeStoredApiKey() },
                onTestConnection = { key, url, model ->
                    viewModel.testConnection(key, url, model)
                },
            )
        }

        composable(MaxxenRoutes.VOICE_CONFIG) {
            VoiceConfigScreen(
                settings = settings,
                availableVoices = availableVoices,
                onBack = { navController.popBackStack() },
                onSaveVoice = { rate, pitch, voice, lang, tone, loop ->
                    viewModel.updateVoiceSettings(rate, pitch, voice, lang, tone, loop)
                },
                onTestVoice = { viewModel.speakTestSample() },
            )
        }

        composable(MaxxenRoutes.WAKE_SETTINGS) {
            WakeWordSettingsScreen(
                settings = settings,
                isWakeServiceActive = isWakeActive,
                wakeStatusDetail = wakeDetail,
                calibrationMessage = calibrationMessage,
                onBack = { navController.popBackStack() },
                onUpdateWakeConfig = { enabled, sens, timeout ->
                    if (enabled && !viewModel.permissionManager.hasPermission(Manifest.permission.RECORD_AUDIO)) {
                        val perms = buildList {
                            add(Manifest.permission.RECORD_AUDIO)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }.toTypedArray()
                        wakePermLauncher.launch(perms)
                    } else {
                        viewModel.updateWakeWordConfig(enabled, sens, timeout)
                    }
                },
                onCalibratePhrase = { phrase ->
                    if (!viewModel.permissionManager.hasPermission(Manifest.permission.RECORD_AUDIO)) {
                        runtimePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        viewModel.calibrateWakePhrase(phrase)
                    }
                },
            )
        }

        composable(MaxxenRoutes.AUTOMATION_HISTORY) {
            AutomationHistoryScreen(
                auditLogs = auditLogs,
                onBack = { navController.popBackStack() },
                onClearLogs = { viewModel.clearAuditLogs() },
            )
        }

        composable(MaxxenRoutes.PRIVACY) {
            PrivacySettingsScreen(
                settings = settings,
                memories = memories,
                onBack = { navController.popBackStack() },
                onToggleSaveHistory = { viewModel.updatePrivacyToggles(it, settings.saveAutomationLogs) },
                onToggleSaveAudit = { viewModel.updatePrivacyToggles(settings.saveConversationHistory, it) },
                onDeleteMemoryFact = { key ->
                    viewModel.deleteMemoryFact(key) { deletedKey ->
                        cloudSyncViewModel?.deleteMemory(deletedKey)
                    }
                },
                onClearHistory = { viewModel.clearConversationHistory() },
                onClearAuditLogs = { viewModel.clearAuditLogs() },
                onWipeAllData = { viewModel.wipeAllLocalData() },
            )
        }
    }
}
