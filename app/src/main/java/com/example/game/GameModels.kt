package com.example.game

import androidx.compose.ui.geometry.Offset
import kotlin.math.atan2
import kotlin.math.hypot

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
        subtitle = "Звичайна мапа • 4 поїзди",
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
        subtitle = "Величезна мапа • 15 поїздів по всій Україні",
        mapScale = 2.3f,
        maxTrains = 15,
        targetSpeedMultiplier = 1.15f,
        scoreMultiplier = 1.75f,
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

data class StationNode(
    val id: String,
    val name: String,
    val x: Float,
    val y: Float,
    val minDifficulty: DifficultyLevel = DifficultyLevel.EASY,
)

data class RailwayCorridor(
    val id: String,
    val routeName: String,
    val trainNumber: String,
    val category: TrainCategory,
    val points: List<Offset>,
    val minDifficulty: DifficultyLevel,
    val baseCruiseSpeed: Float,
) {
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
    BRAKING("ГАЛЬМУВАННЯ"),
    STOPPED("СТОП"),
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
    val commandedStop: Boolean,
    val status: TrainStatus,
    val damagedTimerSec: Float = 0f,
    val isThreatened: Boolean = false,
    val threatEtaSec: Float? = null,
    val x: Float = 0f,
    val y: Float = 0f,
    val angleRad: Float = 0f,
) {
    val displayKmh: Int
        get() = when (status) {
            TrainStatus.DAMAGED -> 0
            TrainStatus.STOPPED -> 0
            else -> {
                val topKmh = if (category == TrainCategory.EXPRESS) 140f else 85f
                (speedFraction * topKmh).toInt()
            }
        }
}

enum class TargetType(
    val title: String,
    val baseSpeed: Float,
    val maxHp: Float,
    val blastRadius: Float,
    val damage: Int,
    val rewardSave: Int,
    val rewardIntercept: Int,
) {
    SHAHED_UAV(
        title = "БПЛА",
        baseSpeed = 0.056f,
        maxHp = 1.0f,
        blastRadius = 0.062f,
        damage = 16,
        rewardSave = 120,
        rewardIntercept = 160,
    ),
    JET_UAV(
        title = "Реактивний БПЛА",
        baseSpeed = 0.098f,
        maxHp = 1.5f,
        blastRadius = 0.068f,
        damage = 22,
        rewardSave = 180,
        rewardIntercept = 240,
    ),
    MISSILE(
        title = "Ракета",
        baseSpeed = 0.145f,
        maxHp = 2.4f,
        blastRadius = 0.080f,
        damage = 30,
        rewardSave = 260,
        rewardIntercept = 360,
    ),
}

data class AerialTarget(
    val id: Long,
    val type: TargetType,
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val targetX: Float,
    val targetY: Float,
    val targetTrainId: String?,
    val isAimedAtTrain: Boolean,
    val hp: Float,
    val maxHp: Float,
    val jammedSlowFactor: Float = 1f,
) {
    fun distanceToTarget(): Float = hypot(targetX - x, targetY - y)
}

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
        description = "Глушить прості БПЛА та сповільнює реактивні БПЛА у радіусі дії.",
        cooldownSec = 8.0f,
        durationSec = 8.0f,
        radius = 0.17f,
    ),
    MOBILE_AA(
        shortName = "МВГ Зеніт",
        fullName = "Мобільна вогнева група «Зеніт»",
        description = "Швидко перехоплює прості та реактивні БПЛА вогнем зенітної турелі.",
        cooldownSec = 6.5f,
        durationSec = 6.0f,
        radius = 0.18f,
    ),
    ARMORED_AA(
        shortName = "Бронепоїзд",
        fullName = "Бронепоїзд ППО «Фортеця»",
        description = "Важкий ППО-купол: збиває реактивні БПЛА та перехоплює ракети.",
        cooldownSec = 13.0f,
        durationSec = 8.5f,
        radius = 0.20f,
    ),
    REPAIR_CREW(
        shortName = "Ремпотяг",
        fullName = "Аварійно-відновлювальний потяг",
        description = "Миттєво ремонтує пошкоджений поїзд, додає +14% міцності мережі та гальмує поїзди поруч.",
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
    val maxAgeSec: Float = 1.4f,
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
    val phaseRemainingSec: Float = 24f,
    val remainingWaveSpawns: Int = 0,
    val score: Int = 0,
    val networkIntegrity: Int = 100,
    val trainsSaved: Int = 0,
    val threatsNeutralized: Int = 0,
    val hitsTaken: Int = 0,
    val elapsedSeconds: Int = 0,
    val isPaused: Boolean = false,
    val isGameOver: Boolean = false,
    val isSavingResult: Boolean = false,
    val resultSaved: Boolean = false,
    val saveError: String? = null,
    val selectedTrainId: String? = null,
    val armedUnit: SpecialUnitType? = null,
    val unitCooldowns: Map<SpecialUnitType, Float> = SpecialUnitType.entries.associateWith { 0f },
    val trains: List<TrainState> = emptyList(),
    val targets: List<AerialTarget> = emptyList(),
    val deployedUnits: List<DeployedUnit> = emptyList(),
    val impacts: List<ImpactEvent> = emptyList(),
    val beams: List<InterceptorBeam> = emptyList(),
    val alertBanner: String? = null,
    val waveBanner: String? = null,
    val screenShake: Float = 0f,
    val cameraCenterX: Float = 0.5f,
    val cameraCenterY: Float = 0.5f,
)

