package com.example.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.game.AerialTarget
import com.example.game.AlertLevel
import com.example.game.AutoRepairTrain
import com.example.game.CityLifeState
import com.example.game.DeployedUnit
import com.example.game.DifficultyLevel
import com.example.game.GameUiState
import com.example.game.ImpactEvent
import com.example.game.InfraKind
import com.example.game.InfrastructureObject
import com.example.game.PlacedPvo
import com.example.game.PvoDefenseType
import com.example.game.RadarTheme
import com.example.game.RepairTrainPhase
import com.example.game.SpecialUnitType
import com.example.game.SupplyDrop
import com.example.game.TargetAimKind
import com.example.game.TargetType
import com.example.game.TrainCategory
import com.example.game.TrainState
import com.example.game.TrainStatus
import com.example.game.UkraineRailMap
import com.example.game.WavePhase
import com.example.ui.theme.UzAlertRed
import com.example.ui.theme.UzAlertRedBright
import com.example.ui.theme.UzAzureLight
import com.example.ui.theme.UzAzurePrimary
import com.example.ui.theme.UzDroneOrange
import com.example.ui.theme.UzGoldAmber
import com.example.ui.theme.UzJetMagenta
import com.example.ui.theme.UzNightBg
import com.example.ui.theme.UzOutline
import com.example.ui.theme.UzRadarCyan
import com.example.ui.theme.UzSafeGreen
import com.example.ui.theme.UzSafeGreenContainer
import com.example.ui.theme.UzSurface
import com.example.ui.theme.UzSurfaceLow
import com.example.ui.theme.UzTextPrimary
import com.example.ui.theme.UzTextSecondary
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val BASE_WORLD_SPAN = 1.24f // Shows +100km outer radar zone around Ukraine!

