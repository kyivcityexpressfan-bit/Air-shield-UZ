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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.example.game.AerialTarget
import com.example.game.DeployedUnit
import com.example.game.GameUiState
import com.example.game.ImpactEvent
import com.example.game.SpecialUnitType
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
import com.example.ui.theme.UzSurface
import com.example.ui.theme.UzSurfaceLow
import com.example.ui.theme.UzTextPrimary
import com.example.ui.theme.UzTextSecondary
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun RadarMapCanvas(
    state: GameUiState,
    onMapTap: (Float, Float) -> Unit,
    onPanCamera: (Float, Float) -> Unit,
    onResetCamera: () -> Unit,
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

    val stationPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = UzTextSecondary.toArgb()
            textSize = 25f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val trainLabelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = UzTextPrimary.toArgb()
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val impactLabelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = UzGoldAmber.toArgb()
            textSize = 28f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    val mapScale = state.difficulty.mapScale
    val borderColor = when {
        state.armedUnit != null -> UzGoldAmber
        state.wavePhase == WavePhase.BREAK -> UzSafeGreen.copy(alpha = 0.7f)
        else -> UzOutline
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
                .pointerInput(mapScale, state.cameraCenterX, state.cameraCenterY) {
                    detectTapGestures { offset ->
                        val normX = ((offset.x / size.width.toFloat()) - 0.5f) / mapScale + state.cameraCenterX
                        val normY = ((offset.y / size.height.toFloat()) - 0.5f) / mapScale + state.cameraCenterY
                        onMapTap(normX.coerceIn(0f, 1f), normY.coerceIn(0f, 1f))
                    }
                }
                .pointerInput(mapScale) {
                    if (mapScale > 1.01f) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val dx = dragAmount.x / (size.width.toFloat() * mapScale)
                            val dy = dragAmount.y / (size.height.toFloat() * mapScale)
                            onPanCamera(dx, dy)
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val shakeOffset = if (state.screenShake > 0.02f) {
                Offset(
                    x = sin(state.screenShake * 45f) * state.screenShake * 11f,
                    y = cos(state.screenShake * 38f) * state.screenShake * 9f,
                )
            } else {
                Offset.Zero
            }

            fun toPx(nx: Float, ny: Float): Offset {
                val sx = ((nx - state.cameraCenterX) * mapScale + 0.5f) * w + shakeOffset.x
                val sy = ((ny - state.cameraCenterY) * mapScale + 0.5f) * h + shakeOffset.y
                return Offset(sx, sy)
            }

            // 1. Deep night radar background
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF0E213B), UzNightBg),
                    center = Offset(w * 0.5f, h * 0.45f),
                    radius = maxOf(w, h) * 0.78f,
                )
            )

            // 2. Tactical coordinate grid (scaled with world)
            val gridSteps = (8 * mapScale).toInt().coerceAtLeast(8)
            for (i in 1 until gridSteps) {
                val n = i.toFloat() / gridSteps
                val vx = toPx(n, 0f).x
                val hy = toPx(0f, n).y
                if (vx in 0f..w) {
                    drawLine(
                        color = UzRadarCyan.copy(alpha = 0.07f),
                        start = Offset(vx, 0f),
                        end = Offset(vx, h),
                        strokeWidth = 1f,
                    )
                }
                if (hy in 0f..h) {
                    drawLine(
                        color = UzRadarCyan.copy(alpha = 0.07f),
                        start = Offset(0f, hy),
                        end = Offset(w, hy),
                        strokeWidth = 1f,
                    )
                }
            }

            // 3. Concentric radar range rings + sweep centered on world
            val radarCenter = toPx(0.5f, 0.46f)
            val maxR = min(w, h) * 0.47f * mapScale
            listOf(0.33f, 0.66f, 1f).forEach { frac ->
                drawCircle(
                    color = UzRadarCyan.copy(alpha = 0.12f),
                    radius = maxR * frac,
                    center = radarCenter,
                    style = Stroke(width = 1.2f),
                )
            }
            rotate(degrees = radarSweepDeg, pivot = radarCenter) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to Color.Transparent,
                        0.82f to Color.Transparent,
                        0.96f to UzRadarCyan.copy(alpha = 0.10f),
                        1.0f to UzRadarCyan.copy(alpha = 0.28f),
                        center = radarCenter,
                    ),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = true,
                    topLeft = Offset(radarCenter.x - maxR * 1.15f, radarCenter.y - maxR * 1.15f),
                    size = Size(maxR * 2.3f, maxR * 2.3f),
                )
            }

            // 4. Ukraine border silhouette
            val borderPath = Path().apply {
                UkraineRailMap.borderOutline.forEachIndexed { idx, pt ->
                    val px = toPx(pt.x, pt.y)
                    if (idx == 0) moveTo(px.x, px.y) else lineTo(px.x, px.y)
                }
                close()
            }
            drawPath(path = borderPath, color = UzAzurePrimary.copy(alpha = 0.08f))
            drawPath(path = borderPath, color = UzRadarCyan.copy(alpha = 0.25f), style = Stroke(width = 2f))

            // 5. Railway corridors filtered/highlighted by difficulty
            UkraineRailMap.corridors.forEach { corridor ->
                val isActive = corridor.minDifficulty.ordinal <= state.difficulty.ordinal
                val railPath = Path().apply {
                    corridor.points.forEachIndexed { idx, pt ->
                        val p = toPx(pt.x, pt.y)
                        if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                    }
                }
                if (isActive) {
                    val isCommuter = corridor.category == TrainCategory.ELEKTRYCHKA
                    drawPath(
                        path = railPath,
                        color = (if (isCommuter) UzRadarCyan else UzAzurePrimary).copy(alpha = 0.22f),
                        style = Stroke(width = if (isCommuter) 6f else 8f, cap = StrokeCap.Round),
                    )
                    drawPath(
                        path = railPath,
                        color = (if (isCommuter) UzRadarCyan else UzAzureLight).copy(alpha = 0.72f),
                        style = Stroke(
                            width = if (isCommuter) 2f else 2.6f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                        ),
                    )
                }
            }

            // 6. Stations visible for current difficulty
            UkraineRailMap.stations
                .filter { it.minDifficulty.ordinal <= state.difficulty.ordinal }
                .forEach { station ->
                    val sp = toPx(station.x, station.y)
                    if (sp.x in -40f..(w + 40f) && sp.y in -40f..(h + 40f)) {
                        drawCircle(color = UzNightBg, radius = 6f, center = sp)
                        drawCircle(
                            color = UzGoldAmber,
                            radius = 5f,
                            center = sp,
                            style = Stroke(width = 2f),
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            station.name,
                            sp.x,
                            sp.y + 23f,
                            stationPaint,
                        )
                    }
                }

            // 7. Deployed Special Units
            state.deployedUnits.forEach { unit ->
                drawDeployedUnit(
                    unit = unit,
                    center = toPx(unit.x, unit.y),
                    radiusPx = unit.radius * min(w, h) * mapScale,
                    pulsePhase = pulsePhase,
                )
            }

            // 8. Interceptor tracer beams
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

            // 9. Trains (Express & Elektrycky)
            state.trains.forEach { train ->
                val center = toPx(train.x, train.y)
                drawTrainMarker(
                    train = train,
                    center = center,
                    isSelected = train.id == state.selectedTrainId,
                    pulsePhase = pulsePhase,
                    labelPaint = trainLabelPaint,
                )
            }

            // 10. Aerial targets + trajectory lines
            state.targets.forEach { target ->
                drawAerialTarget(
                    target = target,
                    pos = toPx(target.x, target.y),
                    aimPos = toPx(target.targetX, target.targetY),
                    blastRadiusPx = target.type.blastRadius * min(w, h) * mapScale,
                    pulsePhase = pulsePhase,
                )
            }

            // 11. Impacts
            state.impacts.forEach { impact ->
                drawImpactEffect(
                    impact = impact,
                    center = toPx(impact.x, impact.y),
                    baseRadiusPx = impact.radius * min(w, h) * mapScale,
                    labelPaint = impactLabelPaint,
                )
            }
        }

        // Map hint / Center button on Medium & Hard
        if (mapScale > 1.01f) {
            SmallFloatingActionButton(
                onClick = onResetCamera,
                containerColor = UzSurface.copy(alpha = 0.9f),
                contentColor = UzRadarCyan,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CenterFocusStrong,
                    contentDescription = "Центрувати мапу",
                )
            }
        }

        if (state.armedUnit != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(UzNightBg.copy(alpha = 0.88f))
                    .border(1.dp, UzGoldAmber, RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "НАТИСНІТЬ НА МАПІ: ${state.armedUnit.shortName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = UzGoldAmber,
                )
            }
        } else if (mapScale > 1.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(UzNightBg.copy(alpha = 0.78f))
                    .border(1.dp, UzOutline, RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "Тягніть мапу • Масштаб ${state.difficulty.mapScale}x",
                    style = MaterialTheme.typography.labelSmall,
                    color = UzTextSecondary,
                )
            }
        }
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
    drawCircle(color = color, radius = 9f, center = center)
    drawCircle(color = UzNightBg, radius = 4f, center = center)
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
        train.status == TrainStatus.STOPPED -> UzRadarCyan
        train.status == TrainStatus.BRAKING -> UzGoldAmber
        isElektrycka -> UzRadarCyan
        else -> UzSafeGreen
    }

    if (train.isThreatened || isSelected) {
        drawCircle(
            color = statusColor.copy(alpha = if (train.isThreatened) 0.26f else 0.16f),
            radius = if (train.isThreatened) 24f + pulsePhase * 8f else 21f,
            center = center,
        )
        drawCircle(
            color = statusColor.copy(alpha = 0.85f),
            radius = 21f,
            center = center,
            style = Stroke(width = if (isSelected) 2.5f else 1.8f),
        )
    }

    val deg = (train.angleRad * 180f / PI.toFloat())
    val bodyW = if (isElektrycka) 24f else 32f
    val bodyH = if (isElektrycka) 13f else 15f

    rotate(degrees = deg, pivot = center) {
        if (train.status == TrainStatus.MOVING) {
            val beam = Path().apply {
                moveTo(center.x + bodyW * 0.4f, center.y)
                lineTo(center.x + bodyW * 1.15f, center.y - 9f)
                lineTo(center.x + bodyW * 1.15f, center.y + 9f)
                close()
            }
            drawPath(beam, color = UzGoldAmber.copy(alpha = 0.22f))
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
            style = Stroke(width = 2.4f),
        )
        if (isElektrycka) {
            // Commuter dual-stripe accent for Elektrycka
            drawLine(
                color = UzGoldAmber,
                start = Offset(center.x - 4f, center.y - bodyH / 2f + 2f),
                end = Offset(center.x - 4f, center.y + bodyH / 2f - 2f),
                strokeWidth = 2f,
            )
        }
        drawCircle(color = statusColor, radius = 3.2f, center = Offset(center.x + bodyW * 0.28f, center.y))
    }

    labelPaint.color = statusColor.toArgb()
    drawContext.canvas.nativeCanvas.drawText(
        if (isElektrycka) "${train.number} ЕЛ" else train.number,
        center.x,
        center.y - 22f,
        labelPaint,
    )
}

