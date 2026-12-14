package com.example.game

enum class MapBiome(val shortLabel: String) {
    Jungle("Jungle"),
    Winter("Winter"),
    Meadow("Meadow"),
    Desert("Desert"),
    Ocean("Ocean"),
    Volcano("Volcano")
}

data class ChapterInfo(
    val chapterNumber: Int,
    val name: String,
    val emoji: String,
    val startLevel: Int,
    val endLevel: Int,
    val themeDescription: String,
    val uniqueBlocker: String,
    val biome: MapBiome = MapBiome.Jungle
)

object LevelCatalog {
    const val MAX_LEVELS = 1000
    const val LEVELS_PER_CHAPTER = 50
    const val TOTAL_CHAPTERS = 20

    val CHAPTERS: List<ChapterInfo> = listOf(
        ChapterInfo(1, "Emerald Jungle", "🌴", 1, 50, "Lush emerald canopy and tropical vines", "Sugar Jelly", MapBiome.Jungle),
        ChapterInfo(2, "Winter Wonderland", "❄️", 51, 100, "Snowy alpine peaks and crystal glaciers", "Chocolate Squares", MapBiome.Winter),
        ChapterInfo(3, "Candy Meadow", "🌸", 101, 150, "Sunny floral hills with sugar blooms", "Frosting Ice Cages", MapBiome.Meadow),
        ChapterInfo(4, "Golden Desert", "🏜️", 151, 200, "Warm amber dunes and caramel oasis", "Double Sugar Frosting", MapBiome.Desert),
        ChapterInfo(5, "Coral Ocean", "🌊", 201, 250, "Sparkling turquoise waves and sea pearls", "Spreading Honey", MapBiome.Ocean),
        ChapterInfo(6, "Volcano Peak", "🌋", 251, 300, "Glowing magma ridges and toffee sparks", "Sticky Caramel", MapBiome.Volcano),
        ChapterInfo(7, "Rainforest Falls", "🦜", 301, 350, "Misty jungle waterfalls and bamboo bridges", "Sugar Clouds", MapBiome.Jungle),
        ChapterInfo(8, "Frostbite Glacier", "🏔️", 351, 400, "Northern aurora over frozen crystal valleys", "Licorice Swirls", MapBiome.Winter),
        ChapterInfo(9, "Sakura Blossom", "🌺", 401, 450, "Floating pink petals and sweet breezes", "Licorice Locks", MapBiome.Meadow),
        ChapterInfo(10, "Sunstone Canyon", "☀️", 451, 500, "Sunlit sandstone mesas and honeycomb caves", "Marshmallow Pillows", MapBiome.Desert),
        ChapterInfo(11, "Sapphire Lagoon", "🐚", 501, 550, "Crystal reef coves and drifting bubbles", "Peppermint Cages", MapBiome.Ocean),
        ChapterInfo(12, "Ember Fortress", "🔥", 551, 600, "Obsidian spires lit by golden embers", "Bubblegum Cages", MapBiome.Volcano),
        ChapterInfo(13, "Treetop Canopy", "🌿", 601, 650, "High jungle walkways glowing with fireflies", "Stretchy Taffy Cages", MapBiome.Jungle),
        ChapterInfo(14, "Snowdrop Village", "☃️", 651, 700, "Cozy winter pines and sparkling snowfall", "Thorned Licorice", MapBiome.Winter),
        ChapterInfo(15, "Lavender Valley", "🪻", 701, 750, "Fragrant violet meadows under pastel skies", "Hard Wafer Blocks", MapBiome.Meadow),
        ChapterInfo(16, "Mirage Oasis", "🐪", 751, 800, "Golden twilight sands and shimmering palms", "Molten Chocolate", MapBiome.Desert),
        ChapterInfo(17, "Deep Sea Reef", "🐠", 801, 850, "Luminous underwater coral gardens", "Dense Sugar Vines", MapBiome.Ocean),
        ChapterInfo(18, "Magma Summit", "⚡", 851, 900, "Crackling volcanic peaks at dusk", "Lollipop Barricades", MapBiome.Volcano),
        ChapterInfo(19, "Ancient Jungle Ruins", "🗿", 901, 950, "Hidden emerald temples covered in vines", "Macaron Shells", MapBiome.Jungle),
        ChapterInfo(20, "Aurora Ice Crown", "✨", 951, 1000, "Frozen starlight summit at the top of the world", "Cosmic Crystal Gates", MapBiome.Winter)
    )

