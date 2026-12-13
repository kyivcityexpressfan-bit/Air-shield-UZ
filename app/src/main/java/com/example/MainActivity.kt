package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.auth.signOut
import com.example.data.MonitoringRepository
import com.example.game.GameEngineViewModel
import com.example.ui.GameScreen
import com.example.ui.LeaderboardScreen
import com.example.ui.LeaderboardViewModel
import com.example.ui.theme.UzMonitorTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppDestination {
    RADAR_GAME,
    LEADERBOARD,
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UzMonitorTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        val defaultCallsign = MonitoringRepository.sanitizeCallsign(
            user.displayName?.takeIf { it.isNotBlank() } ?: "Диспетчер-${uid.take(4)}"
        )
        key(uid) {
            AuthenticatedApp(
                currentUserId = uid,
                defaultCallsign = defaultCallsign,
            )
        }
    }
}

@Composable
private fun AuthenticatedApp(
    currentUserId: String,
    defaultCallsign: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val gameViewModel: GameEngineViewModel = viewModel(
        key = "game_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                GameEngineViewModel(
                    repository = MonitoringRepository(db),
                    currentUserId = currentUserId,
                    defaultCallsign = defaultCallsign,
                )
            }
        },
    )

    val leaderboardViewModel: LeaderboardViewModel = viewModel(
        key = "lb_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                LeaderboardViewModel(
                    repository = MonitoringRepository(db),
                    currentUserId = currentUserId,
                )
            }
        },
    )

    var destination by remember { mutableStateOf(AppDestination.RADAR_GAME) }

    when (destination) {
        AppDestination.RADAR_GAME -> {
            GameScreen(
                viewModel = gameViewModel,
                onOpenLeaderboard = { destination = AppDestination.LEADERBOARD },
            )
        }
        AppDestination.LEADERBOARD -> {
            LeaderboardScreen(
                viewModel = leaderboardViewModel,
                currentUserId = currentUserId,
                defaultCallsign = defaultCallsign,
                onBack = { destination = AppDestination.RADAR_GAME },
                onSignOut = {
                    signOut(credentialManager = credentialManager, scope = scope)
                },
            )
        }
    }
}
