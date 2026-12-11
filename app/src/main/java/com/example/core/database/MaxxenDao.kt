package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MaxxenDao {

    // Sessions
    @Query("SELECT * FROM conversation_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<ConversationSessionEntity>>

    @Query("SELECT * FROM conversation_sessions ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestSession(): ConversationSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: ConversationSessionEntity)

    @Query("DELETE FROM conversation_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("DELETE FROM conversation_sessions")
    suspend fun clearAllSessions()

    // Messages
    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    fun observeMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun getRecentMessages(sessionId: String, limit: Int): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clearAllMessages()

    // Memory
    @Query("SELECT * FROM assistant_memory ORDER BY updatedAt DESC")
    fun observeMemory(): Flow<List<AssistantMemoryEntity>>

    @Query("SELECT * FROM assistant_memory ORDER BY updatedAt DESC")
    suspend fun getAllMemory(): List<AssistantMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(entry: AssistantMemoryEntity)

    @Query("DELETE FROM assistant_memory WHERE memoryKey = :key")
    suspend fun deleteMemory(key: String)

    @Query("DELETE FROM assistant_memory")
    suspend fun clearAllMemory()

    // Frequent Apps
    @Query("SELECT * FROM app_usage_metrics ORDER BY launchCount DESC, lastUsedAt DESC LIMIT :limit")
    fun observeTopApps(limit: Int = 8): Flow<List<AppUsageEntity>>

    @Query("SELECT * FROM app_usage_metrics WHERE packageName = :packageName LIMIT 1")
    suspend fun getAppMetric(packageName: String): AppUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAppMetric(metric: AppUsageEntity)

    @Query("DELETE FROM app_usage_metrics")
    suspend fun clearAppMetrics()

    // Automation Audit Log
    @Query("SELECT * FROM automation_audit_log ORDER BY timestamp DESC LIMIT 200")
    fun observeAuditLogs(): Flow<List<AutomationAuditEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(entry: AutomationAuditEntity): Long

    @Query("DELETE FROM automation_audit_log")
    suspend fun clearAuditLogs()

    // Agentic Routines
    @Query("SELECT * FROM automation_routines ORDER BY isBuiltIn DESC, createdAt ASC")
    fun observeRoutines(): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM automation_routines ORDER BY isBuiltIn DESC, createdAt ASC")
    suspend fun getAllRoutines(): List<RoutineEntity>

    @Query("SELECT * FROM automation_routines WHERE id = :id LIMIT 1")
    suspend fun getRoutineById(id: String): RoutineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoutine(routine: RoutineEntity)

    @Query("DELETE FROM automation_routines WHERE id = :id")
    suspend fun deleteRoutine(id: String)

    // Countdown Timers
    @Query("SELECT * FROM countdown_timers ORDER BY createdAt ASC")
    fun observeTimers(): Flow<List<CountdownTimerEntity>>

    @Query("SELECT * FROM countdown_timers ORDER BY createdAt ASC")
    suspend fun getAllTimers(): List<CountdownTimerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTimer(timer: CountdownTimerEntity)

    @Query("DELETE FROM countdown_timers WHERE id = :id")
    suspend fun deleteTimer(id: String)

    @Query("DELETE FROM countdown_timers")
    suspend fun clearAllTimers()
}
