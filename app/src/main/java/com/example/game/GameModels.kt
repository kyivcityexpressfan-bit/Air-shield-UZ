package com.example.game

import androidx.compose.ui.geometry.Offset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

fun formatGameClock(totalMinutes: Float): String {
    val wrapped = ((totalMinutes.toInt() % 1440) + 1440) % 1440
    val hh = wrapped / 60
    val mm = wrapped % 60
    return String.format(Locale.US, "%02d:%02d", hh, mm)
}

enum class DifficultyLevel(
    val title: String,
    val subtitle: String,
    val mapScale: Float,
    val maxTrains: Int,
    val targetSpeedMultiplier: Float,
    val scoreMultiplier: Float,
) {
    EASY(
        title = "Легкий",
        subtitle = "Звичайна мапа • 4 поїзди + міста й села",
        mapScale = 1.0f,
        maxTrains = 4,
        targetSpeedMultiplier = 0.85f,
        scoreMultiplier = 1.0f,
    ),
    MEDIUM(
        title = "Середній",
        subtitle = "Збільшена мапа • 9 поїздів (експреси + електрички)",
        mapScale = 1.6f,
        maxTrains = 9,
        targetSpeedMultiplier = 1.0f,
        scoreMultiplier = 1.3f,
    ),
    HARD(
        title = "Складний",
        subtitle = "Величезна мапа • 15 поїздів, усі міста й мости",
        mapScale = 2.3f,
        maxTrains = 15,
        targetSpeedMultiplier = 1.15f,
        scoreMultiplier = 1.75f,
    ),
    SANDBOX(
        title = "Пісочниця",
        subtitle = "Вільний режим • Безліміт монет, 15 поїздів, ручний спавн цілей",
        mapScale = 1.0f,
        maxTrains = 15,
        targetSpeedMultiplier = 1.0f,
        scoreMultiplier = 0f,
    ),
}

enum class TrainCategory(val badge: String) {
    EXPRESS("ЕКСПР"),
    ELEKTRYCHKA("ЕЛЕКТР"),
}

enum class WavePhase {
    ALERT,
    BREAK,
}

enum class AlertLevel(val label: String) {
    CALM("СПОКІЙНО"),
    EARLY_WARNING("ВИЯВЛЕННЯ >70 км"),
    YELLOW_DRONE("ЖОВТА ТРИВОГА • БПЛА ≤70 км"),
    RED_MISSILE("ЧЕРВОНА ТРИВОГА • РАКЕТА ≤70 км"),
}

enum class RadarTheme(val title: String) {
    NIGHT_RADAR("Нічний"),
    FLIR_THERMAL("Тепловізор"),
    COMMAND_BLUE("Штабний"),
}

data class SettlementNode(
    val id: String,
    val name: String,
    val x: Float,
    val y: Float,
    val isVillage: Boolean,
    val populationLabel: String,
    val minDifficulty: DifficultyLevel = DifficultyLevel.EASY,
)

data class CityLifeState(
    val settlement: SettlementNode,
    val lightsLevel: Float = 1f,
    val activityLevel: Float = 1f,
    val statusText: String = "Жвавий рух • Місто живе",
    val damagedTimerSec: Float = 0f,
)

data class CityTrafficDot(
    val cityId: String,
    val angleRad: Float,
    val angularSpeed: Float,
    val orbitRadius: Float,
    val isTram: Boolean,
)

enum class InfraKind(val title: String) {
    BRIDGE("Міст"),
    POWER_PLANT("ТЕС"),
    DEPOT("Депо"),
    SUBSTATION("Підстанція"),
}

data class InfrastructureObject(
    val id: String,
    val name: String,
    val kind: InfraKind,
    val cityId: String,
    val x: Float,
    val y: Float,
    val hp: Int = 100,
    val maxHp: Int = 100,
    val repairTimerSec: Float = 0f,
    val minDifficulty: DifficultyLevel = DifficultyLevel.EASY,
) {
    val isDamaged: Boolean get() = hp < maxHp
    val isOffline: Boolean get() = hp <= 0
}

data class CorridorStop(
    val stationName: String,
    val progress: Float,
    val dwellMinutes: Int,
    val isTerminus: Boolean,
)