@Composable
fun RadarMapCanvas(
    state: GameUiState,
    onMapTap: (Float, Float) -> Unit,
    onPanCamera: (Float, Float) -> Unit,
    onResetCamera: () -> Unit,
    onDismissCity: () -> Unit,
    onUpgradePvo: () -> Unit,
    onSellPvo: () -> Unit,
    onDismissPvo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "radar")
    val radarSweepDeg by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sweep",
    )
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse",
    )

    val cityPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = UzTextPrimary.toArgb()
            textSize = 23f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val villagePaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = UzTextSecondary.toArgb()
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
    }
    val trainLabelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = UzTextPrimary.toArgb()
            textSize = 22f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val impactLabelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = UzGoldAmber.toArgb()
            textSize = 25f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val rangeLabelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = UzRadarCyan.copy(alpha = 0.65f).toArgb()
            textSize = 20f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
    }

    val viewScale = state.difficulty.mapScale / BASE_WORLD_SPAN
    val borderColor = when {
        state.armedSandboxTarget != null -> UzDroneOrange
        state.armedPvo != null || state.armedUnit != null -> UzGoldAmber
        state.alertLevel == AlertLevel.RED_MISSILE -> UzAlertRed
        state.alertLevel == AlertLevel.YELLOW_DRONE -> UzGoldAmber
        state.wavePhase == WavePhase.BREAK -> UzSafeGreen.copy(alpha = 0.7f)
        else -> UzOutline
    }

    val selectedCity = remember(state.selectedCityId, state.cities) {
        state.cities.firstOrNull { it.settlement.id == state.selectedCityId }
    }
    val selectedPvo = remember(state.selectedPvoId, state.placedPvo) {
        state.placedPvo.firstOrNull { it.id == state.selectedPvoId }
    }

    val (bgCenterColor, bgEdgeColor, gridAccent) = when (state.radarTheme) {
        RadarTheme.NIGHT_RADAR -> Triple(Color(0xFF0E213B), UzNightBg, UzRadarCyan)
        RadarTheme.FLIR_THERMAL -> Triple(Color(0xFF0B2A1E), Color(0xFF030F0A), Color(0xFF34D399))
        RadarTheme.COMMAND_BLUE -> Triple(Color(0xFF16325C), Color(0xFF09152B), UzAzureLight)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(UzSurfaceLow)
            .border(1.5.dp, borderColor, RoundedCornerShape(18.dp))
            .testTag("radar_map_canvas"),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(viewScale, state.cameraCenterX, state.cameraCenterY) {
                    detectTapGestures { offset ->
                        val normX = ((offset.x / size.width.toFloat()) - 0.5f) / viewScale + state.cameraCenterX
                        val normY = ((offset.y / size.height.toFloat()) - 0.5f) / viewScale + state.cameraCenterY
                        onMapTap(normX.coerceIn(-0.18f, 1.18f), normY.coerceIn(-0.18f, 1.18f))
                    }
                }
                .pointerInput(state.difficulty.mapScale, viewScale) {
                    if (state.difficulty.mapScale > 1.01f) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val dx = dragAmount.x / (size.width.toFloat() * viewScale)
                            val dy = dragAmount.y / (size.height.toFloat() * viewScale)
                            onPanCamera(dx, dy)
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val shakeOffset = if (state.screenShake > 0.02f) {
                Offset(
                    x = sin(state.screenShake * 45f) * state.screenShake * 10f,
                    y = cos(state.screenShake * 38f) * state.screenShake * 8f,
                )
            } else {
                Offset.Zero
            }

            fun toPx(nx: Float, ny: Float): Offset {
                val sx = ((nx - state.cameraCenterX) * viewScale + 0.5f) * w + shakeOffset.x
                val sy = ((ny - state.cameraCenterY) * viewScale + 0.5f) * h + shakeOffset.y
                return Offset(sx, sy)
            }

            // 1. Radar background
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(bgCenterColor, bgEdgeColor),
                    center = Offset(w * 0.5f, h * 0.46f),
                    radius = maxOf(w, h) * 0.80f,
                )
            )

            // 2. Tactical grid
            val gridSteps = (10 * state.difficulty.mapScale).toInt().coerceAtLeast(10)
            for (i in -1..gridSteps + 1) {
                val n = i.toFloat() / gridSteps
                val vx = toPx(n, 0f).x
                val hy = toPx(0f, n).y
                if (vx in 0f..w) {
                    drawLine(gridAccent.copy(alpha = 0.07f), Offset(vx, 0f), Offset(vx, h), 1f)
                }
                if (hy in 0f..h) {
                    drawLine(gridAccent.copy(alpha = 0.07f), Offset(0f, hy), Offset(w, hy), 1f)
                }
            }

            // 3. +100 km early-detection ring & 70 km alert perimeter + radar sweep
            val radarCenter = toPx(0.50f, 0.46f)
            val baseR = min(w, h) * 0.46f * viewScale
            val alert70R = baseR * 0.92f
            val early100R = baseR * 1.15f

            drawCircle(
                color = gridAccent.copy(alpha = 0.18f),
                radius = early100R,
                center = radarCenter,
                style = Stroke(width = 1.6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)),
            )
            val alertRingColor = when (state.alertLevel) {
                AlertLevel.RED_MISSILE -> UzAlertRed.copy(alpha = 0.45f)
                AlertLevel.YELLOW_DRONE -> UzGoldAmber.copy(alpha = 0.42f)
                else -> UzGoldAmber.copy(alpha = 0.16f)
            }
            drawCircle(
                color = alertRingColor,
                radius = alert70R,
                center = radarCenter,
                style = Stroke(width = 1.8f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)),
            )
            rangeLabelPaint.color = gridAccent.copy(alpha = 0.7f).toArgb()
            drawContext.canvas.nativeCanvas.drawText(
                "+100 КМ РАННІЙ РАДАР • ${state.radarTheme.title.uppercase()}",
                (radarCenter.x - early100R * 0.50f).coerceIn(14f, w - 240f),
                (radarCenter.y - early100R + 22f).coerceIn(24f, h - 20f),
                rangeLabelPaint,
            )

            rotate(degrees = radarSweepDeg, pivot = radarCenter) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.82f to Color.Transparent,
                        0.96f to gridAccent.copy(alpha = 0.09f),
                        1.0f to gridAccent.copy(alpha = 0.25f),
                        center = radarCenter,
                    ),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = true,
                    topLeft = Offset(radarCenter.x - early100R, radarCenter.y - early100R),
                    size = Size(early100R * 2f, early100R * 2f),
                )
            }

            // 4. Ukraine border + Dnipro River
            val borderPath = Path().apply {
                UkraineRailMap.borderOutline.forEachIndexed { idx, pt ->
                    val px = toPx(pt.x, pt.y)
                    if (idx == 0) moveTo(px.x, px.y) else lineTo(px.x, px.y)
                }
                close()
            }
            drawPath(path = borderPath, color = UzAzurePrimary.copy(alpha = 0.07f))
            drawPath(path = borderPath, color = UzRadarCyan.copy(alpha = 0.24f), style = Stroke(width = 2f))

            val riverPath = Path().apply {
                UkraineRailMap.dniproRiver.forEachIndexed { idx, pt ->
                    val px = toPx(pt.x, pt.y)
                    if (idx == 0) moveTo(px.x, px.y) else lineTo(px.x, px.y)
                }
            }
            drawPath(
                path = riverPath,
                color = UzAzurePrimary.copy(alpha = 0.30f),
                style = Stroke(width = 7f * viewScale.coerceAtMost(1.5f), cap = StrokeCap.Round),
            )

            // 5. Railway corridors
            UkraineRailMap.corridors.forEach { corridor ->
                if (corridor.minDifficulty.ordinal <= state.difficulty.ordinal) {
                    val railPath = Path().apply {
                        corridor.points.forEachIndexed { idx, pt ->
                            val p = toPx(pt.x, pt.y)
                            if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                        }
                    }
                    val isCommuter = corridor.category == TrainCategory.ELEKTRYCHKA
                    drawPath(
                        path = railPath,
                        color = (if (isCommuter) UzRadarCyan else UzAzurePrimary).copy(alpha = 0.22f),
                        style = Stroke(width = if (isCommuter) 5.5f else 7.5f, cap = StrokeCap.Round),
                    )
                    drawPath(
                        path = railPath,
                        color = (if (isCommuter) UzRadarCyan else UzAzureLight).copy(alpha = 0.72f),
                        style = Stroke(
                            width = if (isCommuter) 1.8f else 2.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                        ),
                    )
                }
            }

            // 6. Cities, Villages, and Living City Traffic
            state.cities.forEach { city ->
                val sp = toPx(city.settlement.x, city.settlement.y)
                if (sp.x in -60f..(w + 60f) && sp.y in -60f..(h + 60f)) {
                    if (city.settlement.isVillage) {
                        drawCircle(
                            color = UzSafeGreen.copy(alpha = 0.35f * city.lightsLevel),
                            radius = 6f,
                            center = sp,
                        )
                        drawCircle(color = UzSafeGreen, radius = 3.2f, center = sp)
                        drawContext.canvas.nativeCanvas.drawText(
                            city.settlement.name,
                            sp.x,
                            sp.y + 18f,
                            villagePaint,
                        )
                    } else {
                        // Warm city glow reflecting city life & blackout/alert level
                        val glowColor = if (city.damagedTimerSec > 0f) UzAlertRed else UzGoldAmber
                        drawCircle(
                            color = glowColor.copy(alpha = 0.14f * city.lightsLevel),
                            radius = 20f * viewScale.coerceIn(0.85f, 1.35f),
                            center = sp,
                        )
                        drawCircle(
                            color = glowColor.copy(alpha = 0.28f * city.lightsLevel),
                            radius = 12f * viewScale.coerceIn(0.85f, 1.35f),
                            center = sp,
                            style = Stroke(width = 1.2f),
                        )
                        drawCircle(color = UzNightBg, radius = 6f, center = sp)
                        drawCircle(color = UzGoldAmber, radius = 4.8f, center = sp, style = Stroke(width = 2f))

                        drawContext.canvas.nativeCanvas.drawText(
                            city.settlement.name,
                            sp.x,
                            sp.y + 24f,
                            cityPaint,
                        )
                    }
                }
            }

            // City traffic / tram animated dots ("життя в містах")
            val cityLookup = state.cities.associateBy { it.settlement.id }
            state.cityTrafficDots.forEach { dot ->
                val city = cityLookup[dot.cityId] ?: return@forEach
                val cx = city.settlement.x + cos(dot.angleRad) * dot.orbitRadius
                val cy = city.settlement.y + sin(dot.angleRad) * dot.orbitRadius * 0.8f
                val px = toPx(cx, cy)
                drawCircle(
                    color = if (dot.isTram) UzRadarCyan.copy(alpha = 0.9f) else UzGoldAmber.copy(alpha = 0.8f),
                    radius = if (dot.isTram) 3.1f else 2.2f,
                    center = px,
                )
            }

            // 7. City Infrastructure Objects (Bridges, Power Plants, Depots)
            state.infrastructure.forEach { infra ->
                drawInfrastructureMarker(
                    infra = infra,
                    center = toPx(infra.x, infra.y),
                )
            }

            // 8. Permanent Placed PVO (with upgrade level radius & pips)
            state.placedPvo.forEach { pvo ->
                drawPlacedPvo(
                    pvo = pvo,
                    center = toPx(pvo.x, pvo.y),
                    radiusPx = pvo.effectiveRadius * min(w, h) * viewScale,
                    isSelected = pvo.id == state.selectedPvoId,
                    pulsePhase = pulsePhase,
                    sweepDeg = radarSweepDeg,
                )
            }

            // 9. Temporary Tactical Special Units
            state.deployedUnits.forEach { unit ->
                drawDeployedUnit(
                    unit = unit,
                    center = toPx(unit.x, unit.y),
                    radiusPx = unit.radius * min(w, h) * viewScale,
                    pulsePhase = pulsePhase,
                )
            }

            // 9b. Volunteer Supply Drops (tap to collect coins & repair!)
            state.supplyDrops.forEach { drop ->
                drawSupplyDrop(
                    drop = drop,
                    center = toPx(drop.x, drop.y),
                    pulsePhase = pulsePhase,
                    labelPaint = rangeLabelPaint,
                )
            }

            // 10. Interceptor Tracer Beams
            state.beams.forEach { beam ->
                val alpha = (1f - beam.ageSec / beam.maxAgeSec).coerceIn(0f, 1f)
                val from = toPx(beam.fromX, beam.fromY)
                val to = toPx(beam.toX, beam.toY)
                val beamColor = if (beam.isMissileDefense) UzRadarCyan else UzGoldAmber
                drawLine(
                    color = beamColor.copy(alpha = alpha),
                    start = from,
                    end = to,
                    strokeWidth = if (beam.isMissileDefense) 4f else 2.8f,
                    cap = StrokeCap.Round,
                )
            }

            // 11. Autonomous Repair Trains
            state.autoRepairTrains.forEach { rep ->
                drawAutoRepairTrain(
                    repairTrain = rep,
                    center = toPx(rep.x, rep.y),
                    pulsePhase = pulsePhase,
                )
            }

            // 12. Trains (Express & Elektrycky)
            state.trains.forEach { train ->
                drawTrainMarker(
                    train = train,
                    center = toPx(train.x, train.y),
                    isSelected = train.id == state.selectedTrainId,
                    pulsePhase = pulsePhase,
                    labelPaint = trainLabelPaint,
                )
            }

            // 13. Aerial Targets (+100km early radar visibility + contrails!)
            state.targets.forEach { target ->
                drawAerialTarget(
                    target = target,
                    pos = toPx(target.x, target.y),
                    aimPos = toPx(target.targetX, target.targetY),
                    trailPts = target.trail.map { toPx(it.x, it.y) },
                    blastRadiusPx = target.type.blastRadius * min(w, h) * viewScale,
                    pulsePhase = pulsePhase,
                    rangePaint = villagePaint,
                )
            }

            // 14. Impacts
            state.impacts.forEach { impact ->
                drawImpactEffect(
                    impact = impact,
                    center = toPx(impact.x, impact.y),
                    baseRadiusPx = impact.radius * min(w, h) * viewScale,
                    labelPaint = impactLabelPaint,
                )
            }
        }

        // Camera Reset button on Medium / Hard
        if (state.difficulty.mapScale > 1.01f) {
            SmallFloatingActionButton(
                onClick = onResetCamera,
                containerColor = UzSurface.copy(alpha = 0.9f),
                contentColor = UzRadarCyan,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp),
            ) {
                Icon(Icons.Filled.CenterFocusStrong, contentDescription = "Центрувати мапу")
            }
        }

        // Placement prompt banner
        val activePlacementText = when {
            state.armedSandboxTarget != null -> "НАТИСНІТЬ НА МАПІ: ЗАПУСТИТИ ${state.armedSandboxTarget.title.uppercase()}"
            state.armedPvo != null -> "НАТИСНІТЬ НА МАПІ: ПОСТАВИТИ ${state.armedPvo.shortName}"
            state.armedUnit != null -> "НАТИСНІТЬ НА МАПІ: ${state.armedUnit.shortName}"
            else -> null
        }
        if (activePlacementText != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(UzNightBg.copy(alpha = 0.90f))
                    .border(1.dp, UzGoldAmber, RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    text = activePlacementText,
                    style = MaterialTheme.typography.labelMedium,
                    color = UzGoldAmber,
                )
            }
        } else if (selectedPvo != null) {
            PvoUpgradeInfoPill(
                pvo = selectedPvo,
                canAffordUpgrade = state.difficulty == DifficultyLevel.SANDBOX || state.coins >= selectedPvo.upgradeCost,
                isSandbox = state.difficulty == DifficultyLevel.SANDBOX,
                onUpgrade = onUpgradePvo,
                onSell = onSellPvo,
                onDismiss = onDismissPvo,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            )
        } else if (selectedCity != null) {
            CityLifeInfoPill(
                city = selectedCity,
                infraList = state.infrastructure.filter { it.cityId == selectedCity.settlement.id },
                onDismiss = onDismissCity,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            )
        } else if (state.targets.isNotEmpty() || state.difficulty.mapScale > 1.01f) {
            val fireHint = when {
                state.targets.isNotEmpty() && state.manualFireCooldownSec <= 0.05f -> "🎯 ТИЦЬНІТЬ ПО ЦІЛІ: ВОГОНЬ МВГ"
                state.targets.isNotEmpty() -> "🎯 ПЕРЕЗАРЯДКА..."
                else -> "Тягніть мапу • ${state.difficulty.mapScale}x"
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(UzNightBg.copy(alpha = 0.78f))
                    .border(1.dp, if (state.targets.isNotEmpty() && state.manualFireCooldownSec <= 0.05f) UzSafeGreen else UzOutline, RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = fireHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.targets.isNotEmpty() && state.manualFireCooldownSec <= 0.05f) UzSafeGreen else UzTextSecondary,
                )
            }
        }
    }
}

