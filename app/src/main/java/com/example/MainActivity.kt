package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.ai.configureAppCheck
import com.example.core.firebase.CloudSyncViewModel
import com.example.core.firebase.FirestoreCloudRepository
import com.example.core.firebase.UiState
import com.example.core.firebase.signOutFromFirebase
import com.example.features.assistant.MaxxenViewModel
import com.example.features.auth.AuthScreen
import com.example.ui.theme.MaxxenTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_START_LISTENING = "com.example.extra.START_LISTENING"
        const val EXTRA_RESUME_WAKE = "com.example.extra.RESUME_WAKE"
        const val EXTRA_RUN_BRIEFING = "com.example.extra.RUN_BRIEFING"
    }

    private val viewModel: MaxxenViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        dispatchAssistantIntent(intent)
        setContent {
            MaxxenTheme {
                MaxxenRootContent(assistantViewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchAssistantIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissionsAndTelemetry()
    }

    private fun dispatchAssistantIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        val startListening = action == Intent.ACTION_ASSIST ||
            action == Intent.ACTION_VOICE_COMMAND ||
            intent.getBooleanExtra(EXTRA_START_LISTENING, false)
        val resumeWake = intent.getBooleanExtra(EXTRA_RESUME_WAKE, false)
        val runBriefing = intent.getBooleanExtra(EXTRA_RUN_BRIEFING, false)
        val sharedText = if (action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
        } else {
            null
        }
        if (startListening || resumeWake || runBriefing || !sharedText.isNullOrBlank()) {
            viewModel.handleSystemAssistantIntent(
                startListening = startListening,
                resumeWake = resumeWake,
                runBriefing = runBriefing,
                sharedText = sharedText,
            )
        }
    }
}

@Composable
fun MaxxenRootContent(
    assistantViewModel: MaxxenViewModel,
    auth: FirebaseAuth = Firebase.auth,
) {
    var currentUser by remember { mutableStateOf(auth.currentUser) }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = auth.currentUser })
    } else {
        val uid = user.uid
        key(uid) {
            val cloudSyncViewModel: CloudSyncViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        CloudSyncViewModel(FirestoreCloudRepository(db, auth), uid)
                    }
                },
            )

            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val credentialManager = remember(context) { CredentialManager.create(context) }

            val cloudMemoriesState by cloudSyncViewModel.memoriesState.collectAsStateWithLifecycle()
            val cloudRoutinesState by cloudSyncViewModel.routinesState.collectAsStateWithLifecycle()

            LaunchedEffect(uid) {
                cloudSyncViewModel.ensureProfileInitialized(user.displayName, user.email)
            }

            LaunchedEffect(cloudMemoriesState) {
                val state = cloudMemoriesState
                if (state is UiState.Success) {
                    assistantViewModel.importCloudMemories(state.data.map { it.toLocalEntity() })
                }
            }

            LaunchedEffect(cloudRoutinesState) {
                val state = cloudRoutinesState
                if (state is UiState.Success) {
                    assistantViewModel.importCloudRoutines(state.data.map { it.toLocalEntity() })
                }
            }

            MaxxenNavGraph(
                viewModel = assistantViewModel,
                cloudSyncViewModel = cloudSyncViewModel,
                cloudAccountLabel = user.email?.takeIf { it.isNotBlank() }
                    ?: user.displayName?.takeIf { it.isNotBlank() }
                    ?: uid,
                onSignOut = {
                    signOutFromFirebase(
                        credentialManager = credentialManager,
                        scope = scope,
                    )
                },
            )
        }
    }
}
