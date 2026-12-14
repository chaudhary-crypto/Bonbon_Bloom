package com.example.game

import kotlin.math.roundToInt

enum class DynamicDifficultyTier(
    val displayName: String,
    val emoji: String
) {
    MercyRelief("Lucky Comeback", "🍀"),
    Balanced("Balanced", "🍬"),
    RisingHeat("Rising Heat", "🎯"),
    HotStreak("Hot Streak", "⚡"),
    SuddenDeathBoss("Boss Challenge", "👑"),
    HardModeChallenge("Hard Mode 2×", "🔥")
}

enum class SkillRank(
    val title: String,
    val emoji: String,
    val minMastery: Int,
    val accentHex: Long
) {
    SweetNovice("Sweet Novice", "🌱", 0, 0xFF66BB6A),
    CandyTactician("Candy Tactician", "🎯", 25, 0xFF29B6F6),
    SugarMaster("Sugar Master", "⭐", 50, 0xFFFFCA28),
    Grandmaster("Grandmaster", "💎", 72, 0xFFAB47BC),
    CandyLegend("Candy Legend", "👑", 88, 0xFFFF7043)
}

data class DynamicDifficultyProfile(
    val tier: DynamicDifficultyTier = DynamicDifficultyTier.Balanced,
    val moveDelta: Int = 0,
    val targetMultiplier: Float = 1.0f,
    val extraIceCount: Int = 0,
    val extraChocolateCount: Int = 0,
    val tightDropBias: Float = 0.0f,
    val coinRewardMultiplier: Float = 1.0f,
    val seedStarterStriped: Boolean = false,
    val bonusBossWinHammer: Boolean = false,
    val badgeText: String = "",
    val shortReason: String = "",
    val isProtectedOnboarding: Boolean = false
) {
    val isEscalated: Boolean
        get() = tier == DynamicDifficultyTier.RisingHeat ||
            tier == DynamicDifficultyTier.HotStreak ||
            tier == DynamicDifficultyTier.SuddenDeathBoss ||
            tier == DynamicDifficultyTier.HardModeChallenge
}

/**
 * Pure Adaptive Dynamic Difficulty Director & Skill Rank engine.
 *
 * Dynamically scales game challenge when a player is winning easily (win streaks, dominant fast clears)
 * or opts into Hard Mode (2× coins), while protecting Levels 1–3 / active Play & Powers Trail and
 * offering Mercy Relief after 2+ consecutive losses on a tough stage.
 */
object AdaptiveDifficultyDirector {
    const val MIN_SAFE_MOVES = 10
    const val ONBOARDING_SHIELD_MAX_LEVEL = 3
    const val DOMINANT_CLEAR_REMAINING_RATIO = 0.40f

    fun computeSkillRank(masteryRating: Int, bestWinStreak: Int): SkillRank {
        val effectiveScore = (masteryRating + (bestWinStreak.coerceAtMost(10) * 2)).coerceIn(0, 100)
        return SkillRank.entries.lastOrNull { effectiveScore >= it.minMastery } ?: SkillRank.SweetNovice
    }

    /**
     * Updates rolling mastery rating (0..100) after a win.
     * Dominant fast clears (>= 40% moves remaining) raise mastery faster.
     */
    fun nextMasteryAfterWin(
        currentMastery: Int,
        movesLeft: Int,
        maxMoves: Int,
        wasHardOrBoss: Boolean
    ): Pair<Int, Boolean> {
        val safeMax = maxMoves.coerceAtLeast(1)
        val remainingRatio = movesLeft.toFloat() / safeMax.toFloat()
        val isDominantClear = remainingRatio >= DOMINANT_CLEAR_REMAINING_RATIO
        val delta = when {
            isDominantClear && wasHardOrBoss -> 12
            isDominantClear -> 9
            wasHardOrBoss -> 7
            else -> 4
        }
        return (currentMastery + delta).coerceIn(0, 100) to isDominantClear
    }

    /** Gently lowers mastery rating on loss so the next stage feels fair and winnable. */
    fun nextMasteryAfterLoss(currentMastery: Int): Int {
        return (currentMastery - 10).coerceIn(0, 100)
    }