object UkraineRailMap {
    val stations = listOf(
        // Easy + Core Hubs
        StationNode("lviv", "Львів", 0.14f, 0.34f, DifficultyLevel.EASY),
        StationNode("vinnytsia", "Вінниця", 0.35f, 0.44f, DifficultyLevel.EASY),
        StationNode("kyiv", "Київ", 0.50f, 0.24f, DifficultyLevel.EASY),
        StationNode("odesa", "Одеса", 0.48f, 0.80f, DifficultyLevel.EASY),
        StationNode("dnipro", "Дніпро", 0.74f, 0.52f, DifficultyLevel.EASY),
        StationNode("kharkiv", "Харків", 0.84f, 0.27f, DifficultyLevel.EASY),
        // Medium additional stations
        StationNode("fastiv", "Фастів", 0.44f, 0.31f, DifficultyLevel.MEDIUM),
        StationNode("poltava", "Полтава", 0.68f, 0.34f, DifficultyLevel.MEDIUM),
        StationNode("zaporizhzhia", "Запоріжжя", 0.79f, 0.70f, DifficultyLevel.MEDIUM),
        StationNode("zhytomyr", "Житомир", 0.38f, 0.27f, DifficultyLevel.MEDIUM),
        StationNode("stryi", "Стрий", 0.12f, 0.48f, DifficultyLevel.MEDIUM),
        // Hard huge network additional stations
        StationNode("rivne", "Рівне", 0.24f, 0.24f, DifficultyLevel.HARD),
        StationNode("chernihiv", "Чернігів", 0.55f, 0.13f, DifficultyLevel.HARD),
        StationNode("sumy", "Суми", 0.74f, 0.17f, DifficultyLevel.HARD),
        StationNode("kryvyi_rih", "Кривий Ріг", 0.64f, 0.63f, DifficultyLevel.HARD),
        StationNode("mykolaiv", "Миколаїв", 0.57f, 0.77f, DifficultyLevel.HARD),
        StationNode("ivano_frankivsk", "Ів.-Франківськ", 0.16f, 0.56f, DifficultyLevel.HARD),
        StationNode("kremenchuk", "Кременчук", 0.63f, 0.44f, DifficultyLevel.HARD),
    )

    val borderOutline = listOf(
        Offset(0.09f, 0.22f),
        Offset(0.24f, 0.14f),
        Offset(0.45f, 0.10f),
        Offset(0.67f, 0.10f),
        Offset(0.86f, 0.16f),
        Offset(0.94f, 0.34f),
        Offset(0.91f, 0.54f),
        Offset(0.85f, 0.73f),
        Offset(0.71f, 0.87f),
        Offset(0.58f, 0.90f),
        Offset(0.49f, 0.85f),
        Offset(0.36f, 0.75f),
        Offset(0.22f, 0.62f),
        Offset(0.10f, 0.48f),
        Offset(0.07f, 0.32f),
    )

