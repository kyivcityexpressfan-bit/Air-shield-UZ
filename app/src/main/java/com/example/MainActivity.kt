package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.MonitoringRepository
import com.example.game.GameEngineViewModel
import com.example.ui.GameScreen
import com.example.ui.LeaderboardScreen
import com.example.ui.LeaderboardViewModel
import com.example.ui.theme.UzMonitorTheme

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
    val gameViewModel: GameEngineViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                GameEngineViewModel(repository = MonitoringRepository(app))
            }
        },
    )

    val leaderboardViewModel: LeaderboardViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                LeaderboardViewModel(repository = MonitoringRepository(app))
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
                onBack = { destination = AppDestination.RADAR_GAME },
            )
        }
    }
}
