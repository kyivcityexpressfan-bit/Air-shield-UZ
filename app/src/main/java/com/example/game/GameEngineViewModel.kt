package com.example.game

import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.TacticalSoundEngine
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

    private val soundEngine = TacticalSoundEngine()
    private var loopJob: Job? = null
    private var nextEntityId = 1L
    private var spawnTimerSec = 1.6f
    private var supplyDropTimerSec = 14f
    private var elapsedAccumulatorSec = 0f
    private var scoreAccumulator = 0f
    private var coinAccumulator = 0f
    private var alertBannerTimerSec = 0f
    private var waveBannerTimerSec = 0f
    private val evacAccumulators = mutableMapOf<String, Float>()

    fun openDifficultyPicker() {
        loopJob?.cancel()
        _uiState.update { it.copy(showDifficultyPicker = true, isPaused = false, isGameOver = false) }
    }

    fun startNewShift(difficulty: DifficultyLevel = _uiState.value.difficulty) {
        loopJob?.cancel()
        nextEntityId = 1L
        spawnTimerSec = 1.6f
        supplyDropTimerSec = 13f
        elapsedAccumulatorSec = 0f
        scoreAccumulator = 0f
        coinAccumulator = 0f
        alertBannerTimerSec = 0f
        waveBannerTimerSec = 3.2f
        evacAccumulators.clear()

        val startClock = 480f // 08:00
        val initialTrains = createTrainsForDifficulty(difficulty, startClock)
        val activeCities = UkraineRailMap.settlements
            .filter { it.minDifficulty.ordinal <= difficulty.ordinal }
            .map { CityLifeState(settlement = it) }
        val trafficDots = createTrafficDots(activeCities)
        val activeInfra = UkraineRailMap.infrastructure
            .filter { it.minDifficulty.ordinal <= difficulty.ordinal }
            .map { it.copy(hp = it.maxHp, repairTimerSec = 0f) }
        val isSandbox = difficulty == DifficultyLevel.SANDBOX
        val wave1Spawns = waveSpawnCount(wave = 1, difficulty = difficulty)
        val wave1RailBudget = railStrikeBudgetForWave(wave = 1, maxSpawns = wave1Spawns)
        val prevTheme = _uiState.value.radarTheme
        val prevMuted = _uiState.value.isMuted

        val initialLog = listOf(
            RadioLogEntry(
                id = nextEntityId++,
                timeStr = formatGameClock(startClock),
                message = if (isSandbox) "Пісочниця активована • Усі 15 маршрутів на зв'язку" else "Зміну відкрито • Радар +100 км онлайн",
                isUrgent = false,
            )
        )

        _uiState.value = GameUiState(
            difficulty = difficulty,
            showDifficultyPicker = false,
            wave = 1,
            wavePhase = WavePhase.ALERT,
            alertLevel = AlertLevel.CALM,
            phaseRemainingSec = 0f,
            remainingWaveSpawns = if (isSandbox) 0 else wave1Spawns,
            railTargetsBudgetRemaining = wave1RailBudget,
            gameTimeMinutes = startClock,
            score = 0,
            coins = if (isSandbox) SANDBOX_COINS else STARTING_COINS,
            totalCoinsEarned = if (isSandbox) 0 else STARTING_COINS,
            networkIntegrity = 100,
            trains = initialTrains,
            cities = activeCities,
            cityTrafficDots = trafficDots,
            infrastructure = activeInfra,
            selectedTrainId = initialTrains.firstOrNull()?.id,
            armedSandboxTarget = null,
            sandboxAutoWaves = false,
            sandboxGodMode = true,
            sandboxTimeScale = 1f,
            radarTheme = prevTheme,
            isMuted = prevMuted,
            radioLog = initialLog,
            waveBanner = if (isSandbox) {
                "ПІСОЧНИЦЯ • БЕЗЛІМІТ ППО І СПЕЦТЕХНІКИ • ТИЦЬНІТЬ ПО ЦІЛІ ДЛЯ СТРІЛЬБИ"
            } else {
                "ХВИЛЯ 1 • РАДАР +100 КМ • ТИЦЬНІТЬ ПО ЦІЛЯХ ДЛЯ ВОГНЮ МВГ"
            },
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

    fun toggleMute() {
        _uiState.update { state ->
            val next = !state.isMuted
            soundEngine.isMuted = next
            state.copy(isMuted = next)
        }
    }

    fun cycleRadarTheme() {
        _uiState.update { state ->
            val all = RadarTheme.entries
            val next = all[(state.radarTheme.ordinal + 1) % all.size]
            state.copy(radarTheme = next)
        }
    }

    fun dismissSelectedCity() {
        _uiState.update { it.copy(selectedCityId = null) }
    }

    fun dismissSelectedPvo() {
        _uiState.update { it.copy(selectedPvoId = null) }
    }

    fun upgradeSelectedPvo() {
        _uiState.update { state ->
            val pvoId = state.selectedPvoId ?: return@update state
            val pvo = state.placedPvo.firstOrNull { it.id == pvoId } ?: return@update state
            if (pvo.level >= 3) return@update state
            val isSandbox = state.difficulty == DifficultyLevel.SANDBOX
            val cost = pvo.upgradeCost
            if (!isSandbox && state.coins < cost) {
                alertBannerTimerSec = 2.0f
                return@update state.copy(alertBanner = "Для апгрейду потрібно $cost монет")
            }
            soundEngine.playCoin()
            state.copy(
                coins = if (isSandbox) SANDBOX_COINS else state.coins - cost,
                placedPvo = state.placedPvo.map { if (it.id == pvoId) it.copy(level = it.level + 1) else it },
                impacts = state.impacts + ImpactEvent(
                    id = nextEntityId++,
                    x = pvo.x,
                    y = pvo.y,
                    radius = pvo.effectiveRadius * 0.45f,
                    isTrainHit = false,
                    label = "LVL ${pvo.level + 1} ▲",
                ),
            )
        }
    }

    fun sellSelectedPvo() {
        _uiState.update { state ->
            val pvoId = state.selectedPvoId ?: return@update state
            val pvo = state.placedPvo.firstOrNull { it.id == pvoId } ?: return@update state
            val isSandbox = state.difficulty == DifficultyLevel.SANDBOX
            val refund = pvo.sellRefund
            soundEngine.playCoin()
            state.copy(
                coins = if (isSandbox) SANDBOX_COINS else state.coins + refund,
                placedPvo = state.placedPvo.filterNot { it.id == pvoId },
                selectedPvoId = null,
                impacts = state.impacts + ImpactEvent(
                    id = nextEntityId++,
                    x = pvo.x,
                    y = pvo.y,
                    radius = 0.07f,
                    isTrainHit = false,
                    label = if (isSandbox) "ДЕМОНТАЖ" else "+$refund🪙",
                ),
            )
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
            var didStop = true
            val updated = state.trains.map { train ->
                if (train.id != trainId || train.status == TrainStatus.DAMAGED) {
                    train
                } else {
                    val stop = !train.commandedStop
                    didStop = stop
                    train.copy(
                        commandedStop = stop,
                        isBoosted = if (stop) false else train.isBoosted,
                        status = when {
                            stop -> if (train.speedFraction <= 0.02f) TrainStatus.STOPPED else TrainStatus.BRAKING
                            train.stationDwellMinutes > 0f -> TrainStatus.AT_STATION
                            train.isBoosted -> TrainStatus.BOOSTED
                            else -> TrainStatus.MOVING
                        },
                    )
                }
            }
            soundEngine.playTrainCommand(didStop)
            state.copy(trains = updated, selectedTrainId = trainId)
        }
    }

    fun toggleTrainBoost(trainId: String) {
        _uiState.update { state ->
            val updated = state.trains.map { train ->
                if (train.id != trainId || train.status == TrainStatus.DAMAGED) {
                    train
                } else {
                    val nextBoost = !train.isBoosted
                    train.copy(
                        isBoosted = nextBoost,
                        commandedStop = if (nextBoost) false else train.commandedStop,
                        stationDwellMinutes = if (nextBoost) 0f else train.stationDwellMinutes,
                        currentStationName = if (nextBoost) null else train.currentStationName,
                        isTerminusDwell = if (nextBoost) false else train.isTerminusDwell,
                        status = when {
                            nextBoost -> TrainStatus.BOOSTED
                            train.commandedStop -> TrainStatus.STOPPED
                            train.stationDwellMinutes > 0f -> TrainStatus.AT_STATION
                            else -> TrainStatus.MOVING
                        },
                    )
                }
            }
            soundEngine.playTrainCommand(isStop = false)
            state.copy(trains = updated, selectedTrainId = trainId)
        }
    }

    fun emergencyStopAllThreatened() {
        _uiState.update { state ->
            val updated = state.trains.map { train ->
                if (train.isThreatened && train.status != TrainStatus.DAMAGED) {
                    train.copy(
                        commandedStop = true,
                        isBoosted = false,
                        status = if (train.speedFraction <= 0.02f) TrainStatus.STOPPED else TrainStatus.BRAKING,
                    )
                } else {
                    train
                }
            }
            soundEngine.playTrainCommand(isStop = true)
            state.copy(trains = updated)
        }
    }

    fun armSpecialUnit(unit: SpecialUnitType) {
        _uiState.update { state ->
            val cd = state.unitCooldowns[unit] ?: 0f
            if (cd > 0f && state.difficulty != DifficultyLevel.SANDBOX) return@update state
            val nextArmed = if (state.armedUnit == unit) null else unit
            state.copy(armedUnit = nextArmed, armedPvo = null, armedSandboxTarget = null)
        }
    }

    fun armPvo(pvo: PvoDefenseType) {
        _uiState.update { state ->
            val isSandbox = state.difficulty == DifficultyLevel.SANDBOX
            if (!isSandbox && state.coins < pvo.costCoins) {
                alertBannerTimerSec = 2.0f
                return@update state.copy(
                    armedPvo = null,
                    armedUnit = null,
                    armedSandboxTarget = null,
                    alertBanner = "Потрібно ${pvo.costCoins} монет (у вас ${state.coins})",
                )
            }
            val nextArmed = if (state.armedPvo == pvo) null else pvo
            state.copy(armedPvo = nextArmed, armedUnit = null, armedSandboxTarget = null)
        }
    }

    fun armSandboxTarget(targetType: TargetType) {
        _uiState.update { state ->
            if (state.difficulty != DifficultyLevel.SANDBOX) return@update state
            val nextArmed = if (state.armedSandboxTarget == targetType) null else targetType
            state.copy(armedSandboxTarget = nextArmed, armedPvo = null, armedUnit = null)
        }
    }

    fun toggleSandboxAutoWaves() {
        _uiState.update { state ->
            if (state.difficulty != DifficultyLevel.SANDBOX) return@update state
            val nextAuto = !state.sandboxAutoWaves
            waveBannerTimerSec = 2.8f
            if (nextAuto) {
                val spawns = waveSpawnCount(state.wave, DifficultyLevel.SANDBOX)
                state.copy(
                    sandboxAutoWaves = true,
                    wavePhase = WavePhase.ALERT,
                    remainingWaveSpawns = if (state.remainingWaveSpawns > 0) state.remainingWaveSpawns else spawns,
                    railTargetsBudgetRemaining = railStrikeBudgetForWave(state.wave, spawns),
                    waveBanner = "ПІСОЧНИЦЯ • АВТОХВИЛІ УВІМКНЕНО",
                )
            } else {
                state.copy(
                    sandboxAutoWaves = false,
                    remainingWaveSpawns = 0,
                    waveBanner = "ПІСОЧНИЦЯ • АВТОХВИЛІ ВИМКНЕНО (РУЧНИЙ РЕЖИМ)",
                )
            }
        }
    }

    fun toggleSandboxGodMode() {
        _uiState.update { state ->
            if (state.difficulty != DifficultyLevel.SANDBOX) return@update state
            val nextGod = !state.sandboxGodMode
            state.copy(
                sandboxGodMode = nextGod,
                networkIntegrity = if (nextGod) 100 else state.networkIntegrity,
            )
        }
    }

    fun cycleSandboxTimeScale() {
        _uiState.update { state ->
            if (state.difficulty != DifficultyLevel.SANDBOX) return@update state
            val nextScale = when {
                state.sandboxTimeScale < 1.5f -> 2f
                state.sandboxTimeScale < 3.0f -> 4f
                else -> 1f
            }
            state.copy(sandboxTimeScale = nextScale)
        }
    }

    fun spawnSupplyDropNow() {
        _uiState.update { state ->
            val drop = createSupplyDrop(state.cities)
            state.copy(supplyDrops = state.supplyDrops + drop)
        }
    }

    fun triggerSandboxWaveNow() {
        _uiState.update { state ->
            if (state.difficulty != DifficultyLevel.SANDBOX || state.trains.isEmpty()) return@update state
            val newTargets = (1..4).map { idx ->
                spawnAerialTarget(
                    wave = state.wave + 1,
                    difficulty = DifficultyLevel.SANDBOX,
                    trains = state.trains,
                    cities = state.cities,
                    infrastructure = state.infrastructure,
                    remainingSpawns = 5 - idx,
                    railBudgetRemaining = if (idx == 1) 1 else 0,
                ).first
            }
            soundEngine.playAlert(isRed = true)
            waveBannerTimerSec = 2.6f
            state.copy(
                targets = state.targets + newTargets,
                waveBanner = "ПІСОЧНИЦЯ • ЗАЛП ХВИЛІ (+4 ЦІЛІ)",
            )
        }
    }

    fun clearSandboxSky() {
        _uiState.update { state ->
            if (state.difficulty != DifficultyLevel.SANDBOX) return@update state
            alertBannerTimerSec = 2.0f
            state.copy(
                targets = emptyList(),
                impacts = emptyList(),
                beams = emptyList(),
                remainingWaveSpawns = 0,
                alertLevel = AlertLevel.CALM,
                alertBanner = "ПІСОЧНИЦЯ • НЕБО ОЧИЩЕНО",
            )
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
        if (state.difficulty == DifficultyLevel.SANDBOX && state.armedSandboxTarget != null) {
            spawnManualSandboxTargetAt(state.armedSandboxTarget, mapX, mapY)
            return
        }

        // 1. Collect Supply Drop crate if tapped
        val tappedDrop = state.supplyDrops.minByOrNull { hypot(it.x - mapX, it.y - mapY) }
        if (tappedDrop != null && hypot(tappedDrop.x - mapX, tappedDrop.y - mapY) <= 0.075f) {
            soundEngine.playCoin()
            val isSandbox = state.difficulty == DifficultyLevel.SANDBOX
            _uiState.update { s ->
                s.copy(
                    supplyDrops = s.supplyDrops.filterNot { it.id == tappedDrop.id },
                    coins = if (isSandbox) SANDBOX_COINS else s.coins + tappedDrop.coinsReward,
                    totalCoinsEarned = if (isSandbox) 0 else s.totalCoinsEarned + tappedDrop.coinsReward,
                    networkIntegrity = (s.networkIntegrity + tappedDrop.integrityReward).coerceAtMost(100),
                    score = s.score + 80,
                    impacts = s.impacts + ImpactEvent(
                        id = nextEntityId++,
                        x = tappedDrop.x,
                        y = tappedDrop.y,
                        radius = 0.09f,
                        isTrainHit = false,
                        label = tappedDrop.label,
                    ),
                    radioLog = appendRadioLog(
                        s.radioLog,
                        s.gameTimeMinutes,
                        "Волонтерський дрон доставив допомогу: ${tappedDrop.label}",
                        isUrgent = false,
                    ),
                )
            }
            return
        }

        // 2. Tap aerial target directly to fire manual MVB interceptor burst!
        val targetThreshold = 0.085f / state.difficulty.mapScale.coerceAtLeast(1f) + 0.03f
        val tappedTarget = state.targets.minByOrNull { hypot(it.x - mapX, it.y - mapY) }
        if (tappedTarget != null && hypot(tappedTarget.x - mapX, tappedTarget.y - mapY) <= targetThreshold) {
            fireManualShotAtTarget(tappedTarget.id)
            return
        }

        // 3. Tap train to Stop / Go
        val hitThreshold = 0.085f / state.difficulty.mapScale.coerceAtLeast(1f) + 0.025f
        val nearestTrain = state.trains.minByOrNull { hypot(it.x - mapX, it.y - mapY) }
        if (nearestTrain != null && hypot(nearestTrain.x - mapX, nearestTrain.y - mapY) <= hitThreshold) {
            toggleTrainStop(nearestTrain.id)
            return
        }

        // 4. Tap placed PVO to inspect / upgrade / sell
        val nearestPvo = state.placedPvo.minByOrNull { hypot(it.x - mapX, it.y - mapY) }
        if (nearestPvo != null && hypot(nearestPvo.x - mapX, nearestPvo.y - mapY) <= 0.06f) {
            _uiState.update { it.copy(selectedPvoId = nearestPvo.id, selectedCityId = null) }
            return
        }

        // 5. Tap city for life/infra status
        val nearestCity = state.cities.minByOrNull { hypot(it.settlement.x - mapX, it.settlement.y - mapY) }
        if (nearestCity != null && hypot(nearestCity.settlement.x - mapX, nearestCity.settlement.y - mapY) <= hitThreshold) {
            _uiState.update { it.copy(selectedCityId = nearestCity.settlement.id, selectedPvoId = null) }
        } else if (state.selectedCityId != null || state.selectedPvoId != null) {
            _uiState.update { it.copy(selectedCityId = null, selectedPvoId = null) }
        }
    }

    private fun fireManualShotAtTarget(targetId: Long) {
        _uiState.update { state ->
            val isSandbox = state.difficulty == DifficultyLevel.SANDBOX
            if (!isSandbox && state.manualFireCooldownSec > 0f) return@update state
            val target = state.targets.firstOrNull { it.id == targetId } ?: return@update state

            val shooterOffset = state.placedPvo
                .minByOrNull { hypot(it.x - target.x, it.y - target.y) }
                ?.let { Offset(it.x, it.y) }
                ?: state.cities
                    .minByOrNull { hypot(it.settlement.x - target.x, it.settlement.y - target.y) }
                    ?.let { Offset(it.settlement.x, it.settlement.y) }
                ?: Offset(0.5f, 0.46f)

            val manualDmg = 0.65f
            val newHp = target.hp - manualDmg
            val beam = InterceptorBeam(
                id = nextEntityId++,
                fromX = shooterOffset.x,
                fromY = shooterOffset.y,
                toX = target.x,
                toY = target.y,
                isMissileDefense = target.type == TargetType.MISSILE,
            )

            soundEngine.playShot(target.type == TargetType.MISSILE)

            if (newHp <= 0f) {
                val nextCombo = state.comboStreak + 1
                val comboMult = comboBonusMultiplier(nextCombo)
                val pts = (target.type.rewardIntercept * state.difficulty.scoreMultiplier * comboMult).toInt()
                val coinBonus = if (nextCombo >= 3) 4 else 0
                val totalCoins = target.type.coinReward + coinBonus
                soundEngine.playExplosion(isHit = false)
                soundEngine.playCoin()
                state.copy(
                    targets = state.targets.filterNot { it.id == targetId },
                    beams = state.beams + beam,
                    impacts = state.impacts + ImpactEvent(
                        id = nextEntityId++,
                        x = target.x,
                        y = target.y,
                        radius = target.type.blastRadius * 0.8f,
                        isTrainHit = false,
                        label = if (nextCombo >= 2) "x$nextCombo ЗБИТО! +$totalCoins🪙" else "ЗБИТО! +$totalCoins🪙",
                    ),
                    comboStreak = nextCombo,
                    maxComboStreak = maxOf(state.maxComboStreak, nextCombo),
                    threatsNeutralized = state.threatsNeutralized + 1,
                    score = state.score + pts,
                    coins = if (isSandbox) SANDBOX_COINS else state.coins + totalCoins,
                    totalCoinsEarned = if (isSandbox) 0 else state.totalCoinsEarned + totalCoins,
                    manualFireCooldownSec = if (isSandbox) 0.1f else 0.85f,
                )
            } else {
                state.copy(
                    targets = state.targets.map { if (it.id == targetId) it.copy(hp = newHp) else it },
                    beams = state.beams + beam,
                    manualFireCooldownSec = if (isSandbox) 0.1f else 0.85f,
                )
            }
        }
    }

    private fun spawnManualSandboxTargetAt(type: TargetType, mapX: Float, mapY: Float) {
        val state = _uiState.value
        val edgeRoll = Random.nextFloat()
        val spawnPos = when {
            edgeRoll < 0.44f -> Offset(Random.nextFloat().coerceIn(-0.04f, 1.06f), -0.15f)
            edgeRoll < 0.80f -> Offset(1.16f, Random.nextFloat().coerceIn(-0.04f, 0.96f))
            else -> Offset(Random.nextFloat().coerceIn(0.28f, 1.08f), 1.15f)
        }
        val speed = type.baseSpeed * state.difficulty.targetSpeedMultiplier

        val nearTrain = state.trains.minByOrNull { hypot(it.x - mapX, it.y - mapY) }
            ?.takeIf { hypot(it.x - mapX, it.y - mapY) <= 0.07f }
        val nearInfra = if (nearTrain == null) {
            state.infrastructure.minByOrNull { hypot(it.x - mapX, it.y - mapY) }
                ?.takeIf { hypot(it.x - mapX, it.y - mapY) <= 0.06f }
        } else null
        val nearCity = if (nearTrain == null && nearInfra == null) {
            state.cities.filter { !it.settlement.isVillage }
                .minByOrNull { hypot(it.settlement.x - mapX, it.settlement.y - mapY) }
                ?.takeIf { hypot(it.settlement.x - mapX, it.settlement.y - mapY) <= 0.06f }
        } else null

        val tx: Float
        val ty: Float
        val aimKind: TargetAimKind
        when {
            nearTrain != null -> {
                tx = nearTrain.x
                ty = nearTrain.y
                aimKind = TargetAimKind.TRAIN
            }
            nearInfra != null -> {
                tx = nearInfra.x
                ty = nearInfra.y
                aimKind = TargetAimKind.INFRASTRUCTURE
            }
            nearCity != null -> {
                tx = nearCity.settlement.x
                ty = nearCity.settlement.y
                aimKind = TargetAimKind.CITY
            }
            else -> {
                tx = mapX.coerceIn(-0.04f, 1.04f)
                ty = mapY.coerceIn(-0.04f, 1.04f)
                aimKind = TargetAimKind.TRANSIT
            }
        }

        val dx = tx - spawnPos.x
        val dy = ty - spawnPos.y
        val dist = hypot(dx, dy).coerceAtLeast(0.05f)
        val newTarget = AerialTarget(
            id = nextEntityId++,
            type = type,
            aimKind = aimKind,
            x = spawnPos.x,
            y = spawnPos.y,
            vx = (dx / dist) * speed,
            vy = (dy / dist) * speed,
            targetX = tx,
            targetY = ty,
            targetTrainId = nearTrain?.id,
            targetCityId = nearCity?.settlement?.id,
            targetInfraId = nearInfra?.id,
            distanceKm = dist * UkraineRailMap.KM_PER_UNIT,
            hp = type.maxHp,
            maxHp = type.maxHp,
        )
        _uiState.update { it.copy(targets = it.targets + newTarget) }
    }

    private fun placePermanentPvoAt(mapX: Float, mapY: Float) {
        val state = _uiState.value
        val pvoType = state.armedPvo ?: return
        val isSandbox = state.difficulty == DifficultyLevel.SANDBOX
        if (!isSandbox && state.coins < pvoType.costCoins) {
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
            coins = if (isSandbox) SANDBOX_COINS else state.coins - pvoType.costCoins,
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
            this[armed] = if (state.difficulty == DifficultyLevel.SANDBOX) 0f else armed.cooldownSec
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

    private fun stepSimulation(rawDt: Float) {
        val state = _uiState.value
        val difficulty = state.difficulty
        val isSandbox = difficulty == DifficultyLevel.SANDBOX
        val dt = if (isSandbox) rawDt * state.sandboxTimeScale else rawDt

        elapsedAccumulatorSec += dt
        // 1 real second = 1 in-game minute (cleanly aligns 10-min terminus & 1-3 min station stops)
        val nextGameTimeMinutes = (state.gameTimeMinutes + dt) % 1440f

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

        // 1. Trains movement, station dwells (10m terminus / 1-3m intermediate), boost, and delay tracking
        val waveSpeedBoost = 1f + (state.wave - 1) * 0.035f
        var movingTrainCount = 0
        var trains = state.trains.map { train ->
            val corridor = UkraineRailMap.corridors.first { it.id == train.corridorId }
            val brakeRate = if (train.category == TrainCategory.ELEKTRYCHKA) 2.2f else 1.55f
            val accelRate = if (train.category == TrainCategory.ELEKTRYCHKA) 1.25f else 0.95f

            var nextStatus = train.status
            var nextDamagedTimer = train.damagedTimerSec
            var nextSpeedFraction = train.speedFraction
            var nextCommandedStop = train.commandedStop
            var nextBoosted = train.isBoosted
            var nextDelay = train.delayMinutes
            var nextDwell = train.stationDwellMinutes
            var nextStationName = train.currentStationName
            var nextIsTerminus = train.isTerminusDwell
            var nextLastStopProg = train.lastServedStopProgress
            var nextProgress = train.progress
            var nextDir = train.direction
            var nextPassengers = train.passengerCount
            var nextEvacuated = train.evacuatedPassengers
            var nextLegStart = train.legStartGameMinutes

            if (nextStatus == TrainStatus.DAMAGED) {
                nextDamagedTimer = (nextDamagedTimer - dt).coerceAtLeast(0f)
                nextSpeedFraction = 0f
                nextBoosted = false
                nextDelay += 1.6f * dt
                if (nextDamagedTimer <= 0f) {
                    nextStatus = TrainStatus.STOPPED
                    nextCommandedStop = true
                }
            } else if (nextCommandedStop) {
                nextBoosted = false
                nextSpeedFraction = (nextSpeedFraction - brakeRate * dt).coerceAtLeast(0f)
                nextStatus = if (nextSpeedFraction <= 0.015f) TrainStatus.STOPPED else TrainStatus.BRAKING
                nextDelay += 1.0f * dt
            } else if (nextDwell > 0f) {
                nextSpeedFraction = 0f
                nextDwell = (nextDwell - dt).coerceAtLeast(0f)
                nextStatus = TrainStatus.AT_STATION
                if (nextDwell <= 0f) {
                    if (nextIsTerminus) {
                        nextPassengers = (corridor.basePassengers + Random.nextInt(-35, 55)).coerceAtLeast(140)
                        nextEvacuated = 0
                        nextLegStart = nextGameTimeMinutes
                    } else if (nextPassengers < corridor.basePassengers / 2 && state.alertLevel == AlertLevel.CALM) {
                        nextPassengers = (nextPassengers + 85).coerceAtMost(corridor.basePassengers)
                    }
                    nextStationName = null
                    nextIsTerminus = false
                    nextStatus = if (nextBoosted) TrainStatus.BOOSTED else TrainStatus.MOVING
                }
            } else {
                val targetSpeedFrac = 1f
                nextSpeedFraction = (nextSpeedFraction + accelRate * dt).coerceAtMost(targetSpeedFrac)
                nextStatus = if (nextBoosted) TrainStatus.BOOSTED else TrainStatus.MOVING
                movingTrainCount++
                if (nextBoosted && nextDelay > 0f) {
                    nextDelay = (nextDelay - 0.55f * dt).coerceAtLeast(0f)
                } else if (nextSpeedFraction > 0.85f && nextDelay > 0f) {
                    nextDelay = (nextDelay - 0.14f * dt).coerceAtLeast(0f)
                }

                val boostMult = if (nextBoosted) 1.48f else 1.0f
                val prevProgress = train.progress
                val candidateProgress = prevProgress + nextDir * train.maxCruiseSpeed * waveSpeedBoost * nextSpeedFraction * boostMult * dt

                // Check intermediate scheduled stops (1-3 in-game minutes)
                val crossedStop = corridor.stops.firstOrNull { stop ->
                    !stop.isTerminus &&
                        abs(stop.progress - nextLastStopProg) > 0.04f &&
                        if (nextDir > 0) {
                            prevProgress < stop.progress && candidateProgress >= stop.progress
                        } else {
                            prevProgress > stop.progress && candidateProgress <= stop.progress
                        }
                }

                if (crossedStop != null) {
                    nextProgress = crossedStop.progress
                    nextDwell = crossedStop.dwellMinutes.toFloat()
                    nextStationName = crossedStop.stationName
                    nextIsTerminus = false
                    nextLastStopProg = crossedStop.progress
                    nextSpeedFraction = 0f
                    nextBoosted = false
                    nextStatus = TrainStatus.AT_STATION
                } else if (candidateProgress >= 1f) {
                    val endStop = corridor.stops.last()
                    nextProgress = 1f
                    nextDir = -1
                    nextDwell = endStop.dwellMinutes.toFloat() // 10 game minutes at terminus
                    nextStationName = endStop.stationName
                    nextIsTerminus = true
                    nextLastStopProg = endStop.progress
                    nextSpeedFraction = 0f
                    nextBoosted = false
                    nextStatus = TrainStatus.AT_STATION
                } else if (candidateProgress <= 0f) {
                    val startStop = corridor.stops.first()
                    nextProgress = 0f
                    nextDir = 1
                    nextDwell = startStop.dwellMinutes.toFloat() // 10 game minutes at terminus
                    nextStationName = startStop.stationName
                    nextIsTerminus = true
                    nextLastStopProg = startStop.progress
                    nextSpeedFraction = 0f
                    nextBoosted = false
                    nextStatus = TrainStatus.AT_STATION
                } else {
                    nextProgress = candidateProgress
                }
            }

            val pos = corridor.positionAt(nextProgress)
            val angle = corridor.headingAngleRadAt(nextProgress, nextDir)
            val (nextStopName, nextEtaMin) = computeNextStopEta(
                corridor = corridor,
                progress = nextProgress,
                direction = nextDir,
                dwellRemaining = nextDwell,
                isBoosted = nextBoosted,
            )

            train.copy(
                progress = nextProgress,
                direction = nextDir,
                speedFraction = nextSpeedFraction,
                passengerCount = nextPassengers,
                evacuatedPassengers = nextEvacuated,
                delayMinutes = nextDelay,
                commandedStop = nextCommandedStop,
                isBoosted = nextBoosted,
                status = nextStatus,
                stationDwellMinutes = nextDwell,
                currentStationName = nextStationName,
                isTerminusDwell = nextIsTerminus,
                lastServedStopProgress = nextLastStopProg,
                legStartGameMinutes = nextLegStart,
                nextStationName = nextStopName,
                etaToNextStationMinutes = nextEtaMin,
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

        // 3. Wave & 15-second break state machine (Cities primary, 1-3 targets aimed at rail per wave)
        var currentWave = state.wave
        var wavePhase = state.wavePhase
        var phaseRemainingSec = state.phaseRemainingSec
        var remainingWaveSpawns = state.remainingWaveSpawns
        var railBudget = state.railTargetsBudgetRemaining
        var bonusScore = 0
        var integrity = state.networkIntegrity
        val spawnedTargets = mutableListOf<AerialTarget>()

        if (!isSandbox || state.sandboxAutoWaves) {
            when (wavePhase) {
                WavePhase.ALERT -> {
                    if (remainingWaveSpawns > 0) {
                        spawnTimerSec -= dt
                        if (spawnTimerSec <= 0f && trains.isNotEmpty()) {
                            val (target, usedRailBudget) = spawnAerialTarget(
                                wave = currentWave,
                                difficulty = difficulty,
                                trains = trains,
                                cities = state.cities,
                                infrastructure = state.infrastructure,
                                remainingSpawns = remainingWaveSpawns,
                                railBudgetRemaining = railBudget,
                            )
                            spawnedTargets.add(target)
                            if (usedRailBudget) railBudget = (railBudget - 1).coerceAtLeast(0)
                            remainingWaveSpawns--
                            val baseInterval = when (difficulty) {
                                DifficultyLevel.EASY -> (3.3f - (currentWave - 1) * 0.20f).coerceAtLeast(1.75f)
                                DifficultyLevel.MEDIUM -> (2.7f - (currentWave - 1) * 0.18f).coerceAtLeast(1.35f)
                                DifficultyLevel.HARD, DifficultyLevel.SANDBOX -> (2.1f - (currentWave - 1) * 0.16f).coerceAtLeast(1.05f)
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
                        railBudget = railStrikeBudgetForWave(currentWave, remainingWaveSpawns)
                        spawnTimerSec = 1.2f
                        waveBanner = when (currentWave) {
                            2 -> "ХВИЛЯ 2 • БПЛА ТА РЕАКТИВНІ ПО МІСТАХ І ЖД"
                            3 -> "ХВИЛЯ 3 • РАКЕТИ Й ДРОНИ НА МІСТА (1-3 НА ЖД)"
                            else -> "ХВИЛЯ $currentWave • МАСОВАНА АТАКА ПО МІСТАХ І ЖД"
                        }
                        waveBannerTimerSec = 3.5f
                    }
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

            // 4a. Permanent coin-bought PVO turrets (with upgrade level multipliers!)
            for (pvo in state.placedPvo) {
                val dist = hypot(pvo.x - target.x, pvo.y - target.y)
                if (dist <= pvo.effectiveRadius) {
                    if (pvo.type.slowFactor < 1f && target.type != TargetType.MISSILE) {
                        slowFactor = minOf(slowFactor, pvo.type.slowFactor)
                    }
                    val baseDps = when (target.type) {
                        TargetType.SHAHED_UAV -> pvo.type.dpsShahed
                        TargetType.JET_UAV -> pvo.type.dpsJet
                        TargetType.MISSILE -> pvo.type.dpsMissile
                    }
                    val dps = baseDps * pvo.dpsMultiplier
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
                val cReward = target.type.coinReward
                actionScore += (target.type.rewardIntercept * difficulty.scoreMultiplier * comboBonusMultiplier(state.comboStreak + neutralizedDelta)).toInt()
                earnedCoins += cReward
                if (killerPvoId != null) {
                    pvoKillCounts[killerPvoId] = (pvoKillCounts[killerPvoId] ?: 0) + 1
                }
                soundEngine.playExplosion(isHit = false)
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
                    soundEngine.playExplosion(isHit = true)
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
                    soundEngine.playExplosion(isHit = true)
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
                        val pts = (target.type.rewardSave * difficulty.scoreMultiplier * comboBonusMultiplier(state.comboStreak + savedDelta)).toInt()
                        val cReward = target.type.coinReward + 8
                        actionScore += pts
                        earnedCoins += cReward
                        soundEngine.playCoin()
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
                } else if (target.isAimedAtCity) {
                    val cityId = target.targetCityId
                    val hitCity = state.cities.firstOrNull { it.settlement.id == cityId }
                    if (cityId != null) damagedCityIdsThisTick.add(cityId)
                    val cityNetDmg = (target.type.damage / 3).coerceAtLeast(4)
                    hitsDelta++
                    integrity = (integrity - cityNetDmg).coerceAtLeast(0)
                    shake = 0.65f
                    soundEngine.playExplosion(isHit = true)
                    val cityName = hitCity?.settlement?.name ?: "Місто"
                    alertBanner = "ПРИЛІТ ПО МІСТУ $cityName (-$cityNetDmg%)"
                    alertBannerTimerSec = 2.8f
                    newImpacts.add(
                        ImpactEvent(
                            id = nextEntityId++,
                            x = target.targetX,
                            y = target.targetY,
                            radius = target.type.blastRadius * 1.1f,
                            isTrainHit = true,
                            label = "УДАР: $cityName",
                        )
                    )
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
                val nextTrail = if (target.trail.isEmpty() || hypot(stepX - target.trail.last().x, stepY - target.trail.last().y) >= 0.015f) {
                    (target.trail + Offset(stepX, stepY)).takeLast(8)
                } else {
                    target.trail
                }
                remainingTargets.add(
                    target.copy(
                        x = stepX,
                        y = stepY,
                        hp = updatedHp,
                        distanceKm = distKm,
                        jammedSlowFactor = slowFactor,
                        trail = nextTrail,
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

        var nextRadioLog = state.radioLog
        if (nextAlertLevel == AlertLevel.RED_MISSILE && state.alertLevel != AlertLevel.RED_MISSILE) {
            alertBanner = "ЧЕРВОНА ТРИВОГА! Ракета увійшла в радіус 70 км"
            alertBannerTimerSec = 3.0f
            soundEngine.playAlert(isRed = true)
            nextRadioLog = appendRadioLog(nextRadioLog, nextGameTimeMinutes, "ЧЕРВОНА ТРИВОГА: ракета в межах 70 км!", isUrgent = true)
        } else if (nextAlertLevel == AlertLevel.YELLOW_DRONE &&
            (state.alertLevel == AlertLevel.CALM || state.alertLevel == AlertLevel.EARLY_WARNING)
        ) {
            alertBanner = "ЖОВТА ТРИВОГА! БПЛА увійшов у радіус 70 км"
            alertBannerTimerSec = 2.6f
            soundEngine.playAlert(isRed = false)
            nextRadioLog = appendRadioLog(nextRadioLog, nextGameTimeMinutes, "Жовта тривога: БПЛА увійшов в периметр 70 км", isUrgent = false)
        }
        if (hitsDelta > 0 && alertBanner != null) {
            nextRadioLog = appendRadioLog(nextRadioLog, nextGameTimeMinutes, alertBanner, isUrgent = true)
        } else if (neutralizedDelta > 0) {
            nextRadioLog = appendRadioLog(nextRadioLog, nextGameTimeMinutes, "ППО збило ціль! Серія: ${state.comboStreak + neutralizedDelta}x", isUrgent = false)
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

        // 9. Mark threatened trains (including city/infra targets flying over or near trains!) & Evacuate passengers
        trains = trains.map { train ->
            val threatening = remainingTargets.filter { t ->
                val distToImpact = hypot(train.x - t.targetX, train.y - t.targetY)
                val distNow = hypot(train.x - t.x, train.y - t.y)
                val distToSegment = distancePointToSegment(
                    px = train.x,
                    py = train.y,
                    ax = t.x,
                    ay = t.y,
                    bx = t.targetX,
                    by = t.targetY,
                )
                (t.isAimedAtTrain && t.targetTrainId == train.id) ||
                    distToImpact <= t.type.blastRadius * 1.55f ||
                    distToSegment <= t.type.blastRadius * 1.35f ||
                    distNow <= t.type.blastRadius * 1.65f
            }
            val minEta = threatening.minOfOrNull { t ->
                val speed = hypot(t.vx, t.vy).coerceAtLeast(0.01f)
                t.distanceToTarget() / speed
            }
            val isThreat = threatening.isNotEmpty()
            val nearbyTarget = isThreat || remainingTargets.any { t -> hypot(train.x - t.x, train.y - t.y) <= 0.14f }
            val isStoppedSafe = train.status == TrainStatus.STOPPED ||
                train.status == TrainStatus.AT_STATION ||
                (train.status == TrainStatus.BRAKING && train.speedFraction < 0.25f)

            var pax = train.passengerCount
            var evacTotal = train.evacuatedPassengers
            var evacNow = false
            if (isStoppedSafe && nearbyTarget && pax > 0) {
                evacNow = true
                val acc = (evacAccumulators[train.id] ?: 0f) + 58f * dt
                val stepEvac = acc.toInt().coerceAtMost(pax)
                evacAccumulators[train.id] = acc - stepEvac
                if (stepEvac > 0) {
                    pax -= stepEvac
                    evacTotal += stepEvac
                    savedPassengersDelta += stepEvac
                    actionScore += stepEvac * 2
                }
            }

            train.copy(
                passengerCount = pax,
                evacuatedPassengers = evacTotal,
                isEvacuating = evacNow,
                isThreatened = isThreat,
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

        // 10. Step volunteer supply drops & manual fire cooldown
        var updatedDrops = state.supplyDrops.mapNotNull { d ->
            val rem = d.remainingSec - dt
            if (rem <= 0f) null else d.copy(remainingSec = rem)
        }
        supplyDropTimerSec -= dt
        if (supplyDropTimerSec <= 0f && updatedDrops.size < 2 && state.cities.isNotEmpty()) {
            updatedDrops = updatedDrops + createSupplyDrop(state.cities)
            supplyDropTimerSec = 17f + Random.nextFloat() * 8f
        }
        val nextManualCd = (state.manualFireCooldownSec - dt).coerceAtLeast(0f)
        val nextCombo = if (hitsDelta > 0) 0 else state.comboStreak + neutralizedDelta + savedDelta
        val nextMaxCombo = maxOf(state.maxComboStreak, nextCombo)

        if (isSandbox && state.sandboxGodMode) {
            integrity = 100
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
            railTargetsBudgetRemaining = railBudget,
            gameTimeMinutes = nextGameTimeMinutes,
            score = totalScore,
            coins = if (isSandbox) SANDBOX_COINS else state.coins + earnedCoins,
            totalCoinsEarned = if (isSandbox) 0 else state.totalCoinsEarned + earnedCoins,
            networkIntegrity = integrity,
            trainsSaved = totalSaved,
            passengersSaved = totalPassengersSaved,
            threatsNeutralized = totalNeutralized,
            hitsTaken = totalHits,
            elapsedSeconds = totalElapsedSec,
            isGameOver = gameOver,
            comboStreak = nextCombo,
            maxComboStreak = nextMaxCombo,
            manualFireCooldownSec = nextManualCd,
            trains = trains,
            autoRepairTrains = updatedRepairTrains,
            cities = updatedCities,
            cityTrafficDots = updatedDots,
            infrastructure = updatedInfra,
            placedPvo = updatedPvo,
            targets = remainingTargets,
            deployedUnits = activeUnits,
            supplyDrops = updatedDrops,
            impacts = agedImpacts,
            beams = agedBeams,
            radioLog = nextRadioLog,
            unitCooldowns = nextCooldowns,
            alertBanner = alertBanner,
            waveBanner = waveBanner,
            screenShake = shake,
        )

        if (gameOver && !state.isGameOver && !isSandbox) {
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

    private fun railStrikeBudgetForWave(wave: Int, maxSpawns: Int): Int {
        val budget = if (wave == 1) Random.nextInt(1, 3) else Random.nextInt(1, 4) // strictly 1..3 per wave
        return budget.coerceAtMost(maxSpawns)
    }

    private fun spawnAerialTarget(
        wave: Int,
        difficulty: DifficultyLevel,
        trains: List<TrainState>,
        cities: List<CityLifeState>,
        infrastructure: List<InfrastructureObject>,
        remainingSpawns: Int,
        railBudgetRemaining: Int,
    ): Pair<AerialTarget, Boolean> {
        val targetType = chooseTargetTypeForWave(wave)
        val edgeRoll = Random.nextFloat()
        // Spawn out at +100..150 km outside the rail/city bounds so players see targets in advance!
        val spawnPos = when {
            edgeRoll < 0.44f -> Offset(Random.nextFloat().coerceIn(-0.04f, 1.06f), -0.15f)
            edgeRoll < 0.80f -> Offset(1.16f, Random.nextFloat().coerceIn(-0.04f, 0.96f))
            else -> Offset(Random.nextFloat().coerceIn(0.28f, 1.08f), 1.15f)
        }

        val speedScale = difficulty.targetSpeedMultiplier * (1f + (wave - 1) * 0.035f)
        val speed = targetType.baseSpeed * speedScale

        // Enforce strictly 1-3 rail strikes per wave; majority of targets fly toward cities & city infrastructure
        val shouldStrikeRail = railBudgetRemaining > 0 &&
            (remainingSpawns <= railBudgetRemaining || Random.nextFloat() < 0.30f)

        val majorCities = cities.filter { !it.settlement.isVillage }
        val aimKind = when {
            shouldStrikeRail -> TargetAimKind.TRAIN
            infrastructure.isNotEmpty() && Random.nextFloat() < 0.42f -> TargetAimKind.INFRASTRUCTURE
            majorCities.isNotEmpty() -> TargetAimKind.CITY
            else -> TargetAimKind.TRANSIT
        }

        val target = when (aimKind) {
            TargetAimKind.TRAIN -> {
                val chosenTrain = trains.random()
                val corridor = UkraineRailMap.corridors.first { it.id == chosenTrain.corridorId }
                val aimPoint: Offset = if (chosenTrain.status == TrainStatus.STOPPED ||
                    chosenTrain.status == TrainStatus.AT_STATION ||
                    chosenTrain.status == TrainStatus.DAMAGED
                ) {
                    val ahead = (chosenTrain.progress + chosenTrain.direction * 0.11f).coerceIn(0.06f, 0.94f)
                    corridor.positionAt(ahead)
                } else {
                    val leadProgress = (chosenTrain.progress + chosenTrain.direction * chosenTrain.maxCruiseSpeed * (3.2f + Random.nextFloat() * 1.1f))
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
            TargetAimKind.CITY -> {
                val chosenCity = majorCities.random()
                val jitterX = (Random.nextFloat() - 0.5f) * 0.025f
                val jitterY = (Random.nextFloat() - 0.5f) * 0.025f
                val tx = (chosenCity.settlement.x + jitterX).coerceIn(0.08f, 0.92f)
                val ty = (chosenCity.settlement.y + jitterY).coerceIn(0.10f, 0.88f)
                val dx = tx - spawnPos.x
                val dy = ty - spawnPos.y
                val dist = hypot(dx, dy).coerceAtLeast(0.05f)
                AerialTarget(
                    id = nextEntityId++,
                    type = targetType,
                    aimKind = TargetAimKind.CITY,
                    x = spawnPos.x,
                    y = spawnPos.y,
                    vx = (dx / dist) * speed,
                    vy = (dy / dist) * speed,
                    targetX = tx,
                    targetY = ty,
                    targetCityId = chosenCity.settlement.id,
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
        return target to (aimKind == TargetAimKind.TRAIN)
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
            DifficultyLevel.HARD, DifficultyLevel.SANDBOX -> 10
        }
        return base + (wave - 1) * 2
    }

    private fun computeNextStopEta(
        corridor: RailwayCorridor,
        progress: Float,
        direction: Int,
        dwellRemaining: Float,
        isBoosted: Boolean,
    ): Pair<String, Int> {
        val ordered = corridor.orderedStops(direction)
        val nextStop = if (direction >= 0) {
            ordered.firstOrNull { it.progress > progress + 0.01f } ?: ordered.last()
        } else {
            ordered.firstOrNull { it.progress < progress - 0.01f } ?: ordered.last()
        }
        val speed = corridor.baseCruiseSpeed * (if (isBoosted) 1.48f else 1.0f)
        val travelMin = abs(nextStop.progress - progress) / speed.coerceAtLeast(0.01f)
        return nextStop.stationName to (dwellRemaining + travelMin).toInt().coerceAtLeast(0)
    }

    private fun createTrainsForDifficulty(difficulty: DifficultyLevel, startClockMinutes: Float): List<TrainState> {
        val activeCorridors = UkraineRailMap.corridors
            .filter { it.minDifficulty.ordinal <= difficulty.ordinal }
            .take(difficulty.maxTrains)

        return activeCorridors.mapIndexed { idx, corridor ->
            val initialProgress = if (idx == 0) 0f else ((idx * 0.23f) + 0.16f) % 0.78f + 0.11f
            val dir = if (idx % 2 == 0) 1 else -1
            val startAtTerminus = idx == 0
            val pos = corridor.positionAt(initialProgress)
            val angle = corridor.headingAngleRadAt(initialProgress, dir)
            val (nextStopName, nextEta) = computeNextStopEta(
                corridor = corridor,
                progress = initialProgress,
                direction = dir,
                dwellRemaining = if (startAtTerminus) 10f else 0f,
                isBoosted = false,
            )
            val legOffsetMin = if (dir > 0) initialProgress / corridor.baseCruiseSpeed else (1f - initialProgress) / corridor.baseCruiseSpeed
            TrainState(
                id = "train_${corridor.id}",
                number = corridor.trainNumber,
                routeName = corridor.routeName,
                category = corridor.category,
                corridorId = corridor.id,
                progress = initialProgress,
                direction = dir,
                speedFraction = if (startAtTerminus) 0f else 1f,
                maxCruiseSpeed = corridor.baseCruiseSpeed,
                passengerCount = (corridor.basePassengers + Random.nextInt(-30, 50)).coerceAtLeast(140),
                delayMinutes = 0f,
                commandedStop = false,
                isBoosted = false,
                status = if (startAtTerminus) TrainStatus.AT_STATION else TrainStatus.MOVING,
                stationDwellMinutes = if (startAtTerminus) 10f else 0f,
                currentStationName = if (startAtTerminus) corridor.stops.first().stationName else null,
                isTerminusDwell = startAtTerminus,
                lastServedStopProgress = if (startAtTerminus) 0f else -1f,
                legStartGameMinutes = startClockMinutes - legOffsetMin,
                nextStationName = nextStopName,
                etaToNextStationMinutes = nextEta,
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

    private fun comboBonusMultiplier(combo: Int): Float =
        (1f + (combo / 3) * 0.25f).coerceAtMost(2.5f)

    private fun createSupplyDrop(cities: List<CityLifeState>): SupplyDrop {
        val anchor = cities.randomOrNull()
        val x = ((anchor?.settlement?.x ?: 0.5f) + (Random.nextFloat() - 0.5f) * 0.14f).coerceIn(0.12f, 0.88f)
        val y = ((anchor?.settlement?.y ?: 0.46f) + (Random.nextFloat() - 0.5f) * 0.14f).coerceIn(0.14f, 0.84f)
        val isRepairDrop = Random.nextFloat() < 0.36f
        return if (isRepairDrop) {
            SupplyDrop(
                id = nextEntityId++,
                x = x,
                y = y,
                coinsReward = 22,
                integrityReward = 12,
                remainingSec = 14f,
                maxSec = 14f,
                label = "📦 +22🪙 +12% Мережа",
            )
        } else {
            SupplyDrop(
                id = nextEntityId++,
                x = x,
                y = y,
                coinsReward = 45,
                integrityReward = 3,
                remainingSec = 14f,
                maxSec = 14f,
                label = "📦 +45🪙 Волонтери",
            )
        }
    }

    private fun appendRadioLog(
        current: List<RadioLogEntry>,
        gameTimeMinutes: Float,
        message: String,
        isUrgent: Boolean,
    ): List<RadioLogEntry> {
        val entry = RadioLogEntry(
            id = nextEntityId++,
            timeStr = formatGameClock(gameTimeMinutes),
            message = message,
            isUrgent = isUrgent,
        )
        return (listOf(entry) + current).take(4)
    }

    override fun onCleared() {
        super.onCleared()
        loopJob?.cancel()
    }

    companion object {
        const val BREAK_DURATION_SEC = 15f
        const val STARTING_COINS = 120
        const val SANDBOX_COINS = 99999
    }
}
