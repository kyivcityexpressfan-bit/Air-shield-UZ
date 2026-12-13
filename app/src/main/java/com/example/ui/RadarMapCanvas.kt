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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.game.TrainState
import com.example.game.TrainStatus
import com.example.game.UkraineRailMap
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
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val trainLabelPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = UzTextPrimary.toArgb()
            textSize = 25f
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

    val borderColor = if (state.armedUnit != null) UzGoldAmber else UzOutline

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
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val normX = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val normY = (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                        onMapTap(normX, normY)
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

            fun toPx(nx: Float, ny: Float): Offset = Offset(nx * w + shakeOffset.x, ny * h + shakeOffset.y)

            // 1. Deep night radar background gradient
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF0E213B), UzNightBg),
                    center = Offset(w * 0.5f, h * 0.45f),
                    radius = maxOf(w, h) * 0.78f,
                )
            )

            // 2. Tactical coordinate grid
            val gridSteps = 8
            for (i in 1 until gridSteps) {
                val gx = (w / gridSteps) * i
                val gy = (h / gridSteps) * i
                drawLine(
                    color = UzRadarCyan.copy(alpha = 0.07f),
                    start = Offset(gx, 0f),
                    end = Offset(gx, h),
                    strokeWidth = 1f,
                )
                drawLine(
                    color = UzRadarCyan.copy(alpha = 0.07f),
                    start = Offset(0f, gy),
                    end = Offset(w, gy),
                    strokeWidth = 1f,
                )
            }

            // 3. Concentric radar range rings + sweep
            val radarCenter = Offset(w * 0.5f, h * 0.46f)
            val maxR = min(w, h) * 0.47f
            listOf(0.33f, 0.66f, 1f).forEach { frac ->
                drawCircle(
                    color = UzRadarCyan.copy(alpha = 0.13f),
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
                        0.96f to UzRadarCyan.copy(alpha = 0.12f),
                        1.0f to UzRadarCyan.copy(alpha = 0.34f),
                        center = radarCenter,
                    ),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = true,
                    topLeft = Offset(radarCenter.x - maxR * 1.15f, radarCenter.y - maxR * 1.15f),
                    size = Size(maxR * 2.3f, maxR * 2.3f),
                )
            }

            // 4. Stylized Ukraine silhouette
            val borderPath = Path().apply {
                UkraineRailMap.borderOutline.forEachIndexed { idx, pt ->
                    val px = toPx(pt.x, pt.y)
                    if (idx == 0) moveTo(px.x, px.y) else lineTo(px.x, px.y)
                }
                close()
            }
            drawPath(
                path = borderPath,
                color = UzAzurePrimary.copy(alpha = 0.08f),
            )
            drawPath(
                path = borderPath,
                color = UzRadarCyan.copy(alpha = 0.25f),
                style = Stroke(width = 2f),
            )

            // 5. Railway corridors
            UkraineRailMap.corridors.forEach { corridor ->
                val isUnlocked = corridor.unlockLevel <= state.level
                val railPath = Path().apply {
                    corridor.points.forEachIndexed { idx, pt ->
                        val p = toPx(pt.x, pt.y)
                        if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                    }
                }
                if (isUnlocked) {
                    drawPath(
                        path = railPath,
                        color = UzAzurePrimary.copy(alpha = 0.28f),
                        style = Stroke(width = 8f, cap = StrokeCap.Round),
                    )
                    drawPath(
                        path = railPath,
                        color = UzAzureLight.copy(alpha = 0.78f),
                        style = Stroke(
                            width = 2.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                        ),
                    )
                } else {
                    drawPath(
                        path = railPath,
                        color = UzTextSecondary.copy(alpha = 0.16f),
                        style = Stroke(
                            width = 1.8f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 10f), 0f),
                        ),
                    )
                }
            }

            // 6. Stations
            UkraineRailMap.stations.forEach { station ->
                val sp = toPx(station.x, station.y)
                drawCircle(color = UzNightBg, radius = 6.5f, center = sp)
                drawCircle(
                    color = UzGoldAmber,
                    radius = 5.5f,
                    center = sp,
                    style = Stroke(width = 2.2f),
                )
                drawContext.canvas.nativeCanvas.drawText(
                    station.name,
                    sp.x,
                    sp.y + 24f,
                    stationPaint,
                )
            }

            // 7. Deployed Special Equipment Zones
            state.deployedUnits.forEach { unit ->
                drawDeployedUnit(unit, toPx(unit.x, unit.y), unit.radius * min(w, h), pulsePhase)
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

            // 9. Trains on tracks
            state.trains.forEach { train ->
                drawTrainMarker(
                    train = train,
                    center = toPx(train.x, train.y),
                    isSelected = train.id == state.selectedTrainId,
                    pulsePhase = pulsePhase,
                    labelPaint = trainLabelPaint,
                )
            }

            // 10. Aerial targets + threat trajectory lines
            state.targets.forEach { target ->
                drawAerialTarget(
                    target = target,
                    pos = toPx(target.x, target.y),
                    aimPos = toPx(target.targetX, target.targetY),
                    blastRadiusPx = target.type.blastRadius * min(w, h),
                    pulsePhase = pulsePhase,
                )
            }

            // 11. Impacts ("Прильоти" & Saves)
            state.impacts.forEach { impact ->
                drawImpactEffect(
                    impact = impact,
                    center = toPx(impact.x, impact.y),
                    baseRadiusPx = impact.radius * min(w, h),
                    labelPaint = impactLabelPaint,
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

    drawCircle(
        color = color.copy(alpha = 0.10f),
        radius = radiusPx,
        center = center,
    )
    drawCircle(
        color = color.copy(alpha = 0.55f),
        radius = radiusPx,
        center = center,
        style = Stroke(
            width = 2.2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
        ),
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
    val statusColor = when {
        train.status == TrainStatus.DAMAGED -> UzAlertRed
        train.isThreatened -> if (pulsePhase < 0.5f) UzAlertRedBright else UzGoldAmber
        train.status == TrainStatus.STOPPED -> UzRadarCyan
        train.status == TrainStatus.BRAKING -> UzGoldAmber
        else -> UzSafeGreen
    }

    if (train.isThreatened || isSelected) {
        drawCircle(
            color = statusColor.copy(alpha = if (train.isThreatened) 0.25f else 0.16f),
            radius = if (train.isThreatened) 24f + pulsePhase * 8f else 22f,
            center = center,
        )
        drawCircle(
            color = statusColor.copy(alpha = 0.85f),
            radius = 22f,
            center = center,
            style = Stroke(width = if (isSelected) 2.5f else 1.8f),
        )
    }

    // Rotate train body along rail heading
    val deg = (train.angleRad * 180f / PI.toFloat())
    rotate(degrees = deg, pivot = center) {
        if (train.status == TrainStatus.MOVING) {
            // Headlight beam
            val beam = Path().apply {
                moveTo(center.x + 12f, center.y)
                lineTo(center.x + 36f, center.y - 10f)
                lineTo(center.x + 36f, center.y + 10f)
                close()
            }
            drawPath(beam, color = UzGoldAmber.copy(alpha = 0.22f))
        }
        drawRoundRect(
            color = UzNightBg,
            topLeft = Offset(center.x - 16f, center.y - 8f),
            size = Size(32f, 16f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
        )
        drawRoundRect(
            color = statusColor,
            topLeft = Offset(center.x - 15f, center.y - 7f),
            size = Size(30f, 14f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5f, 5f),
            style = Stroke(width = 2.6f),
        )
        // Cab nose dot
        drawCircle(
            color = statusColor,
            radius = 3.5f,
            center = Offset(center.x + 9f, center.y),
        )
    }

    // Train number badge
    labelPaint.color = statusColor.toArgb()
    drawContext.canvas.nativeCanvas.drawText(
        train.number,
        center.x,
        center.y - 24f,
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

    // Vector trajectory line + strike zone reticle
    drawLine(
        color = color.copy(alpha = 0.34f),
        start = pos,
        end = aimPos,
        strokeWidth = 1.6f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
    )
    drawCircle(
        color = color.copy(alpha = 0.12f + pulsePhase * 0.08f),
        radius = blastRadiusPx,
        center = aimPos,
    )
    drawCircle(
        color = color.copy(alpha = 0.6f),
        radius = blastRadiusPx,
        center = aimPos,
        style = Stroke(
            width = 1.6f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
        ),
    )

    val headingDeg = (atan2(target.vy.toDouble(), target.vx.toDouble()) * 180.0 / PI).toFloat()
    rotate(degrees = headingDeg, pivot = pos) {
        when (target.type) {
            TargetType.SHAHED_UAV -> {
                // Classic delta UAV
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
                // Sleek swept-wing jet UAV + exhaust glow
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
                // Cruise/ballistic missile silhouette + shock cone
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

    // Small HP bar if damaged
    if (target.hp < target.maxHp) {
        val ratio = (target.hp / target.maxHp).coerceIn(0f, 1f)
        drawRect(
            color = UzNightBg,
            topLeft = Offset(pos.x - 12f, pos.y - 18f),
            size = Size(24f, 4f),
        )
        drawRect(
            color = color,
            topLeft = Offset(pos.x - 12f, pos.y - 18f),
            size = Size(24f * ratio, 4f),
        )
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

    drawCircle(
        color = color.copy(alpha = alpha * 0.28f),
        radius = ringR,
        center = center,
    )
    drawCircle(
        color = color.copy(alpha = alpha),
        radius = ringR,
        center = center,
        style = Stroke(width = 3.5f),
    )

    labelPaint.color = color.copy(alpha = alpha).toArgb()
    drawContext.canvas.nativeCanvas.drawText(
        impact.label,
        center.x,
        center.y - 16f - t * 28f,
        labelPaint,
    )
}
