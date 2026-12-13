package com.example.game

import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot

data class StationNode(
    val id: String,
    val name: String,
    val x: Float,
    val y: Float,
)

data class RailwayCorridor(
    val id: String,
    val routeName: String,
    val trainNumber: String,
    val points: List<Offset>,
    val unlockLevel: Int,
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
        return kotlin.math.atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble()).toFloat()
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
            else -> (speedFraction * 140f).toInt()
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
        baseSpeed = 0.072f,
        maxHp = 1.0f,
        blastRadius = 0.068f,
        damage = 18,
        rewardSave = 120,
        rewardIntercept = 160,
    ),
    JET_UAV(
        title = "Реактивний БПЛА",
        baseSpeed = 0.132f,
        maxHp = 1.6f,
        blastRadius = 0.076f,
        damage = 25,
        rewardSave = 180,
        rewardIntercept = 240,
    ),
    MISSILE(
        title = "Ракета",
        baseSpeed = 0.195f,
        maxHp = 2.6f,
        blastRadius = 0.088f,
        damage = 34,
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
    val isHomingOnTrain: Boolean,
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
        cooldownSec = 8.5f,
        durationSec = 7.5f,
        radius = 0.17f,
    ),
    MOBILE_AA(
        shortName = "МВГ Зеніт",
        fullName = "Мобільна вогнева група «Зеніт»",
        description = "Швидко перехоплює прості та реактивні БПЛА вогнем зенітної турелі.",
        cooldownSec = 7.0f,
        durationSec = 5.5f,
        radius = 0.18f,
    ),
    ARMORED_AA(
        shortName = "Бронепоїзд",
        fullName = "Бронепоїзд ППО «Фортеця»",
        description = "Важкий ППО-купол: збиває реактивні БПЛА та перехоплює ракети.",
        cooldownSec = 14.0f,
        durationSec = 8.0f,
        radius = 0.20f,
    ),
    REPAIR_CREW(
        shortName = "Ремпотяг",
        fullName = "Аварійно-відновлювальний потяг",
        description = "Миттєво ремонтує пошкоджений поїзд, додає +14% міцності мережі та гальмує поїзди поруч.",
        cooldownSec = 12.0f,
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
    val level: Int = 1,
    val levelProgress: Float = 0f,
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
    val levelBanner: String? = null,
    val screenShake: Float = 0f,
)

object UkraineRailMap {
    val stations = listOf(
        StationNode("lviv", "Львів", 0.14f, 0.34f),
        StationNode("vinnytsia", "Вінниця", 0.35f, 0.44f),
        StationNode("kyiv", "Київ", 0.50f, 0.24f),
        StationNode("odesa", "Одеса", 0.48f, 0.80f),
        StationNode("dnipro", "Дніпро", 0.74f, 0.52f),
        StationNode("kharkiv", "Харків", 0.84f, 0.27f),
        StationNode("zaporizhzhia", "Запоріжжя", 0.79f, 0.70f),
    )

    // Stylized border polygon of Ukraine for tactical radar backdrop
    val borderOutline = listOf(
        Offset(0.10f, 0.22f),
        Offset(0.24f, 0.15f),
        Offset(0.45f, 0.12f),
        Offset(0.65f, 0.11f),
        Offset(0.84f, 0.17f),
        Offset(0.93f, 0.34f),
        Offset(0.90f, 0.54f),
        Offset(0.84f, 0.72f),
        Offset(0.71f, 0.86f),
        Offset(0.58f, 0.89f),
        Offset(0.49f, 0.84f),
        Offset(0.37f, 0.74f),
        Offset(0.24f, 0.60f),
        Offset(0.11f, 0.46f),
        Offset(0.08f, 0.32f),
    )

    val corridors = listOf(
        RailwayCorridor(
            id = "kyiv_lviv",
            routeName = "Київ — Львів",
            trainNumber = "№ 715",
            points = listOf(Offset(0.50f, 0.24f), Offset(0.32f, 0.30f), Offset(0.14f, 0.34f)),
            unlockLevel = 1,
        ),
        RailwayCorridor(
            id = "kyiv_kharkiv",
            routeName = "Київ — Харків",
            trainNumber = "№ 724",
            points = listOf(Offset(0.50f, 0.24f), Offset(0.67f, 0.25f), Offset(0.84f, 0.27f)),
            unlockLevel = 1,
        ),
        RailwayCorridor(
            id = "kyiv_odesa",
            routeName = "Київ — Одеса",
            trainNumber = "№ 105",
            points = listOf(Offset(0.50f, 0.24f), Offset(0.47f, 0.53f), Offset(0.48f, 0.80f)),
            unlockLevel = 2,
        ),
        RailwayCorridor(
            id = "dnipro_zp",
            routeName = "Дніпро — Запоріжжя",
            trainNumber = "№ 038",
            points = listOf(Offset(0.74f, 0.52f), Offset(0.77f, 0.61f), Offset(0.79f, 0.70f)),
            unlockLevel = 3,
        ),
        RailwayCorridor(
            id = "vinnytsia_dnipro",
            routeName = "Вінниця — Дніпро",
            trainNumber = "№ 086",
            points = listOf(Offset(0.35f, 0.44f), Offset(0.55f, 0.49f), Offset(0.74f, 0.52f)),
            unlockLevel = 4,
        ),
    )
}
