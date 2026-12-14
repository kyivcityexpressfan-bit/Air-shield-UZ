package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DirectionsRailway
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.TrainCategory
import com.example.game.TrainState
import com.example.game.TrainStatus
import com.example.ui.theme.UzAlertRed
import com.example.ui.theme.UzAlertRedContainer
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
import com.example.ui.theme.UzSurfaceLow
import com.example.ui.theme.UzTextPrimary
import com.example.ui.theme.UzTextSecondary
import java.util.Locale
import kotlin.math.ceil

@Composable
fun TrainDispatchBoard(
    trains: List<TrainState>,
    selectedTrainId: String?,
    onSelectAndFocusTrain: (String) -> Unit,
    onToggleStop: (String) -> Unit,
    onToggleBoost: (String) -> Unit,
    onEmergencyStopThreatened: () -> Unit,
    onOpenSchedule: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val threatenedCount = trains.count {
        it.isThreatened && !it.commandedStop && it.status != TrainStatus.STOPPED && it.status != TrainStatus.AT_STATION && it.status != TrainStatus.DAMAGED
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = UzSurfaceLow,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, UzOutline, RoundedCornerShape(16.dp))
            .testTag("train_dispatch_board"),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DirectionsRailway,
                        contentDescription = null,
                        tint = UzGoldAmber,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "ТАБЛО",
                        style = MaterialTheme.typography.labelLarge,
                        color = UzGoldAmber,
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(UzRadarCyanContainer)
                            .border(1.dp, UzRadarCyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                            .clickable { onOpenSchedule() }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("board_schedule_button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = "Графік і розклад",
                                tint = UzRadarCyan,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "РОЗКЛАД",
                                style = MaterialTheme.typography.labelSmall,
                                color = UzRadarCyan,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                if (threatenedCount > 0) {
                    Button(
                        onClick = onEmergencyStopThreatened,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = UzAlertRed,
                            contentColor = UzTextPrimary,
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .testTag("emergency_stop_all_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = " СТОП ($threatenedCount)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                } else {
                    val totalPax = trains.sumOf { it.passengerCount }
                    Text(
                        text = "${trains.size} П. • $totalPax ПАС.",
                        style = MaterialTheme.typography.labelSmall,
                        color = UzRadarCyan,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 172.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Fixed corridor order so stop/boost buttons NEVER jump under the user's finger
                items(trains, key = { it.id }) { train ->
                    TrainBoardRow(
                        train = train,
                        isSelected = train.id == selectedTrainId,
                        onSelect = { onSelectAndFocusTrain(train.id) },
                        onToggleStop = { onToggleStop(train.id) },
                        onToggleBoost = { onToggleBoost(train.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrainBoardRow(
    train: TrainState,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onToggleStop: () -> Unit,
    onToggleBoost: () -> Unit,
) {
    val rowBg = when {
        train.status == TrainStatus.DAMAGED -> UzAlertRedContainer.copy(alpha = 0.65f)
        train.isThreatened -> UzGoldContainer.copy(alpha = 0.55f)
        train.isEvacuating -> UzSafeGreenContainer.copy(alpha = 0.50f)
        isSelected -> UzSurfaceHigh
        else -> UzSurface
    }
    val borderColor = when {
        train.isThreatened -> UzAlertRed
        train.isEvacuating -> UzSafeGreen
        train.isBoosted -> UzGoldAmber
        isSelected -> UzAzurePrimary
        else -> UzOutline.copy(alpha = 0.6f)
    }

    val isElektrycka = train.category == TrainCategory.ELEKTRYCHKA
    val statusColor = when {
        train.status == TrainStatus.DAMAGED -> UzAlertRed
        train.isThreatened -> UzGoldAmber
        train.status == TrainStatus.BOOSTED -> UzGoldAmber
        train.status == TrainStatus.AT_STATION -> UzRadarCyan
        train.status == TrainStatus.STOPPED -> UzRadarCyan
        train.status == TrainStatus.BRAKING -> UzGoldAmber
        isElektrycka -> UzRadarCyan
        else -> UzSafeGreen
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable { onSelect() }
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("train_board_row_${train.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(statusColor)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 40.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isElektrycka) UzRadarCyanContainer else UzAzurePrimary.copy(alpha = 0.25f))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = train.category.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isElektrycka) UzRadarCyan else UzAzureLight,
                        maxLines = 1,
                    )
                }
                Text(
                    text = train.number,
                    style = MaterialTheme.typography.labelLarge,
                    color = UzGoldAmber,
                    maxLines = 1,
                )
                Text(
                    text = train.routeName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = UzTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val speedOrStation = when {
                    train.status == TrainStatus.AT_STATION ->
                        "Ст.${train.currentStationName ?: ""} ${ceil(train.stationDwellMinutes).toInt()}хв"
                    train.isBoosted -> "⚡${train.displayKmh}"
                    else -> "${train.displayKmh} км/г"
                }
                Text(
                    text = speedOrStation,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Groups,
                        contentDescription = null,
                        tint = if (train.isEvacuating) UzSafeGreen else UzTextSecondary,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = if (train.isEvacuating) {
                            "${train.passengerCount} (Евак:${train.evacuatedPassengers})"
                        } else {
                            "${train.passengerCount}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (train.isEvacuating) UzSafeGreen else UzTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = if (train.delayMinutesRounded > 0) UzGoldAmber else UzSafeGreen,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = if (train.delayMinutesRounded > 0) "+${train.delayMinutesRounded}хв" else "Вчасно",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (train.delayMinutesRounded > 0) UzGoldAmber else UzSafeGreen,
                        maxLines = 1,
                    )
                }
                if (train.isThreatened && train.threatEtaSec != null) {
                    val eta = String.format(Locale.US, "%.0fс", train.threatEtaSec)
                    Text(
                        text = "⚠~$eta",
                        style = MaterialTheme.typography.labelSmall,
                        color = UzAlertRed,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }

        // Fixed-width Boost / Acceleration button
        Button(
            onClick = onToggleBoost,
            enabled = train.status != TrainStatus.DAMAGED,
            shape = RoundedCornerShape(9.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (train.isBoosted) UzGoldAmber else UzSurfaceHigh,
                contentColor = if (train.isBoosted) UzNightBg else UzGoldAmber,
                disabledContainerColor = UzNightBg,
                disabledContentColor = UzTextSecondary,
            ),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .width(44.dp)
                .testTag("train_boost_toggle_${train.id}"),
        ) {
            Icon(
                imageVector = Icons.Filled.Bolt,
                contentDescription = if (train.isBoosted) "Вимкнути прискорення" else "Прискорити поїзд",
                modifier = Modifier.size(16.dp),
            )
        }

        val isStoppedOrBraking = train.commandedStop || train.status == TrainStatus.STOPPED || train.status == TrainStatus.BRAKING
        val btnColor = when {
            train.status == TrainStatus.DAMAGED -> UzSurfaceHigh
            isStoppedOrBraking -> UzSafeGreenContainer
            else -> UzAlertRedContainer
        }
        val btnContentColor = when {
            train.status == TrainStatus.DAMAGED -> UzTextSecondary
            isStoppedOrBraking -> UzSafeGreen
            else -> UzAlertRed
        }

        // Fixed-width Stop / Go button so layout stays 100% locked
        Button(
            onClick = onToggleStop,
            enabled = train.status != TrainStatus.DAMAGED,
            shape = RoundedCornerShape(9.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = btnColor,
                contentColor = btnContentColor,
                disabledContainerColor = UzNightBg,
                disabledContentColor = UzTextSecondary,
            ),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .width(76.dp)
                .testTag("train_stop_toggle_${train.id}"),
        ) {
            Icon(
                imageVector = if (isStoppedOrBraking) Icons.Filled.PlayArrow else Icons.Filled.Stop,
                contentDescription = if (isStoppedOrBraking) "Відновити рух" else "Зупинити поїзд",
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = when {
                    train.status == TrainStatus.DAMAGED -> "РЕМ"
                    isStoppedOrBraking -> "РУХ"
                    else -> "СТОП"
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

