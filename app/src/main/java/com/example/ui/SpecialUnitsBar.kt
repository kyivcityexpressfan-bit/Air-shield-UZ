package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.PvoDefenseType
import com.example.game.SpecialUnitType
import com.example.ui.theme.UzAzureLight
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
import kotlin.math.ceil

@Composable
fun SpecialUnitsBar(
    coins: Int,
    placedPvoCount: Int,
    armedPvo: PvoDefenseType?,
    armedUnit: SpecialUnitType?,
    cooldowns: Map<SpecialUnitType, Float>,
    onArmPvo: (PvoDefenseType) -> Unit,
    onArmUnit: (SpecialUnitType) -> Unit,
    isSandbox: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Постійне ППО (монетки), 1 = Спецтехніка (КД)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val coinLabel = if (isSandbox) "∞" else "$coins"
                ModeChip(
                    label = "ППО ($placedPvoCount) • $coinLabel 🪙",
                    selected = modeTab == 0,
                    accent = UzGoldAmber,
                    onClick = { modeTab = 0 },
                    testTag = "tab_pvo_shop",
                )
                ModeChip(
                    label = "СПЕЦТЕХНІКА",
                    selected = modeTab == 1,
                    accent = UzRadarCyan,
                    onClick = { modeTab = 1 },
                    testTag = "tab_special_units",
                )
            }

            val hintText = when {
                armedPvo != null -> "Тицьніть на мапу"
                armedUnit != null -> "Тицьніть на мапу"
                else -> if (modeTab == 0) "Стоїть постійно" else "Перезарядка"
            }
            Text(
                text = hintText,
                style = MaterialTheme.typography.labelSmall,
                color = if (armedPvo != null || armedUnit != null) UzGoldAmber else UzTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (modeTab == 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PvoDefenseType.entries.forEach { pvo ->
                    val canAfford = isSandbox || coins >= pvo.costCoins
                    val isArmed = armedPvo == pvo
                    val accentColor = when (pvo) {
                        PvoDefenseType.ZUSHKA_AA -> UzGoldAmber
                        PvoDefenseType.POKROVA_EW -> UzRadarCyan
                        PvoDefenseType.IRIS_SAM -> UzSafeGreen
                    }
                    val icon: ImageVector = when (pvo) {
                        PvoDefenseType.ZUSHKA_AA -> Icons.Filled.GpsFixed
                        PvoDefenseType.POKROVA_EW -> Icons.Filled.WifiTethering
                        PvoDefenseType.IRIS_SAM -> Icons.Filled.Radar
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    isArmed -> UzGoldContainer
                                    canAfford -> UzSurface
                                    else -> UzNightBg
                                }
                            )
                            .border(
                                width = if (isArmed) 1.5.dp else 1.dp,
                                color = when {
                                    isArmed -> UzGoldAmber
                                    canAfford -> accentColor.copy(alpha = 0.65f)
                                    else -> UzOutline.copy(alpha = 0.35f)
                                },
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable(enabled = canAfford) { onArmPvo(pvo) }
                            .padding(horizontal = 6.dp, vertical = 7.dp)
                            .testTag("pvo_buy_${pvo.name.lowercase()}"),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = pvo.fullName,
                                tint = if (canAfford) accentColor else UzTextSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                            Text(
                                text = pvo.shortName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (canAfford) UzTextPrimary else UzTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MonetizationOn,
                                    contentDescription = null,
                                    tint = if (canAfford) UzGoldAmber else UzTextSecondary,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = if (isArmed) "СТАВИТИ" else if (isSandbox) "0" else "${pvo.costCoins}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isArmed) UzGoldAmber else if (canAfford) UzGoldAmber else UzTextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SpecialUnitType.entries.forEach { unit ->
                    val cd = cooldowns[unit] ?: 0f
                    val isReady = cd <= 0.05f
                    val isArmed = armedUnit == unit
                    val accentColor = when (unit) {
                        SpecialUnitType.EW_RAILCAR -> UzRadarCyan
                        SpecialUnitType.MOBILE_AA -> UzGoldAmber
                        SpecialUnitType.ARMORED_AA -> UzAzureLight
                        SpecialUnitType.REPAIR_CREW -> UzSafeGreen
                    }
                    val icon: ImageVector = when (unit) {
                        SpecialUnitType.EW_RAILCAR -> Icons.Filled.WifiTethering
                        SpecialUnitType.MOBILE_AA -> Icons.Filled.GpsFixed
                        SpecialUnitType.ARMORED_AA -> Icons.Filled.Security
                        SpecialUnitType.REPAIR_CREW -> Icons.Filled.Build
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                when {
                                    isArmed -> accentColor.copy(alpha = 0.22f)
                                    isReady -> UzSurface
                                    else -> UzNightBg
                                }
                            )
                            .border(
                                width = if (isArmed) 1.5.dp else 1.dp,
                                color = when {
                                    isArmed -> UzGoldAmber
                                    isReady -> accentColor.copy(alpha = 0.6f)
                                    else -> UzOutline.copy(alpha = 0.4f)
                                },
                                shape = RoundedCornerShape(12.dp),
                            )
                            .clickable(enabled = isReady) { onArmUnit(unit) }
                            .padding(horizontal = 6.dp, vertical = 7.dp)
                            .testTag("special_unit_${unit.name.lowercase()}"),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = unit.fullName,
                                tint = if (isReady) accentColor else UzTextSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                            Text(
                                text = unit.shortName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isReady) UzTextPrimary else UzTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isReady) {
                                Text(
                                    text = if (isArmed) "ЦІЛЬ..." else "ГОТОВО",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isArmed) UzGoldAmber else accentColor,
                                )
                            } else {
                                val progress = (1f - (cd / unit.cooldownSec)).coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = accentColor,
                                    trackColor = UzSurfaceHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                )
                                Text(
                                    text = "${ceil(cd).toInt()}с",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = UzTextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) UzAzurePrimary.copy(alpha = 0.25f) else UzSurface)
            .border(1.dp, if (selected) accent else UzOutline, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag(testTag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) accent else UzTextSecondary,
        )
    }
}