data class RailwayCorridor(
    val id: String,
    val routeName: String,
    val trainNumber: String,
    val category: TrainCategory,
    val points: List<Offset>,
    val minDifficulty: DifficultyLevel,
    val baseCruiseSpeed: Float,
    val basePassengers: Int,
    val stops: List<CorridorStop>,
) {
    fun orderedStops(direction: Int): List<CorridorStop> =
        if (direction >= 0) stops else stops.asReversed()

    fun positionAt(progress: Float): Offset {
        if (points.size < 2) return points.firstOrNull() ?: Offset.Zero
        val clamped = progress.coerceIn(0f, 1f)
        val segments = points.size - 1
        val scaled = clamped * segments
        val idx = scaled.toInt().coerceIn(0, segments - 1)
        val localT = scaled - idx
        val a = points[idx]
        val b = points[idx + 1]
        return Offset(
            x = a.x + (b.x - a.x) * localT,
            y = a.y + (b.y - a.y) * localT,
        )
    }

    fun headingAngleRadAt(progress: Float, direction: Int): Float {
        if (points.size < 2) return 0f
        val clamped = progress.coerceIn(0f, 1f)
        val segments = points.size - 1
        val scaled = clamped * segments
        val idx = scaled.toInt().coerceIn(0, segments - 1)
        val a = if (direction >= 0) points[idx] else points[idx + 1]
        val b = if (direction >= 0) points[idx + 1] else points[idx]
        return atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble()).toFloat()
    }
}

enum class TrainStatus(val label: String) {
    MOVING("РУХ"),
    BOOSTED("ПРИСКОРЕННЯ"),
    BRAKING("ГАЛЬМУВАННЯ"),
    STOPPED("СТОП"),
    AT_STATION("НА СТАНЦІЇ"),
    DAMAGED("ПРИЛІТ! РЕМОНТ"),
}

data class TrainState(
    val id: String,
    val number: String,
    val routeName: String,
    val category: TrainCategory,
    val corridorId: String,
    val progress: Float,
    val direction: Int,
    val speedFraction: Float,
    val maxCruiseSpeed: Float,
    val passengerCount: Int,
    val delayMinutes: Float = 0f,
    val commandedStop: Boolean,
    val isBoosted: Boolean = false,
    val status: TrainStatus,
    val stationDwellMinutes: Float = 0f,
    val currentStationName: String? = null,
    val isTerminusDwell: Boolean = false,
    val lastServedStopProgress: Float = -1f,
    val evacuatedPassengers: Int = 0,
    val isEvacuating: Boolean = false,
    val legStartGameMinutes: Float = 480f,
    val nextStationName: String = "",
    val etaToNextStationMinutes: Int = 0,
    val damagedTimerSec: Float = 0f,
    val isThreatened: Boolean = false,
    val threatEtaSec: Float? = null,
    val x: Float = 0f,
    val y: Float = 0f,
    val angleRad: Float = 0f,
) {
    val displayKmh: Int
        get() = when (status) {
            TrainStatus.DAMAGED, TrainStatus.STOPPED, TrainStatus.AT_STATION -> 0
            TrainStatus.BOOSTED -> {
                val topKmh = if (category == TrainCategory.EXPRESS) 140f else 85f
                (speedFraction * topKmh * 1.48f).toInt()
            }
            else -> {
                val topKmh = if (category == TrainCategory.EXPRESS) 140f else 85f
                (speedFraction * topKmh).toInt()
            }
        }

    val delayMinutesRounded: Int get() = delayMinutes.toInt().coerceAtLeast(0)
}

enum class RepairTrainPhase {
    DISPATCHING,
    WORKING,
    RETURNING,
}

data class AutoRepairTrain(
    val id: Long,
    val corridorId: String,
    val startProgress: Float,
    val targetProgress: Float,
    val currentProgress: Float,
    val phase: RepairTrainPhase,
    val workRemainingSec: Float,
    val x: Float,
    val y: Float,
    val angleRad: Float,
    val targetTrainId: String? = null,
)

enum class TargetType(
    val title: String,
    val baseSpeed: Float,
    val maxHp: Float,
    val blastRadius: Float,
    val damage: Int,
    val rewardSave: Int,
    val rewardIntercept: Int,
    val coinReward: Int,
) {
    SHAHED_UAV(
        title = "БПЛА",
        baseSpeed = 0.032f,
        maxHp = 1.0f,
        blastRadius = 0.058f,
        damage = 14,
        rewardSave = 120,
        rewardIntercept = 160,
        coinReward = 18,
    ),
    JET_UAV(
        title = "Реактивний БПЛА",
        baseSpeed = 0.056f,
        maxHp = 1.5f,
        blastRadius = 0.065f,
        damage = 20,
        rewardSave = 180,
        rewardIntercept = 240,
        coinReward = 26,
    ),
    MISSILE(
        title = "Ракета",
        baseSpeed = 0.084f,
        maxHp = 2.4f,
        blastRadius = 0.075f,
        damage = 28,
        rewardSave = 260,
        rewardIntercept = 360,
        coinReward = 40,
    ),
}

