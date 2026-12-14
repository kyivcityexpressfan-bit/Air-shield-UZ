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
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

class GameEngineViewModel(
    private val repository: MonitoringRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GameUiState())
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    private var loopJob: Job? = null
    private var nextEntityId = 1L
    private var spawnTimerSec = 1.6f
    private var elapsedAccumulatorSec = 0f
    private var scoreAccumulator = 0f
    private var coinAccumulator = 0f
    private var alertBannerTimerSec = 0f
    private var waveBannerTimerSec = 0f

    fun openDifficultyPicker() {
        loopJob?.cancel()
        _uiState.update { it.copy(showDifficultyPicker = true, isPaused = false, isGameOver = false) }
    }

    fun startNewShift(difficulty: DifficultyLevel = _uiState.value.difficulty) {
        loopJob?.cancel()
        nextEntityId = 1L
        spawnTimerSec = 1.4f
        elapsedAccumulatorSec = 0f
        scoreAccumulator = 0f
        coinAccumulator = 0f
        alertBannerTimerSec = 0f
        waveBannerTimerSec = 3.2f

        val initialTrains = createTrainsForDifficulty(difficulty)
        val activeCities = UkraineRailMap.settlements
            .filter { it.minDifficulty.ordinal <= difficulty.ordinal }
            .map { CityLifeState(settlement = it) }
        val trafficDots = createTrafficDots(activeCities)
        val activeInfra = UkraineRailMap.infrastructure
            .filter { it.minDifficulty.ordinal <= difficulty.ordinal }
            .map { it.copy(hp = it.maxHp, repairTimerSec = 0f) }
        val wave1Spawns = waveSpawnCount(wave = 1, difficulty = difficulty)

        _uiState.value = GameUiState(
            difficulty = difficulty,
            showDifficultyPicker = false,
            wave = 1,
            wavePhase = WavePhase.ALERT,
            alertLevel = AlertLevel.CALM,
            phaseRemainingSec = 0f,
            remainingWaveSpawns = wave1Spawns,
            score = 0,
            coins = STARTING_COINS,
            totalCoinsEarned = STARTING_COINS,
            networkIntegrity = 100,
            trains = initialTrains,
            cities = activeCities,
            cityTrafficDots = trafficDots,
            infrastructure = activeInfra,
            selectedTrainId = initialTrains.firstOrNull()?.id,
            waveBanner = "ХВИЛЯ 1 • ДАЛЬНІЙ РАДАР +100 КМ АКТИВНИЙ",
            cameraCenterX = 0.5f,
            cameraCenterY = 0.46f,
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
                    selectedCityId = null,
                    cameraCenterX = cx,
                    cameraCenterY = cy,
                )
            }
        }
    }

    fun dismissSelectedCity() {
        _uiState.update { it.copy(selectedCityId = null) }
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
            state.copy(armedUnit = nextArmed, armedPvo = null)
        }
    }

    fun armPvo(pvo: PvoDefenseType) {
        _uiState.update { state ->
            if (state.coins < pvo.costCoins) {
                alertBannerTimerSec = 2.0f
                return@update state.copy(
                    armedPvo = null,
                    armedUnit = null,
                    alertBanner = "Потрібно ${pvo.costCoins} монет (у вас ${state.coins})",
                )
            }
            val nextArmed = if (state.armedPvo == pvo) null else pvo
            state.copy(armedPvo = nextArmed, armedUnit = null)
        }
    }

    fun onRadarTap(mapX: Float, mapY: Float) {
        val state = _uiState.value
        if (state.isPaused || state.isGameOver || state.showDifficultyPicker) return

        if (state.armedPvo != null) {
            placePermanentPvoAt(mapX, mapY)
            return
        }
        if (state.armedUnit != null) {
            deploySpecialUnitAt(mapX, mapY)
            return
        }

        val hitThreshold = 0.085f / state.difficulty.mapScale.coerceAtLeast(1f) + 0.025f
        val nearestTrain = state.trains.minByOrNull { hypot(it.x - mapX, it.y - mapY) }
        if (nearestTrain != null && hypot(nearestTrain.x - mapX, nearestTrain.y - mapY) <= hitThreshold) {
            toggleTrainStop(nearestTrain.id)
            return
        }

        val nearestCity = state.cities.minByOrNull { hypot(it.settlement.x - mapX, it.settlement.y - mapY) }
        if (nearestCity != null && hypot(nearestCity.settlement.x - mapX, nearestCity.settlement.y - mapY) <= hitThreshold) {
            _uiState.update { it.copy(selectedCityId = nearestCity.settlement.id) }
        } else if (state.selectedCityId != null) {
            _uiState.update { it.copy(selectedCityId = null) }
        }
    }

    private fun placePermanentPvoAt(mapX: Float, mapY: Float) {
        val state = _uiState.value
        val pvoType = state.armedPvo ?: return
        if (state.coins < pvoType.costCoins) {
            _uiState.update {
                it.copy(
                    armedPvo = null,
                    alertBanner = "Недостатньо монет для ${pvoType.shortName}",
                )
            }
            return
        }

        val cx = mapX.coerceIn(-0.04f, 1.04f)
        val cy = mapY.coerceIn(-0.04f, 1.04f)
        val newPvo = PlacedPvo(
            id = nextEntityId++,
            type = pvoType,
            x = cx,
            y = cy,
        )
        alertBannerTimerSec = 2.4f
        _uiState.value = state.copy(
            coins = state.coins - pvoType.costCoins,
            placedPvo = state.placedPvo + newPvo,
            armedPvo = null,
            alertBanner = "Розгорнуто постійне ППО: ${pvoType.shortName}",
            impacts = state.impacts + ImpactEvent(
                id = nextEntityId++,
                x = cx,
                y = cy,
                radius = pvoType.radius * 0.6f,
                isTrainHit = false,
                label = "ППО ПОСТАВЛЕНО",
            ),
        )
    }

    private fun deploySpecialUnitAt(mapX: Float, mapY: Float) {
        val state = _uiState.value
        val armed = state.armedUnit ?: return
        val cd = state.unitCooldowns[armed] ?: 0f
        if (cd > 0f) return

        val clampedX = mapX.coerceIn(-0.02f, 1.02f)
        val clampedY = mapY.coerceIn(-0.02f, 1.02f)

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
        var updatedInfra = state.infrastructure
        var updatedIntegrity = state.networkIntegrity
        var banner = "Розгорнуто: ${armed.shortName}"
        val extraImpacts = mutableListOf<ImpactEvent>()

        if (armed == SpecialUnitType.REPAIR_CREW) {
            var repairedCount = 0
            updatedTrains = state.trains.map { train ->
                val dist = hypot(train.x - clampedX, train.y - clampedY)
                if (dist <= armed.radius + 0.06f && train.status == TrainStatus.DAMAGED) {
                    repairedCount++
                    train.copy(
                        status = TrainStatus.STOPPED,
                        commandedStop = true,
                        damagedTimerSec = 0f,
                        speedFraction = 0f,
                    )
                } else {
                    train
                }
            }
            updatedInfra = state.infrastructure.map { infra ->
                if (hypot(infra.x - clampedX, infra.y - clampedY) <= armed.radius + 0.06f && infra.isDamaged) {
                    repairedCount++
                    infra.copy(hp = infra.maxHp, repairTimerSec = 0f)
                } else {
                    infra
                }
            }
            updatedIntegrity = (state.networkIntegrity + 14).coerceAtMost(100)
            banner = if (repairedCount > 0) {
                "Ремпотяг відновив об'єкти та поїзд! +14% мережі"
            } else {
                "Екстрений ремпотяг: +14% міцності мережі"
            }
            extraImpacts.add(
                ImpactEvent(
                    id = nextEntityId++,
                    x = clampedX,
                    y = clampedY,
                    radius = armed.radius,
                    isTrainHit = false,
                    label = "+14% РЕМОНТ",
                )
            )
        }

        val nextCooldowns = state.unitCooldowns.toMutableMap().apply {
            this[armed] = armed.cooldownSec
        }

        alertBannerTimerSec = 2.4f
        _uiState.value = state.copy(
            trains = updatedTrains,
            infrastructure = updatedInfra,
            networkIntegrity = updatedIntegrity,
            deployedUnits = state.deployedUnits + unitEntity,
            impacts = state.impacts + extraImpacts,
            unitCooldowns = nextCooldowns,
            armedUnit = null,
            alertBanner = banner,
        )
    }

    private fun stepSimulation(dt: Float) {
        val state = _uiState.value
        val difficulty = state.difficulty

        elapsedAccumulatorSec += dt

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

        val nextCooldowns = state.unitCooldowns.mapValues { (_, v) ->
            (v - dt).coerceAtLeast(0f)
        }

        // 1. Trains movement, passenger turnover, and schedule delay tracking
        val waveSpeedBoost = 1f + (state.wave - 1) * 0.035f
        var movingTrainCount = 0
        var trains = state.trains.map { train ->
            val corridor = UkraineRailMap.corridors.first { it.id == train.corridorId }
            val brakeRate = if (train.category == TrainCategory.ELEKTRYCHKA) 2.2f else 1.55f
            val accelRate = if (train.category == TrainCategory.ELEKTRYCHKA) 1.15f else 0.85f

            var nextStatus = train.status
            var nextDamagedTimer = train.damagedTimerSec
            var nextSpeedFraction = train.speedFraction
            var nextCommandedStop = train.commandedStop
            var nextDelay = train.delayMinutes

            if (nextStatus == TrainStatus.DAMAGED) {
                nextDamagedTimer = (nextDamagedTimer - dt).coerceAtLeast(0f)
                nextSpeedFraction = 0f
                nextDelay += 2.2f * dt
                if (nextDamagedTimer <= 0f) {
                    nextStatus = TrainStatus.STOPPED
                    nextCommandedStop = true
                }
            } else if (nextCommandedStop) {
                nextSpeedFraction = (nextSpeedFraction - brakeRate * dt).coerceAtLeast(0f)
                nextStatus = if (nextSpeedFraction <= 0.015f) TrainStatus.STOPPED else TrainStatus.BRAKING
                nextDelay += 1.25f * dt
            } else {
                nextSpeedFraction = (nextSpeedFraction + accelRate * dt).coerceAtMost(1f)
                nextStatus = TrainStatus.MOVING
                movingTrainCount++
                if (nextSpeedFraction > 0.85f && nextDelay > 0f) {
                    nextDelay = (nextDelay - 0.18f * dt).coerceAtLeast(0f)
                }
            }

            var nextProgress = train.progress + train.direction * train.maxCruiseSpeed * waveSpeedBoost * nextSpeedFraction * dt
            var nextDir = train.direction
            var nextPassengers = train.passengerCount
            if (nextProgress >= 1f) {
                nextProgress = 1f - (nextProgress - 1f)
                nextDir = -1
                nextPassengers = (corridor.basePassengers + Random.nextInt(-45, 65)).coerceAtLeast(120)
            } else if (nextProgress <= 0f) {
                nextProgress = -nextProgress
                nextDir = 1
                nextPassengers = (corridor.basePassengers + Random.nextInt(-45, 65)).coerceAtLeast(120)
            }

            val pos = corridor.positionAt(nextProgress)
            val angle = corridor.headingAngleRadAt(nextProgress, nextDir)

            train.copy(
                progress = nextProgress,
                direction = nextDir,
                speedFraction = nextSpeedFraction,
                passengerCount = nextPassengers,
                delayMinutes = nextDelay,
                commandedStop = nextCommandedStop,
                status = nextStatus,
                damagedTimerSec = nextDamagedTimer,
                x = pos.x,
                y = pos.y,
                angleRad = angle,
            )
        }

        // 2. Passive score and coins from moving passenger trains + living cities
        val healthyCitiesCount = state.cities.count { !it.settlement.isVillage && it.damagedTimerSec <= 0f }
        scoreAccumulator += movingTrainCount * 2.4f * difficulty.scoreMultiplier * dt
        val passivePts = scoreAccumulator.toInt()
        if (passivePts > 0) scoreAccumulator -= passivePts

        coinAccumulator += (movingTrainCount * 0.85f + healthyCitiesCount * 0.25f) * dt
        var earnedCoins = coinAccumulator.toInt()
        if (earnedCoins > 0) coinAccumulator -= earnedCoins

        // 3. Wave & 15-second break state machine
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
                        spawnedTargets.add(
                            spawnAerialTarget(
                                wave = currentWave,
                                difficulty = difficulty,
                                trains = trains,
                                infrastructure = state.infrastructure,
                            )
                        )
                        remainingWaveSpawns--
                        val baseInterval = when (difficulty) {
                            DifficultyLevel.EASY -> (3.3f - (currentWave - 1) * 0.20f).coerceAtLeast(1.75f)
                            DifficultyLevel.MEDIUM -> (2.7f - (currentWave - 1) * 0.18f).coerceAtLeast(1.35f)
                            DifficultyLevel.HARD -> (2.1f - (currentWave - 1) * 0.16f).coerceAtLeast(1.05f)
                        }
                        spawnTimerSec = baseInterval * (0.85f + Random.nextFloat() * 0.35f)
                    }
                } else if (state.targets.isEmpty() && spawnedTargets.isEmpty()) {
                    wavePhase = WavePhase.BREAK
                    phaseRemainingSec = BREAK_DURATION_SEC
                    bonusScore += currentWave * 150
                    earnedCoins += 45 + currentWave * 15
                    integrity = (integrity + 8).coerceAtMost(100)
                    waveBanner = "ВІДБІЙ! Перерва 15 с • +${45 + currentWave * 15} монет на ППО"
                    waveBannerTimerSec = 3.5f
                }
            }
            WavePhase.BREAK -> {
                phaseRemainingSec = (phaseRemainingSec - dt).coerceAtLeast(0f)
                if (phaseRemainingSec <= 0f) {
                    currentWave++
                    wavePhase = WavePhase.ALERT
                    remainingWaveSpawns = waveSpawnCount(currentWave, difficulty)
                    spawnTimerSec = 1.2f
                    waveBanner = when (currentWave) {
                        2 -> "ХВИЛЯ 2 • БПЛА ТА РЕАКТИВНІ ДРОНИ"
                        3 -> "ХВИЛЯ 3 • БПЛА, РЕАКТИВНІ ТА РАКЕТИ"
                        else -> "ХВИЛЯ $currentWave • МАСОВАНА АТАКА"
                    }
                    waveBannerTimerSec = 3.5f
                }
            }
        }

        // 4. Deployed temporary units
        val activeUnits = state.deployedUnits.mapNotNull { unit ->
            val rem = unit.remainingSec - dt
            if (rem <= 0f) null else unit.copy(remainingSec = rem)
        }

        val newImpacts = mutableListOf<ImpactEvent>()
        val newBeams = mutableListOf<InterceptorBeam>()
        val newAutoRepairs = mutableListOf<AutoRepairTrain>()
        val pvoKillCounts = mutableMapOf<Long, Int>()
        var updatedInfra = state.infrastructure.map { infra ->
            if (infra.isDamaged) {
                val nextTimer = (infra.repairTimerSec - dt).coerceAtLeast(0f)
                if (nextTimer <= 0f) {
                    infra.copy(hp = infra.maxHp, repairTimerSec = 0f)
                } else {
                    infra.copy(repairTimerSec = nextTimer)
                }
            } else {
                infra
            }
        }
        val damagedCityIdsThisTick = mutableSetOf<String>()

        var savedDelta = 0
        var savedPassengersDelta = 0
        var neutralizedDelta = 0
        var hitsDelta = 0
        var actionScore = 0
        var shake = (state.screenShake - dt * 2.5f).coerceAtLeast(0f)

        val remainingTargets = mutableListOf<AerialTarget>()
        for (target in (state.targets + spawnedTargets)) {
            var slowFactor = 1f
            var hpDrain = 0f
            var killerPvoId: Long? = null

            // 4a. Permanent coin-bought PVO turrets
            for (pvo in state.placedPvo) {
                val dist = hypot(pvo.x - target.x, pvo.y - target.y)
                if (dist <= pvo.type.radius) {
                    if (pvo.type.slowFactor < 1f && target.type != TargetType.MISSILE) {
                        slowFactor = minOf(slowFactor, pvo.type.slowFactor)
                    }
                    val dps = when (target.type) {
                        TargetType.SHAHED_UAV -> pvo.type.dpsShahed
                        TargetType.JET_UAV -> pvo.type.dpsJet
                        TargetType.MISSILE -> pvo.type.dpsMissile
                    }
                    if (dps > 0f) {
                        hpDrain += dps * dt
                        killerPvoId = pvo.id
                        if (pvo.type != PvoDefenseType.POKROVA_EW && Random.nextFloat() < 0.25f) {
                            newBeams.add(
                                InterceptorBeam(
                                    id = nextEntityId++,
                                    fromX = pvo.x,
                                    fromY = pvo.y,
                                    toX = target.x,
                                    toY = target.y,
                                    isMissileDefense = pvo.type == PvoDefenseType.IRIS_SAM,
                                )
                            )
                        }
                    }
                }
            }

            // 4b. Temporary tactical special units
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
                val cReward = target.type.coinReward
                actionScore += pts
                earnedCoins += cReward
                if (killerPvoId != null) {
                    pvoKillCounts[killerPvoId] = (pvoKillCounts[killerPvoId] ?: 0) + 1
                }
                newImpacts.add(
                    ImpactEvent(
                        id = nextEntityId++,
                        x = target.x,
                        y = target.y,
                        radius = target.type.blastRadius * 0.75f,
                        isTrainHit = false,
                        label = "ЗБИТО! +$cReward🪙",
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

                val hitInfra = updatedInfra.firstOrNull {
                    hypot(it.x - target.targetX, it.y - target.targetY) <= target.type.blastRadius * 1.1f
                }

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
                                damagedTimerSec = 10.0f,
                            )
                        } else {
                            t
                        }
                    }
                    // Auto-dispatch Repair Train along railway!
                    val hitTrain = trains.firstOrNull { it.id in hitTrainIds }
                    if (hitTrain != null) {
                        val alreadyHasRepair = (state.autoRepairTrains + newAutoRepairs).any {
                            it.corridorId == hitTrain.corridorId && it.phase != RepairTrainPhase.RETURNING
                        }
                        if (!alreadyHasRepair) {
                            newAutoRepairs.add(createAutoRepairTrain(hitTrain.corridorId, hitTrain.progress, hitTrain.id))
                        }
                    }

                    val firstHitNum = hitTrain?.number ?: ""
                    alertBanner = "ПРИЛІТ ПО $firstHitNum! Виїхав авт. ремпотяг"
                    alertBannerTimerSec = 3.4f
                    newImpacts.add(
                        ImpactEvent(
                            id = nextEntityId++,
                            x = target.targetX,
                            y = target.targetY,
                            radius = target.type.blastRadius * 1.3f,
                            isTrainHit = true,
                            label = "ПРИЛІТ! -${target.type.damage}%",
                        )
                    )
                } else if (hitInfra != null) {
                    val infraDmg = (target.type.damage * 2).coerceAtLeast(25)
                    val netDmg = (target.type.damage / 2).coerceAtLeast(6)
                    hitsDelta++
                    integrity = (integrity - netDmg).coerceAtLeast(0)
                    shake = 0.85f
                    damagedCityIdsThisTick.add(hitInfra.cityId)
                    updatedInfra = updatedInfra.map { inf ->
                        if (inf.id == hitInfra.id) {
                            inf.copy(hp = (inf.hp - infraDmg).coerceAtLeast(0), repairTimerSec = 12f)
                        } else {
                            inf
                        }
                    }
                    alertBanner = "УДАР ПО ІНФРАСТРУКТУРІ: ${hitInfra.name} (-$netDmg%)"
                    alertBannerTimerSec = 3.2f
                    newImpacts.add(
                        ImpactEvent(
                            id = nextEntityId++,
                            x = target.targetX,
                            y = target.targetY,
                            radius = target.type.blastRadius * 1.2f,
                            isTrainHit = true,
                            label = "${hitInfra.kind.title.uppercase()} УРАЖЕНО",
                        )
                    )
                } else if (target.isAimedAtTrain) {
                    val aimedTrain = trains.firstOrNull { it.id == target.targetTrainId }
                    val wasSavedByStop = aimedTrain != null &&
                        (aimedTrain.commandedStop || aimedTrain.status == TrainStatus.STOPPED || aimedTrain.status == TrainStatus.BRAKING)

                    // Check if blast clipped the railway corridor -> auto-dispatch repair train!
                    val corridorHit = aimedTrain?.let { tr ->
                        val cor = UkraineRailMap.corridors.firstOrNull { it.id == tr.corridorId }
                        val nearPoint = cor?.let { nearestProgressOnCorridor(it, Offset(target.targetX, target.targetY)) }
                        if (nearPoint != null && nearPoint.second <= target.type.blastRadius * 0.9f) {
                            tr.corridorId to nearPoint.first
                        } else {
                            null
                        }
                    }
                    if (corridorHit != null) {
                        val alreadyHasRepair = (state.autoRepairTrains + newAutoRepairs).any {
                            it.corridorId == corridorHit.first && it.phase != RepairTrainPhase.RETURNING
                        }
                        if (!alreadyHasRepair) {
                            newAutoRepairs.add(createAutoRepairTrain(corridorHit.first, corridorHit.second, null))
                        }
                    }

                    if (wasSavedByStop && aimedTrain != null) {
                        savedDelta++
                        savedPassengersDelta += aimedTrain.passengerCount
                        val pts = (target.type.rewardSave * difficulty.scoreMultiplier).toInt()
                        val cReward = target.type.coinReward + 8
                        actionScore += pts
                        earnedCoins += cReward
                        newImpacts.add(
                            ImpactEvent(
                                id = nextEntityId++,
                                x = target.targetX,
                                y = target.targetY,
                                radius = target.type.blastRadius,
                                isTrainHit = false,
                                label = "ВРЯТОВАНО! +$cReward🪙",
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
                val distKm = computeNearestAssetDistanceKm(
                    x = stepX,
                    y = stepY,
                    trains = trains,
                    cities = state.cities,
                    infra = updatedInfra,
                )
                remainingTargets.add(
                    target.copy(
                        x = stepX,
                        y = stepY,
                        hp = updatedHp,
                        distanceKm = distKm,
                        jammedSlowFactor = slowFactor,
                    )
                )
            }
        }

        // 5. Update permanent PVO kill counts
        val updatedPvo = if (pvoKillCounts.isEmpty()) {
            state.placedPvo
        } else {
            state.placedPvo.map { pvo ->
                val add = pvoKillCounts[pvo.id] ?: 0
                if (add > 0) pvo.copy(kills = pvo.kills + add) else pvo
            }
        }

        // 6. Step autonomous Repair Trains
        val updatedRepairTrains = mutableListOf<AutoRepairTrain>()
        for (rep in (state.autoRepairTrains + newAutoRepairs)) {
            val corridor = UkraineRailMap.corridors.firstOrNull { it.id == rep.corridorId } ?: continue
            val repairSpeed = 0.145f
            when (rep.phase) {
                RepairTrainPhase.DISPATCHING -> {
                    val delta = rep.targetProgress - rep.currentProgress
                    val step = repairSpeed * dt
                    if (abs(delta) <= step + 0.01f) {
                        val p = corridor.positionAt(rep.targetProgress)
                        val ang = corridor.headingAngleRadAt(rep.targetProgress, if (delta >= 0f) 1 else -1)
                        updatedRepairTrains.add(
                            rep.copy(
                                currentProgress = rep.targetProgress,
                                phase = RepairTrainPhase.WORKING,
                                workRemainingSec = 4.5f,
                                x = p.x,
                                y = p.y,
                                angleRad = ang,
                            )
                        )
                    } else {
                        val dir = if (delta >= 0f) 1 else -1
                        val nextProg = (rep.currentProgress + dir * step).coerceIn(0f, 1f)
                        val p = corridor.positionAt(nextProg)
                        val ang = corridor.headingAngleRadAt(nextProg, dir)
                        updatedRepairTrains.add(
                            rep.copy(currentProgress = nextProg, x = p.x, y = p.y, angleRad = ang)
                        )
                    }
                }
                RepairTrainPhase.WORKING -> {
                    val rem = rep.workRemainingSec - dt
                    if (rem <= 0f) {
                        integrity = (integrity + 6).coerceAtMost(100)
                        if (rep.targetTrainId != null) {
                            trains = trains.map { t ->
                                if (t.id == rep.targetTrainId && t.status == TrainStatus.DAMAGED) {
                                    t.copy(
                                        status = TrainStatus.STOPPED,
                                        commandedStop = true,
                                        damagedTimerSec = 0f,
                                        speedFraction = 0f,
                                    )
                                } else {
                                    t
                                }
                            }
                        }
                        newImpacts.add(
                            ImpactEvent(
                                id = nextEntityId++,
                                x = rep.x,
                                y = rep.y,
                                radius = 0.08f,
                                isTrainHit = false,
                                label = "РЕМПОТЯГ: ВІДНОВЛЕНО +6%",
                            )
                        )
                        updatedRepairTrains.add(rep.copy(phase = RepairTrainPhase.RETURNING, workRemainingSec = 0f))
                    } else {
                        updatedRepairTrains.add(rep.copy(workRemainingSec = rem))
                    }
                }
                RepairTrainPhase.RETURNING -> {
                    val delta = rep.startProgress - rep.currentProgress
                    val step = repairSpeed * 1.15f * dt
                    if (abs(delta) > step + 0.01f) {
                        val dir = if (delta >= 0f) 1 else -1
                        val nextProg = (rep.currentProgress + dir * step).coerceIn(0f, 1f)
                        val p = corridor.positionAt(nextProg)
                        val ang = corridor.headingAngleRadAt(nextProg, dir)
                        updatedRepairTrains.add(
                            rep.copy(currentProgress = nextProg, x = p.x, y = p.y, angleRad = ang)
                        )
                    }
                }
            }
        }

        // 7. Compute 70 km proximity AlertLevel (Yellow for drones, Red for missiles)
        val hasMissileWithin70 = remainingTargets.any {
            it.type == TargetType.MISSILE && it.distanceKm <= UkraineRailMap.ALERT_RADIUS_KM
        }
        val hasDroneWithin70 = remainingTargets.any {
            it.type != TargetType.MISSILE && it.distanceKm <= UkraineRailMap.ALERT_RADIUS_KM
        }
        val nextAlertLevel = when {
            hasMissileWithin70 -> AlertLevel.RED_MISSILE
            hasDroneWithin70 -> AlertLevel.YELLOW_DRONE
            remainingTargets.isNotEmpty() -> AlertLevel.EARLY_WARNING
            else -> AlertLevel.CALM
        }

        if (nextAlertLevel == AlertLevel.RED_MISSILE && state.alertLevel != AlertLevel.RED_MISSILE) {
            alertBanner = "ЧЕРВОНА ТРИВОГА! Ракета увійшла в радіус 70 км"
            alertBannerTimerSec = 3.0f
        } else if (nextAlertLevel == AlertLevel.YELLOW_DRONE &&
            (state.alertLevel == AlertLevel.CALM || state.alertLevel == AlertLevel.EARLY_WARNING)
        ) {
            alertBanner = "ЖОВТА ТРИВОГА! БПЛА увійшов у радіус 70 км"
            alertBannerTimerSec = 2.6f
        }

        // 8. Update city life & traffic dots
        val updatedCities = state.cities.map { city ->
            val cityInfraDamaged = updatedInfra.any { it.cityId == city.settlement.id && it.isDamaged }
            val nextDamagedTimer = if (city.settlement.id in damagedCityIdsThisTick) {
                8.5f
            } else {
                (city.damagedTimerSec - dt).coerceAtLeast(0f)
            }

            val (lights, activity, statusText) = when {
                nextDamagedTimer > 0f || cityInfraDamaged -> Triple(
                    0.45f,
                    0.35f,
                    if (city.settlement.isVillage) "Аварійні роботи в селі" else "Аварійний режим • Ремонт мосту/ТЕС",
                )
                nextAlertLevel == AlertLevel.RED_MISSILE -> Triple(
                    0.55f,
                    0.20f,
                    if (city.settlement.isVillage) "Укриття • Червона тривога" else "Червона тривога • Мешканці в укритті",
                )
                nextAlertLevel == AlertLevel.YELLOW_DRONE -> Triple(
                    0.82f,
                    0.65f,
                    if (city.settlement.isVillage) "Спостереження • Жовта тривога" else "Жовта тривога • Обережний рух",
                )
                else -> Triple(
                    1.0f,
                    1.0f,
                    if (city.settlement.isVillage) "Спокійне життя • Польові роботи" else "Активне життя • Трамваї та авто",
                )
            }
            city.copy(
                lightsLevel = lights,
                activityLevel = activity,
                statusText = statusText,
                damagedTimerSec = nextDamagedTimer,
            )
        }
        val cityActivityMap = updatedCities.associate { it.settlement.id to it.activityLevel }
        val updatedDots = state.cityTrafficDots.map { dot ->
            val act = cityActivityMap[dot.cityId] ?: 1f
            dot.copy(angleRad = dot.angleRad + dot.angularSpeed * act * dt)
        }

        // 9. Mark threatened trains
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
        val totalPassengersSaved = state.passengersSaved + savedPassengersDelta
        val totalNeutralized = state.threatsNeutralized + neutralizedDelta
        val totalHits = state.hitsTaken + hitsDelta
        val totalElapsedSec = elapsedAccumulatorSec.toInt()
        val gameOver = integrity <= 0

        _uiState.value = state.copy(
            wave = currentWave,
            wavePhase = wavePhase,
            alertLevel = nextAlertLevel,
            phaseRemainingSec = phaseRemainingSec,
            remainingWaveSpawns = remainingWaveSpawns,
            score = totalScore,
            coins = state.coins + earnedCoins,
            totalCoinsEarned = state.totalCoinsEarned + earnedCoins,
            networkIntegrity = integrity,
            trainsSaved = totalSaved,
            passengersSaved = totalPassengersSaved,
            threatsNeutralized = totalNeutralized,
            hitsTaken = totalHits,
            elapsedSeconds = totalElapsedSec,
            isGameOver = gameOver,
            trains = trains,
            autoRepairTrains = updatedRepairTrains,
            cities = updatedCities,
            cityTrafficDots = updatedDots,
            infrastructure = updatedInfra,
            placedPvo = updatedPvo,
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
                difficultyTitle = difficulty.title,
                score = totalScore,
                levelReached = currentWave,
                trainsSaved = totalSaved,
                passengersSaved = totalPassengersSaved,
                threatsNeutralized = totalNeutralized,
                hitsTaken = totalHits,
                coinsEarned = state.totalCoinsEarned + earnedCoins,
                durationSeconds = totalElapsedSec,
            )
        }
    }

    private fun persistShiftResult(
        difficultyTitle: String,
        score: Int,
        levelReached: Int,
        trainsSaved: Int,
        passengersSaved: Int,
        threatsNeutralized: Int,
        hitsTaken: Int,
        coinsEarned: Int,
        durationSeconds: Int,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingResult = true, saveError = null) }
            val result = repository.submitShiftResult(
                difficultyTitle = difficultyTitle,
                score = score,
                levelReached = levelReached,
                trainsSaved = trainsSaved,
                passengersSaved = passengersSaved,
                threatsNeutralized = threatsNeutralized,
                hitsTaken = hitsTaken,
                coinsEarned = coinsEarned,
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
        infrastructure: List<InfrastructureObject>,
    ): AerialTarget {
        val targetType = chooseTargetTypeForWave(wave)
        val edgeRoll = Random.nextFloat()
        // Spawn out at +100..150 km outside the rail/city bounds so players see targets in advance!
        val spawnPos = when {
            edgeRoll < 0.44f -> Offset(Random.nextFloat().coerceIn(-0.04f, 1.06f), -0.15f)
            edgeRoll < 0.80f -> Offset(1.16f, Random.nextFloat().coerceIn(-0.04f, 0.96f))
            else -> Offset(Random.nextFloat().coerceIn(0.28f, 1.08f), 1.15f)
        }

        val speedScale = difficulty.targetSpeedMultiplier * (1f + (wave - 1) * 0.05f)
        val speed = targetType.baseSpeed * speedScale

        val roll = Random.nextFloat()
        val aimKind = when {
            roll < 0.46f -> TargetAimKind.TRAIN
            roll < 0.78f && infrastructure.isNotEmpty() -> TargetAimKind.INFRASTRUCTURE
            else -> TargetAimKind.TRANSIT
        }

        return when (aimKind) {
            TargetAimKind.TRAIN -> {
                val chosenTrain = trains.random()
                val corridor = UkraineRailMap.corridors.first { it.id == chosenTrain.corridorId }
                val aimPoint: Offset = if (chosenTrain.status == TrainStatus.STOPPED || chosenTrain.status == TrainStatus.DAMAGED) {
                    val ahead = (chosenTrain.progress + chosenTrain.direction * 0.11f).coerceIn(0.06f, 0.94f)
                    corridor.positionAt(ahead)
                } else {
                    val leadProgress = (chosenTrain.progress + chosenTrain.direction * chosenTrain.maxCruiseSpeed * (2.2f + Random.nextFloat() * 0.8f))
                        .coerceIn(0.05f, 0.95f)
                    corridor.positionAt(leadProgress)
                }
                val dx = aimPoint.x - spawnPos.x
                val dy = aimPoint.y - spawnPos.y
                val dist = hypot(dx, dy).coerceAtLeast(0.05f)
                AerialTarget(
                    id = nextEntityId++,
                    type = targetType,
                    aimKind = TargetAimKind.TRAIN,
                    x = spawnPos.x,
                    y = spawnPos.y,
                    vx = (dx / dist) * speed,
                    vy = (dy / dist) * speed,
                    targetX = aimPoint.x,
                    targetY = aimPoint.y,
                    targetTrainId = chosenTrain.id,
                    distanceKm = dist * UkraineRailMap.KM_PER_UNIT,
                    hp = targetType.maxHp,
                    maxHp = targetType.maxHp,
                )
            }
            TargetAimKind.INFRASTRUCTURE -> {
                val chosenInfra = infrastructure.random()
                val dx = chosenInfra.x - spawnPos.x
                val dy = chosenInfra.y - spawnPos.y
                val dist = hypot(dx, dy).coerceAtLeast(0.05f)
                AerialTarget(
                    id = nextEntityId++,
                    type = targetType,
                    aimKind = TargetAimKind.INFRASTRUCTURE,
                    x = spawnPos.x,
                    y = spawnPos.y,
                    vx = (dx / dist) * speed,
                    vy = (dy / dist) * speed,
                    targetX = chosenInfra.x,
                    targetY = chosenInfra.y,
                    targetInfraId = chosenInfra.id,
                    distanceKm = dist * UkraineRailMap.KM_PER_UNIT,
                    hp = targetType.maxHp,
                    maxHp = targetType.maxHp,
                )
            }
            TargetAimKind.TRANSIT -> {
                val randomPoint = Offset(
                    Random.nextFloat().coerceIn(0.14f, 0.86f),
                    Random.nextFloat().coerceIn(0.16f, 0.84f),
                )
                val dx = randomPoint.x - spawnPos.x
                val dy = randomPoint.y - spawnPos.y
                val dist = hypot(dx, dy).coerceAtLeast(0.05f)
                AerialTarget(
                    id = nextEntityId++,
                    type = targetType,
                    aimKind = TargetAimKind.TRANSIT,
                    x = spawnPos.x,
                    y = spawnPos.y,
                    vx = (dx / dist) * speed,
                    vy = (dy / dist) * speed,
                    targetX = randomPoint.x,
                    targetY = randomPoint.y,
                    distanceKm = dist * UkraineRailMap.KM_PER_UNIT,
                    hp = targetType.maxHp,
                    maxHp = targetType.maxHp,
                )
            }
        }
    }

    private fun computeNearestAssetDistanceKm(
        x: Float,
        y: Float,
        trains: List<TrainState>,
        cities: List<CityLifeState>,
        infra: List<InfrastructureObject>,
    ): Float {
        var minNorm = 10f
        for (t in trains) {
            minNorm = minOf(minNorm, hypot(t.x - x, t.y - y))
        }
        for (c in cities) {
            minNorm = minOf(minNorm, hypot(c.settlement.x - x, c.settlement.y - y))
        }
        for (i in infra) {
            minNorm = minOf(minNorm, hypot(i.x - x, i.y - y))
        }
        return minNorm * UkraineRailMap.KM_PER_UNIT
    }

    private fun createAutoRepairTrain(
        corridorId: String,
        targetProgress: Float,
        targetTrainId: String?,
    ): AutoRepairTrain {
        val corridor = UkraineRailMap.corridors.first { it.id == corridorId }
        val startProg = if (targetProgress <= 0.5f) 0f else 1f
        val pos = corridor.positionAt(startProg)
        val dir = if (targetProgress >= startProg) 1 else -1
        return AutoRepairTrain(
            id = nextEntityId++,
            corridorId = corridorId,
            startProgress = startProg,
            targetProgress = targetProgress.coerceIn(0.04f, 0.96f),
            currentProgress = startProg,
            phase = RepairTrainPhase.DISPATCHING,
            workRemainingSec = 4.5f,
            x = pos.x,
            y = pos.y,
            angleRad = corridor.headingAngleRadAt(startProg, dir),
            targetTrainId = targetTrainId,
        )
    }

    private fun nearestProgressOnCorridor(corridor: RailwayCorridor, point: Offset): Pair<Float, Float> {
        var bestProg = 0.5f
        var bestDist = Float.MAX_VALUE
        for (step in 0..24) {
            val p = step / 24f
            val pt = corridor.positionAt(p)
            val d = hypot(pt.x - point.x, pt.y - point.y)
            if (d < bestDist) {
                bestDist = d
                bestProg = p
            }
        }
        return bestProg to bestDist
    }

    private fun chooseTargetTypeForWave(wave: Int): TargetType {
        val r = Random.nextFloat()
        return when (wave) {
            1 -> TargetType.SHAHED_UAV
            2 -> if (r < 0.55f) TargetType.SHAHED_UAV else TargetType.JET_UAV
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
                passengerCount = (corridor.basePassengers + Random.nextInt(-30, 50)).coerceAtLeast(120),
                delayMinutes = 0f,
                commandedStop = false,
                status = TrainStatus.MOVING,
                x = pos.x,
                y = pos.y,
                angleRad = angle,
            )
        }
    }

    private fun createTrafficDots(cities: List<CityLifeState>): List<CityTrafficDot> {
        val dots = mutableListOf<CityTrafficDot>()
        cities.filter { !it.settlement.isVillage }.forEachIndexed { idx, city ->
            val count = if (city.settlement.id in setOf("kyiv", "kharkiv", "dnipro", "odesa", "lviv")) 4 else 2
            repeat(count) { i ->
                dots.add(
                    CityTrafficDot(
                        cityId = city.settlement.id,
                        angleRad = (i * 1.6f + idx * 0.7f),
                        angularSpeed = (1.1f + (i % 3) * 0.45f) * if (i % 2 == 0) 1f else -1f,
                        orbitRadius = 0.015f + (i % 2) * 0.009f,
                        isTram = i == 0,
                    )
                )
            }
        }
        return dots
    }

    private fun clampCamera(x: Float, y: Float, scale: Float): Pair<Float, Float> {
        if (scale <= 1.01f) return 0.5f to 0.46f
        val halfSpan = 0.58f / scale
        return x.coerceIn(halfSpan - 0.10f, 1.10f - halfSpan) to y.coerceIn(halfSpan - 0.10f, 1.10f - halfSpan)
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
        const val STARTING_COINS = 120
    }
}