@Composable
private fun PvoUpgradeInfoPill(
    pvo: PlacedPvo,
    canAffordUpgrade: Boolean,
    isSandbox: Boolean,
    onUpgrade: () -> Unit,
    onSell: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SurfacePillContainer(modifier = modifier, borderColor = UzRadarCyan) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "${pvo.type.shortName} • LVL ${pvo.level} • Збито: ${pvo.kills}",
                    style = MaterialTheme.typography.labelLarge,
                    color = UzGoldAmber,
                )
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Закрити",
                    tint = UzTextSecondary,
                    modifier = Modifier.clickable { onDismiss() },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (pvo.level < 3) {
                    Button(
                        onClick = onUpgrade,
                        enabled = canAffordUpgrade,
                        colors = ButtonDefaults.buttonColors(containerColor = UzSafeGreenContainer, contentColor = UzSafeGreen),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("pvo_upgrade_button"),
                    ) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = null, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (isSandbox) " LVL ${pvo.level + 1} (0🪙)" else " LVL ${pvo.level + 1} (${pvo.upgradeCost}🪙)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onSell,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("pvo_sell_button"),
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = UzAlertRed, modifier = Modifier.size(14.dp))
                    Text(
                        text = if (isSandbox) " ЗНЯТИ" else " +${pvo.sellRefund}🪙",
                        style = MaterialTheme.typography.labelSmall,
                        color = UzAlertRed,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun SurfacePillContainer(
    modifier: Modifier = Modifier,
    borderColor: Color,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(UzSurface.copy(alpha = 0.94f))
            .border(1.dp, borderColor.copy(alpha = 0.78f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        content()
    }
}

@Composable
private fun CityLifeInfoPill(
    city: CityLifeState,
    infraList: List<InfrastructureObject>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(UzSurface.copy(alpha = 0.94f))
            .border(1.dp, UzGoldAmber.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column {
            Text(
                text = "${city.settlement.name} (${city.settlement.populationLabel})",
                style = MaterialTheme.typography.labelLarge,
                color = UzGoldAmber,
            )
            Text(
                text = city.statusText,
                style = MaterialTheme.typography.labelSmall,
                color = UzTextPrimary,
            )
            if (infraList.isNotEmpty()) {
                val infraSummary = infraList.joinToString(" • ") { "${it.name}: ${it.hp}%" }
                Text(
                    text = infraSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = UzRadarCyan,
                )
            }
        }
        Icon(
            imageVector = Icons.Filled.Close,
            contentDescription = "Закрити",
            tint = UzTextSecondary,
            modifier = Modifier.clickable { onDismiss() },
        )
    }
}

private fun DrawScope.drawInfrastructureMarker(
    infra: InfrastructureObject,
    center: Offset,
) {
    val color = when {
        infra.isOffline -> UzAlertRed
        infra.isDamaged -> UzGoldAmber
        infra.kind == InfraKind.BRIDGE -> UzRadarCyan
        else -> UzAzureLight
    }
    val sizePx = 11f
    drawRoundRect(
        color = UzNightBg,
        topLeft = Offset(center.x - sizePx * 0.6f, center.y - sizePx * 0.6f),
        size = Size(sizePx * 1.2f, sizePx * 1.2f),
        cornerRadius = CornerRadius(3f, 3f),
    )
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - sizePx * 0.6f, center.y - sizePx * 0.6f),
        size = Size(sizePx * 1.2f, sizePx * 1.2f),
        cornerRadius = CornerRadius(3f, 3f),
        style = Stroke(width = 2f),
    )
    if (infra.kind == InfraKind.BRIDGE) {
        drawLine(color, Offset(center.x - 9f, center.y), Offset(center.x + 9f, center.y), 2.2f)
    }
    if (infra.isDamaged) {
        val ratio = (infra.hp / infra.maxHp.toFloat()).coerceIn(0f, 1f)
        drawRect(UzNightBg, Offset(center.x - 11f, center.y - 12f), Size(22f, 3.5f))
        drawRect(color, Offset(center.x - 11f, center.y - 12f), Size(22f * ratio, 3.5f))
    }
}