enum class TargetAimKind {
    TRAIN,
    CITY,
    INFRASTRUCTURE,
    TRANSIT,
}

data class AerialTarget(
    val id: Long,
    val type: TargetType,
    val aimKind: TargetAimKind,
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val targetX: Float,
    val targetY: Float,
    val targetTrainId: String? = null,
    val targetCityId: String? = null,
    val targetInfraId: String? = null,
    val distanceKm: Float = 120f,
    val hp: Float,
    val maxHp: Float,
    val jammedSlowFactor: Float = 1f,
    val trail: List<Offset> = emptyList(),
) {
    val isAimedAtTrain: Boolean get() = aimKind == TargetAimKind.TRAIN
    val isAimedAtCity: Boolean get() = aimKind == TargetAimKind.CITY
    val isAimedAtInfra: Boolean get() = aimKind == TargetAimKind.INFRASTRUCTURE
    fun distanceToTarget(): Float = hypot(targetX - x, targetY - y)
}

enum class PvoDefenseType(
    val shortName: String,
    val fullName: String,
    val description: String,
    val costCoins: Int,
    val radius: Float,
    val dpsShahed: Float,
    val dpsJet: Float,
    val dpsMissile: Float,
    val slowFactor: Float = 1f,
) {
    ZUSHKA_AA(
        shortName = "ЗУ-23",
        fullName = "Зенітка ЗУ-23 «Зушка»",
        description = "Стоїть постійно. Збиває прості та реактивні БПЛА біля колій і мостів.",
        costCoins = 75,
        radius = 0.145f,
        dpsShahed = 1.55f,
        dpsJet = 1.10f,
        dpsMissile = 0.18f,
    ),
    POKROVA_EW(
        shortName = "РЕБ-Пост",
        fullName = "Комплекс РЕБ «Покрова»",
        description = "Стоїть постійно. Глушить та сповільнює БПЛА у широкому радіусі.",
        costCoins = 95,
        radius = 0.175f,
        dpsShahed = 0.90f,
        dpsJet = 0.45f,
        dpsMissile = 0f,
        slowFactor = 0.48f,
    ),
    IRIS_SAM(
        shortName = "ЗРК IRIS",
        fullName = "Комплекс ППО «IRIS-T»",
        description = "Стоїть постійно. Перехоплює ракети, реактивні та прості БПЛА на підльоті.",
        costCoins = 145,
        radius = 0.195f,
        dpsShahed = 2.0f,
        dpsJet = 1.8f,
        dpsMissile = 1.45f,
    ),
}

data class PlacedPvo(
    val id: Long,
    val type: PvoDefenseType,
    val x: Float,
    val y: Float,
    val level: Int = 1,
    val kills: Int = 0,
) {
    val effectiveRadius: Float get() = type.radius * (1f + (level - 1) * 0.15f)
    val dpsMultiplier: Float get() = 1f + (level - 1) * 0.42f
    val upgradeCost: Int get() = (type.costCoins * 0.70f * level).toInt()
    val sellRefund: Int get() = ((type.costCoins * level) * 0.60f).toInt()
}

data class SupplyDrop(
    val id: Long,
    val x: Float,
    val y: Float,
    val coinsReward: Int,
    val integrityReward: Int,
    val remainingSec: Float,
    val maxSec: Float,
    val label: String,
)

data class RadioLogEntry(
    val id: Long,
    val timeStr: String,
    val message: String,
    val isUrgent: Boolean = false,
)

