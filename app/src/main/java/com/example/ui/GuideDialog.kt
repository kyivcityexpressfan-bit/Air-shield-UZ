package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.game.PvoDefenseType
import com.example.game.SpecialUnitType
import com.example.ui.theme.UzAlertRed
import com.example.ui.theme.UzAzureLight
import com.example.ui.theme.UzAzurePrimary
import com.example.ui.theme.UzDroneOrange
import com.example.ui.theme.UzGoldAmber
import com.example.ui.theme.UzJetMagenta
import com.example.ui.theme.UzOutline
import com.example.ui.theme.UzRadarCyan
import com.example.ui.theme.UzSafeGreen
import com.example.ui.theme.UzSurface
import com.example.ui.theme.UzTextPrimary
import com.example.ui.theme.UzTextSecondary

@Composable
fun GuideDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = UzSurface,
        title = {
            Text(
                text = "ДОВІДНИК ДИСПЕТЧЕРА",
                style = MaterialTheme.typography.titleLarge,
                color = UzGoldAmber,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "ТРИВОГИ ТА РАДАР +100 КМ",
                    style = MaterialTheme.typography.labelLarge,
                    color = UzRadarCyan,
                )
                GuideItemRow(
                    dotColor = UzRadarCyan,
                    title = "Ранній радар +100 км",
                    desc = "Цілі видно за 100+ км до залізниці та міст. Встигайте зупиняти поїзди або ставити ППО.",
                )
                GuideItemRow(
                    dotColor = UzGoldAmber,
                    title = "Жовта тривога (≤70 км)",
                    desc = "У радіусі 70 км зафіксовані БПЛА. Міський транспорт переходить у обережний режим.",
                )
                GuideItemRow(
                    dotColor = UzAlertRed,
                    title = "Червона тривога (≤70 км)",
                    desc = "Ракета у зоні 70 км! Мешканці міст прямують в укриття. Рятуйте мости, поїзди та ТЕС.",
                )

                HorizontalDivider(color = UzOutline)

                Text(
                    text = "ПОВІТРЯНІ ЦІЛІ ТА РЕМОНТ",
                    style = MaterialTheme.typography.labelLarge,
                    color = UzDroneOrange,
                )
                GuideItemRow(
                    dotColor = UzDroneOrange,
                    title = "БПЛА / Реактивний БПЛА",
                    desc = "Летять по поїздах, електричках та мостах/ТЕС. Зупинка поїзда додає час запізнення (+хв).",
                )
                GuideItemRow(
                    dotColor = UzJetMagenta,
                    title = "Автоматичний ремпотяг",
                    desc = "Після прильоту по залізниці або поїзду ремпотяг сам виїжджає зі станції й відновлює колію.",
                )

                HorizontalDivider(color = UzOutline)

                Text(
                    text = "ПОСТІЙНЕ ППО ЗА МОНЕТКИ 🪙",
                    style = MaterialTheme.typography.labelLarge,
                    color = UzGoldAmber,
                )
                PvoDefenseType.entries.forEach { pvo ->
                    val c = when (pvo) {
                        PvoDefenseType.ZUSHKA_AA -> UzGoldAmber
                        PvoDefenseType.POKROVA_EW -> UzRadarCyan
                        PvoDefenseType.IRIS_SAM -> UzSafeGreen
                    }
                    GuideItemRow(
                        dotColor = c,
                        title = "${pvo.fullName} (${pvo.costCoins} 🪙)",
                        desc = pvo.description,
                    )
                }

                HorizontalDivider(color = UzOutline)

                Text(
                    text = "СПЕЦТЕХНІКА (ПЕРЕЗАРЯДКА)",
                    style = MaterialTheme.typography.labelLarge,
                    color = UzAzureLight,
                )
                SpecialUnitType.entries.forEach { unit ->
                    val c = when (unit) {
                        SpecialUnitType.EW_RAILCAR -> UzRadarCyan
                        SpecialUnitType.MOBILE_AA -> UzGoldAmber
                        SpecialUnitType.ARMORED_AA -> UzAzureLight
                        SpecialUnitType.REPAIR_CREW -> UzSafeGreen
                    }
                    GuideItemRow(
                        dotColor = c,
                        title = unit.fullName,
                        desc = unit.description,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = UzAzurePrimary),
            ) {
                Text("ЗРОЗУМІЛО")
            }
        },
    )
}

@Composable
private fun GuideItemRow(
    dotColor: Color,
    title: String,
    desc: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, UzOutline.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(12.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = UzTextPrimary,
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodyMedium,
                color = UzTextSecondary,
            )
        }
    }
}