private fun DrawScope.drawPlacedPvo(
    pvo: PlacedPvo,
    center: Offset,
    radiusPx: Float,
    isSelected: Boolean,
    pulsePhase: Float,
    sweepDeg: Float,
) {
    val color = when (pvo.type) {
        PvoDefenseType.ZUSHKA_AA -> UzGoldAmber
        PvoDefenseType.POKROVA_EW -> UzRadarCyan
        PvoDefenseType.IRIS_SAM -> UzSafeGreen
    }
    drawCircle(color = color.copy(alpha = if (isSelected) 0.14f else 0.08f), radius = radiusPx, center = center)
    drawCircle(
        color = color.copy(alpha = if (isSelected) 0.85f else 0.50f),
        radius = radiusPx,
        center = center,
        style = Stroke(width = if (isSelected) 2.4f else 1.8f),
    )
    // Permanent radar turret diamond
    val s = 9f + (pvo.level - 1) * 1.5f
    val path = Path().apply {
        moveTo(center.x, center.y - s)
        lineTo(center.x + s, center.y)
        lineTo(center.x, center.y + s)
        lineTo(center.x - s, center.y)
        close()
    }
    drawPath(path, color = UzNightBg)
    drawPath(path, color = color, style = Stroke(width = 2.4f))
    rotate(degrees = sweepDeg, pivot = center) {
        drawLine(color, center, Offset(center.x + 11f, center.y), strokeWidth = 2.2f)
    }
    // Level pips above turret
    val pipCount = pvo.level.coerceIn(1, 3)
    val startX = center.x - ((pipCount - 1) * 6f) / 2f
    for (i in 0 until pipCount) {
        drawCircle(
            color = UzGoldAmber,
            radius = 2.3f,
            center = Offset(startX + i * 6f, center.y - s - 5f),
        )
    }
    if (pulsePhase > 0.7f) {
        drawCircle(color = color.copy(alpha = 0.35f), radius = 14f, center = center, style = Stroke(1.2f))
    }
}