enum class SpecialUnitType(
    val shortName: String,
    val fullName: String,
    val description: String,
    val cooldownSec: Float,
    val durationSec: Float,
    val radius: Float,
) {
    EW_RAILCAR(
        shortName = "РЕБ-Дрезина",
        fullName = "РЕБ-Дрезина «Щит»",
        description = "Тимчасове посилення: глушить БПЛА вздовж колії.",
        cooldownSec = 8.0f,
        durationSec = 8.0f,
        radius = 0.17f,
    ),
    MOBILE_AA(
        shortName = "МВГ Зеніт",
        fullName = "Мобільна вогнева група «Зеніт»",
        description = "Миттєво перекриває небезпечний сектор вогнем по БПЛА.",
        cooldownSec = 6.5f,
        durationSec = 6.0f,
        radius = 0.18f,
    ),
    ARMORED_AA(
        shortName = "Бронепоїзд",
        fullName = "Бронепоїзд ППО «Фортеця»",
        description = "Важкий ППО-купол: перехоплює ракети та реактивні дрони.",
        cooldownSec = 13.0f,
        durationSec = 8.5f,
        radius = 0.20f,
    ),
    REPAIR_CREW(
        shortName = "Ремпотяг+",
        fullName = "Екстрений ремпотяг",
        description = "Терміновий ремонт колії, мосту або поїзда поруч (+14% мережі).",
        cooldownSec = 11.0f,
        durationSec = 3.5f,
        radius = 0.21f,
    ),
}

data class DeployedUnit(
    val id: Long,
    val type: SpecialUnitType,
    val x: Float,
    val y: Float,
    val remainingSec: Float,
    val maxSec: Float,
    val radius: Float,
)

data class ImpactEvent(
    val id: Long,
    val x: Float,
    val y: Float,
    val radius: Float,
    val isTrainHit: Boolean,
    val label: String,
    val ageSec: Float = 0f,
    val maxAgeSec: Float = 1.5f,
)

data class InterceptorBeam(
    val id: Long,
    val fromX: Float,
    val fromY: Float,
    val toX: Float,
    val toY: Float,
    val isMissileDefense: Boolean,
    val ageSec: Float = 0f,
    val maxAgeSec: Float = 0.28f,
)

data class GameUiState(
    val difficulty: DifficultyLevel = DifficultyLevel.EASY,
    val showDifficultyPicker: Boolean = true,
    val wave: Int = 1,
    val wavePhase: WavePhase = WavePhase.ALERT,
    val alertLevel: AlertLevel = AlertLevel.CALM,
    val phaseRemainingSec: Float = 0f,
    val remainingWaveSpawns: Int = 0,
    val railTargetsBudgetRemaining: Int = 2,
    val gameTimeMinutes: Float = 480f,
    val score: Int = 0,
    val coins: Int = 120,
    val totalCoinsEarned: Int = 0,
    val networkIntegrity: Int = 100,
    val trainsSaved: Int = 0,
    val passengersSaved: Int = 0,
    val threatsNeutralized: Int = 0,
    val hitsTaken: Int = 0,
    val elapsedSeconds: Int = 0,
    val isPaused: Boolean = false,
    val isGameOver: Boolean = false,
    val isSavingResult: Boolean = false,
    val resultSaved: Boolean = false,
    val saveError: String? = null,
    val selectedTrainId: String? = null,
    val selectedCityId: String? = null,
    val selectedPvoId: Long? = null,
    val armedUnit: SpecialUnitType? = null,
    val armedPvo: PvoDefenseType? = null,
    val armedSandboxTarget: TargetType? = null,
    val sandboxAutoWaves: Boolean = false,
    val sandboxGodMode: Boolean = true,
    val sandboxTimeScale: Float = 1f,
    val radarTheme: RadarTheme = RadarTheme.NIGHT_RADAR,
    val isMuted: Boolean = false,
    val comboStreak: Int = 0,
    val maxComboStreak: Int = 0,
    val manualFireCooldownSec: Float = 0f,
    val unitCooldowns: Map<SpecialUnitType, Float> = SpecialUnitType.entries.associateWith { 0f },
    val trains: List<TrainState> = emptyList(),
    val autoRepairTrains: List<AutoRepairTrain> = emptyList(),
    val cities: List<CityLifeState> = emptyList(),
    val cityTrafficDots: List<CityTrafficDot> = emptyList(),
    val infrastructure: List<InfrastructureObject> = emptyList(),
    val placedPvo: List<PlacedPvo> = emptyList(),
    val targets: List<AerialTarget> = emptyList(),
    val deployedUnits: List<DeployedUnit> = emptyList(),
    val supplyDrops: List<SupplyDrop> = emptyList(),
    val impacts: List<ImpactEvent> = emptyList(),
    val beams: List<InterceptorBeam> = emptyList(),
    val radioLog: List<RadioLogEntry> = emptyList(),
    val alertBanner: String? = null,
    val waveBanner: String? = null,
    val screenShake: Float = 0f,
    val cameraCenterX: Float = 0.5f,
    val cameraCenterY: Float = 0.46f,
)
