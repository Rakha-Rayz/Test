package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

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

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    trySend(currentUser)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
private fun EchoForgeRoot(activity: ComponentActivity) {
    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                // Auth state listener emits the authenticated FirebaseUser automatically
            },
        )
    } else {
        key(user.uid) {
            val app = activity.application
            val studioViewModel: StudioViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        StudioViewModel(
                            app = app,
                            currentUserId = user.uid,
                            repository = ProjectRepository(app),
                            sampleDb = SampleDatabase.getInstance(app),
                            preferences = StudioPreferences(app),
                            geminiService = GeminiProducerService(),
                            permissionManager = AiPermissionManager(),
                        )
                    }
                },
            )
            EchoForgeApp(viewModel = studioViewModel)
        }
    }
}