private fun DrawScope.drawSupplyDrop(
    drop: SupplyDrop,
    center: Offset,
    pulsePhase: Float,
    labelPaint: Paint,
) {
    val frac = (drop.remainingSec / drop.maxSec).coerceIn(0f, 1f)
    drawCircle(
        color = UzSafeGreen.copy(alpha = 0.22f + pulsePhase * 0.12f),
        radius = 18f + pulsePhase * 6f,
        center = center,
    )
    drawArc(
        color = UzGoldAmber,
        startAngle = -90f,
        sweepAngle = 360f * frac,
        useCenter = false,
        topLeft = Offset(center.x - 16f, center.y - 16f),
        size = Size(32f, 32f),
        style = Stroke(width = 2.5f, cap = StrokeCap.Round),
    )
    drawRoundRect(
        color = UzGoldAmber,
        topLeft = Offset(center.x - 8f, center.y - 7f),
        size = Size(16f, 14f),
        cornerRadius = CornerRadius(3f, 3f),
    )
    drawLine(UzNightBg, Offset(center.x - 8f, center.y), Offset(center.x + 8f, center.y), strokeWidth = 2f)
    drawLine(UzNightBg, Offset(center.x, center.y - 7f), Offset(center.x, center.y + 7f), strokeWidth = 2f)
    labelPaint.color = UzSafeGreen.toArgb()
    drawContext.canvas.nativeCanvas.drawText("📦", center.x, center.y - 20f, labelPaint)
}

