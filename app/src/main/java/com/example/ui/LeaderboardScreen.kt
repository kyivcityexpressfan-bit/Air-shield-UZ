package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ShiftRunEntity
import com.example.data.UiState
import com.example.ui.theme.UzAlertRed
import com.example.ui.theme.UzAzurePrimary
import com.example.ui.theme.UzGoldAmber
import com.example.ui.theme.UzNightBg
import com.example.ui.theme.UzOutline
import com.example.ui.theme.UzRadarCyan
import com.example.ui.theme.UzSafeGreen
import com.example.ui.theme.UzSurface
import com.example.ui.theme.UzSurfaceHigh
import com.example.ui.theme.UzSurfaceLow
import com.example.ui.theme.UzTextPrimary
import com.example.ui.theme.UzTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaderboardScreen(
    viewModel: LeaderboardViewModel,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val topRunsState by viewModel.topRunsState.collectAsStateWithLifecycle()
    val recentRunsState by viewModel.recentRunsState.collectAsStateWithLifecycle()
    val profile by viewModel.profileState.collectAsStateWithLifecycle()
    val statusMsg by viewModel.callsignStatus.collectAsStateWithLifecycle()

    val currentCallsign = profile?.callsign ?: "Диспетчер-УЗ"
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingCallsign by remember { mutableStateOf(false) }
    var callsignInput by remember(currentCallsign) { mutableStateOf(currentCallsign) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(UzNightBg)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("leaderboard_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Назад до радару",
                        tint = UzTextPrimary,
                    )
                }
                Text(
                    text = "ТАБЛИЦЯ РЕКОРДІВ",
                    style = MaterialTheme.typography.titleLarge,
                    color = UzGoldAmber,
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = UzSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, UzOutline, RoundedCornerShape(16.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ПОЗИВНИЙ ДИСПЕТЧЕРА",
                                style = MaterialTheme.typography.labelSmall,
                                color = UzTextSecondary,
                            )
                            Text(
                                text = currentCallsign,
                                style = MaterialTheme.typography.titleMedium,
                                color = UzRadarCyan,
                            )
                        }
                        IconButton(
                            onClick = {
                                viewModel.clearStatus()
                                editingCallsign = !editingCallsign
                            },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Змінити позивний",
                                tint = UzGoldAmber,
                            )
                        }
                    }

                    if (editingCallsign) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = callsignInput,
                                onValueChange = { if (it.length <= 30) callsignInput = it },
                                singleLine = true,
                                label = { Text("Новий позивний (2–30)") },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = UzRadarCyan,
                                    unfocusedBorderColor = UzOutline,
                                    focusedTextColor = UzTextPrimary,
                                    unfocusedTextColor = UzTextPrimary,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = {
                                    viewModel.updateCallsign(callsignInput)
                                    editingCallsign = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = UzAzurePrimary),
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Text("ОК")
                            }
                        }
                    }

                    if (statusMsg != null) {
                        Text(
                            text = statusMsg ?: "",
                            style = MaterialTheme.typography.labelMedium,
                            color = UzSafeGreen,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        StatBadge("РЕКОРД", "${profile?.bestScore ?: 0}", UzGoldAmber)
                        StatBadge("ХВИЛЯ", "${profile?.highestLevel ?: 1}", UzRadarCyan)
                        StatBadge("ПАСАЖИРІВ", "${profile?.passengersSaved ?: 0}", UzSafeGreen)
                        StatBadge("ЗБИТО", "${profile?.threatsNeutralized ?: 0}", UzAzurePrimary)
                    }
                }
            }

            SecondaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = UzSurfaceLow,
                contentColor = UzGoldAmber,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, UzOutline, RoundedCornerShape(12.dp)),
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Кращі зміни") },
                    icon = { Icon(Icons.Filled.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Останні зміни") },
                    icon = { Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (selectedTab == 0) {
                    ShiftRunList(state = topRunsState, isRanking = true)
                } else {
                    ShiftRunList(state = recentRunsState, isRanking = false)
                }
            }
        }
    }
}

@Composable
private fun StatBadge(
    label: String,
    value: String,
    color: Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = color,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = UzTextSecondary,
        )
    }
}

@Composable
private fun ShiftRunList(
    state: UiState<List<ShiftRunEntity>>,
    isRanking: Boolean,
) {
    val dateFormat = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }

    when (state) {
        is UiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = UzGoldAmber)
            }
        }
        is UiState.Error -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(text = state.message, style = MaterialTheme.typography.bodyMedium, color = UzAlertRed)
            }
        }
        is UiState.Success -> {
            if (state.data.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = UzGoldAmber, modifier = Modifier.size(40.dp))
                        Text(
                            text = "Завершіть першу зміну, щоб записати рекорд!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = UzTextSecondary,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("leaderboard_list"),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(state.data, key = { _, item -> item.id }) { index, run ->
                        val rankColor = when {
                            !isRanking -> UzRadarCyan
                            index == 0 -> UzGoldAmber
                            index == 1 -> UzRadarCyan
                            index == 2 -> UzSafeGreen
                            else -> UzTextSecondary
                        }
                        val dateText = dateFormat.format(Date(run.createdAtMs))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isRanking && index == 0) UzSurfaceHigh else UzSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isRanking && index == 0) 1.5.dp else 1.dp,
                                    color = if (isRanking && index == 0) UzGoldAmber else UzOutline,
                                    shape = RoundedCornerShape(14.dp),
                                ),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(rankColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (isRanking) "#${index + 1}" else "${run.levelReached}хв",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = rankColor,
                                    )
                                }

                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${run.callsign} • ${run.difficultyTitle}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = UzTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "$dateText • Хвиля ${run.levelReached} • ${run.passengersSaved} пас. • ${run.threatsNeutralized} збито",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = UzTextSecondary,
                                    )
                                }

                                Text(
                                    text = "${run.score}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = UzGoldAmber,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
