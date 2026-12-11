package com.example.core.database

import com.example.core.security.SensitiveDataFilter
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class MemoryRepository(private val dao: MaxxenDao) {

    val sessions: Flow<List<ConversationSessionEntity>> = dao.observeSessions()
    val memories: Flow<List<AssistantMemoryEntity>> = dao.observeMemory()
    val topApps: Flow<List<AppUsageEntity>> = dao.observeTopApps(8)
    val auditLogs: Flow<List<AutomationAuditEntity>> = dao.observeAuditLogs()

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
