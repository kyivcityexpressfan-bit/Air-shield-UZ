package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.GameEngineViewModel
import com.example.game.GameUiState
import com.example.ui.theme.UzAlertRed
import com.example.ui.theme.UzAlertRedContainer
import com.example.ui.theme.UzAzurePrimary
import com.example.ui.theme.UzGoldAmber
import com.example.ui.theme.UzGoldContainer
import com.example.ui.theme.UzNightBg
import com.example.ui.theme.UzOutline
import com.example.ui.theme.UzRadarCyan
import com.example.ui.theme.UzSafeGreen
import com.example.ui.theme.UzSurface
import com.example.ui.theme.UzSurfaceHigh
import com.example.ui.theme.UzTextPrimary
import com.example.ui.theme.UzTextSecondary

@Composable
fun GameScreen(
    viewModel: GameEngineViewModel,
    onOpenLeaderboard: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    var showGuide by remember { mutableStateOf(false) }
    var lastHitsCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(state.hitsTaken) {
        if (state.hitsTaken > lastHitsCount) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        lastHitsCount = state.hitsTaken
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(UzNightBg)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            val isWide = maxWidth >= 720.dp

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TopTacticalHud(
                    state = state,
                    onTogglePause = viewModel::togglePause,
                    onOpenGuide = { showGuide = true },
                    onOpenLeaderboard = onOpenLeaderboard,
                )

                // Alert or Level-Up strip
                AnimatedVisibility(
                    visible = state.alertBanner != null || state.levelBanner != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    val isAlert = state.alertBanner != null && state.alertBanner!!.contains("ПРИЛІТ")
                    val text = state.alertBanner ?: state.levelBanner ?: ""
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isAlert) UzAlertRedContainer else UzGoldContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (isAlert) UzAlertRed else UzGoldAmber,
                                RoundedCornerShape(10.dp),
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = null,
                                tint = if (isAlert) UzAlertRed else UzGoldAmber,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = text,
                                style = MaterialTheme.typography.labelMedium,
                                color = UzTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (isWide) {
                    // Adaptive Side-by-Side Layout for tablets / foldables
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        RadarMapCanvas(
                            state = state,
                            onMapTap = viewModel::onRadarTap,
                            modifier = Modifier
                                .weight(1.25f)
                                .fillMaxHeight(),
                        )
                        Column(
                            modifier = Modifier
                                .weight(0.95f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            TrainDispatchBoard(
                                trains = state.trains,
                                selectedTrainId = state.selectedTrainId,
                                onSelectTrain = viewModel::selectTrain,
                                onToggleStop = viewModel::toggleTrainStop,
                                onEmergencyStopThreatened = viewModel::emergencyStopAllThreatened,
                                modifier = Modifier.weight(1f),
                            )
                            SpecialUnitsBar(
                                armedUnit = state.armedUnit,
                                cooldowns = state.unitCooldowns,
                                onArmUnit = viewModel::armSpecialUnit,
                            )
                        }
                    }
                } else {
                    // Phone vertical tactical cockpit: Radar + Табло + Спецтехніка
                    RadarMapCanvas(
                        state = state,
                        onMapTap = viewModel::onRadarTap,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                    TrainDispatchBoard(
                        trains = state.trains,
                        selectedTrainId = state.selectedTrainId,
                        onSelectTrain = viewModel::selectTrain,
                        onToggleStop = viewModel::toggleTrainStop,
                        onEmergencyStopThreatened = viewModel::emergencyStopAllThreatened,
                    )
                    SpecialUnitsBar(
                        armedUnit = state.armedUnit,
                        cooldowns = state.unitCooldowns,
                        onArmUnit = viewModel::armSpecialUnit,
                    )
                }
            }
        }

        // Pause Overlay
        if (state.isPaused && !state.isGameOver) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(UzNightBg.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = UzSurface,
                    modifier = Modifier
                        .padding(24.dp)
                        .border(1.5.dp, UzGoldAmber, RoundedCornerShape(20.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = "ПАУЗА МОНІТОРИНГУ",
                            style = MaterialTheme.typography.titleLarge,
                            color = UzGoldAmber,
                        )
                        Text(
                            text = "Рівень ${state.level} • Рахунок ${state.score}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = UzTextSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = viewModel::togglePause,
                                colors = ButtonDefaults.buttonColors(containerColor = UzAzurePrimary),
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("ПРОДОВЖИТИ")
                            }
                            OutlinedButton(
                                onClick = viewModel::startNewShift,
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, tint = UzGoldAmber)
                                Spacer(Modifier.width(6.dp))
                                Text("ЗАНОВО", color = UzGoldAmber)
                            }
                        }
                    }
                }
            }
        }

        // Game Over Shift Report
        if (state.isGameOver) {
            GameOverOverlay(
                state = state,
                onRestart = viewModel::startNewShift,
                onOpenLeaderboard = onOpenLeaderboard,
            )
        }

        if (showGuide) {
            GuideDialog(onDismiss = { showGuide = false })
        }
    }
}