private fun DrawScope.drawAerialTarget(
    target: AerialTarget,
    pos: Offset,
    aimPos: Offset,
    blastRadiusPx: Float,
    pulsePhase: Float,
) {
    val color = when (target.type) {
        TargetType.SHAHED_UAV -> UzDroneOrange
        TargetType.JET_UAV -> UzJetMagenta
        TargetType.MISSILE -> UzAlertRed
    }

    // Trajectory: strong danger vector if aimed near a train; subtle dim path if transit
    val lineAlpha = if (target.isAimedAtTrain) 0.44f else 0.16f
    drawLine(
        color = color.copy(alpha = lineAlpha),
        start = pos,
        end = aimPos,
        strokeWidth = if (target.isAimedAtTrain) 1.8f else 1.1f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
    )

    if (target.isAimedAtTrain) {
        drawCircle(
            color = color.copy(alpha = 0.14f + pulsePhase * 0.08f),
            radius = blastRadiusPx,
            center = aimPos,
        )
        drawCircle(
            color = color.copy(alpha = 0.65f),
            radius = blastRadiusPx,
            center = aimPos,
            style = Stroke(width = 1.6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)),
        )
    } else {
        drawCircle(
            color = color.copy(alpha = 0.22f),
            radius = blastRadiusPx * 0.45f,
            center = aimPos,
            style = Stroke(width = 1f),
        )
    }

    val headingDeg = (atan2(target.vy.toDouble(), target.vx.toDouble()) * 180.0 / PI).toFloat()
    rotate(degrees = headingDeg, pivot = pos) {
        when (target.type) {
            TargetType.SHAHED_UAV -> {
                val p = Path().apply {
                    moveTo(pos.x + 12f, pos.y)
                    lineTo(pos.x - 10f, pos.y - 9f)
                    lineTo(pos.x - 5f, pos.y)
                    lineTo(pos.x - 10f, pos.y + 9f)
                    close()
                }
                drawPath(p, color = color)
            }
            TargetType.JET_UAV -> {
                drawLine(
                    color = UzGoldAmber.copy(alpha = 0.75f),
                    start = Offset(pos.x - 22f, pos.y),
                    end = Offset(pos.x - 9f, pos.y),
                    strokeWidth = 3.5f,
                    cap = StrokeCap.Round,
                )
                val p = Path().apply {
                    moveTo(pos.x + 15f, pos.y)
                    lineTo(pos.x - 11f, pos.y - 11f)
                    lineTo(pos.x - 6f, pos.y)
                    lineTo(pos.x - 11f, pos.y + 11f)
                    close()
                }
                drawPath(p, color = color)
            }
            TargetType.MISSILE -> {
                drawLine(
                    color = UzAlertRedBright.copy(alpha = 0.85f),
                    start = Offset(pos.x - 28f, pos.y),
                    end = Offset(pos.x - 10f, pos.y),
                    strokeWidth = 4.2f,
                    cap = StrokeCap.Round,
                )
                val p = Path().apply {
                    moveTo(pos.x + 17f, pos.y)
                    lineTo(pos.x - 9f, pos.y - 6f)
                    lineTo(pos.x - 13f, pos.y - 10f)
                    lineTo(pos.x - 10f, pos.y)
                    lineTo(pos.x - 13f, pos.y + 10f)
                    lineTo(pos.x - 9f, pos.y + 6f)
                    close()
                }
                drawPath(p, color = color)
            }
        }
    }

    if (target.hp < target.maxHp) {
        val ratio = (target.hp / target.maxHp).coerceIn(0f, 1f)
        drawRect(color = UzNightBg, topLeft = Offset(pos.x - 12f, pos.y - 18f), size = Size(24f, 4f))
        drawRect(color = color, topLeft = Offset(pos.x - 12f, pos.y - 18f), size = Size(24f * ratio, 4f))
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
    drawCircle(color = color.copy(alpha = alpha), radius = ringR, center = center, style = Stroke(width = 3.5f))

    labelPaint.color = color.copy(alpha = alpha).toArgb()
    drawContext.canvas.nativeCanvas.drawText(
        impact.label,
        center.x,
        center.y - 16f - t * 28f,
        labelPaint,
    )
}
