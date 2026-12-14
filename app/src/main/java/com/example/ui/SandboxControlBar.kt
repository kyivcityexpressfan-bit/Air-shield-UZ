package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.game.TargetType
import com.example.ui.theme.UzAlertRed
import com.example.ui.theme.UzAlertRedContainer
import com.example.ui.theme.UzDroneOrange
import com.example.ui.theme.UzGoldAmber
import com.example.ui.theme.UzGoldContainer
import com.example.ui.theme.UzJetMagenta
import com.example.ui.theme.UzNightBg
import com.example.ui.theme.UzOutline
import com.example.ui.theme.UzRadarCyan
import com.example.ui.theme.UzRadarCyanContainer
import com.example.ui.theme.UzSafeGreen
import com.example.ui.theme.UzSafeGreenContainer
import com.example.ui.theme.UzSurface
import com.example.ui.theme.UzTextPrimary
import com.example.ui.theme.UzTextSecondary

@Composable
fun SandboxControlBar(
    armedTarget: TargetType?,
    autoWaves: Boolean,
    godMode: Boolean,
    timeScale: Float,
    onArmTarget: (TargetType) -> Unit,
    onToggleAutoWaves: () -> Unit,
    onToggleGodMode: () -> Unit,
    onCycleTimeScale: () -> Unit,
    onTriggerWave: () -> Unit,
    onSpawnDrop: () -> Unit,
    onClearSky: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = UzSurface,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, UzRadarCyan.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .testTag("sandbox_control_bar"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SandboxChip(
                label = if (armedTarget == TargetType.SHAHED_UAV) "+БПЛА ✓" else "+БПЛА",
                icon = Icons.Filled.FlightTakeoff,
                active = armedTarget == TargetType.SHAHED_UAV,
                accent = UzDroneOrange,
                activeBg = UzGoldContainer,
                onClick = { onArmTarget(TargetType.SHAHED_UAV) },
                testTag = "sandbox_spawn_shahed",
            )
            SandboxChip(
                label = if (armedTarget == TargetType.JET_UAV) "+Реакт. ✓" else "+Реакт.",
                icon = Icons.Filled.FlightTakeoff,
                active = armedTarget == TargetType.JET_UAV,
                accent = UzJetMagenta,
                activeBg = UzAlertRedContainer,
                onClick = { onArmTarget(TargetType.JET_UAV) },
                testTag = "sandbox_spawn_jet",
            )
            SandboxChip(
                label = if (armedTarget == TargetType.MISSILE) "+Ракета ✓" else "+Ракета",
                icon = Icons.Filled.FlightTakeoff,
                active = armedTarget == TargetType.MISSILE,
                accent = UzAlertRed,
                activeBg = UzAlertRedContainer,
                onClick = { onArmTarget(TargetType.MISSILE) },
                testTag = "sandbox_spawn_missile",
            )
            SandboxChip(
                label = if (autoWaves) "Хвилі: АВТО" else "Хвилі: ВИМК",
                icon = Icons.Filled.Waves,
                active = autoWaves,
                accent = UzGoldAmber,
                activeBg = UzGoldContainer,
                onClick = onToggleAutoWaves,
                testTag = "sandbox_toggle_waves",
            )
            SandboxChip(
                label = if (godMode) "Щит 100%" else "Шкода УВІМК",
                icon = Icons.Filled.Shield,
                active = godMode,
                accent = UzSafeGreen,
                activeBg = UzSafeGreenContainer,
                onClick = onToggleGodMode,
                testTag = "sandbox_toggle_godmode",
            )
            SandboxChip(
                label = "x${timeScale.toInt()}",
                icon = Icons.Filled.FastForward,
                active = timeScale > 1.1f,
                accent = UzRadarCyan,
                activeBg = UzRadarCyanContainer,
                onClick = onCycleTimeScale,
                testTag = "sandbox_cycle_speed",
            )
            SandboxChip(
                label = "+Залп",
                icon = Icons.Filled.Bolt,
                active = false,
                accent = UzGoldAmber,
                activeBg = UzGoldContainer,
                onClick = onTriggerWave,
                testTag = "sandbox_trigger_wave",
            )
            SandboxChip(
                label = "+Дроп",
                icon = Icons.Filled.CardGiftcard,
                active = false,
                accent = UzSafeGreen,
                activeBg = UzSafeGreenContainer,
                onClick = onSpawnDrop,
                testTag = "sandbox_spawn_drop",
            )
            SandboxChip(
                label = "Чисте небо",
                icon = Icons.Filled.CleaningServices,
                active = false,
                accent = UzTextPrimary,
                activeBg = UzNightBg,
                onClick = onClearSky,
                testTag = "sandbox_clear_sky",
            )
        }
    }
}

@Composable
private fun SandboxChip(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accent: Color,
    activeBg: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) activeBg else UzNightBg)
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) accent else UzOutline.copy(alpha = 0.7f),
                shape = RoundedCornerShape(10.dp),
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) accent else UzTextSecondary,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) accent else UzTextPrimary,
                softWrap = false,
            )
        }
    }
}
