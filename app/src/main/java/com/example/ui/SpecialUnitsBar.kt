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
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.game.SpecialUnitType
import com.example.ui.theme.UzAzureLight
import com.example.ui.theme.UzGoldAmber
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
    armedUnit: SpecialUnitType?,
    cooldowns: Map<SpecialUnitType, Float>,
    onArmUnit: (SpecialUnitType) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = if (armedUnit != null) {
                "АКТИВНО: ${armedUnit.fullName} — торкніться точки на радарі"
            } else {
                "СПЕЦТЕХНІКА ЗАХИСТУ КОЛІЙ"
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (armedUnit != null) UzGoldAmber else UzTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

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
                        .padding(horizontal = 6.dp, vertical = 8.dp)
                        .testTag("special_unit_${unit.name.lowercase()}"),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = unit.fullName,
                            tint = if (isReady) accentColor else UzTextSecondary,
                            modifier = Modifier.size(20.dp),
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
