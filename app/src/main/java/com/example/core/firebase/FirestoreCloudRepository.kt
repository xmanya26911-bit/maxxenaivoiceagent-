package com.example.core.firebase

import android.content.Context
import com.example.R
import com.example.core.ai.StructuredAudioTranscript
import com.example.core.database.RoutineEntity
import com.example.core.security.SensitiveDataFilter
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreCloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeUserProfile(userId: String): Flow<UserProfileDoc?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val docRef = db.collection("users").document(userId)
        val path = docRef.path
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                },
        )
    }

    fun observeMemories(userId: String): Flow<List<CloudMemoryDoc>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val colRef = db.collection("users").document(userId).collection("memories")
        val path = colRef.path
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudMemoryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    fun observeRoutines(userId: String): Flow<List<CloudRoutineDoc>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val colRef = db.collection("users").document(userId).collection("routines")
        val path = colRef.path
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudRoutineDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    fun observeTranscripts(userId: String): Flow<List<CloudTranscriptDoc>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val colRef = db.collection("users").document(userId).collection("transcripts")
        val path = colRef.path
        emitAll(
            colRef.orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudTranscriptDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String?,
        email: String?,
    ): Result<Unit> {
        var docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user write." }
            val safeName = (displayName?.trim()?.take(100)).orEmpty().ifBlank { "MAXXEN Operator" }
            val safeEmail = email?.trim()?.take(200)?.takeIf { it.isNotBlank() }
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (safeEmail != null) {
                    updates["email"] = safeEmail
                }
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "cloudSyncEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertMemory(
        userId: String,
        memoryKey: String,
        memoryValue: String,
        category: String,
    ): Result<Unit> {
        val docId = toSafeFirestoreId(memoryKey)
        var docPath = "users/$userId/memories/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user write." }
            val safeKey = memoryKey.trim().take(64)
            val safeValue = SensitiveDataFilter.redact(memoryValue.trim().take(240))
            require(safeKey.isNotBlank()) { "Memory key cannot be blank." }
            require(safeValue.isNotBlank()) { "Memory value cannot be blank." }
            val safeCategory = if (category in ALLOWED_MEMORY_CATEGORIES) category else "PREFERENCE"

            val docRef = db.collection("users").document(uid).collection("memories").document(docId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "memoryKey" to safeKey,
                        "memoryValue" to safeValue,
                        "category" to safeCategory,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "memoryKey" to safeKey,
                        "memoryValue" to safeValue,
                        "category" to safeCategory,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(userId: String, memoryKeyOrId: String): Result<Unit> {
        val docId = toSafeFirestoreId(memoryKeyOrId)
        var docPath = "users/$userId/memories/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user delete." }
            val docRef = db.collection("users").document(uid).collection("memories").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertRoutine(userId: String, routine: RoutineEntity): Result<Unit> {
        val docId = toSafeFirestoreId(routine.id)
        var docPath = "users/$userId/routines/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user write." }
            val safeName = routine.name.trim().take(80)
            require(safeName.isNotBlank()) { "Routine name cannot be blank." }
            val safeDesc = routine.description.trim().take(300)
            val safeTrigger = if (routine.triggerType in ALLOWED_TRIGGER_TYPES) routine.triggerType else "MANUAL"
            val safePhrase = routine.voicePhrase.trim().take(100)
            val safeHour = routine.scheduleHour.coerceIn(-1, 23).toLong()
            val safeMinute = routine.scheduleMinute.coerceIn(0, 59).toLong()
            val safeSteps = routine.stepsJson.ifBlank { "[]" }.take(8000)

            val docRef = db.collection("users").document(uid).collection("routines").document(docId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "name" to safeName,
                        "description" to safeDesc,
                        "triggerType" to safeTrigger,
                        "voicePhrase" to safePhrase,
                        "scheduleHour" to safeHour,
                        "scheduleMinute" to safeMinute,
                        "stepsJson" to safeSteps,
                        "enabled" to routine.enabled,
                        "builtIn" to routine.isBuiltIn,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to safeName,
                        "description" to safeDesc,
                        "triggerType" to safeTrigger,
                        "voicePhrase" to safePhrase,
                        "scheduleHour" to safeHour,
                        "scheduleMinute" to safeMinute,
                        "stepsJson" to safeSteps,
                        "enabled" to routine.enabled,
                        "builtIn" to routine.isBuiltIn,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleRoutineEnabled(userId: String, routineId: String, enabled: Boolean): Result<Unit> {
        val docId = toSafeFirestoreId(routineId)
        var docPath = "users/$userId/routines/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user update." }
            val docRef = db.collection("users").document(uid).collection("routines").document(docId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRoutine(userId: String, routineId: String): Result<Unit> {
        val docId = toSafeFirestoreId(routineId)
        var docPath = "users/$userId/routines/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user delete." }
            val docRef = db.collection("users").document(uid).collection("routines").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveTranscript(userId: String, result: StructuredAudioTranscript): Result<String> {
        var docPath = "users/$userId/transcripts"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user create." }
            val safeLabel = result.sourceLabel.trim().take(120).ifBlank { "Voice Note" }
            val safeLang = result.detectedLanguage.trim().take(64).ifBlank { "Detected" }
            val safeSummary = SensitiveDataFilter.redact(result.summary.trim().take(1000))
            val safeVerbatim = SensitiveDataFilter.redact(result.verbatimTranscript.trim().take(20000))
            require(safeVerbatim.isNotBlank()) { "Cannot save an empty transcript." }
            val safeSegments = result.segments.take(100).map { SensitiveDataFilter.redact(it.trim().take(500)) }
            val safeActionItems = result.actionItems.take(50).map { SensitiveDataFilter.redact(it.trim().take(300)) }

            val docRef = db.collection("users").document(uid).collection("transcripts").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "sourceLabel" to safeLabel,
                    "detectedLanguage" to safeLang,
                    "summary" to safeSummary,
                    "verbatimTranscript" to safeVerbatim,
                    "segments" to safeSegments,
                    "actionItems" to safeActionItems,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTranscript(userId: String, transcriptId: String): Result<Unit> {
        val docId = toSafeFirestoreId(transcriptId)
        var docPath = "users/$userId/transcripts/$docId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user delete." }
            val docRef = db.collection("users").document(uid).collection("transcripts").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private companion object {
        val ALLOWED_MEMORY_CATEGORIES = setOf("PREFERENCE", "TASK", "VOICE", "CONTEXT")
        val ALLOWED_TRIGGER_TYPES = setOf("MANUAL", "SCHEDULED", "VOICE_PHRASE")
    }
}
