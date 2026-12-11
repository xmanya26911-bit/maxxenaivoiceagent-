package com.example.core.database

import com.example.core.security.SensitiveDataFilter
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class MemoryRepository(private val dao: MaxxenDao) {

    val sessions: Flow<List<ConversationSessionEntity>> = dao.observeSessions()
    val memories: Flow<List<AssistantMemoryEntity>> = dao.observeMemory()
    val topApps: Flow<List<AppUsageEntity>> = dao.observeTopApps(8)
    val auditLogs: Flow<List<AutomationAuditEntity>> = dao.observeAuditLogs()
    val routines: Flow<List<RoutineEntity>> = dao.observeRoutines()
    val timers: Flow<List<CountdownTimerEntity>> = dao.observeTimers()

    fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>> =
        dao.observeMessagesForSession(sessionId)

    suspend fun getOrCreateActiveSession(): ConversationSessionEntity {
        val existing = dao.getLatestSession()
        if (existing != null) return existing
        val created = ConversationSessionEntity(
            id = UUID.randomUUID().toString(),
            title = "Primary Session",
        )
        dao.upsertSession(created)
        return created
    }

    suspend fun createNewSession(title: String = "Voice Session"): ConversationSessionEntity {
        val created = ConversationSessionEntity(
            id = UUID.randomUUID().toString(),
            title = title,
        )
        dao.upsertSession(created)
        return created
    }

    suspend fun updateSessionSummary(sessionId: String, title: String? = null, summary: String? = null) {
        val latest = dao.getLatestSession()
        val base = if (latest?.id == sessionId) latest else ConversationSessionEntity(
            id = sessionId,
            title = title ?: "Voice Session",
        )
        dao.upsertSession(
            base.copy(
                title = title ?: base.title,
                activeTaskSummary = summary?.let { SensitiveDataFilter.redact(it) } ?: base.activeTaskSummary,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun saveMessage(
        sessionId: String,
        role: String,
        rawText: String,
        normalizedText: String = "",
        detectedLanguage: String = "en",
        toolName: String? = null,
        toolArgs: String? = null,
        latencyMs: Long = 0L,
        persistHistory: Boolean = true,
    ) {
        if (!persistHistory) return
        val safeRaw = SensitiveDataFilter.redact(rawText)
        val safeNormalized = SensitiveDataFilter.redact(normalizedText)
        val safeArgs = toolArgs?.let { SensitiveDataFilter.redact(it) }
        dao.insertMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                role = role,
                rawText = safeRaw,
                normalizedText = safeNormalized,
                detectedLanguage = detectedLanguage,
                toolName = toolName,
                toolArgsSanitized = safeArgs,
                latencyMs = latencyMs,
            ),
        )
    }

    suspend fun getRecentContextMessages(sessionId: String, limit: Int = 14): List<ChatMessageEntity> {
        return dao.getRecentMessages(sessionId, limit).reversed()
    }

    suspend fun rememberFact(key: String, value: String, category: String = "PREFERENCE"): Boolean {
        if (SensitiveDataFilter.containsSensitiveCredential(value) ||
            SensitiveDataFilter.containsSensitiveCredential(key)
        ) {
            return false
        }
        dao.upsertMemory(
            AssistantMemoryEntity(
                memoryKey = key.trim().take(64),
                memoryValue = SensitiveDataFilter.redact(value.trim().take(240)),
                category = category,
            ),
        )
        return true
    }

    suspend fun forgetFact(key: String) = dao.deleteMemory(key)

    suspend fun getAllMemoryFacts(): List<AssistantMemoryEntity> = dao.getAllMemory()

    suspend fun recordAppLaunch(packageName: String, appLabel: String) {
        val existing = dao.getAppMetric(packageName)
        dao.upsertAppMetric(
            AppUsageEntity(
                packageName = packageName,
                appLabel = appLabel,
                launchCount = (existing?.launchCount ?: 0) + 1,
                lastUsedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun recordAudit(
        toolName: String,
        rawArgs: String,
        safetyLevel: String,
        decisionStatus: String,
        success: Boolean,
        resultSummary: String,
        persistLogs: Boolean = true,
    ) {
        if (!persistLogs) return
        dao.insertAuditLog(
            AutomationAuditEntity(
                toolName = toolName,
                sanitizedArgs = SensitiveDataFilter.redact(rawArgs),
                safetyLevel = safetyLevel,
                decisionStatus = decisionStatus,
                success = success,
                resultSummary = SensitiveDataFilter.redact(resultSummary),
            ),
        )
    }

    suspend fun seedDefaultRoutinesIfEmpty() {
        if (dao.getAllRoutines().isNotEmpty()) return
        val starters = listOf(
            RoutineEntity(
                id = "routine_morning_briefing",
                name = "Morning Briefing",
                description = "Daily calendar agenda, unread emails, open tasks, battery & weather-ready summary.",
                triggerType = "SCHEDULED",
                voicePhrase = "morning briefing",
                scheduleHour = 7,
                scheduleMinute = 30,
                stepsJson = com.example.core.automation.RoutineStepCodec.encode(
                    listOf(
                        com.example.core.automation.RoutineStepSpec(
                            label = "Generate Morning Briefing",
                            toolName = "generate_morning_briefing",
                            argumentsJson = "{}",
                        ),
                    ),
                ),
                enabled = true,
                isBuiltIn = true,
            ),
            RoutineEntity(
                id = "routine_deep_focus",
                name = "Deep Focus Sprint",
                description = "Silences media volume to 0% and starts a 25-minute Pomodoro focus timer.",
                triggerType = "VOICE_PHRASE",
                voicePhrase = "deep focus",
                scheduleHour = -1,
                scheduleMinute = 0,
                stepsJson = com.example.core.automation.RoutineStepCodec.encode(
                    listOf(
                        com.example.core.automation.RoutineStepSpec(
                            label = "Mute Media Volume",
                            toolName = "set_media_volume",
                            argumentsJson = """{"level":0}""",
                        ),
                        com.example.core.automation.RoutineStepSpec(
                            label = "Start 25m Focus Timer",
                            toolName = "set_timer",
                            argumentsJson = """{"duration_seconds":1500,"label":"Deep Focus"}""",
                        ),
                    ),
                ),
                enabled = true,
                isBuiltIn = true,
            ),
            RoutineEntity(
                id = "routine_bedtime_lock",
                name = "Bedtime Wind-Down",
                description = "Turns off flashlight, lowers media volume to 15%, and shows your alarms.",
                triggerType = "VOICE_PHRASE",
                voicePhrase = "bedtime routine",
                scheduleHour = 22,
                scheduleMinute = 30,
                stepsJson = com.example.core.automation.RoutineStepCodec.encode(
                    listOf(
                        com.example.core.automation.RoutineStepSpec(
                            label = "Flashlight Off",
                            toolName = "set_flashlight",
                            argumentsJson = """{"enabled":false}""",
                        ),
                        com.example.core.automation.RoutineStepSpec(
                            label = "Volume 15%",
                            toolName = "set_media_volume",
                            argumentsJson = """{"level":15}""",
                        ),
                        com.example.core.automation.RoutineStepSpec(
                            label = "Check Device Battery",
                            toolName = "get_battery_status",
                            argumentsJson = "{}",
                        ),
                    ),
                ),
                enabled = false,
                isBuiltIn = true,
            ),
        )
        starters.forEach { dao.upsertRoutine(it) }
    }

    suspend fun getAllRoutines(): List<RoutineEntity> = dao.getAllRoutines()
    suspend fun getRoutineById(id: String): RoutineEntity? = dao.getRoutineById(id)
    suspend fun upsertRoutine(routine: RoutineEntity) = dao.upsertRoutine(routine)
    suspend fun deleteRoutine(id: String) = dao.deleteRoutine(id)

    suspend fun getAllTimers(): List<CountdownTimerEntity> = dao.getAllTimers()
    suspend fun upsertTimer(timer: CountdownTimerEntity) = dao.upsertTimer(timer)
    suspend fun deleteTimer(id: String) = dao.deleteTimer(id)

    suspend fun clearConversationHistory() {
        dao.clearAllMessages()
        dao.clearAllSessions()
    }

    suspend fun clearAuditHistory() {
        dao.clearAuditLogs()
    }

    suspend fun clearMemoryFacts() {
        dao.clearAllMemory()
        dao.clearAppMetrics()
    }

    suspend fun wipeAllData() {
        clearConversationHistory()
        clearAuditHistory()
        clearMemoryFacts()
    }
}
