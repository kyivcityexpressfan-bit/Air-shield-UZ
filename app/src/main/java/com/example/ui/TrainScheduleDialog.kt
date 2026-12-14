package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.game.TrainCategory
import com.example.game.TrainState
import com.example.game.TrainStatus
import com.example.game.UkraineRailMap
import com.example.game.formatGameClock
import com.example.ui.theme.UzAlertRed
import com.example.ui.theme.UzAzureLight
import com.example.ui.theme.UzAzurePrimary
import com.example.ui.theme.UzGoldAmber
import com.example.ui.theme.UzGoldContainer
import com.example.ui.theme.UzNightBg
import com.example.ui.theme.UzOutline
import com.example.ui.theme.UzRadarCyan
import com.example.ui.theme.UzRadarCyanContainer
import com.example.ui.theme.UzSafeGreen
import com.example.ui.theme.UzSafeGreenContainer
import com.example.ui.theme.UzSurface
import com.example.ui.theme.UzSurfaceHigh
import com.example.ui.theme.UzTextPrimary
import com.example.ui.theme.UzTextSecondary
import kotlin.math.abs
import kotlin.math.ceil

@Composable
fun TrainScheduleDialog(
    trains: List<TrainState>,
    gameTimeMinutes: Float,
    onFocusTrain: (String) -> Unit,
    onToggleBoost: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = UzSurface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "ГРАФІК І РОЗКЛАД РУХУ",
                        style = MaterialTheme.typography.titleMedium,
                        color = UzGoldAmber,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Стоянки: кінцева 10 хв • проміжні 1–3 хв",
                        style = MaterialTheme.typography.labelSmall,
                        color = UzTextSecondary,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(UzRadarCyanContainer)
                        .border(1.dp, UzRadarCyan, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = "Ігровий час",
                            tint = UzRadarCyan,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = formatGameClock(gameTimeMinutes),
                            style = MaterialTheme.typography.labelLarge,
                            color = UzRadarCyan,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .testTag("schedule_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(trains, key = { it.id }) { train ->
                    TrainScheduleCard(
                        train = train,
                        gameTimeMinutes = gameTimeMinutes,
                        onFocusTrain = {
                            onFocusTrain(train.id)
                            onDismiss()
                        },
                        onToggleBoost = { onToggleBoost(train.id) },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = UzAzurePrimary),
                modifier = Modifier.testTag("close_schedule_button"),
            ) {
                Text("ЗАКРИТИ")
            }
        },
    )
}

@Composable
private fun TrainScheduleCard(
    train: TrainState,
    gameTimeMinutes: Float,
    onFocusTrain: () -> Unit,
    onToggleBoost: () -> Unit,
) {
    val corridor = UkraineRailMap.corridors.firstOrNull { it.id == train.corridorId } ?: return
    val orderedStops = corridor.orderedStops(train.direction)
    val isElektrycka = train.category == TrainCategory.ELEKTRYCHKA

    // Compute planned schedule timeline along current direction
    var runningPlanTime = train.legStartGameMinutes
    val stopRows = orderedStops.mapIndexed { idx, stop ->
        if (idx > 0) {
            val prev = orderedStops[idx - 1]
            val segTravel = abs(stop.progress - prev.progress) / corridor.baseCruiseSpeed
            runningPlanTime += segTravel
            if (!prev.isTerminus) runningPlanTime += prev.dwellMinutes.toFloat()
        }
        val plannedTime = runningPlanTime
        val isPassed = if (train.direction >= 0) {
            train.progress > stop.progress + 0.015f
        } else {
            train.progress < stop.progress - 0.015f
        }
        val isCurrentDwell = train.status == TrainStatus.AT_STATION && train.currentStationName == stop.stationName
        val etaText = when {
            isCurrentDwell -> "Стоїть (${ceil(train.stationDwellMinutes).toInt()} хв)"
            isPassed -> "Проїхав"
            else -> {
                val speed = corridor.baseCruiseSpeed * (if (train.isBoosted) 1.48f else 1.0f)
                val travelMin = abs(stop.progress - train.progress) / speed
                val liveArrival = gameTimeMinutes + train.stationDwellMinutes + travelMin
                "Очік. ${formatGameClock(liveArrival)}"
            }
        }
        Triple(stop, plannedTime, Triple(isPassed, isCurrentDwell, etaText))
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = UzNightBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (train.isThreatened) UzAlertRed else UzOutline,
                RoundedCornerShape(12.dp),
            ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${train.number} ${train.routeName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = UzGoldAmber,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (isElektrycka) "ЕЛ" else "ЕКС",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isElektrycka) UzRadarCyan else UzAzureLight,
                        )
                    }
                    val statusSub = when {
                        train.status == TrainStatus.AT_STATION ->
                            "На ст. ${train.currentStationName} (${ceil(train.stationDwellMinutes).toInt()} хв)"
                        train.isBoosted -> "⚡ Прискорення ${train.displayKmh} км/год"
                        train.commandedStop -> "Зупинка диспетчером"
                        else -> "У дорозі • ${train.displayKmh} км/год"
                    }
                    Text(
                        text = "$statusSub • 👥 ${train.passengerCount} пас.",
                        style = MaterialTheme.typography.labelSmall,
                        color = UzTextSecondary,
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (train.delayMinutesRounded > 0) UzGoldContainer else UzSafeGreenContainer)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = if (train.delayMinutesRounded > 0) "+${train.delayMinutesRounded} хв" else "Вчасно",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (train.delayMinutesRounded > 0) UzGoldAmber else UzSafeGreen,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            HorizontalDivider(color = UzOutline.copy(alpha = 0.5f))

            stopRows.forEach { (stop, plannedMin, meta) ->
                val (isPassed, isCurrentDwell, etaText) = meta
                val dotColor = when {
                    isCurrentDwell -> UzGoldAmber
                    isPassed -> UzSafeGreen
                    else -> UzRadarCyan
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Column {
                            Text(
                                text = stop.stationName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isPassed) UzTextSecondary else UzTextPrimary,
                                fontWeight = if (isCurrentDwell) FontWeight.Bold else FontWeight.Normal,
                            )
                            Text(
                                text = if (stop.isTerminus) "Кінцева • стоянка ${stop.dwellMinutes} хв" else "Стоянка ${stop.dwellMinutes} хв",
                                style = MaterialTheme.typography.labelSmall,
                                color = UzTextSecondary,
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "План ${formatGameClock(plannedMin)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = UzTextSecondary,
                        )
                        Text(
                            text = etaText,
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isCurrentDwell -> UzGoldAmber
                                isPassed -> UzSafeGreen
                                else -> UzRadarCyan
                            },
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onFocusTrain,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(14.dp), tint = UzRadarCyan)
                    Spacer(Modifier.width(4.dp))
                    Text("НА МАПІ", style = MaterialTheme.typography.labelSmall, color = UzRadarCyan)
                }
                Button(
                    onClick = onToggleBoost,
                    enabled = train.status != TrainStatus.DAMAGED,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (train.isBoosted) UzGoldAmber else UzSurfaceHigh,
                        contentColor = if (train.isBoosted) UzNightBg else UzGoldAmber,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (train.isBoosted) "ЗВИЧ. ХІД" else "ПРИСКОРИТИ",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
