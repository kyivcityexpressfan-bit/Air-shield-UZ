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
                text = "ДОВІДНИК МОНІТОРИНГУ УЗ",
                style = MaterialTheme.typography.titleLarge,
                color = UzGoldAmber,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "ПОВІТРЯНІ ЦІЛІ",
                    style = MaterialTheme.typography.labelLarge,
                    color = UzRadarCyan,
                )
                GuideItemRow(
                    dotColor = UzDroneOrange,
                    title = "Простий БПЛА",
                    desc = "Помірна швидкість. Зупиняйте поїзд перед зоною удару або глушіть РЕБ-дрезиною / МВГ.",
                )
                GuideItemRow(
                    dotColor = UzJetMagenta,
                    title = "Реактивний БПЛА",
                    desc = "Майже вдвічі швидший! Стійкіший до РЕБ — перехоплюйте МВГ «Зеніт», Бронепоїздом або екстреним СТОПом.",
                )
                GuideItemRow(
                    dotColor = UzAlertRed,
                    title = "Ракета",
                    desc = "Надвисока швидкість і великий радіус прильоту. Рятує миттєвий СТОП поїзда або купол Бронепоїзда ППО.",
                )

                HorizontalDivider(color = UzOutline)

                Text(
                    text = "СПЕЦТЕХНІКА ЗАХИСТУ",
                    style = MaterialTheme.typography.labelLarge,
                    color = UzGoldAmber,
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
