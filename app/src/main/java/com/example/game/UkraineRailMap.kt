package com.example.game

import androidx.compose.ui.geometry.Offset

object UkraineRailMap {
    // 1.0 normalized map span = ~700 km across Ukraine
    const val KM_PER_UNIT = 700f
    const val ALERT_RADIUS_KM = 70f
    const val EARLY_DETECTION_RADIUS_KM = 100f
    const val ALERT_RADIUS_NORM = ALERT_RADIUS_KM / KM_PER_UNIT          // 0.100f
    const val EARLY_RADIUS_NORM = EARLY_DETECTION_RADIUS_KM / KM_PER_UNIT // 0.143f

    val dniproRiver = listOf(
        Offset(0.51f, 0.11f),
        Offset(0.50f, 0.24f),
        Offset(0.57f, 0.35f),
        Offset(0.63f, 0.44f),
        Offset(0.74f, 0.52f),
        Offset(0.79f, 0.70f),
        Offset(0.66f, 0.79f),
        Offset(0.56f, 0.84f),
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

    val settlements = listOf(
        // --- Cities (Міста) ---
        SettlementNode("lviv", "Львів", 0.14f, 0.34f, isVillage = false, populationLabel = "720 тис.", minDifficulty = DifficultyLevel.EASY),
        SettlementNode("vinnytsia", "Вінниця", 0.35f, 0.44f, isVillage = false, populationLabel = "370 тис.", minDifficulty = DifficultyLevel.EASY),
        SettlementNode("kyiv", "Київ", 0.50f, 0.24f, isVillage = false, populationLabel = "2.9 млн", minDifficulty = DifficultyLevel.EASY),
        SettlementNode("odesa", "Одеса", 0.48f, 0.80f, isVillage = false, populationLabel = "1.0 млн", minDifficulty = DifficultyLevel.EASY),
        SettlementNode("dnipro", "Дніпро", 0.74f, 0.52f, isVillage = false, populationLabel = "980 тис.", minDifficulty = DifficultyLevel.EASY),
        SettlementNode("kharkiv", "Харків", 0.84f, 0.27f, isVillage = false, populationLabel = "1.4 млн", minDifficulty = DifficultyLevel.EASY),

        SettlementNode("fastiv", "Фастів", 0.44f, 0.31f, isVillage = false, populationLabel = "44 тис.", minDifficulty = DifficultyLevel.MEDIUM),
        SettlementNode("poltava", "Полтава", 0.68f, 0.34f, isVillage = false, populationLabel = "280 тис.", minDifficulty = DifficultyLevel.MEDIUM),
        SettlementNode("zaporizhzhia", "Запоріжжя", 0.79f, 0.70f, isVillage = false, populationLabel = "710 тис.", minDifficulty = DifficultyLevel.MEDIUM),
        SettlementNode("zhytomyr", "Житомир", 0.38f, 0.27f, isVillage = false, populationLabel = "260 тис.", minDifficulty = DifficultyLevel.MEDIUM),
        SettlementNode("stryi", "Стрий", 0.12f, 0.48f, isVillage = false, populationLabel = "59 тис.", minDifficulty = DifficultyLevel.MEDIUM),

        SettlementNode("rivne", "Рівне", 0.24f, 0.24f, isVillage = false, populationLabel = "245 тис.", minDifficulty = DifficultyLevel.HARD),
        SettlementNode("chernihiv", "Чернігів", 0.55f, 0.13f, isVillage = false, populationLabel = "285 тис.", minDifficulty = DifficultyLevel.HARD),
        SettlementNode("sumy", "Суми", 0.74f, 0.17f, isVillage = false, populationLabel = "260 тис.", minDifficulty = DifficultyLevel.HARD),
        SettlementNode("kryvyi_rih", "Кривий Ріг", 0.64f, 0.63f, isVillage = false, populationLabel = "610 тис.", minDifficulty = DifficultyLevel.HARD),
        SettlementNode("mykolaiv", "Миколаїв", 0.57f, 0.77f, isVillage = false, populationLabel = "470 тис.", minDifficulty = DifficultyLevel.HARD),
        SettlementNode("ivano_frankivsk", "Ів.-Франківськ", 0.16f, 0.56f, isVillage = false, populationLabel = "238 тис.", minDifficulty = DifficultyLevel.HARD),
        SettlementNode("kremenchuk", "Кременчук", 0.63f, 0.44f, isVillage = false, populationLabel = "215 тис.", minDifficulty = DifficultyLevel.HARD),

        // --- Villages (Села) ---
        SettlementNode("v_motovylivka", "с. Мотовилівка", 0.46f, 0.28f, isVillage = true, populationLabel = "3.4 тис.", minDifficulty = DifficultyLevel.EASY),
        SettlementNode("v_yahotyn", "с. Яготин-Поле", 0.59f, 0.28f, isVillage = true, populationLabel = "2.1 тис.", minDifficulty = DifficultyLevel.EASY),
        SettlementNode("v_krasne", "с. Красне", 0.21f, 0.32f, isVillage = true, populationLabel = "4.8 тис.", minDifficulty = DifficultyLevel.EASY),
        SettlementNode("v_synelnykove", "с. Роздори", 0.78f, 0.43f, isVillage = true, populationLabel = "1.8 тис.", minDifficulty = DifficultyLevel.EASY),

        SettlementNode("v_kalynivka", "с. Калинівка", 0.37f, 0.39f, isVillage = true, populationLabel = "3.9 тис.", minDifficulty = DifficultyLevel.MEDIUM),
        SettlementNode("v_grebinka", "с. Гребінка", 0.61f, 0.31f, isVillage = true, populationLabel = "5.2 тис.", minDifficulty = DifficultyLevel.MEDIUM),
        SettlementNode("v_lyubotyn", "с. Люботин", 0.78f, 0.30f, isVillage = true, populationLabel = "4.1 тис.", minDifficulty = DifficultyLevel.MEDIUM),
        SettlementNode("v_znamyanka", "с. Знам'янка", 0.57f, 0.52f, isVillage = true, populationLabel = "3.6 тис.", minDifficulty = DifficultyLevel.MEDIUM),

        SettlementNode("v_borodyanka", "с. Бородянка", 0.43f, 0.21f, isVillage = true, populationLabel = "6.2 тис.", minDifficulty = DifficultyLevel.HARD),
        SettlementNode("v_bakhmach", "с. Бахмач-С.", 0.65f, 0.19f, isVillage = true, populationLabel = "2.9 тис.", minDifficulty = DifficultyLevel.HARD),
        SettlementNode("v_voznesensk", "с. Трикрати", 0.50f, 0.70f, isVillage = true, populationLabel = "1.9 тис.", minDifficulty = DifficultyLevel.HARD),
        SettlementNode("v_kozova", "с. Козова", 0.23f, 0.44f, isVillage = true, populationLabel = "2.5 тис.", minDifficulty = DifficultyLevel.HARD),
    )

    val infrastructure = listOf(
        InfrastructureObject("inf_kyiv_bridge", "Північний міст", InfraKind.BRIDGE, "kyiv", 0.515f, 0.23f, minDifficulty = DifficultyLevel.EASY),
        InfrastructureObject("inf_dnipro_bridge", "Амурський міст", InfraKind.BRIDGE, "dnipro", 0.73f, 0.505f, minDifficulty = DifficultyLevel.EASY),
        InfrastructureObject("inf_kharkiv_tec", "Харківська ТЕС", InfraKind.POWER_PLANT, "kharkiv", 0.855f, 0.295f, minDifficulty = DifficultyLevel.EASY),
        InfrastructureObject("inf_lviv_depot", "Депо Львів-Захід", InfraKind.DEPOT, "lviv", 0.125f, 0.32f, minDifficulty = DifficultyLevel.EASY),
        InfrastructureObject("inf_vin_sub", "Тягова підстанція", InfraKind.SUBSTATION, "vinnytsia", 0.365f, 0.455f, minDifficulty = DifficultyLevel.EASY),

        InfrastructureObject("inf_zp_bridge", "Міст Преображенського", InfraKind.BRIDGE, "zaporizhzhia", 0.785f, 0.685f, minDifficulty = DifficultyLevel.MEDIUM),
        InfrastructureObject("inf_odesa_port", "Термінал Одеса", InfraKind.DEPOT, "odesa", 0.50f, 0.82f, minDifficulty = DifficultyLevel.MEDIUM),
        InfrastructureObject("inf_poltava_sub", "Вузол Полтава-Пд", InfraKind.SUBSTATION, "poltava", 0.695f, 0.355f, minDifficulty = DifficultyLevel.MEDIUM),

        InfrastructureObject("inf_krem_bridge", "Крюківський міст", InfraKind.BRIDGE, "kremenchuk", 0.635f, 0.43f, minDifficulty = DifficultyLevel.HARD),
        InfrastructureObject("inf_chern_tec", "Чернігівська ТЕЦ", InfraKind.POWER_PLANT, "chernihiv", 0.565f, 0.145f, minDifficulty = DifficultyLevel.HARD),
        InfrastructureObject("inf_myk_bridge", "Варварівський міст", InfraKind.BRIDGE, "mykolaiv", 0.558f, 0.76f, minDifficulty = DifficultyLevel.HARD),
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
            basePassengers = 540,
            stops = listOf(
                CorridorStop("Київ-Пас.", 0.0f, 10, true),
                CorridorStop("Житомир-В.", 0.36f, 2, false),
                CorridorStop("Красне", 0.78f, 1, false),
                CorridorStop("Львів-Гол.", 1.0f, 10, true),
            ),
        ),
        RailwayCorridor(
            id = "kyiv_kharkiv",
            routeName = "Київ — Харків",
            trainNumber = "№ 724",
            category = TrainCategory.EXPRESS,
            points = listOf(Offset(0.50f, 0.24f), Offset(0.68f, 0.34f), Offset(0.84f, 0.27f)),
            minDifficulty = DifficultyLevel.EASY,
            baseCruiseSpeed = 0.058f,
            basePassengers = 610,
            stops = listOf(
                CorridorStop("Київ-Пас.", 0.0f, 10, true),
                CorridorStop("Гребінка", 0.33f, 2, false),
                CorridorStop("Полтава-К.", 0.52f, 3, false),
                CorridorStop("Харків-Пас.", 1.0f, 10, true),
            ),
        ),
        RailwayCorridor(
            id = "el_kyiv_fastiv",
            routeName = "Київ — Фастів",
            trainNumber = "№ 6012",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.50f, 0.24f), Offset(0.44f, 0.31f), Offset(0.35f, 0.44f)),
            minDifficulty = DifficultyLevel.EASY,
            baseCruiseSpeed = 0.042f,
            basePassengers = 380,
            stops = listOf(
                CorridorStop("Київ-Прим.", 0.0f, 10, true),
                CorridorStop("с. Мотовилівка", 0.30f, 1, false),
                CorridorStop("Фастів", 0.50f, 2, false),
                CorridorStop("Вінниця", 1.0f, 10, true),
            ),
        ),
        RailwayCorridor(
            id = "el_dnipro_kharkiv",
            routeName = "Дніпро — Харків",
            trainNumber = "№ 6508",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.74f, 0.52f), Offset(0.79f, 0.40f), Offset(0.84f, 0.27f)),
            minDifficulty = DifficultyLevel.EASY,
            baseCruiseSpeed = 0.040f,
            basePassengers = 320,
            stops = listOf(
                CorridorStop("Дніпро-Гол.", 0.0f, 10, true),
                CorridorStop("с. Роздори", 0.45f, 2, false),
                CorridorStop("Люботин", 0.80f, 1, false),
                CorridorStop("Харків-Лев.", 1.0f, 10, true),
            ),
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
            basePassengers = 580,
            stops = listOf(
                CorridorStop("Київ-Пас.", 0.0f, 10, true),
                CorridorStop("Знам'янка", 0.50f, 3, false),
                CorridorStop("Трикрати", 0.82f, 2, false),
                CorridorStop("Одеса-Гол.", 1.0f, 10, true),
            ),
        ),
        RailwayCorridor(
            id = "dnipro_zp",
            routeName = "Дніпро — Запоріжжя",
            trainNumber = "№ 6504",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.74f, 0.52f), Offset(0.77f, 0.61f), Offset(0.79f, 0.70f)),
            minDifficulty = DifficultyLevel.MEDIUM,
            baseCruiseSpeed = 0.044f,
            basePassengers = 410,
            stops = listOf(
                CorridorStop("Дніпро-Гол.", 0.0f, 10, true),
                CorridorStop("Синельникове", 0.50f, 2, false),
                CorridorStop("Запоріжжя-1", 1.0f, 10, true),
            ),
        ),
        RailwayCorridor(
            id = "vinnytsia_dnipro",
            routeName = "Вінниця — Дніпро",
            trainNumber = "№ 086",
            category = TrainCategory.EXPRESS,
            points = listOf(Offset(0.35f, 0.44f), Offset(0.55f, 0.49f), Offset(0.74f, 0.52f)),
            minDifficulty = DifficultyLevel.MEDIUM,
            baseCruiseSpeed = 0.052f,
            basePassengers = 490,
            stops = listOf(
                CorridorStop("Вінниця", 0.0f, 10, true),
                CorridorStop("Знам'янка", 0.54f, 3, false),
                CorridorStop("Дніпро-Гол.", 1.0f, 10, true),
            ),
        ),
        RailwayCorridor(
            id = "el_lviv_stryi",
            routeName = "Львів — Стрий",
            trainNumber = "№ 6108",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.14f, 0.34f), Offset(0.13f, 0.41f), Offset(0.12f, 0.48f)),
            minDifficulty = DifficultyLevel.MEDIUM,
            baseCruiseSpeed = 0.045f,
            basePassengers = 290,
            stops = listOf(
                CorridorStop("Львів-Прим.", 0.0f, 10, true),
                CorridorStop("Миколаїв-Дн.", 0.50f, 1, false),
                CorridorStop("Стрий", 1.0f, 10, true),
            ),
        ),
        RailwayCorridor(
            id = "el_kyiv_zhytomyr",
            routeName = "Київ — Житомир",
            trainNumber = "№ 6414",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.50f, 0.24f), Offset(0.44f, 0.25f), Offset(0.38f, 0.27f)),
            minDifficulty = DifficultyLevel.MEDIUM,
            baseCruiseSpeed = 0.043f,
            basePassengers = 340,
            stops = listOf(
                CorridorStop("Київ-Волин.", 0.0f, 10, true),
                CorridorStop("с. Бородянка", 0.50f, 2, false),
                CorridorStop("Житомир", 1.0f, 10, true),
            ),
        ),

        // --- HARD (+6 trains = 15 total) ---
        RailwayCorridor(
            id = "el_kyiv_chernihiv",
            routeName = "Київ — Чернігів",
            trainNumber = "№ 6802",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.50f, 0.24f), Offset(0.53f, 0.18f), Offset(0.55f, 0.13f)),
            minDifficulty = DifficultyLevel.HARD,
            baseCruiseSpeed = 0.044f,
            basePassengers = 310,
            stops = listOf(
                CorridorStop("Київ-Дарн.", 0.0f, 10, true),
                CorridorStop("Ніжин", 0.52f, 2, false),
                CorridorStop("Чернігів", 1.0f, 10, true),
            ),
        ),
        RailwayCorridor(
            id = "kharkiv_sumy",
            routeName = "Харків — Суми",
            trainNumber = "№ 6204",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.84f, 0.27f), Offset(0.79f, 0.22f), Offset(0.74f, 0.17f)),
            minDifficulty = DifficultyLevel.HARD,
            baseCruiseSpeed = 0.043f,
            basePassengers = 260,
            stops = listOf(
                CorridorStop("Харків-Пас.", 0.0f, 10, true),
                CorridorStop("Богодухів", 0.50f, 2, false),
                CorridorStop("Суми", 1.0f, 10, true),
            ),
        ),
        RailwayCorridor(
            id = "kyiv_rivne",
            routeName = "Київ — Рівне",
            trainNumber = "№ 043",
            category = TrainCategory.EXPRESS,
            points = listOf(Offset(0.50f, 0.24f), Offset(0.37f, 0.25f), Offset(0.24f, 0.24f)),
            minDifficulty = DifficultyLevel.HARD,
            baseCruiseSpeed = 0.056f,
            basePassengers = 510,
            stops = listOf(
                CorridorStop("Київ-Пас.", 0.0f, 10, true),
                CorridorStop("Коростень", 0.46f, 2, false),
                CorridorStop("Рівне", 1.0f, 10, true),
            ),
        ),
        RailwayCorridor(
            id = "dnipro_kryvyi_rih",
            routeName = "Дніпро — Кривий Ріг",
            trainNumber = "№ 6402",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.74f, 0.52f), Offset(0.69f, 0.58f), Offset(0.64f, 0.63f)),
            minDifficulty = DifficultyLevel.HARD,
            baseCruiseSpeed = 0.045f,
            basePassengers = 395,
            stops = listOf(
                CorridorStop("Дніпро-Гол.", 0.0f, 10, true),
                CorridorStop("Верхівцеве", 0.50f, 2, false),
                CorridorStop("Кривий Ріг", 1.0f, 10, true),
            ),
        ),
        RailwayCorridor(
            id = "odesa_mykolaiv",
            routeName = "Одеса — Миколаїв",
            trainNumber = "№ 6310",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.48f, 0.80f), Offset(0.53f, 0.78f), Offset(0.57f, 0.77f)),
            minDifficulty = DifficultyLevel.HARD,
            baseCruiseSpeed = 0.044f,
            basePassengers = 275,
            stops = listOf(
                CorridorStop("Одеса-Сх.", 0.0f, 10, true),
                CorridorStop("Коблеве", 0.50f, 1, false),
                CorridorStop("Миколаїв", 1.0f, 10, true),
            ),
        ),
        RailwayCorridor(
            id = "lviv_if",
            routeName = "Львів — Ів.-Франківськ",
            trainNumber = "№ 6422",
            category = TrainCategory.ELEKTRYCHKA,
            points = listOf(Offset(0.14f, 0.34f), Offset(0.14f, 0.46f), Offset(0.16f, 0.56f)),
            minDifficulty = DifficultyLevel.HARD,
            baseCruiseSpeed = 0.042f,
            basePassengers = 330,
            stops = listOf(
                CorridorStop("Львів-Прим.", 0.0f, 10, true),
                CorridorStop("Ходорів", 0.52f, 2, false),
                CorridorStop("Ів.-Франківськ", 1.0f, 10, true),
            ),
        ),
    )
}
