package com.example.game

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MonitoringRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

class GameEngineViewModel(
    private val repository: MonitoringRepository,
    private val currentUserId: String,
    private val defaultCallsign: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    private var loopJob: Job? = null
    private var nextEntityId = 1L
    private var spawnTimerSec = 1.6f
    private var levelTimerSec = 0f
    private var elapsedAccumulatorSec = 0f
    private var scoreAccumulator = 0f
    private var alertBannerTimerSec = 0f
    private var levelBannerTimerSec = 0f

    init {
        startNewShift()
    }

    fun startNewShift() {
        loopJob?.cancel()
        nextEntityId = 1L
        spawnTimerSec = 1.4f
        levelTimerSec = 0f
        elapsedAccumulatorSec = 0f
        scoreAccumulator = 0f
        alertBannerTimerSec = 0f
        levelBannerTimerSec = 2.4f

        val initialTrains = createTrainsForLevel(1, emptyList())
        _uiState.value = GameUiState(
            level = 1,
            levelProgress = 0f,
            score = 0,
            networkIntegrity = 100,
            trains = initialTrains,
            selectedTrainId = initialTrains.firstOrNull()?.id,
            levelBanner = "ЗМІНА 1 • ЧЕРГОВИЙ ПОСТА",
        )
        startLoop()
    }

    private fun startLoop() {
        loopJob?.cancel()
        loopJob = viewModelScope.launch {
            var lastTimeMs = System.currentTimeMillis()
            while (isActive) {
                delay(16L)
                val nowMs = System.currentTimeMillis()
                val rawDt = ((nowMs - lastTimeMs).coerceIn(1L, 60L)) / 1000f
                lastTimeMs = nowMs

                val current = _uiState.value
                if (!current.isPaused && !current.isGameOver) {
                    stepSimulation(rawDt)
                }
            }
        }
    }

    fun togglePause() {
        _uiState.update { state ->
            if (state.isGameOver) state else state.copy(isPaused = !state.isPaused)
        }
    }

    fun selectTrain(trainId: String) {
        _uiState.update { it.copy(selectedTrainId = trainId) }
    }

    fun toggleTrainStop(trainId: String) {
        _uiState.update { state ->
            val updated = state.trains.map { train ->
                if (train.id != trainId || train.status == TrainStatus.DAMAGED) {
                    train
                } else {
                    val stop = !train.commandedStop
                    train.copy(
                        commandedStop = stop,
                        status = if (stop) {
                            if (train.speedFraction <= 0.02f) TrainStatus.STOPPED else TrainStatus.BRAKING
                        } else {
                            TrainStatus.MOVING
                        },
                    )
                }
            }
            state.copy(trains = updated, selectedTrainId = trainId)
        }
    }

    fun emergencyStopAllThreatened() {
        _uiState.update { state ->
            val updated = state.trains.map { train ->
                if (train.isThreatened && train.status != TrainStatus.DAMAGED) {
                    train.copy(
                        commandedStop = true,
                        status = if (train.speedFraction <= 0.02f) TrainStatus.STOPPED else TrainStatus.BRAKING,
                    )
                } else {
                    train
                }
            }
            state.copy(trains = updated)
        }
    }

    fun armSpecialUnit(unit: SpecialUnitType) {
        _uiState.update { state ->
            val cd = state.unitCooldowns[unit] ?: 0f
            if (cd > 0f) return@update state
            val nextArmed = if (state.armedUnit == unit) null else unit
            state.copy(armedUnit = nextArmed)
        }
    }

    fun deploySpecialUnitAt(mapX: Float, mapY: Float) {
        val state = _uiState.value
        val armed = state.armedUnit ?: return
        val cd = state.unitCooldowns[armed] ?: 0f
        if (cd > 0f || state.isPaused || state.isGameOver) return

        val clampedX = mapX.coerceIn(0.06f, 0.94f)
        val clampedY = mapY.coerceIn(0.06f, 0.94f)

        val unitEntity = DeployedUnit(
            id = nextEntityId++,
            type = armed,
            x = clampedX,
            y = clampedY,
            remainingSec = armed.durationSec,
            maxSec = armed.durationSec,
            radius = armed.radius,
        )

        var updatedTrains = state.trains
        var updatedIntegrity = state.networkIntegrity
        var banner = "Розгорнуто: ${armed.shortName}"
        val extraImpacts = mutableListOf<ImpactEvent>()

        if (armed == SpecialUnitType.REPAIR_CREW) {
            var repairedCount = 0
            updatedTrains = state.trains.map { train ->
                val dist = hypot(train.x - clampedX, train.y - clampedY)
                if (dist <= armed.radius + 0.06f) {
                    if (train.status == TrainStatus.DAMAGED) {
                        repairedCount++
                        train.copy(
                            status = TrainStatus.STOPPED,
                            commandedStop = true,
                            damagedTimerSec = 0f,
                            speedFraction = 0f,
                        )
                    } else if (train.isThreatened) {
                        train.copy(
                            commandedStop = true,
                            status = if (train.speedFraction <= 0.02f) TrainStatus.STOPPED else TrainStatus.BRAKING,
                        )
                    } else {
                        train
                    }
                } else {
                    train
                }
            }
            updatedIntegrity = (state.networkIntegrity + 14).coerceAtMost(100)
            banner = if (repairedCount > 0) {
                "Ремпотяг відновив колію та поїзд! +14% мережі"
            } else {
                "Ремпотяг: +14% міцності та прикриття сектора"
            }
            extraImpacts.add(
                ImpactEvent(
                    id = nextEntityId++,
                    x = clampedX,
                    y = clampedY,
                    radius = armed.radius,
                    isTrainHit = false,
                    label = "+14% МЕРЕЖА",
                )
            )
        }

        val nextCooldowns = state.unitCooldowns.toMutableMap().apply {
            this[armed] = armed.cooldownSec
        }

        alertBannerTimerSec = 2.4f
        _uiState.value = state.copy(
            trains = updatedTrains,
            networkIntegrity = updatedIntegrity,
            deployedUnits = state.deployedUnits + unitEntity,
            impacts = state.impacts + extraImpacts,
            unitCooldowns = nextCooldowns,
            armedUnit = null,
            alertBanner = banner,
        )
    }

    fun onRadarTap(mapX: Float, mapY: Float) {
        val state = _uiState.value
        if (state.isPaused || state.isGameOver) return

        // If a special vehicle is armed, deploy it at tapped position
        if (state.armedUnit != null) {
            deploySpecialUnitAt(mapX, mapY)
            return
        }

        // Otherwise check if tap is near a train -> toggle stop/go!
        val nearestTrain = state.trains.minByOrNull { hypot(it.x - mapX, it.y - mapY) }
        if (nearestTrain != null && hypot(nearestTrain.x - mapX, nearestTrain.y - mapY) <= 0.095f) {
            toggleTrainStop(nearestTrain.id)
        }
    }

    private fun stepSimulation(dt: Float) {
        val state = _uiState.value
        val level = state.level

        elapsedAccumulatorSec += dt
        levelTimerSec += dt

        // Level progression every 24 seconds
        val levelDuration = 24f
        var newLevel = level
        var newLevelBanner = state.levelBanner
        var trains = state.trains
        var bonusScore = 0
        var integrity = state.networkIntegrity

        if (levelTimerSec >= levelDuration) {
            levelTimerSec -= levelDuration
            newLevel = level + 1
            bonusScore += newLevel * 100
            integrity = (integrity + 6).coerceAtMost(100)
            trains = createTrainsForLevel(newLevel, trains)
            newLevelBanner = "РІВЕНЬ $newLevel • ШВИДКІСТЬ +${(newLevel - 1) * 15}%"
            levelBannerTimerSec = 2.8f
        }

        if (levelBannerTimerSec > 0f) {
            levelBannerTimerSec = (levelBannerTimerSec - dt).coerceAtLeast(0f)
            if (levelBannerTimerSec == 0f) newLevelBanner = null
        }

        var alertBanner = state.alertBanner
        if (alertBannerTimerSec > 0f) {
            alertBannerTimerSec = (alertBannerTimerSec - dt).coerceAtLeast(0f)
            if (alertBannerTimerSec == 0f) alertBanner = null
        }

        // Cooldowns
        val nextCooldowns = state.unitCooldowns.mapValues { (_, v) ->
            (v - dt).coerceAtLeast(0f)
        }

        // Update trains movement & braking
        val levelSpeedScale = 1f + (newLevel - 1) * 0.08f
        val brakeRate = (1.7f - (newLevel - 1) * 0.07f).coerceAtLeast(0.95f)
        val accelRate = 0.85f

        var movingTrainCount = 0
        trains = trains.map { train ->
            val corridor = UkraineRailMap.corridors.first { it.id == train.corridorId }
            var nextStatus = train.status
            var nextDamagedTimer = train.damagedTimerSec
            var nextSpeedFraction = train.speedFraction
            var nextCommandedStop = train.commandedStop

            if (nextStatus == TrainStatus.DAMAGED) {
                nextDamagedTimer = (nextDamagedTimer - dt).coerceAtLeast(0f)
                nextSpeedFraction = 0f
                if (nextDamagedTimer <= 0f) {
                    nextStatus = TrainStatus.STOPPED
                    nextCommandedStop = true
                }
            } else if (nextCommandedStop) {
                nextSpeedFraction = (nextSpeedFraction - brakeRate * dt).coerceAtLeast(0f)
                nextStatus = if (nextSpeedFraction <= 0.015f) TrainStatus.STOPPED else TrainStatus.BRAKING
            } else {
                nextSpeedFraction = (nextSpeedFraction + accelRate * dt).coerceAtMost(1f)
                nextStatus = TrainStatus.MOVING
                movingTrainCount++
            }

            var nextProgress = train.progress + train.direction * train.maxCruiseSpeed * levelSpeedScale * nextSpeedFraction * dt
            var nextDir = train.direction
            if (nextProgress >= 1f) {
                nextProgress = 1f - (nextProgress - 1f)
                nextDir = -1
            } else if (nextProgress <= 0f) {
                nextProgress = -nextProgress
                nextDir = 1
            }

            val pos = corridor.positionAt(nextProgress)
            val angle = corridor.headingAngleRadAt(nextProgress, nextDir)

            train.copy(
                progress = nextProgress,
                direction = nextDir,
                speedFraction = nextSpeedFraction,
                commandedStop = nextCommandedStop,
                status = nextStatus,
                damagedTimerSec = nextDamagedTimer,
                x = pos.x,
                y = pos.y,
                angleRad = angle,
            )
        }

        // Passive score for keeping passenger trains moving safely
        scoreAccumulator += movingTrainCount * 3.5f * dt
        val passivePts = scoreAccumulator.toInt()
        if (passivePts > 0) {
            scoreAccumulator -= passivePts
        }

        // Spawn aerial targets
        spawnTimerSec -= dt
        val spawnedTargets = mutableListOf<AerialTarget>()
        if (spawnTimerSec <= 0f && trains.isNotEmpty()) {
            spawnedTargets.add(spawnAerialTarget(newLevel, trains))
            val baseInterval = (3.4f - (newLevel - 1) * 0.28f).coerceAtLeast(1.15f)
            spawnTimerSec = baseInterval * Random.nextFloat().let { 0.8f + it * 0.45f }
        }

        // Update deployed special units
        val activeUnits = state.deployedUnits.mapNotNull { unit ->
            val rem = unit.remainingSec - dt
            if (rem <= 0f) null else unit.copy(remainingSec = rem)
        }

        val newImpacts = mutableListOf<ImpactEvent>()
        val newBeams = mutableListOf<InterceptorBeam>()
        var savedDelta = 0
        var neutralizedDelta = 0
        var hitsDelta = 0
        var actionScore = 0
        var shake = (state.screenShake - dt * 2.5f).coerceAtLeast(0f)

        // Update targets & check special unit interactions & arrivals
        val remainingTargets = mutableListOf<AerialTarget>()
        for (rawTarget in (state.targets + spawnedTargets)) {
            var target = rawTarget

            // Homing UAVs update aim slightly toward their assigned train if still moving
            if (target.isHomingOnTrain && target.targetTrainId != null) {
                val tracked = trains.firstOrNull { it.id == target.targetTrainId }
                if (tracked != null) {
                    val dx = tracked.x - target.x
                    val dy = tracked.y - target.y
                    val d = hypot(dx, dy).coerceAtLeast(0.001f)
                    val speed = hypot(target.vx, target.vy)
                    target = target.copy(
                        targetX = tracked.x,
                        targetY = tracked.y,
                        vx = (dx / d) * speed,
                        vy = (dy / d) * speed,
                    )
                }
            }

            // Apply Special Units defense in radius
            var slowFactor = 1f
            var hpDrain = 0f
            for (unit in activeUnits) {
                val dist = hypot(unit.x - target.x, unit.y - target.y)
                if (dist <= unit.radius) {
                    when (unit.type) {
                        SpecialUnitType.EW_RAILCAR -> {
                            when (target.type) {
                                TargetType.SHAHED_UAV -> {
                                    hpDrain += 0.95f * dt
                                    slowFactor = minOf(slowFactor, 0.45f)
                                }
                                TargetType.JET_UAV -> {
                                    hpDrain += 0.35f * dt
                                    slowFactor = minOf(slowFactor, 0.65f)
                                }
                                TargetType.MISSILE -> Unit
                            }
                        }
                        SpecialUnitType.MOBILE_AA -> {
                            when (target.type) {
                                TargetType.SHAHED_UAV -> hpDrain += 1.7f * dt
                                TargetType.JET_UAV -> hpDrain += 1.35f * dt
                                TargetType.MISSILE -> hpDrain += 0.25f * dt
                            }
                            if (Random.nextFloat() < 0.24f) {
                                newBeams.add(
                                    InterceptorBeam(
                                        id = nextEntityId++,
                                        fromX = unit.x,
                                        fromY = unit.y,
                                        toX = target.x,
                                        toY = target.y,
                                        isMissileDefense = false,
                                    )
                                )
                            }
                        }
                        SpecialUnitType.ARMORED_AA -> {
                            when (target.type) {
                                TargetType.SHAHED_UAV -> hpDrain += 2.2f * dt
                                TargetType.JET_UAV -> hpDrain += 1.9f * dt
                                TargetType.MISSILE -> hpDrain += 1.45f * dt
                            }
                            if (Random.nextFloat() < 0.32f) {
                                newBeams.add(
                                    InterceptorBeam(
                                        id = nextEntityId++,
                                        fromX = unit.x,
                                        fromY = unit.y,
                                        toX = target.x,
                                        toY = target.y,
                                        isMissileDefense = target.type == TargetType.MISSILE,
                                    )
                                )
                            }
                        }
                        SpecialUnitType.REPAIR_CREW -> Unit
                    }
                }
            }

            val updatedHp = target.hp - hpDrain
            if (updatedHp <= 0f) {
                neutralizedDelta++
                actionScore += target.type.rewardIntercept
                newImpacts.add(
                    ImpactEvent(
                        id = nextEntityId++,
                        x = target.x,
                        y = target.y,
                        radius = target.type.blastRadius * 0.7f,
                        isTrainHit = false,
                        label = "ЗБИТО! +${target.type.rewardIntercept}",
                    )
                )
                continue
            }

            val stepX = target.x + target.vx * slowFactor * dt
            val stepY = target.y + target.vy * slowFactor * dt
            val distBefore = hypot(target.targetX - target.x, target.targetY - target.y)
            val distAfter = hypot(target.targetX - stepX, target.targetY - stepY)
            val stepMove = hypot(stepX - target.x, stepY - target.y)

            val arrived = distAfter <= stepMove + 0.012f || distAfter > distBefore + 0.005f
            if (arrived) {
                // Check if any train is inside the blast radius!
                val hitTrainIds = trains
                    .filter { hypot(it.x - target.targetX, it.y - target.targetY) <= target.type.blastRadius }
                    .map { it.id }
                    .toSet()

                if (hitTrainIds.isNotEmpty()) {
                    hitsDelta++
                    integrity = (integrity - target.type.damage).coerceAtLeast(0)
                    shake = 1.0f
                    trains = trains.map { t ->
                        if (t.id in hitTrainIds) {
                            t.copy(
                                status = TrainStatus.DAMAGED,
                                commandedStop = true,
                                speedFraction = 0f,
                                damagedTimerSec = 7.0f,
                            )
                        } else {
                            t
                        }
                    }
                    val firstHitNum = trains.firstOrNull { it.id in hitTrainIds }?.number ?: ""
                    alertBanner = "ПРИЛІТ! $firstHitNum зазнав ураження (-${target.type.damage}%)"
                    alertBannerTimerSec = 3.2f
                    newImpacts.add(
                        ImpactEvent(
                            id = nextEntityId++,
                            x = target.targetX,
                            y = target.targetY,
                            radius = target.type.blastRadius * 1.25f,
                            isTrainHit = true,
                            label = "ПРИЛІТ! -${target.type.damage}%",
                        )
                    )
                } else {
                    // Check if the targeted train was stopped in time!
                    val aimedTrain = trains.firstOrNull { it.id == target.targetTrainId }
                    val wasSavedByStop = aimedTrain != null &&
                        (aimedTrain.commandedStop || aimedTrain.status == TrainStatus.STOPPED || aimedTrain.status == TrainStatus.BRAKING)
                    if (wasSavedByStop) {
                        savedDelta++
                        actionScore += target.type.rewardSave
                        newImpacts.add(
                            ImpactEvent(
                                id = nextEntityId++,
                                x = target.targetX,
                                y = target.targetY,
                                radius = target.type.blastRadius,
                                isTrainHit = false,
                                label = "ВРЯТОВАНО! +${target.type.rewardSave}",
                            )
                        )
                    } else {
                        actionScore += 40
                        newImpacts.add(
                            ImpactEvent(
                                id = nextEntityId++,
                                x = target.targetX,
                                y = target.targetY,
                                radius = target.type.blastRadius,
                                isTrainHit = false,
                                label = "МИМО +40",
                            )
                        )
                    }
                }
            } else {
                remainingTargets.add(
                    target.copy(
                        x = stepX,
                        y = stepY,
                        hp = updatedHp,
                        jammedSlowFactor = slowFactor,
                    )
                )
            }
        }

        // Mark threatened trains & earliest ETA
        trains = trains.map { train ->
            val threatening = remainingTargets.filter { t ->
                val distToImpact = hypot(train.x - t.targetX, train.y - t.targetY)
                val distTrainCurrent = hypot(train.x - t.x, train.y - t.y)
                t.targetTrainId == train.id || distToImpact <= t.type.blastRadius * 1.65f || distTrainCurrent <= 0.14f
            }
            val minEta = threatening.minOfOrNull { t ->
                val speed = hypot(t.vx, t.vy).coerceAtLeast(0.01f)
                t.distanceToTarget() / speed
            }
            train.copy(
                isThreatened = threatening.isNotEmpty(),
                threatEtaSec = minEta,
            )
        }

        // Age existing impacts & beams
        val agedImpacts = (state.impacts + newImpacts).mapNotNull { imp ->
            val nextAge = imp.ageSec + dt
            if (nextAge >= imp.maxAgeSec) null else imp.copy(ageSec = nextAge)
        }
        val agedBeams = (state.beams + newBeams).mapNotNull { beam ->
            val nextAge = beam.ageSec + dt
            if (nextAge >= beam.maxAgeSec) null else beam.copy(ageSec = nextAge)
        }

        val totalScore = state.score + passivePts + bonusScore + actionScore
        val totalSaved = state.trainsSaved + savedDelta
        val totalNeutralized = state.threatsNeutralized + neutralizedDelta
        val totalHits = state.hitsTaken + hitsDelta
        val totalElapsedSec = elapsedAccumulatorSec.toInt()
        val gameOver = integrity <= 0

        _uiState.value = state.copy(
            level = newLevel,
            levelProgress = (levelTimerSec / levelDuration).coerceIn(0f, 1f),
            score = totalScore,
            networkIntegrity = integrity,
            trainsSaved = totalSaved,
            threatsNeutralized = totalNeutralized,
            hitsTaken = totalHits,
            elapsedSeconds = totalElapsedSec,
            isGameOver = gameOver,
            trains = trains,
            targets = remainingTargets,
            deployedUnits = activeUnits,
            impacts = agedImpacts,
            beams = agedBeams,
            unitCooldowns = nextCooldowns,
            alertBanner = alertBanner,
            levelBanner = newLevelBanner,
            screenShake = shake,
        )

        if (gameOver && !state.isGameOver) {
            persistShiftResult(
                score = totalScore,
                levelReached = newLevel,
                trainsSaved = totalSaved,
                threatsNeutralized = totalNeutralized,
                hitsTaken = totalHits,
                durationSeconds = totalElapsedSec,
            )
        }
    }

    private fun persistShiftResult(
        score: Int,
        levelReached: Int,
        trainsSaved: Int,
        threatsNeutralized: Int,
        hitsTaken: Int,
        durationSeconds: Int,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingResult = true, saveError = null) }
            val result = repository.submitShiftResult(
                callsign = defaultCallsign,
                score = score,
                levelReached = levelReached,
                trainsSaved = trainsSaved,
                threatsNeutralized = threatsNeutralized,
                hitsTaken = hitsTaken,
                durationSeconds = durationSeconds,
            )
            result.fold(
                onSuccess = {
                    _uiState.update { it.copy(isSavingResult = false, resultSaved = true) }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSavingResult = false,
                            saveError = error.localizedMessage ?: "Не вдалося зберегти рекорд у таблицю лідерів",
                        )
                    }
                },
            )
        }
    }

    private fun spawnAerialTarget(level: Int, trains: List<TrainState>): AerialTarget {
        val targetType = chooseTargetType(level)
        val chosenTrain = trains.random()
        val corridor = UkraineRailMap.corridors.first { it.id == chosenTrain.corridorId }

        // Spawn from an outer border edge (usually North, East, or South-East)
        val edgeRoll = Random.nextFloat()
        val spawnPos = when {
            edgeRoll < 0.45f -> Offset(Random.nextFloat().coerceIn(0.15f, 0.92f), -0.04f) // North
            edgeRoll < 0.80f -> Offset(1.04f, Random.nextFloat().coerceIn(0.10f, 0.85f)) // East
            else -> Offset(Random.nextFloat().coerceIn(0.35f, 0.95f), 1.04f) // South
        }

        // Most threats aim ahead along the train's trajectory so stopping saves the train!
        val isHoming = targetType != TargetType.MISSILE && Random.nextFloat() < 0.30f
        val levelSpeedScale = 1f + (level - 1) * 0.14f
        val speed = targetType.baseSpeed * levelSpeedScale

        val aimPoint: Offset = if (isHoming || chosenTrain.status == TrainStatus.STOPPED || chosenTrain.status == TrainStatus.DAMAGED) {
            Offset(chosenTrain.x, chosenTrain.y)
        } else {
            // Predict train forward position ~1.7..2.4 seconds ahead along corridor
            val leadProgress = (chosenTrain.progress + chosenTrain.direction * chosenTrain.maxCruiseSpeed * (1.8f + Random.nextFloat() * 0.7f))
                .coerceIn(0.05f, 0.95f)
            corridor.positionAt(leadProgress)
        }

        val dx = aimPoint.x - spawnPos.x
        val dy = aimPoint.y - spawnPos.y
        val dist = hypot(dx, dy).coerceAtLeast(0.05f)
        val vx = (dx / dist) * speed
        val vy = (dy / dist) * speed

        // Give slightly curved or angled look via heading
        return AerialTarget(
            id = nextEntityId++,
            type = targetType,
            x = spawnPos.x,
            y = spawnPos.y,
            vx = vx,
            vy = vy,
            targetX = aimPoint.x,
            targetY = aimPoint.y,
            targetTrainId = chosenTrain.id,
            isHomingOnTrain = isHoming,
            hp = targetType.maxHp,
            maxHp = targetType.maxHp,
        )
    }

    private fun chooseTargetType(level: Int): TargetType {
        val r = Random.nextFloat()
        return when {
            level == 1 -> if (r < 0.82f) TargetType.SHAHED_UAV else TargetType.JET_UAV
            level == 2 -> when {
                r < 0.58f -> TargetType.SHAHED_UAV
                r < 0.90f -> TargetType.JET_UAV
                else -> TargetType.MISSILE
            }
            level == 3 -> when {
                r < 0.42f -> TargetType.SHAHED_UAV
                r < 0.78f -> TargetType.JET_UAV
                else -> TargetType.MISSILE
            }
            else -> when {
                r < 0.32f -> TargetType.SHAHED_UAV
                r < 0.68f -> TargetType.JET_UAV
                else -> TargetType.MISSILE
            }
        }
    }

    private fun createTrainsForLevel(level: Int, existing: List<TrainState>): List<TrainState> {
        val activeCorridors = UkraineRailMap.corridors.filter { it.unlockLevel <= level }
        val existingById = existing.associateBy { it.corridorId }
        return activeCorridors.mapIndexed { idx, corridor ->
            existingById[corridor.id] ?: run {
                val initialProgress = ((idx * 0.27f) + 0.18f) % 0.8f + 0.1f
                val dir = if (idx % 2 == 0) 1 else -1
                val pos = corridor.positionAt(initialProgress)
                val angle = corridor.headingAngleRadAt(initialProgress, dir)
                TrainState(
                    id = "train_${corridor.id}",
                    number = corridor.trainNumber,
                    routeName = corridor.routeName,
                    corridorId = corridor.id,
                    progress = initialProgress,
                    direction = dir,
                    speedFraction = 1f,
                    maxCruiseSpeed = 0.068f + idx * 0.004f,
                    commandedStop = false,
                    status = TrainStatus.MOVING,
                    x = pos.x,
                    y = pos.y,
                    angleRad = angle,
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        loopJob?.cancel()
    }
}