    fun getChapterForLevel(levelId: Int): ChapterInfo {
        val clamped = levelId.coerceIn(1, MAX_LEVELS)
        val chapterIdx = ((clamped - 1) / LEVELS_PER_CHAPTER).coerceIn(0, CHAPTERS.lastIndex)
        return CHAPTERS[chapterIdx]
    }

    fun getBiomeForChapter(chapterNumber: Int): MapBiome {
        val idx = (chapterNumber - 1).coerceIn(0, CHAPTERS.lastIndex)
        return CHAPTERS[idx].biome
    }

    fun getWorldName(levelId: Int): String = getChapterForLevel(levelId).name
    fun getWorldNumber(levelId: Int): Int = getChapterForLevel(levelId).chapterNumber

    /**
     * Difficulty classification for player transparency and balanced telemetry:
     * - Easy (85-95% win rate)
     * - Normal (55-70% win rate)
     * - Hard (25-40% win rate) — every 10th level
     * - Relief (85-95% win rate) — immediately after hard level
     * - Boss (25-35% win rate) — final level of each chapter (50, 100, 150... 1000)
     */
    enum class LevelDifficulty {
        Tutorial,
        Easy,
        Normal,
        Hard,
        Relief,
        Boss
    }

    fun getDifficultyForLevel(levelId: Int): LevelDifficulty {
        return when {
            levelId <= 5 -> LevelDifficulty.Tutorial
            levelId % 50 == 0 -> LevelDifficulty.Boss
            levelId % 10 == 0 -> LevelDifficulty.Hard
            levelId % 10 == 1 && levelId > 10 -> LevelDifficulty.Relief
            levelId % 3 == 0 -> LevelDifficulty.Normal
            else -> LevelDifficulty.Easy
        }
    }

    fun getDifficultyLabel(levelId: Int): String = when (getDifficultyForLevel(levelId)) {
        LevelDifficulty.Tutorial -> "✨ Tutorial Warmup"
        LevelDifficulty.Easy -> "🌸 Breezy Stage"
        LevelDifficulty.Normal -> "🍬 Classic Challenge"
        LevelDifficulty.Hard -> "🔥 Hard Stage"
        LevelDifficulty.Relief -> "🍀 Sweet Relief"
        LevelDifficulty.Boss -> "👑 Chapter Boss"
    }

    fun getTacticalHint(level: LevelConfig): String {
        val hasIce = level.initialIcePositions.isNotEmpty()
        val hasChoc = level.initialChocolatePositions.isNotEmpty()
        return when {
            hasChoc && hasIce -> "Clear spreading chocolate first, then strike rockets through ice cages."
            hasChoc -> "Match beside dark chocolate squares early before they block combos!"
            hasIce -> "Create 4-in-a-row rockets or bombs to shatter frozen candy cages."
            level.objective is LevelObjective.ClearAllJelly -> "Match near jelly squares — Striped + Bomb combos clear corners fast!"
            level.objective is LevelObjective.CollectCandy -> "Focus on collecting ${(level.objective as LevelObjective.CollectCandy).candyType.name} clusters & Rainbow Bombs."
            else -> "Chain 4+ candy matches for specials to multiply your cascade score!"
        }
    }

