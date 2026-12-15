package com.example.core.firebase

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ai.StructuredAudioTranscript
import com.example.core.database.AssistantMemoryEntity
import com.example.core.database.RoutineEntity
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CloudSyncViewModel(
    private val repository: FirestoreCloudRepository,
    val currentUserId: String,
) : ViewModel() {

    val userProfileState: StateFlow<UiState<UserProfileDoc?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfileDoc?, UiState<UserProfileDoc?>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrThrowCancellation(error)
            Log.w(TAG, "Error observing user profile", root)
            emit(UiState.Error(root.message ?: "Failed to load profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val memoriesState: StateFlow<UiState<List<CloudMemoryDoc>>> = repository.observeMemories(currentUserId)
        .map<List<CloudMemoryDoc>, UiState<List<CloudMemoryDoc>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrThrowCancellation(error)
            Log.w(TAG, "Error observing cloud memories", root)
            emit(UiState.Error(root.message ?: "Failed to sync memories"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val routinesState: StateFlow<UiState<List<CloudRoutineDoc>>> = repository.observeRoutines(currentUserId)
        .map<List<CloudRoutineDoc>, UiState<List<CloudRoutineDoc>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrThrowCancellation(error)
            Log.w(TAG, "Error observing cloud routines", root)
            emit(UiState.Error(root.message ?: "Failed to sync routines"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val transcriptsState: StateFlow<UiState<List<CloudTranscriptDoc>>> = repository.observeTranscripts(currentUserId)
        .map<List<CloudTranscriptDoc>, UiState<List<CloudTranscriptDoc>>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreOrThrowCancellation(error)
            Log.w(TAG, "Error observing cloud transcripts", root)
            emit(UiState.Error(root.message ?: "Failed to sync transcripts"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    fun ensureProfileInitialized(displayName: String?, email: String?) {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserId, displayName, email)
                .onFailure { e ->
                    _syncMessage.value = e.localizedMessage ?: "Cloud profile initialization failed."
                }
        }
    }

    fun pushMemory(key: String, value: String, category: String) {
        viewModelScope.launch {
            repository.upsertMemory(currentUserId, key, value, category)
                .onFailure { e ->
                    _syncMessage.value = e.localizedMessage ?: "Failed to sync memory fact."
                }
        }
    }

    fun deleteMemory(memoryKey: String) {
        viewModelScope.launch {
            repository.deleteMemory(currentUserId, memoryKey)
                .onFailure { e ->
                    _syncMessage.value = e.localizedMessage ?: "Failed to delete cloud memory."
                }
        }
    }

    fun pushRoutine(routine: RoutineEntity) {
        viewModelScope.launch {
            repository.upsertRoutine(currentUserId, routine)
                .onFailure { e ->
                    _syncMessage.value = e.localizedMessage ?: "Failed to sync routine."
                }
        }
    }

    fun toggleRoutineEnabled(routineId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleRoutineEnabled(currentUserId, routineId, enabled)
                .onFailure { e ->
                    _syncMessage.value = e.localizedMessage ?: "Failed to update routine state."
                }
        }
    }

    fun deleteRoutine(routineId: String) {
        viewModelScope.launch {
            repository.deleteRoutine(currentUserId, routineId)
                .onFailure { e ->
                    _syncMessage.value = e.localizedMessage ?: "Failed to delete cloud routine."
                }
        }
    }

    fun saveTranscript(result: StructuredAudioTranscript) {
        viewModelScope.launch {
            _isSyncing.value = true
            repository.saveTranscript(currentUserId, result)
                .onSuccess {
                    _syncMessage.value = "Transcript saved to Firebase Cloud."
                }
                .onFailure { e ->
                    _syncMessage.value = e.localizedMessage ?: "Failed to save transcript."
                }
            _isSyncing.value = false
        }
    }

    fun deleteTranscript(transcriptId: String) {
        viewModelScope.launch {
            repository.deleteTranscript(currentUserId, transcriptId)
                .onFailure { e ->
                    _syncMessage.value = e.localizedMessage ?: "Failed to delete transcript."
                }
        }
    }

    fun syncLocalSnapshotNow(
        localMemories: List<AssistantMemoryEntity>,
        localRoutines: List<RoutineEntity>,
    ) {
        viewModelScope.launch {
            _isSyncing.value = true
            var errors = 0
            localMemories.forEach { mem ->
                if (repository.upsertMemory(currentUserId, mem.memoryKey, mem.memoryValue, mem.category).isFailure) {
                    errors++
                }
            }
            localRoutines.forEach { routine ->
                if (repository.upsertRoutine(currentUserId, routine).isFailure) {
                    errors++
                }
            }
            _isSyncing.value = false
            _syncMessage.value = if (errors == 0) {
                "Cloud sync complete (${localRoutines.size} routines, ${localMemories.size} memories)."
            } else {
                "Cloud sync finished with $errors error(s)."
            }
        }
    }

    fun dismissSyncMessage() {
        _syncMessage.value = null
    }

    private fun unwrapFirestoreOrThrowCancellation(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    private companion object {
        const val TAG = "CloudSyncVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