private fun DrawScope.drawAutoRepairTrain(
    repairTrain: AutoRepairTrain,
    center: Offset,
    pulsePhase: Float,
) {
    val deg = repairTrain.angleRad * 180f / PI.toFloat()
    if (repairTrain.phase == RepairTrainPhase.WORKING) {
        drawCircle(
            color = UzSafeGreen.copy(alpha = (1f - pulsePhase) * 0.45f),
            radius = 12f + pulsePhase * 16f,
            center = center,
            style = Stroke(width = 2.5f),
        )
    }
    rotate(degrees = deg, pivot = center) {
        drawRoundRect(
            color = UzGoldAmber,
            topLeft = Offset(center.x - 13f, center.y - 6f),
            size = Size(26f, 12f),
            cornerRadius = CornerRadius(4f, 4f),
        )
        drawRoundRect(
            color = UzSafeGreen,
            topLeft = Offset(center.x - 6f, center.y - 6f),
            size = Size(12f, 12f),
        )
    }
}

private fun DrawScope.drawDeployedUnit(
    unit: DeployedUnit,
    center: Offset,
    radiusPx: Float,
    pulsePhase: Float,
) {
    val color = when (unit.type) {
        SpecialUnitType.EW_RAILCAR -> UzRadarCyan
        SpecialUnitType.MOBILE_AA -> UzGoldAmber
        SpecialUnitType.ARMORED_AA -> UzAzureLight
        SpecialUnitType.REPAIR_CREW -> UzSafeGreen
    }
    val pulseRadius = radiusPx * (0.45f + 0.55f * pulsePhase)

    drawCircle(color = color.copy(alpha = 0.10f), radius = radiusPx, center = center)
    drawCircle(
        color = color.copy(alpha = 0.55f),
        radius = radiusPx,
        center = center,
        style = Stroke(width = 2.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)),
    )
    drawCircle(
        color = color.copy(alpha = (1f - pulsePhase) * 0.45f),
        radius = pulseRadius,
        center = center,
        style = Stroke(width = 2f),
    )
    drawCircle(color = color, radius = 8f, center = center)
    drawCircle(color = UzNightBg, radius = 3.5f, center = center)
}