    val corridors = listOf(
        // --- EASY (4 trains: 2 Express + 2 Elektrycky) ---
        RailwayCorridor(
            id = "kyiv_lviv",
            routeName = "Київ — Львів",
            trainNumber = "№ 715",
            category = TrainCategory.EXPRESS,
            points = listOf(Offset(0.50f, 0.24f), Offset(0.32f, 0.30f), Offset(0.14f, 0.34f)),
            minDifficulty = DifficultyLevel.EASY,
            baseCruiseSpeed = 0.056f,
        ),
        RailwayCorridor(
            id = "kyiv_kharkiv",
            routeName = "Київ — Харків",
            trainNumber = "№ 724",
            category = TrainCategory.EXPRESS,
            points = listOf(Offset(0.50f, 0.24f), Offset(0.68f, 0.34f), Offset(0.84f, 0.27f)),
            minDifficulty = DifficultyLevel.EASY,
            baseCruiseSpeed = 0.058f,
        ),
        RailwayCorridor(
            id = "el_kyiv_fastiv",
            routeName = "Київ — Фастів",
            trainNumber = "№ 6012",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.50f, 0.24f), Offset(0.44f, 0.31f), Offset(0.35f, 0.44f)),
            minDifficulty = DifficultyLevel.EASY,
            baseCruiseSpeed = 0.042f,
        ),
        RailwayCorridor(
            id = "el_dnipro_kharkiv",
            routeName = "Дніпро — Харків",
            trainNumber = "№ 6508",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.74f, 0.52f), Offset(0.79f, 0.40f), Offset(0.84f, 0.27f)),
            minDifficulty = DifficultyLevel.EASY,
            baseCruiseSpeed = 0.040f,
        ),

        // --- MEDIUM (+5 trains = 9 total) ---
        RailwayCorridor(
            id = "kyiv_odesa",
            routeName = "Київ — Одеса",
            trainNumber = "№ 105",
            category = TrainCategory.EXPRESS,
            points = listOf(Offset(0.50f, 0.24f), Offset(0.45f, 0.54f), Offset(0.48f, 0.80f)),
            minDifficulty = DifficultyLevel.MEDIUM,
            baseCruiseSpeed = 0.055f,
        ),
        RailwayCorridor(
            id = "dnipro_zp",
            routeName = "Дніпро — Запоріжжя",
            trainNumber = "№ 6504",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.74f, 0.52f), Offset(0.77f, 0.61f), Offset(0.79f, 0.70f)),
            minDifficulty = DifficultyLevel.MEDIUM,
            baseCruiseSpeed = 0.044f,
        ),
        RailwayCorridor(
            id = "vinnytsia_dnipro",
            routeName = "Вінниця — Дніпро",
            trainNumber = "№ 086",
            category = TrainCategory.EXPRESS,
            points = listOf(Offset(0.35f, 0.44f), Offset(0.55f, 0.49f), Offset(0.74f, 0.52f)),
            minDifficulty = DifficultyLevel.MEDIUM,
            baseCruiseSpeed = 0.052f,
        ),
        RailwayCorridor(
            id = "el_lviv_stryi",
            routeName = "Львів — Стрий",
            trainNumber = "№ 6108",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.14f, 0.34f), Offset(0.13f, 0.41f), Offset(0.12f, 0.48f)),
            minDifficulty = DifficultyLevel.MEDIUM,
            baseCruiseSpeed = 0.045f,
        ),
        RailwayCorridor(
            id = "el_kyiv_zhytomyr",
            routeName = "Київ — Житомир",
            trainNumber = "№ 6414",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.50f, 0.24f), Offset(0.44f, 0.25f), Offset(0.38f, 0.27f)),
            minDifficulty = DifficultyLevel.MEDIUM,
            baseCruiseSpeed = 0.043f,
        ),

        // --- HARD (+6 trains = 15 total across huge map) ---
        RailwayCorridor(
            id = "el_kyiv_chernihiv",
            routeName = "Київ — Чернігів",
            trainNumber = "№ 6802",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.50f, 0.24f), Offset(0.53f, 0.18f), Offset(0.55f, 0.13f)),
            minDifficulty = DifficultyLevel.HARD,
            baseCruiseSpeed = 0.044f,
        ),
        RailwayCorridor(
            id = "kharkiv_sumy",
            routeName = "Харків — Суми",
            trainNumber = "№ 6204",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.84f, 0.27f), Offset(0.79f, 0.22f), Offset(0.74f, 0.17f)),
            minDifficulty = DifficultyLevel.HARD,
            baseCruiseSpeed = 0.043f,
        ),
        RailwayCorridor(
            id = "kyiv_rivne",
            routeName = "Київ — Рівне",
            trainNumber = "№ 043",
            category = TrainCategory.EXPRESS,
            points = listOf(Offset(0.50f, 0.24f), Offset(0.37f, 0.25f), Offset(0.24f, 0.24f)),
            minDifficulty = DifficultyLevel.HARD,
            baseCruiseSpeed = 0.056f,
        ),
        RailwayCorridor(
            id = "dnipro_kryvyi_rih",
            routeName = "Дніпро — Кривий Ріг",
            trainNumber = "№ 6402",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.74f, 0.52f), Offset(0.69f, 0.58f), Offset(0.64f, 0.63f)),
            minDifficulty = DifficultyLevel.HARD,
            baseCruiseSpeed = 0.045f,
        ),
        RailwayCorridor(
            id = "odesa_mykolaiv",
            routeName = "Одеса — Миколаїв",
            trainNumber = "№ 6310",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.48f, 0.80f), Offset(0.53f, 0.78f), Offset(0.57f, 0.77f)),
            minDifficulty = DifficultyLevel.HARD,
            baseCruiseSpeed = 0.044f,
        ),
        RailwayCorridor(
            id = "lviv_if",
            routeName = "Львів — Ів.-Франківськ",
            trainNumber = "№ 6422",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.14f, 0.34f), Offset(0.14f, 0.46f), Offset(0.16f, 0.56f)),
            minDifficulty = DifficultyLevel.HARD,
            baseCruiseSpeed = 0.042f,
        ),
    )
}