@Composable
private fun TopTacticalHud(
    state: GameUiState,
    onTogglePause: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenLeaderboard: () -> Unit,
) {
    val integrityColor = when {
        state.networkIntegrity >= 60 -> UzSafeGreen
        state.networkIntegrity >= 30 -> UzGoldAmber
        else -> UzAlertRed
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = UzSurface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, UzOutline, RoundedCornerShape(14.dp)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Level & Score
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(UzAzurePrimary.copy(alpha = 0.22f))
                            .border(1.dp, UzAzurePrimary, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "РІВ.${state.level}",
                            style = MaterialTheme.typography.labelLarge,
                            color = UzRadarCyan,
                        )
                    }
                    Column {
                        Text(
                            text = "${state.score}",
                            style = MaterialTheme.typography.titleLarge,
                            color = UzGoldAmber,
                        )
                        Text(
                            text = "Врятовано: ${state.trainsSaved} • Цілей: ${state.targets.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = UzTextSecondary,
                        )
                    }
                }

                // Action icons
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenGuide,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("guide_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "Довідник цілей та техніки",
                            tint = UzRadarCyan,
                        )
                    }
                    IconButton(
                        onClick = onOpenLeaderboard,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("leaderboard_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EmojiEvents,
                            contentDescription = "Таблиця лідерів",
                            tint = UzGoldAmber,
                        )
                    }
                    IconButton(
                        onClick = onTogglePause,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pause_button"),
                    ) {
                        Icon(
                            imageVector = if (state.isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = "Пауза",
                            tint = UzTextPrimary,
                        )
                    }
                }
            }

            // Network integrity + Level progress
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "МЕРЕЖА ${state.networkIntegrity}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = integrityColor,
                )
                LinearProgressIndicator(
                    progress = { (state.networkIntegrity / 100f).coerceIn(0f, 1f) },
                    color = integrityColor,
                    trackColor = UzSurfaceHigh,
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                )
                Text(
                    text = "ПРИЛЬОТІВ: ${state.hitsTaken}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.hitsTaken > 0) UzAlertRed else UzTextSecondary,
                )
            }
        }
    }
}

@Composable
private fun GameOverOverlay(
    state: GameUiState,
    onRestart: () -> Unit,
    onOpenLeaderboard: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(UzNightBg.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = UzSurface,
            modifier = Modifier
                .padding(22.dp)
                .fillMaxWidth()
                .border(1.5.dp, UzAlertRed, RoundedCornerShape(22.dp))
                .testTag("game_over_dialog"),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "ЗМІНУ ЗАВЕРШЕНО",
                    style = MaterialTheme.typography.headlineSmall,
                    color = UzAlertRed,
                )
                Text(
                    text = "Підсумковий звіт моніторингової групи",
                    style = MaterialTheme.typography.bodyMedium,
                    color = UzTextSecondary,
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = UzSurfaceHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SummaryStatRow("Набрано очок", "${state.score}", UzGoldAmber)
                        SummaryStatRow("Досягнутий рівень", "${state.level}", UzRadarCyan)
                        SummaryStatRow("Врятовано поїздів", "${state.trainsSaved}", UzSafeGreen)
                        SummaryStatRow("Збито повітряних цілей", "${state.threatsNeutralized}", UzAzurePrimary)
                        SummaryStatRow("Прильотів у поїзди", "${state.hitsTaken}", UzAlertRed)
                    }
                }

                when {
                    state.isSavingResult -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = UzGoldAmber, strokeWidth = 2.dp)
                            Text(
                                text = "Збереження у таблицю лідерів...",
                                style = MaterialTheme.typography.labelMedium,
                                color = UzTextSecondary,
                            )
                        }
                    }
                    state.resultSaved -> {
                        Text(
                            text = "Результат збережено у таблицю лідерів!",
                            style = MaterialTheme.typography.labelMedium,
                            color = UzSafeGreen,
                        )
                    }
                    state.saveError != null -> {
                        Text(
                            text = state.saveError,
                            style = MaterialTheme.typography.labelSmall,
                            color = UzAlertRed,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenLeaderboard,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("gameover_leaderboard_button"),
                    ) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = UzGoldAmber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("РЕЙТИНГ", color = UzGoldAmber, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onRestart,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = UzAzurePrimary),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("restart_shift_button"),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("НОВА ЗМІНА", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatRow(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = UzTextSecondary)
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = color)
    }
}