private fun DrawScope.drawTrainMarker(
    train: TrainState,
    center: Offset,
    isSelected: Boolean,
    pulsePhase: Float,
    labelPaint: Paint,
) {
    val isElektrycka = train.category == TrainCategory.ELEKTRYCHKA
    val statusColor = when {
        train.status == TrainStatus.DAMAGED -> UzAlertRed
        train.isThreatened -> if (pulsePhase < 0.5f) UzAlertRedBright else UzGoldAmber
        train.status == TrainStatus.BOOSTED -> UzGoldAmber
        train.status == TrainStatus.AT_STATION -> UzRadarCyan
        train.status == TrainStatus.STOPPED -> UzRadarCyan
        train.status == TrainStatus.BRAKING -> UzGoldAmber
        isElektrycka -> UzRadarCyan
        else -> UzSafeGreen
    }

    if (train.isThreatened || isSelected || train.status == TrainStatus.AT_STATION) {
        drawCircle(
            color = statusColor.copy(alpha = if (train.isThreatened) 0.26f else 0.16f),
            radius = if (train.isThreatened) 23f + pulsePhase * 7f else 20f,
            center = center,
        )
        drawCircle(
            color = statusColor.copy(alpha = 0.85f),
            radius = 20f,
            center = center,
            style = Stroke(width = if (isSelected) 2.5f else 1.8f),
        )
    }

    // Animated passenger evacuation dots stepping off stopped threatened trains
    if (train.isEvacuating) {
        for (i in 0 until 5) {
            val ang = (i * 1.25f) + pulsePhase * 1.4f
            val r = 14f + pulsePhase * 18f + (i % 2) * 4f
            val dotPos = Offset(center.x + cos(ang) * r, center.y + sin(ang) * r)
            drawCircle(
                color = UzSafeGreen.copy(alpha = (1f - pulsePhase * 0.6f)),
                radius = 3.2f,
                center = dotPos,
            )
        }
    }

    val deg = (train.angleRad * 180f / PI.toFloat())
    val bodyW = if (isElektrycka) 22f else 30f
    val bodyH = if (isElektrycka) 12f else 14f

    rotate(degrees = deg, pivot = center) {
        if (train.status == TrainStatus.MOVING || train.status == TrainStatus.BOOSTED) {
            val beam = Path().apply {
                moveTo(center.x + bodyW * 0.4f, center.y)
                lineTo(center.x + bodyW * (if (train.isBoosted) 1.45f else 1.15f), center.y - 8f)
                lineTo(center.x + bodyW * (if (train.isBoosted) 1.45f else 1.15f), center.y + 8f)
                close()
            }
            drawPath(beam, color = UzGoldAmber.copy(alpha = if (train.isBoosted) 0.36f else 0.22f))
        }
        if (train.isBoosted) {
            drawLine(
                color = UzGoldAmber.copy(alpha = 0.85f),
                start = Offset(center.x - bodyW * 0.55f, center.y - 3f),
                end = Offset(center.x - bodyW * 1.15f, center.y - 3f),
                strokeWidth = 2.4f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = UzRadarCyan.copy(alpha = 0.85f),
                start = Offset(center.x - bodyW * 0.55f, center.y + 3f),
                end = Offset(center.x - bodyW * 1.15f, center.y + 3f),
                strokeWidth = 2.4f,
                cap = StrokeCap.Round,
            )
        }
        drawRoundRect(
            color = UzNightBg,
            topLeft = Offset(center.x - bodyW / 2f, center.y - bodyH / 2f),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(5f, 5f),
        )
        drawRoundRect(
            color = statusColor,
            topLeft = Offset(center.x - bodyW / 2f + 1f, center.y - bodyH / 2f + 1f),
            size = Size(bodyW - 2f, bodyH - 2f),
            cornerRadius = CornerRadius(4f, 4f),
            style = Stroke(width = 2.2f),
        )
        if (isElektrycka) {
            drawLine(
                color = UzGoldAmber,
                start = Offset(center.x - 4f, center.y - bodyH / 2f + 2f),
                end = Offset(center.x - 4f, center.y + bodyH / 2f - 2f),
                strokeWidth = 2f,
            )
        }
        drawCircle(color = statusColor, radius = 3f, center = Offset(center.x + bodyW * 0.28f, center.y))
    }

    labelPaint.color = statusColor.toArgb()
    val tagText = when {
        train.isBoosted -> "⚡ ${train.number}"
        isElektrycka -> "${train.number} ЕЛ"
        else -> train.number
    }
    drawContext.canvas.nativeCanvas.drawText(
        tagText,
        center.x,
        center.y - 20f,
        labelPaint,
    )
    if (train.isEvacuating) {
        labelPaint.color = UzSafeGreen.toArgb()
        drawContext.canvas.nativeCanvas.drawText(
            "ЕВАК ${train.evacuatedPassengers}",
            center.x,
            center.y + 28f,
            labelPaint,
        )
    } else if (train.status == TrainStatus.AT_STATION) {
        labelPaint.color = UzRadarCyan.toArgb()
        drawContext.canvas.nativeCanvas.drawText(
            "СТ.${kotlin.math.ceil(train.stationDwellMinutes).toInt()}хв",
            center.x,
            center.y + 28f,
            labelPaint,
        )
    }
}

