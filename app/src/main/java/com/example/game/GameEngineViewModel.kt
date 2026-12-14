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
    private var spawnTimerSec = 1.8f
    private var elapsedAccumulatorSec = 0f
    private var scoreAccumulator = 0f
    private var alertBannerTimerSec = 0f
    private var waveBannerTimerSec = 0f

    fun openDifficultyPicker() {
        loopJob?.cancel()
        _uiState.update { it.copy(showDifficultyPicker = true, isPaused = false, isGameOver = false) }
    }

    fun startNewShift(difficulty: DifficultyLevel = _uiState.value.difficulty) {
        loopJob?.cancel()
        nextEntityId = 1L
        spawnTimerSec = 1.6f
        elapsedAccumulatorSec = 0f
        scoreAccumulator = 0f
        alertBannerTimerSec = 0f
        waveBannerTimerSec = 3.2f

        val initialTrains = createTrainsForDifficulty(difficulty)
        val wave1Spawns = waveSpawnCount(wave = 1, difficulty = difficulty)

        _uiState.value = GameUiState(
            difficulty = difficulty,
            showDifficultyPicker = false,
            wave = 1,
            wavePhase = WavePhase.ALERT,
            phaseRemainingSec = 0f,
            remainingWaveSpawns = wave1Spawns,
            score = 0,
            networkIntegrity = 100,
            trains = initialTrains,
            selectedTrainId = initialTrains.firstOrNull()?.id,
            waveBanner = "ПОВІТРЯНА ТРИВОГА • ХВИЛЯ 1 (БПЛА)",
            cameraCenterX = 0.5f,
            cameraCenterY = 0.45f,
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
                if (!current.isPaused && !current.isGameOver && !current.showDifficultyPicker) {
                    stepSimulation(rawDt)
                }
            }
        }
    }

    fun togglePause() {
        _uiState.update { state ->
            if (state.isGameOver || state.showDifficultyPicker) state
            else state.copy(isPaused = !state.isPaused)
        }
    }

    fun selectAndFocusTrain(trainId: String) {
        _uiState.update { state ->
            val train = state.trains.firstOrNull { it.id == trainId }
            if (train == null) {
                state.copy(selectedTrainId = trainId)
            } else {
                val (cx, cy) = clampCamera(train.x, train.y, state.difficulty.mapScale)
                state.copy(
                    selectedTrainId = trainId,
                    cameraCenterX = cx,
                    cameraCenterY = cy,
                )
            }
        }
    }

    fun panCamera(deltaNormX: Float, deltaNormY: Float) {
        _uiState.update { state ->
            val scale = state.difficulty.mapScale
            if (scale <= 1.01f) return@update state
            val (cx, cy) = clampCamera(
                x = state.cameraCenterX - deltaNormX,
                y = state.cameraCenterY - deltaNormY,
                scale = scale,
            )
            state.copy(cameraCenterX = cx, cameraCenterY = cy)
        }
    }

    fun resetCamera() {
        _uiState.update { it.copy(cameraCenterX = 0.5f, cameraCenterY = 0.46f) }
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
        if (cd > 0f || state.isPaused || state.isGameOver || state.showDifficultyPicker) return

        val clampedX = mapX.coerceIn(0.05f, 0.95f)
        val clampedY = mapY.coerceIn(0.05f, 0.95f)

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
        if (state.isPaused || state.isGameOver || state.showDifficultyPicker) return

        if (state.armedUnit != null) {
            deploySpecialUnitAt(mapX, mapY)
            return
        }

        val hitThreshold = 0.085f / state.difficulty.mapScale.coerceAtLeast(1f) + 0.03f
        val nearestTrain = state.trains.minByOrNull { hypot(it.x - mapX, it.y - mapY) }
        if (nearestTrain != null && hypot(nearestTrain.x - mapX, nearestTrain.y - mapY) <= hitThreshold) {
            toggleTrainStop(nearestTrain.id)
        }
    }

    private fun stepSimulation(dt: Float) {
        val state = _uiState.value
        val difficulty = state.difficulty

        elapsedAccumulatorSec += dt

        // Banners decay
        var waveBanner = state.waveBanner
        if (waveBannerTimerSec > 0f) {
            waveBannerTimerSec = (waveBannerTimerSec - dt).coerceAtLeast(0f)
            if (waveBannerTimerSec == 0f) waveBanner = null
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

        // Train movement & braking (Elektrycky brake faster!)
        val waveSpeedBoost = 1f + (state.wave - 1) * 0.04f
        var movingTrainCount = 0
        var trains = state.trains.map { train ->
            val corridor = UkraineRailMap.corridors.first { it.id == train.corridorId }
            val brakeRate = if (train.category == TrainCategory.ELEKTRYCHKA) 2.2f else 1.55f
            val accelRate = if (train.category == TrainCategory.ELEKTRYCHKA) 1.15f else 0.85f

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

            var nextProgress = train.progress + train.direction * train.maxCruiseSpeed * waveSpeedBoost * nextSpeedFraction * dt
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

        // Passive score for trains moving on schedule
        scoreAccumulator += movingTrainCount * 2.5f * difficulty.scoreMultiplier * dt
        val passivePts = scoreAccumulator.toInt()
        if (passivePts > 0) scoreAccumulator -= passivePts

        // Wave & 15-second break state machine
        var currentWave = state.wave
        var wavePhase = state.wavePhase
        var phaseRemainingSec = state.phaseRemainingSec
        var remainingWaveSpawns = state.remainingWaveSpawns
        var bonusScore = 0
        var integrity = state.networkIntegrity
        val spawnedTargets = mutableListOf<AerialTarget>()

        when (wavePhase) {
            WavePhase.ALERT -> {
                if (remainingWaveSpawns > 0) {
                    spawnTimerSec -= dt
                    if (spawnTimerSec <= 0f && trains.isNotEmpty()) {
                        spawnedTargets.add(spawnAerialTarget(currentWave, difficulty, trains))
                        remainingWaveSpawns--
                        val baseInterval = when (difficulty) {
                            DifficultyLevel.EASY -> (3.1f - (currentWave - 1) * 0.22f).coerceAtLeast(1.65f)
                            DifficultyLevel.MEDIUM -> (2.5f - (currentWave - 1) * 0.20f).coerceAtLeast(1.30f)
                            DifficultyLevel.HARD -> (2.0f - (currentWave - 1) * 0.18f).coerceAtLeast(1.00f)
                        }
                        spawnTimerSec = baseInterval * (0.85f + Random.nextFloat() * 0.35f)
                    }
                } else if (state.targets.isEmpty() && spawnedTargets.isEmpty()) {
                    // Wave cleared! Enter 15-second calm break ("Відбій тривоги")
                    wavePhase = WavePhase.BREAK
                    phaseRemainingSec = BREAK_DURATION_SEC
                    bonusScore += currentWave * 150
                    integrity = (integrity + 8).coerceAtMost(100)
                    waveBanner = "ВІДБІЙ ТРИВОГИ! Перерва 15 с • Відновіть рух поїздів"
                    waveBannerTimerSec = 3.5f
                }
            }
            WavePhase.BREAK -> {
                phaseRemainingSec = (phaseRemainingSec - dt).coerceAtLeast(0f)
                if (phaseRemainingSec <= 0f) {
                    currentWave++
                    wavePhase = WavePhase.ALERT
                    remainingWaveSpawns = waveSpawnCount(currentWave, difficulty)
                    spawnTimerSec = 1.3f
                    waveBanner = when (currentWave) {
                        2 -> "ПОВІТРЯНА ТРИВОГА • ХВИЛЯ 2 (БПЛА + РЕАКТИВНІ)"
                        3 -> "ПОВІТРЯНА ТРИВОГА • ХВИЛЯ 3 (БПЛА + РЕАКТИВНІ + РАКЕТИ)"
                        else -> "ПОВІТРЯНА ТРИВОГА • ХВИЛЯ $currentWave (МАСОВАНА)"
                    }
                    waveBannerTimerSec = 3.5f
                }
            }
        }

        // Deployed special units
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

        val remainingTargets = mutableListOf<AerialTarget>()
        for (target in (state.targets + spawnedTargets)) {
            var slowFactor = 1f
            var hpDrain = 0f
            for (unit in activeUnits) {
                val dist = hypot(unit.x - target.x, unit.y - target.y)
                if (dist <= unit.radius) {
                    when (unit.type) {
                        SpecialUnitType.EW_RAILCAR -> {
                            when (target.type) {
                                TargetType.SHAHED_UAV -> {
                                    hpDrain += 1.05f * dt
                                    slowFactor = minOf(slowFactor, 0.45f)
                                }
                                TargetType.JET_UAV -> {
                                    hpDrain += 0.40f * dt
                                    slowFactor = minOf(slowFactor, 0.65f)
                                }
                                TargetType.MISSILE -> Unit
                            }
                        }
                        SpecialUnitType.MOBILE_AA -> {
                            when (target.type) {
                                TargetType.SHAHED_UAV -> hpDrain += 1.85f * dt
                                TargetType.JET_UAV -> hpDrain += 1.45f * dt
                                TargetType.MISSILE -> hpDrain += 0.30f * dt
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
                                TargetType.SHAHED_UAV -> hpDrain += 2.3f * dt
                                TargetType.JET_UAV -> hpDrain += 2.0f * dt
                                TargetType.MISSILE -> hpDrain += 1.55f * dt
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
                val pts = (target.type.rewardIntercept * difficulty.scoreMultiplier).toInt()
                actionScore += pts
                newImpacts.add(
                    ImpactEvent(
                        id = nextEntityId++,
                        x = target.x,
                        y = target.y,
                        radius = target.type.blastRadius * 0.7f,
                        isTrainHit = false,
                        label = "ЗБИТО! +$pts",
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
                    alertBanner = "ПРИЛІТ! $firstHitNum уражено (-${target.type.damage}%)"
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
                } else if (target.isAimedAtTrain) {
                    val aimedTrain = trains.firstOrNull { it.id == target.targetTrainId }
                    val wasSavedByStop = aimedTrain != null &&
                        (aimedTrain.commandedStop || aimedTrain.status == TrainStatus.STOPPED || aimedTrain.status == TrainStatus.BRAKING)
                    if (wasSavedByStop) {
                        savedDelta++
                        val pts = (target.type.rewardSave * difficulty.scoreMultiplier).toInt()
                        actionScore += pts
                        newImpacts.add(
                            ImpactEvent(
                                id = nextEntityId++,
                                x = target.targetX,
                                y = target.targetY,
                                radius = target.type.blastRadius,
                                isTrainHit = false,
                                label = "ВРЯТОВАНО! +$pts",
                            )
                        )
                    } else {
                        actionScore += 35
                        newImpacts.add(
                            ImpactEvent(
                                id = nextEntityId++,
                                x = target.targetX,
                                y = target.targetY,
                                radius = target.type.blastRadius,
                                isTrainHit = false,
                                label = "МИМО +35",
                            )
                        )
                    }
                } else {
                    // Transit/decoy target landed outside rail routes
                    newImpacts.add(
                        ImpactEvent(
                            id = nextEntityId++,
                            x = target.targetX,
                            y = target.targetY,
                            radius = target.type.blastRadius * 0.75f,
                            isTrainHit = false,
                            label = "ПРОЛІТ",
                        )
                    )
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

        // Mark threatened trains only when an active target actually intersects/aims at them!
        trains = trains.map { train ->
            val threatening = remainingTargets.filter { t ->
                val distToImpact = hypot(train.x - t.targetX, train.y - t.targetY)
                val distToSegment = distancePointToSegment(
                    px = train.x,
                    py = train.y,
                    ax = t.x,
                    ay = t.y,
                    bx = t.targetX,
                    by = t.targetY,
                )
                (t.isAimedAtTrain && t.targetTrainId == train.id) ||
                    distToImpact <= t.type.blastRadius * 1.45f ||
                    distToSegment <= t.type.blastRadius * 1.15f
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
            wave = currentWave,
            wavePhase = wavePhase,
            phaseRemainingSec = phaseRemainingSec,
            remainingWaveSpawns = remainingWaveSpawns,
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
            waveBanner = waveBanner,
            screenShake = shake,
        )

        if (gameOver && !state.isGameOver) {
            persistShiftResult(
                score = totalScore,
                levelReached = currentWave,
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
                            saveError = error.localizedMessage ?: "Не вдалося зберегти рекорд",
                        )
                    }
                },
            )
        }
    }

    private fun spawnAerialTarget(
        wave: Int,
        difficulty: DifficultyLevel,
        trains: List<TrainState>,
    ): AerialTarget {
        val targetType = chooseTargetTypeForWave(wave)
        val edgeRoll = Random.nextFloat()
        val spawnPos = when {
            edgeRoll < 0.45f -> Offset(Random.nextFloat().coerceIn(0.12f, 0.92f), -0.04f)
            edgeRoll < 0.82f -> Offset(1.04f, Random.nextFloat().coerceIn(0.08f, 0.85f))
            else -> Offset(Random.nextFloat().coerceIn(0.32f, 0.95f), 1.04f)
        }

        val speedScale = difficulty.targetSpeedMultiplier * (1f + (wave - 1) * 0.06f)
        val speed = targetType.baseSpeed * speedScale

        // ~58% fly toward a train's projected path; ~42% are transit/non-train targets!
        val aimsAtTrain = Random.nextFloat() < 0.58f
        if (aimsAtTrain) {
            val chosenTrain = trains.random()
            val corridor = UkraineRailMap.corridors.first { it.id == chosenTrain.corridorId }
            val aimPoint: Offset = if (chosenTrain.status == TrainStatus.STOPPED || chosenTrain.status == TrainStatus.DAMAGED) {
                // Aim slightly ahead along corridor rather than unfair direct hit on already stopped train
                val ahead = (chosenTrain.progress + chosenTrain.direction * 0.11f).coerceIn(0.06f, 0.94f)
                corridor.positionAt(ahead)
            } else {
                val leadProgress = (chosenTrain.progress + chosenTrain.direction * chosenTrain.maxCruiseSpeed * (2.1f + Random.nextFloat() * 0.7f))
                    .coerceIn(0.05f, 0.95f)
                corridor.positionAt(leadProgress)
            }
            val dx = aimPoint.x - spawnPos.x
            val dy = aimPoint.y - spawnPos.y
            val dist = hypot(dx, dy).coerceAtLeast(0.05f)
            return AerialTarget(
                id = nextEntityId++,
                type = targetType,
                x = spawnPos.x,
                y = spawnPos.y,
                vx = (dx / dist) * speed,
                vy = (dy / dist) * speed,
                targetX = aimPoint.x,
                targetY = aimPoint.y,
                targetTrainId = chosenTrain.id,
                isAimedAtTrain = true,
                hp = targetType.maxHp,
                maxHp = targetType.maxHp,
            )
        } else {
            // Non-train transit / regional target (not aiming at a train!)
            val randomPoint = Offset(
                Random.nextFloat().coerceIn(0.14f, 0.86f),
                Random.nextFloat().coerceIn(0.16f, 0.84f),
            )
            val dx = randomPoint.x - spawnPos.x
            val dy = randomPoint.y - spawnPos.y
            val dist = hypot(dx, dy).coerceAtLeast(0.05f)
            return AerialTarget(
                id = nextEntityId++,
                type = targetType,
                x = spawnPos.x,
                y = spawnPos.y,
                vx = (dx / dist) * speed,
                vy = (dy / dist) * speed,
                targetX = randomPoint.x,
                targetY = randomPoint.y,
                targetTrainId = null,
                isAimedAtTrain = false,
                hp = targetType.maxHp,
                maxHp = targetType.maxHp,
            )
        }
    }

    private fun chooseTargetTypeForWave(wave: Int): TargetType {
        val r = Random.nextFloat()
        return when (wave) {
            // Wave 1: ONLY standard UAVs (БПЛА)
            1 -> TargetType.SHAHED_UAV
            // Wave 2: Mix of БПЛА + Реактивні БПЛА
            2 -> if (r < 0.55f) TargetType.SHAHED_UAV else TargetType.JET_UAV
            // Wave 3+: БПЛА + Реактивні БПЛА + Ракети
            3 -> when {
                r < 0.38f -> TargetType.SHAHED_UAV
                r < 0.74f -> TargetType.JET_UAV
                else -> TargetType.MISSILE
            }
            else -> when {
                r < 0.28f -> TargetType.SHAHED_UAV
                r < 0.64f -> TargetType.JET_UAV
                else -> TargetType.MISSILE
            }
        }
    }

    private fun waveSpawnCount(wave: Int, difficulty: DifficultyLevel): Int {
        val base = when (difficulty) {
            DifficultyLevel.EASY -> 5
            DifficultyLevel.MEDIUM -> 7
            DifficultyLevel.HARD -> 10
        }
        return base + (wave - 1) * 2
    }

    private fun createTrainsForDifficulty(difficulty: DifficultyLevel): List<TrainState> {
        val activeCorridors = UkraineRailMap.corridors
            .filter { it.minDifficulty.ordinal <= difficulty.ordinal }
            .take(difficulty.maxTrains)

        return activeCorridors.mapIndexed { idx, corridor ->
            val initialProgress = ((idx * 0.23f) + 0.16f) % 0.78f + 0.11f
            val dir = if (idx % 2 == 0) 1 else -1
            val pos = corridor.positionAt(initialProgress)
            val angle = corridor.headingAngleRadAt(initialProgress, dir)
            TrainState(
                id = "train_${corridor.id}",
                number = corridor.trainNumber,
                routeName = corridor.routeName,
                category = corridor.category,
                corridorId = corridor.id,
                progress = initialProgress,
                direction = dir,
                speedFraction = 1f,
                maxCruiseSpeed = corridor.baseCruiseSpeed,
                commandedStop = false,
                status = TrainStatus.MOVING,
                x = pos.x,
                y = pos.y,
                angleRad = angle,
            )
        }
    }

    private fun clampCamera(x: Float, y: Float, scale: Float): Pair<Float, Float> {
        if (scale <= 1.01f) return 0.5f to 0.5f
        val halfSpan = 0.5f / scale
        return x.coerceIn(halfSpan, 1f - halfSpan) to y.coerceIn(halfSpan, 1f - halfSpan)
    }

    private fun distancePointToSegment(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
    ): Float {
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }

    override fun onCleared() {
        super.onCleared()
        loopJob?.cancel()
    }

    companion object {
        const val BREAK_DURATION_SEC = 15f
    }
}
