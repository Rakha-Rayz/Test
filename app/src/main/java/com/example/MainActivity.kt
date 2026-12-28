package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AiPermissionManager
import com.example.ai.GeminiProducerService
import com.example.ai.configureAppCheck
import com.example.data.local.SampleDatabase
import com.example.data.local.StudioPreferences
import com.example.data.remote.ProjectRepository
import com.example.daw.StudioViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.navigation.EchoForgeApp
import com.example.ui.theme.EchoForgeTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must configure App Check before any Firebase AI Logic / Firestore calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            EchoForgeTheme {
                EchoForgeRoot(activity = this)
            }
        }
    }
}

private fun safeAuthStateFlow(firebaseReady: Boolean): Flow<FirebaseUser?> {
    if (!firebaseReady) return flowOf(null)
    val auth = runCatching { Firebase.auth }.getOrNull() ?: return flowOf(null)
    return callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser)
        awaitClose { auth.removeAuthStateListener(listener) }
    }
}

@Composable
private fun EchoForgeRoot(activity: ComponentActivity) {
    val firebaseReady = remember { FirebaseApp.getApps(activity).isNotEmpty() }
    var offlineStudioActive by remember { mutableStateOf(false) }

    val authFlow = remember(firebaseReady) { safeAuthStateFlow(firebaseReady) }
    val initialUser = remember(firebaseReady) {
        if (firebaseReady) runCatching { Firebase.auth.currentUser }.getOrNull() else null
    }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = initialUser)

    val effectiveUid = when {
        currentUser != null -> currentUser!!.uid
        offlineStudioActive -> "local_offline_studio"
        else -> null
    }

    if (effectiveUid == null) {
        AuthScreen(
            firebaseConfigured = firebaseReady,
            onContinueOffline = { offlineStudioActive = true },
            onAuthSuccess = {
                // Auth state listener emits the authenticated FirebaseUser automatically
            },
        )
    } else {
        key(effectiveUid) {
            val app = activity.application
            val studioViewModel: StudioViewModel = viewModel(
                key = effectiveUid,
                factory = viewModelFactory {
                    initializer {
                        StudioViewModel(
                            app = app,
                            currentUserId = effectiveUid,
                            repository = ProjectRepository(app),
                            sampleDb = SampleDatabase.getInstance(app),
                            preferences = StudioPreferences(app),
                            geminiService = GeminiProducerService(),
                            permissionManager = AiPermissionManager(),
                        )
                    }
                },
            )
            EchoForgeApp(
                viewModel = studioViewModel,
                onSignedOut = { offlineStudioActive = false },
            )
        }
    }
}