private fun DrawScope.drawAerialTarget(
    target: AerialTarget,
    pos: Offset,
    aimPos: Offset,
    trailPts: List<Offset>,
    blastRadiusPx: Float,
    pulsePhase: Float,
    rangePaint: Paint,
) {
    val color = when (target.type) {
        TargetType.SHAHED_UAV -> UzDroneOrange
        TargetType.JET_UAV -> UzJetMagenta
        TargetType.MISSILE -> UzAlertRed
    }

    // Fading tactical contrail
    if (trailPts.size >= 2) {
        for (i in 0 until trailPts.size - 1) {
            val alpha = ((i + 1).toFloat() / trailPts.size) * 0.45f
            drawLine(
                color = color.copy(alpha = alpha),
                start = trailPts[i],
                end = trailPts[i + 1],
                strokeWidth = 2.2f,
                cap = StrokeCap.Round,
            )
        }
    }

    val isDangerous = target.aimKind != TargetAimKind.TRANSIT
    val lineAlpha = if (isDangerous) 0.42f else 0.16f
    drawLine(
        color = color.copy(alpha = lineAlpha),
        start = pos,
        end = aimPos,
        strokeWidth = if (isDangerous) 1.7f else 1.1f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
    )

    if (isDangerous) {
        drawCircle(
            color = color.copy(alpha = 0.14f + pulsePhase * 0.08f),
            radius = blastRadiusPx,
            center = aimPos,
        )
        drawCircle(
            color = color.copy(alpha = 0.60f),
            radius = blastRadiusPx,
            center = aimPos,
            style = Stroke(width = 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)),
        )
    }

    val headingDeg = (atan2(target.vy.toDouble(), target.vx.toDouble()) * 180.0 / PI).toFloat()
    rotate(degrees = headingDeg, pivot = pos) {
        when (target.type) {
            TargetType.SHAHED_UAV -> {
                val p = Path().apply {
                    moveTo(pos.x + 11f, pos.y)
                    lineTo(pos.x - 9f, pos.y - 8f)
                    lineTo(pos.x - 4f, pos.y)
                    lineTo(pos.x - 9f, pos.y + 8f)
                    close()
                }
                drawPath(p, color = color)
            }
            TargetType.JET_UAV -> {
                drawLine(
                    color = UzGoldAmber.copy(alpha = 0.75f),
                    start = Offset(pos.x - 20f, pos.y),
                    end = Offset(pos.x - 8f, pos.y),
                    strokeWidth = 3.2f,
                    cap = StrokeCap.Round,
                )
                val p = Path().apply {
                    moveTo(pos.x + 14f, pos.y)
                    lineTo(pos.x - 10f, pos.y - 10f)
                    lineTo(pos.x - 5f, pos.y)
                    lineTo(pos.x - 10f, pos.y + 10f)
                    close()
                }
                drawPath(p, color = color)
            }
            TargetType.MISSILE -> {
                drawLine(
                    color = UzAlertRedBright.copy(alpha = 0.85f),
                    start = Offset(pos.x - 25f, pos.y),
                    end = Offset(pos.x - 9f, pos.y),
                    strokeWidth = 4f,
                    cap = StrokeCap.Round,
                )
                val p = Path().apply {
                    moveTo(pos.x + 16f, pos.y)
                    lineTo(pos.x - 8f, pos.y - 5f)
                    lineTo(pos.x - 12f, pos.y - 9f)
                    lineTo(pos.x - 9f, pos.y)
                    lineTo(pos.x - 12f, pos.y + 9f)
                    lineTo(pos.x - 8f, pos.y + 5f)
                    close()
                }
                drawPath(p, color = color)
            }
        }
    }

    if (target.distanceKm > UkraineRailMap.ALERT_RADIUS_KM) {
        rangePaint.color = color.copy(alpha = 0.85f).toArgb()
        drawContext.canvas.nativeCanvas.drawText(
            "${target.distanceKm.toInt()}км",
            pos.x,
            pos.y + 20f,
            rangePaint,
        )
    }

    if (target.hp < target.maxHp) {
        val ratio = (target.hp / target.maxHp).coerceIn(0f, 1f)
        drawRect(color = UzNightBg, topLeft = Offset(pos.x - 11f, pos.y - 17f), size = Size(22f, 4f))
        drawRect(color = color, topLeft = Offset(pos.x - 11f, pos.y - 17f), size = Size(22f * ratio, 4f))
    }
}

private fun DrawScope.drawImpactEffect(
    impact: ImpactEvent,
    center: Offset,
    baseRadiusPx: Float,
    labelPaint: Paint,
) {
    val t = (impact.ageSec / impact.maxAgeSec).coerceIn(0f, 1f)
    val alpha = (1f - t).coerceIn(0f, 1f)
    val color = if (impact.isTrainHit) UzAlertRed else UzSafeGreen
    val ringR = baseRadiusPx * (0.4f + 0.9f * t)

    drawCircle(color = color.copy(alpha = alpha * 0.28f), radius = ringR, center = center)
    drawCircle(color = color.copy(alpha = alpha), radius = ringR, center = center, style = Stroke(width = 3.2f))

    labelPaint.color = color.copy(alpha = alpha).toArgb()
    drawContext.canvas.nativeCanvas.drawText(
        impact.label,
        center.x,
        center.y - 14f - t * 26f,
        labelPaint,
    )
}
