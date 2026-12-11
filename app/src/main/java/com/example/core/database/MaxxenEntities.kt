package com.example.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "conversation_sessions")
data class ConversationSessionEntity(
    @PrimaryKey val id: String,
    val title: String,
    val activeTaskSummary: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["sessionId"])],
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val role: String, // "user", "assistant", "system", "tool"
    val rawText: String,
    val normalizedText: String = "",
    val detectedLanguage: String = "en",
    val toolName: String? = null,
    val toolArgsSanitized: String? = null,
    val latencyMs: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "assistant_memory")
data class AssistantMemoryEntity(
    @PrimaryKey val memoryKey: String,
    val memoryValue: String,
    val category: String = "PREFERENCE", // PREFERENCE, TASK, VOICE, CONTEXT
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "app_usage_metrics")
data class AppUsageEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val launchCount: Int = 1,
    val lastUsedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "automation_audit_log")
data class AutomationAuditEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val toolName: String,
    val sanitizedArgs: String,
    val safetyLevel: String, // LEVEL_1_SAFE, LEVEL_2_CONFIRM, LEVEL_3_RESTRICTED
    val decisionStatus: String, // AUTO_EXECUTED, USER_CONFIRMED, USER_DENIED, BLOCKED_POLICY, PERMISSION_MISSING, FAILED
    val success: Boolean,
    val resultSummary: String,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "automation_routines")
data class RoutineEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val triggerType: String = "MANUAL", // MANUAL, SCHEDULED, VOICE_PHRASE
    val voicePhrase: String = "",
    val scheduleHour: Int = -1,
    val scheduleMinute: Int = 0,
    val stepsJson: String,
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val lastRunAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "countdown_timers")
data class CountdownTimerEntity(
    @PrimaryKey val id: String,
    val label: String,
    val durationMillis: Long,
    val remainingMillis: Long,
    val targetEndEpochMs: Long,
    val isRunning: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)
