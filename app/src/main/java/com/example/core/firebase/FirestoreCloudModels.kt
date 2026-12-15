package com.example.core.firebase

import androidx.annotation.Keep
import com.example.core.database.AssistantMemoryEntity
import com.example.core.database.RoutineEntity
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val cloudSyncEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudMemoryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val memoryKey: String = "",
    val memoryValue: String = "",
    val category: String = "PREFERENCE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toLocalEntity(): AssistantMemoryEntity = AssistantMemoryEntity(
        memoryKey = memoryKey,
        memoryValue = memoryValue,
        category = category,
        updatedAt = (updatedAt ?: createdAt)?.toDate()?.time ?: System.currentTimeMillis(),
    )
}

@Keep
@IgnoreExtraProperties
data class CloudRoutineDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val triggerType: String = "MANUAL",
    val voicePhrase: String = "",
    val scheduleHour: Long = -1L,
    val scheduleMinute: Long = 0L,
    val stepsJson: String = "[]",
    val enabled: Boolean = true,
    val builtIn: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toLocalEntity(): RoutineEntity = RoutineEntity(
        id = id,
        name = name,
        description = description,
        triggerType = triggerType,
        voicePhrase = voicePhrase,
        scheduleHour = scheduleHour.toInt(),
        scheduleMinute = scheduleMinute.toInt(),
        stepsJson = stepsJson,
        enabled = enabled,
        isBuiltIn = builtIn,
        lastRunAt = 0L,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
    )
}

@Keep
@IgnoreExtraProperties
data class CloudTranscriptDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourceLabel: String = "",
    val detectedLanguage: String = "",
    val summary: String = "",
    val verbatimTranscript: String = "",
    val segments: List<String> = emptyList(),
    val actionItems: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

fun toSafeFirestoreId(raw: String): String {
    val sanitized = raw.trim()
        .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        .trim('_')
        .take(120)
    return sanitized.ifBlank { "item_${System.currentTimeMillis()}" }
}