    fun getLevel(levelId: Int): LevelConfig {
        val id = levelId.coerceIn(1, MAX_LEVELS)
        val chapter = getChapterForLevel(id)
        val chapterNum = chapter.chapterNumber
        val difficulty = getDifficultyForLevel(id)

        // Balanced move curve strictly calibrated to target win-rate curves
        val maxMoves = when (difficulty) {
            LevelDifficulty.Tutorial -> 28
            LevelDifficulty.Relief -> 25
            LevelDifficulty.Easy -> 23
            LevelDifficulty.Normal -> 20
            LevelDifficulty.Hard -> 16
            LevelDifficulty.Boss -> 15
        }

        val baseTarget = when (difficulty) {
            LevelDifficulty.Tutorial -> 1800 + (id * 150)
            LevelDifficulty.Relief -> 2500 + (id * 200)
            LevelDifficulty.Easy -> 3000 + (id * 250)
            LevelDifficulty.Normal -> 3800 + (id * 320)
            LevelDifficulty.Hard -> 4600 + (id * 400)
            LevelDifficulty.Boss -> 5500 + (id * 450)
        }

        val star1 = baseTarget
        val star2 = (baseTarget * 1.45).toInt()
        val star3 = (baseTarget * 2.1).toInt()

        // Objectives cycle predictably
        val objective = when (id % 5) {
            0 -> {
                val jellyTarget = when (difficulty) {
                    LevelDifficulty.Tutorial, LevelDifficulty.Relief -> 8
                    LevelDifficulty.Easy -> 12
                    LevelDifficulty.Normal -> 16
                    LevelDifficulty.Hard, LevelDifficulty.Boss -> 20
                }
                LevelObjective.ClearAllJelly(jellyTarget)
            }
            1 -> {
                val count = when (difficulty) {
                    LevelDifficulty.Tutorial -> 10
                    LevelDifficulty.Relief, LevelDifficulty.Easy -> 16
                    LevelDifficulty.Normal -> 22
                    LevelDifficulty.Hard, LevelDifficulty.Boss -> 28
                }
                LevelObjective.CollectCandy(CandyType.Strawberry, count)
            }
            2 -> {
                val count = when (difficulty) {
                    LevelDifficulty.Tutorial -> 10
                    LevelDifficulty.Relief, LevelDifficulty.Easy -> 16
                    LevelDifficulty.Normal -> 22
                    LevelDifficulty.Hard, LevelDifficulty.Boss -> 28
                }
                LevelObjective.CollectCandy(CandyType.Blueberry, count)
            }
            3 -> {
                val count = when (difficulty) {
                    LevelDifficulty.Tutorial -> 10
                    LevelDifficulty.Relief, LevelDifficulty.Easy -> 16
                    LevelDifficulty.Normal -> 22
                    LevelDifficulty.Hard, LevelDifficulty.Boss -> 28
                }
                LevelObjective.CollectCandy(CandyType.Grape, count)
            }
            else -> LevelObjective.TargetScore(baseTarget)
        }

        // Obstacles placed according to chapter and level difficulty
        val chocolateList = mutableListOf<GridPosition>()
        val iceList = mutableListOf<GridPosition>()
        val jellyList = mutableListOf<GridPosition>()

        // Chocolate blockers from Chapter 2 onward
        if (chapterNum >= 2 && (difficulty == LevelDifficulty.Hard || difficulty == LevelDifficulty.Boss || id % 4 == 0)) {
            chocolateList.add(GridPosition(1, 1))
            chocolateList.add(GridPosition(1, 6))
            if (difficulty == LevelDifficulty.Boss || chapterNum >= 5) {
                chocolateList.add(GridPosition(6, 1))
                chocolateList.add(GridPosition(6, 6))
            }
        }

        // Ice cages from Chapter 3 onward
        if (chapterNum >= 3 && id > 10 && (difficulty == LevelDifficulty.Hard || difficulty == LevelDifficulty.Boss || id % 3 == 0)) {
            iceList.add(GridPosition(3, 3))
            iceList.add(GridPosition(3, 4))
            iceList.add(GridPosition(4, 3))
            iceList.add(GridPosition(4, 4))
        }

        if (objective is LevelObjective.ClearAllJelly || (id > 5 && id % 2 == 0)) {
            val count = if (objective is LevelObjective.ClearAllJelly) objective.total else 8
            for (r in 1..6) {
                for (c in 1..6) {
                    val pos = GridPosition(r, c)
                    if (jellyList.size < count && !chocolateList.contains(pos)) {
                        jellyList.add(pos)
                    }
                }
            }
        }

        return LevelConfig(
            id = id,
            worldNumber = chapterNum,
            worldName = chapter.name,
            targetScore = baseTarget,
            maxMoves = maxMoves,
            objective = objective,
            star1Score = star1,
            star2Score = star2,
            star3Score = star3,
            initialJellyPositions = jellyList,
            initialIcePositions = iceList,
            initialChocolatePositions = chocolateList
        )
    }
}