    fun computeDifficultyProfile(
        levelId: Int,
        winStreak: Int,
        consecutiveLosses: Int,
        masteryRating: Int,
        dominantClearsCount: Int,
        hardModeEnabled: Boolean,
        isTutorialOrTrailActive: Boolean
    ): DynamicDifficultyProfile {
        val isProtected = levelId <= ONBOARDING_SHIELD_MAX_LEVEL || isTutorialOrTrailActive
        val mercyActive = consecutiveLosses >= PlayerEngagementManager.MERCY_LOSS_THRESHOLD

        if (isProtected) {
            return if (mercyActive) {
                DynamicDifficultyProfile(
                    tier = DynamicDifficultyTier.MercyRelief,
                    moveDelta = PlayerEngagementManager.MERCY_BONUS_MOVES,
                    targetMultiplier = 1.0f,
                    extraIceCount = 0,
                    extraChocolateCount = 0,
                    tightDropBias = 0.0f,
                    coinRewardMultiplier = 1.0f,
                    seedStarterStriped = true,
                    bonusBossWinHammer = false,
                    badgeText = "🍀 LUCKY COMEBACK • +2 MOVES",
                    shortReason = "Adaptive Mercy Boost: +2 Moves & Starter Striped Candy!",
                    isProtectedOnboarding = true
                )
            } else {
                DynamicDifficultyProfile(
                    tier = DynamicDifficultyTier.Balanced,
                    seedStarterStriped = winStreak >= PlayerEngagementManager.WIN_STREAK_BONUS_THRESHOLD || isTutorialOrTrailActive,
                    isProtectedOnboarding = true
                )
            }
        }

        // Player explicitly toggled Hard Mode for 2x Coins
        if (hardModeEnabled) {
            val bossBonus = winStreak >= 5
            return DynamicDifficultyProfile(
                tier = DynamicDifficultyTier.HardModeChallenge,
                moveDelta = if (bossBonus) -3 else -2,
                targetMultiplier = if (bossBonus) 1.25f else 1.20f,
                extraIceCount = if (bossBonus) 3 else 2,
                extraChocolateCount = if (bossBonus) 2 else 1,
                tightDropBias = if (bossBonus) 0.40f else 0.35f,
                coinRewardMultiplier = 2.0f,
                seedStarterStriped = false,
                bonusBossWinHammer = bossBonus,
                badgeText = if (bossBonus) "🔥 HARD BOSS • 2× 🟡 + 🔨" else "🔥 HARD MODE • 2× 🟡",
                shortReason = if (bossBonus) {
                    "Hard Mode + ${winStreak}-Win Streak: 2× Coins & +1 Bonus Hammer!"
                } else {
                    "Hard Mode active: tighter moves & extra blockers for 2× Coins!"
                }
            )
        }

        // Mercy Relief takes priority after 2+ losses on the same level
        if (mercyActive) {
            return DynamicDifficultyProfile(
                tier = DynamicDifficultyTier.MercyRelief,
                moveDelta = PlayerEngagementManager.MERCY_BONUS_MOVES,
                targetMultiplier = 1.0f,
                extraIceCount = 0,
                extraChocolateCount = 0,
                tightDropBias = 0.0f,
                coinRewardMultiplier = 1.0f,
                seedStarterStriped = true,
                bonusBossWinHammer = false,
                badgeText = "🍀 LUCKY COMEBACK • +2 MOVES",
                shortReason = "Adaptive Mercy Boost: +2 Moves & Starter Striped Candy!"
            )
        }

        // Dynamic difficulty ramp-up when player is winning easily
        return when {
            winStreak >= 5 -> DynamicDifficultyProfile(
                tier = DynamicDifficultyTier.SuddenDeathBoss,
                moveDelta = -3,
                targetMultiplier = 1.25f,
                extraIceCount = 4,
                extraChocolateCount = 3,
                tightDropBias = 0.40f,
                coinRewardMultiplier = 1.75f,
                seedStarterStriped = false,
                bonusBossWinHammer = true,
                badgeText = "👑 BOSS CHALLENGE • 1.75× 🟡 + 🔨",
                shortReason = "${winStreak}-Win Streak! High-stakes challenge for 1.75× Coins & Bonus Hammer!"
            )

            winStreak >= 4 || (winStreak >= 3 && masteryRating >= 70) -> DynamicDifficultyProfile(
                tier = DynamicDifficultyTier.HotStreak,
                moveDelta = -2,
                targetMultiplier = 1.18f,
                extraIceCount = 3,
                extraChocolateCount = 2,
                tightDropBias = 0.25f,
                coinRewardMultiplier = 1.50f,
                seedStarterStriped = true,
                bonusBossWinHammer = false,
                badgeText = "⚡ HOT STREAK • 1.5× 🟡",
                shortReason = "You're crushing it! Extra blockers & tighter moves for 1.5× Coins!"
            )

            winStreak >= 2 || (dominantClearsCount >= 2 && masteryRating >= 50) -> DynamicDifficultyProfile(
                tier = DynamicDifficultyTier.RisingHeat,
                moveDelta = -1,
                targetMultiplier = 1.10f,
                extraIceCount = 2,
                extraChocolateCount = 0,
                tightDropBias = 0.12f,
                coinRewardMultiplier = 1.25f,
                seedStarterStriped = winStreak >= PlayerEngagementManager.WIN_STREAK_BONUS_THRESHOLD,
                bonusBossWinHammer = false,
                badgeText = "🎯 RISING HEAT • 1.25× 🟡",
                shortReason = "Dynamic challenge engaged: +10% target & extra Ice for 1.25× Coins!"
            )

            else -> DynamicDifficultyProfile(
                tier = DynamicDifficultyTier.Balanced,
                moveDelta = 0,
                targetMultiplier = 1.0f,
                extraIceCount = 0,
                extraChocolateCount = 0,
                tightDropBias = 0.0f,
                coinRewardMultiplier = 1.0f,
                seedStarterStriped = false,
                bonusBossWinHammer = false
            )
        }
    }

    /**
     * Applies a [DynamicDifficultyProfile] to a base [LevelConfig] cleanly and deterministically:
     * - Clamps moves to >= MIN_SAFE_MOVES (10) so no level becomes mathematically impossible.
     * - Scales score / collect objectives and star thresholds proportionally.
     * - Injects deterministic non-overlapping extra Ice & Chocolate blockers in safe interior slots.
     */
    fun applyDifficultyToLevelConfig(
        baseConfig: LevelConfig,
        profile: DynamicDifficultyProfile
    ): LevelConfig {
        if ((profile.isProtectedOnboarding && profile.tier != DynamicDifficultyTier.MercyRelief) ||
            profile.tier == DynamicDifficultyTier.Balanced
        ) {
            return baseConfig
        }

        val minFloor = minOf(MIN_SAFE_MOVES, baseConfig.maxMoves)
        val adjustedMoves = (baseConfig.maxMoves + profile.moveDelta).coerceAtLeast(minFloor)

        val mult = profile.targetMultiplier.coerceAtLeast(1.0f)
        val adjustedObjective = when (val obj = baseConfig.objective) {
            is LevelObjective.TargetScore -> {
                val scaled = ((obj.score * mult) / 50f).roundToInt() * 50
                LevelObjective.TargetScore(scaled.coerceAtLeast(obj.score))
            }
            is LevelObjective.CollectCandy -> {
                val scaledCount = (obj.count * (1f + (mult - 1f) * 0.65f)).roundToInt().coerceAtMost(obj.count + 12)
                LevelObjective.CollectCandy(obj.candyType, scaledCount.coerceAtLeast(obj.count))
            }
            is LevelObjective.ClearAllJelly -> obj
        }

        val scaledStar1 = ((baseConfig.star1Score * mult) / 50f).roundToInt() * 50
        val scaledStar2 = ((baseConfig.star2Score * mult) / 50f).roundToInt() * 50
        val scaledStar3 = ((baseConfig.star3Score * mult) / 50f).roundToInt() * 50

        val occupied = mutableSetOf<GridPosition>().apply {
            addAll(baseConfig.initialIcePositions)
            addAll(baseConfig.initialChocolatePositions)
            addAll(baseConfig.initialJellyPositions)
        }

        // Candidate interior positions (rows 2..8, cols 1..6) so top spawn lanes always stay open
        val candidatePool = buildList {
            for (r in 2..8) {
                for (c in 1..6) {
                    val pos = GridPosition(r, c)
                    if (pos !in occupied) add(pos)
                }
            }
        }

        val seedOffset = (baseConfig.id * 7) % candidatePool.size.coerceAtLeast(1)
        val orderedCandidates = if (candidatePool.isEmpty()) {
            emptyList()
        } else {
            candidatePool.drop(seedOffset) + candidatePool.take(seedOffset)
        }

        val newIce = baseConfig.initialIcePositions.toMutableList()
        val newChocolate = baseConfig.initialChocolatePositions.toMutableList()
        var cursor = 0

        repeat(profile.extraIceCount) {
            if (cursor < orderedCandidates.size) {
                newIce.add(orderedCandidates[cursor++])
            }
        }
        repeat(profile.extraChocolateCount) {
            if (cursor < orderedCandidates.size) {
                newChocolate.add(orderedCandidates[cursor++])
            }
        }

        return baseConfig.copy(
            maxMoves = adjustedMoves,
            objective = adjustedObjective,
            star1Score = scaledStar1.coerceAtLeast(baseConfig.star1Score),
            star2Score = scaledStar2.coerceAtLeast(baseConfig.star2Score),
            star3Score = scaledStar3.coerceAtLeast(baseConfig.star3Score),
            initialIcePositions = newIce,
            initialChocolatePositions = newChocolate
        )
    }
}
