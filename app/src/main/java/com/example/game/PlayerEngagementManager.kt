package com.example.game

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit

/**
 * Interactive 2-level Play & Powers Trail for ALL players (both new & returning):
 * - Part 1 (first auto-guided level): Match basics -> Special Candy -> Hammer -> Shuffle -> Color Blast
 * - Part 2 (second auto-guided level): Magic Wand -> Cosmic Blast -> +5 Extra Moves -> Completed
 */
enum class TutorialTrailStage(
    val trailPart: Int,
    val stepIndex: Int,
    val totalSteps: Int,
    val requiredBooster: BoosterType? = null
) {
    MatchBasicsSwipe(trailPart = 1, stepIndex = 1, totalSteps = 8, requiredBooster = null),
    SpecialCandyTip(trailPart = 1, stepIndex = 2, totalSteps = 8, requiredBooster = null),
    PowerHammer(trailPart = 1, stepIndex = 3, totalSteps = 8, requiredBooster = BoosterType.Hammer),
    PowerShuffle(trailPart = 1, stepIndex = 4, totalSteps = 8, requiredBooster = BoosterType.Shuffle),
    PowerColorBlast(trailPart = 1, stepIndex = 5, totalSteps = 8, requiredBooster = BoosterType.ColorBlast),
    Part1CompleteWaitNextLevel(trailPart = 1, stepIndex = 5, totalSteps = 8, requiredBooster = null),
    PowerMagicWand(trailPart = 2, stepIndex = 6, totalSteps = 8, requiredBooster = BoosterType.MagicWand),
    PowerCosmicBlast(trailPart = 2, stepIndex = 7, totalSteps = 8, requiredBooster = BoosterType.CosmicBlast),
    PowerExtraMoves(trailPart = 2, stepIndex = 8, totalSteps = 8, requiredBooster = BoosterType.ExtraMoves),
    Completed(trailPart = 0, stepIndex = 8, totalSteps = 8, requiredBooster = null);

    val isSwipeStep: Boolean
        get() = this == MatchBasicsSwipe || this == SpecialCandyTip

    val isTargetedPowerStep: Boolean
        get() = requiredBooster == BoosterType.Hammer ||
            requiredBooster == BoosterType.ColorBlast ||
            requiredBooster == BoosterType.MagicWand

    val isInstantPowerStep: Boolean
        get() = requiredBooster == BoosterType.Shuffle ||
            requiredBooster == BoosterType.CosmicBlast ||
            requiredBooster == BoosterType.ExtraMoves
}

data class NearMissEvaluation(
    val completionPercent: Int,
    val isNearMiss: Boolean,
    val shortfallCount: Int,
    val headline: String,
    val detailMessage: String,
    val offerBonusStriped: Boolean
)

data class EngagementState(
    val tutorialStage: TutorialTrailStage = TutorialTrailStage.MatchBasicsSwipe,
    val tutorialDismissed: Boolean = false,
    val trailPart1LevelId: Int? = null,
    val trailPart2LevelId: Int? = null,
    val trailMilestoneToast: String? = null,
    val winStreak: Int = 0,
    val bestWinStreak: Int = 0,
    val hasPendingStreakChest: Boolean = false,
    val hasComebackGiftAvailable: Boolean = false,
    val currentLevelLosses: Int = 0,
    val activeMercyBoostLevelId: Int? = null,
    val hardModeEnabled: Boolean = false,
    val masteryRating: Int = 10,
    val dominantClearsCount: Int = 0,
    val activeDifficultyProfile: DynamicDifficultyProfile = DynamicDifficultyProfile()
) {
    val isStreakBonusActive: Boolean
        get() = winStreak >= PlayerEngagementManager.WIN_STREAK_BONUS_THRESHOLD

    val skillRank: SkillRank
        get() = AdaptiveDifficultyDirector.computeSkillRank(masteryRating, bestWinStreak)

    val currentCoinMultiplier: Float
        get() = when {
            hardModeEnabled -> 2.0f
            winStreak >= 5 -> 1.75f
            winStreak >= 4 || (winStreak >= 3 && masteryRating >= 70) -> 1.50f
            winStreak >= 2 || (dominantClearsCount >= 2 && masteryRating >= 50) -> 1.25f
            else -> 1.0f
        }
}

/**
 * Coordinates fair, transparent player onboarding, adaptive dynamic difficulty, and retention mechanics:
 * 1. Interactive 2-level Play & All-6-Powers Trail for ALL users (new & existing) with free demo activations, skip & replay.
 * 2. Dramatic Near-Miss evaluation on 0 moves so players clearly see how close they came.
 * 3. Adaptive Gentle Mercy Boost after 2+ consecutive losses on the same stage (+2 moves + starter Striped Candy).
 * 4. Adaptive Dynamic Difficulty ramp-up when winning easily (Rising Heat, Hot Streak, Boss Challenge, Hard Mode 2x Coins) + Skill Rank.
 * 5. Win-Streak Bonus & Claimable Streak Treasure Chest (every 3 consecutive wins).
 * 6. Returning-player Comeback Gift after an idle break or losing streak.
 */
object PlayerEngagementManager {
    private const val PREFS_NAME = "bonbon_engagement_prefs"
    private const val KEY_POWERS_TRAIL_STAGE = "powers_trail_v2_stage"
    private const val KEY_POWERS_TRAIL_DISMISSED = "powers_trail_v2_dismissed"
    private const val KEY_TRAIL_PART1_LEVEL = "powers_trail_v2_part1_level"
    private const val KEY_TRAIL_PART2_LEVEL = "powers_trail_v2_part2_level"
    private const val KEY_WIN_STREAK = "win_streak"
    private const val KEY_BEST_WIN_STREAK = "best_win_streak"
    private const val KEY_PENDING_STREAK_CHEST = "pending_streak_chest"
    private const val KEY_COMEBACK_CLAIMED_DAY = "comeback_claimed_day"
    private const val KEY_LAST_SESSION_MS = "last_session_ms"
    private const val KEY_LOSS_PREFIX = "level_losses_"
    private const val KEY_HARD_MODE_ENABLED = "hard_mode_enabled"
    private const val KEY_MASTERY_RATING = "mastery_rating"
    private const val KEY_DOMINANT_CLEARS = "dominant_clears_count"

    const val MERCY_LOSS_THRESHOLD = 2
    const val MERCY_BONUS_MOVES = 2
    const val WIN_STREAK_BONUS_THRESHOLD = 3
    const val COMEBACK_IDLE_HOURS = 6L

    private var appPrefs: SharedPreferences? = null

    private val _state = MutableStateFlow(EngagementState())
    val state: StateFlow<EngagementState> = _state.asStateFlow()

    fun initialize(context: Context, highestUnlockedLevel: Int = 1) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        appPrefs = prefs

        val now = System.currentTimeMillis()
        val lastSessionMs = prefs.getLong(KEY_LAST_SESSION_MS, 0L)
        val today = now / TimeUnit.DAYS.toMillis(1)
        val claimedDay = prefs.getLong(KEY_COMEBACK_CLAIMED_DAY, -1L)

        // Returning player comeback reward if away >= 6 hours and already unlocked past level 1
        val isReturningAfterBreak = lastSessionMs > 0L &&
            (now - lastSessionMs) >= TimeUnit.HOURS.toMillis(COMEBACK_IDLE_HOURS) &&
            highestUnlockedLevel >= 2 &&
            claimedDay < today

        prefs.edit().putLong(KEY_LAST_SESSION_MS, now).apply()

        // v2 All-User 2-Level Play & Powers Trail runs automatically for ALL users who haven't completed/skipped it
        val savedStageName = prefs.getString(KEY_POWERS_TRAIL_STAGE, null)
        val stage = savedStageName?.let { name ->
            TutorialTrailStage.entries.firstOrNull { it.name == name }
        } ?: TutorialTrailStage.MatchBasicsSwipe

        val dismissed = prefs.getBoolean(KEY_POWERS_TRAIL_DISMISSED, false)
        val savedPart1Level = prefs.getInt(KEY_TRAIL_PART1_LEVEL, -1).takeIf { it > 0 }
        val savedPart2Level = prefs.getInt(KEY_TRAIL_PART2_LEVEL, -1).takeIf { it > 0 }

        val winStreak = prefs.getInt(KEY_WIN_STREAK, 0).coerceAtLeast(0)
        val bestStreak = prefs.getInt(KEY_BEST_WIN_STREAK, winStreak).coerceAtLeast(winStreak)
        val pendingChest = prefs.getBoolean(KEY_PENDING_STREAK_CHEST, false)
        val hardModeEnabled = prefs.getBoolean(KEY_HARD_MODE_ENABLED, false)
        val masteryRating = prefs.getInt(KEY_MASTERY_RATING, 10).coerceIn(0, 100)
        val dominantClears = prefs.getInt(KEY_DOMINANT_CLEARS, 0).coerceAtLeast(0)

        _state.value = EngagementState(
            tutorialStage = if (dismissed) TutorialTrailStage.Completed else stage,
            tutorialDismissed = dismissed,
            trailPart1LevelId = savedPart1Level,
            trailPart2LevelId = savedPart2Level,
            winStreak = winStreak,
            bestWinStreak = bestStreak,
            hasPendingStreakChest = pendingChest,
            hasComebackGiftAvailable = isReturningAfterBreak,
            hardModeEnabled = hardModeEnabled,
            masteryRating = masteryRating,
            dominantClearsCount = dominantClears
        )
    }

    fun toggleHardMode(): Boolean {
        val next = !_state.value.hardModeEnabled
        setHardMode(next)
        return next
    }

    fun setHardMode(enabled: Boolean) {
        appPrefs?.edit()?.putBoolean(KEY_HARD_MODE_ENABLED, enabled)?.apply()
        _state.value = _state.value.copy(hardModeEnabled = enabled)
    }

    fun previewDifficultyForLevel(levelId: Int): DynamicDifficultyProfile {
        val s = _state.value
        val trailActive = !s.tutorialDismissed && s.tutorialStage != TutorialTrailStage.Completed
        return AdaptiveDifficultyDirector.computeDifficultyProfile(
            levelId = levelId,
            winStreak = s.winStreak,
            consecutiveLosses = getConsecutiveLosses(levelId),
            masteryRating = s.masteryRating,
            dominantClearsCount = s.dominantClearsCount,
            hardModeEnabled = s.hardModeEnabled,
            isTutorialOrTrailActive = trailActive
        )
    }

    private fun persistTrailState(state: EngagementState) {
        appPrefs?.edit()
            ?.putString(KEY_POWERS_TRAIL_STAGE, state.tutorialStage.name)
            ?.putBoolean(KEY_POWERS_TRAIL_DISMISSED, state.tutorialDismissed)
            ?.putInt(KEY_TRAIL_PART1_LEVEL, state.trailPart1LevelId ?: -1)
            ?.putInt(KEY_TRAIL_PART2_LEVEL, state.trailPart2LevelId ?: -1)
            ?.apply()
    }

    fun shouldShowTutorialForLevel(levelId: Int): Boolean {
        return getActiveTutorialStageForLevel(levelId) != null
    }

    fun getActiveTutorialStageForLevel(levelId: Int): TutorialTrailStage? {
        val s = _state.value
        if (s.tutorialDismissed) return null
        return when (s.tutorialStage) {
            TutorialTrailStage.MatchBasicsSwipe,
            TutorialTrailStage.SpecialCandyTip,
            TutorialTrailStage.PowerHammer,
            TutorialTrailStage.PowerShuffle,
            TutorialTrailStage.PowerColorBlast -> {
                if (s.trailPart1LevelId == null || s.trailPart1LevelId == levelId) s.tutorialStage else null
            }
            TutorialTrailStage.Part1CompleteWaitNextLevel -> null
            TutorialTrailStage.PowerMagicWand,
            TutorialTrailStage.PowerCosmicBlast,
            TutorialTrailStage.PowerExtraMoves -> {
                if (s.trailPart2LevelId == null || s.trailPart2LevelId == levelId) s.tutorialStage else null
            }
            TutorialTrailStage.Completed -> null
        }
    }

    /**
     * Returns the booster currently granted as a single-use FREE trial during the Play & Powers Trail,
     * or null when the current step is a swipe step or the trail is inactive.
     */
    fun getFreeTrialBoosterForLevel(levelId: Int): BoosterType? {
        return getActiveTutorialStageForLevel(levelId)?.requiredBooster
    }

    fun isFreeTrialBoosterActive(levelId: Int, booster: BoosterType): Boolean {
        return booster != BoosterType.None && getFreeTrialBoosterForLevel(levelId) == booster
    }

    fun onPlayerCompletedTutorialMove(levelId: Int) {
        val current = getActiveTutorialStageForLevel(levelId) ?: return
        if (!current.isSwipeStep) return
        val next = when (current) {
            TutorialTrailStage.MatchBasicsSwipe -> TutorialTrailStage.SpecialCandyTip
            TutorialTrailStage.SpecialCandyTip -> TutorialTrailStage.PowerHammer
            else -> current
        }
        val updated = _state.value.copy(
            tutorialStage = next,
            trailPart1LevelId = _state.value.trailPart1LevelId ?: levelId,
            trailMilestoneToast = null
        )
        persistTrailState(updated)
        _state.value = updated
    }

    fun onPlayerUsedTrailBooster(levelId: Int, booster: BoosterType) {
        val current = getActiveTutorialStageForLevel(levelId) ?: return
        if (current.requiredBooster != booster) return

        val (nextStage, milestoneToast) = when (current) {
            TutorialTrailStage.PowerHammer -> TutorialTrailStage.PowerShuffle to null
            TutorialTrailStage.PowerShuffle -> TutorialTrailStage.PowerColorBlast to null
            TutorialTrailStage.PowerColorBlast -> TutorialTrailStage.Part1CompleteWaitNextLevel to
                "🎉 Core Powers Mastered! Super Powers (Wand, Cosmic & +5) await on your next level!"
            TutorialTrailStage.PowerMagicWand -> TutorialTrailStage.PowerCosmicBlast to null
            TutorialTrailStage.PowerCosmicBlast -> TutorialTrailStage.PowerExtraMoves to null
            TutorialTrailStage.PowerExtraMoves -> TutorialTrailStage.Completed to
                "🏆 All 6 Powers Mastered! You're ready to crush any level!"
            else -> current to null
        }

        val isNowDone = nextStage == TutorialTrailStage.Completed
        val updated = _state.value.copy(
            tutorialStage = nextStage,
            tutorialDismissed = isNowDone,
            trailMilestoneToast = milestoneToast
        )
        persistTrailState(updated)
        _state.value = updated
    }

    fun clearMilestoneToast() {
        if (_state.value.trailMilestoneToast != null) {
            _state.value = _state.value.copy(trailMilestoneToast = null)
        }
    }

    fun skipTutorial() {
        val updated = _state.value.copy(
            tutorialStage = TutorialTrailStage.Completed,
            tutorialDismissed = true,
            trailMilestoneToast = null
        )
        persistTrailState(updated)
        _state.value = updated
    }

    fun resetTutorialForReplay() {
        val updated = _state.value.copy(
            tutorialStage = TutorialTrailStage.MatchBasicsSwipe,
            tutorialDismissed = false,
            trailPart1LevelId = null,
            trailPart2LevelId = null,
            trailMilestoneToast = null
        )
        persistTrailState(updated)
        _state.value = updated
    }

    /** Immediately starts the interactive Play & Powers Trail on the currently active level. */
    fun startReplayOnCurrentLevel(levelId: Int) {
        val updated = _state.value.copy(
            tutorialStage = TutorialTrailStage.MatchBasicsSwipe,
            tutorialDismissed = false,
            trailPart1LevelId = levelId,
            trailPart2LevelId = null,
            trailMilestoneToast = null
        )
        persistTrailState(updated)
        _state.value = updated
    }

    fun getConsecutiveLosses(levelId: Int): Int {
        return appPrefs?.getInt("$KEY_LOSS_PREFIX$levelId", 0)?.coerceAtLeast(0)
            ?: _state.value.currentLevelLosses
    }

    fun shouldApplyMercyBoost(levelId: Int): Boolean {
        return getConsecutiveLosses(levelId) >= MERCY_LOSS_THRESHOLD
    }

    fun onLevelStarted(levelId: Int): Pair<Int, Boolean> {
        val profile = onLevelStartedWithDifficulty(levelId)
        return profile.moveDelta.coerceAtLeast(0) to profile.seedStarterStriped
    }

    fun onLevelStartedWithDifficulty(levelId: Int): DynamicDifficultyProfile {
        val losses = getConsecutiveLosses(levelId)
        val mercyActive = losses >= MERCY_LOSS_THRESHOLD

        var updated = _state.value.copy(
            currentLevelLosses = losses,
            activeMercyBoostLevelId = if (mercyActive) levelId else null,
            trailMilestoneToast = null
        )

        if (!updated.tutorialDismissed) {
            when {
                updated.tutorialStage == TutorialTrailStage.Part1CompleteWaitNextLevel -> {
                    // Automatically begin Part 2 (Magic Wand, Cosmic Blast, +5 Moves) on the next started level!
                    updated = updated.copy(
                        tutorialStage = TutorialTrailStage.PowerMagicWand,
                        trailPart2LevelId = levelId
                    )
                    persistTrailState(updated)
                }
                updated.tutorialStage.trailPart == 1 && updated.trailPart1LevelId == null -> {
                    updated = updated.copy(trailPart1LevelId = levelId)
                    persistTrailState(updated)
                }
                updated.tutorialStage.trailPart == 1 && updated.trailPart1LevelId != levelId -> {
                    // Player jumped to another level before finishing Part 1 — follow them seamlessly
                    updated = updated.copy(trailPart1LevelId = levelId)
                    persistTrailState(updated)
                }
                updated.tutorialStage.trailPart == 2 && updated.trailPart2LevelId != levelId -> {
                    updated = updated.copy(trailPart2LevelId = levelId)
                    persistTrailState(updated)
                }
            }
        }

        val isTrailActiveForLevel = !updated.tutorialDismissed &&
            updated.tutorialStage != TutorialTrailStage.Completed &&
            updated.tutorialStage != TutorialTrailStage.Part1CompleteWaitNextLevel

        val difficultyProfile = AdaptiveDifficultyDirector.computeDifficultyProfile(
            levelId = levelId,
            winStreak = updated.winStreak,
            consecutiveLosses = losses,
            masteryRating = updated.masteryRating,
            dominantClearsCount = updated.dominantClearsCount,
            hardModeEnabled = updated.hardModeEnabled,
            isTutorialOrTrailActive = isTrailActiveForLevel
        )

        val finalSeedStriped = difficultyProfile.seedStarterStriped ||
            (updated.tutorialStage == TutorialTrailStage.SpecialCandyTip) ||
            (updated.tutorialStage == TutorialTrailStage.MatchBasicsSwipe && !updated.tutorialDismissed)

        val finalProfile = difficultyProfile.copy(seedStarterStriped = finalSeedStriped)
        _state.value = updated.copy(activeDifficultyProfile = finalProfile)
        return finalProfile
    }

    fun recordLevelWin(levelId: Int, movesLeft: Int = 0, maxMoves: Int = 20): Boolean {
        val current = _state.value
        val newStreak = current.winStreak + 1
        val newBest = maxOf(current.bestWinStreak, newStreak)
        val unlockedChest = newStreak > 0 && newStreak % WIN_STREAK_BONUS_THRESHOLD == 0

        val wasHardOrBoss = current.activeDifficultyProfile.tier == DynamicDifficultyTier.HardModeChallenge ||
            current.activeDifficultyProfile.tier == DynamicDifficultyTier.SuddenDeathBoss
        val (newMastery, isDominant) = AdaptiveDifficultyDirector.nextMasteryAfterWin(
            currentMastery = current.masteryRating,
            movesLeft = movesLeft,
            maxMoves = maxMoves,
            wasHardOrBoss = wasHardOrBoss
        )
        val newDominantClears = if (isDominant) current.dominantClearsCount + 1 else current.dominantClearsCount

        appPrefs?.edit()
            ?.putInt("$KEY_LOSS_PREFIX$levelId", 0)
            ?.putInt(KEY_WIN_STREAK, newStreak)
            ?.putInt(KEY_BEST_WIN_STREAK, newBest)
            ?.putBoolean(KEY_PENDING_STREAK_CHEST, unlockedChest || current.hasPendingStreakChest)
            ?.putInt(KEY_MASTERY_RATING, newMastery)
            ?.putInt(KEY_DOMINANT_CLEARS, newDominantClears)
            ?.putLong(KEY_LAST_SESSION_MS, System.currentTimeMillis())
            ?.apply()

        // If player cleared their Part 1 level naturally before finishing all Part 1 steps, smoothly transition to Part 2 on next level
        val currentStage = current.tutorialStage
        val updatedStage = when {
            current.tutorialDismissed -> currentStage
            currentStage.trailPart == 1 && current.trailPart1LevelId == levelId ->
                TutorialTrailStage.Part1CompleteWaitNextLevel
            currentStage.trailPart == 2 && current.trailPart2LevelId == levelId ->
                TutorialTrailStage.Completed
            else -> currentStage
        }
        val tutorialDone = current.tutorialDismissed || updatedStage == TutorialTrailStage.Completed

        val updated = current.copy(
            tutorialStage = updatedStage,
            tutorialDismissed = tutorialDone,
            winStreak = newStreak,
            bestWinStreak = newBest,
            hasPendingStreakChest = unlockedChest || current.hasPendingStreakChest,
            currentLevelLosses = 0,
            activeMercyBoostLevelId = null,
            masteryRating = newMastery,
            dominantClearsCount = newDominantClears
        )
        persistTrailState(updated)
        _state.value = updated
        return unlockedChest
    }

    fun recordLevelLoss(levelId: Int): Int {
        val nextLosses = getConsecutiveLosses(levelId) + 1
        val today = System.currentTimeMillis() / TimeUnit.DAYS.toMillis(1)
        val claimedDay = appPrefs?.getLong(KEY_COMEBACK_CLAIMED_DAY, -1L) ?: -1L
        val offerComeback = nextLosses >= 3 && claimedDay < today
        val loweredMastery = AdaptiveDifficultyDirector.nextMasteryAfterLoss(_state.value.masteryRating)

        appPrefs?.edit()
            ?.putInt("$KEY_LOSS_PREFIX$levelId", nextLosses)
            ?.putInt(KEY_WIN_STREAK, 0)
            ?.putInt(KEY_MASTERY_RATING, loweredMastery)
            ?.putInt(KEY_DOMINANT_CLEARS, 0)
            ?.putLong(KEY_LAST_SESSION_MS, System.currentTimeMillis())
            ?.apply()

        _state.value = _state.value.copy(
            winStreak = 0,
            currentLevelLosses = nextLosses,
            masteryRating = loweredMastery,
            dominantClearsCount = 0,
            hasComebackGiftAvailable = _state.value.hasComebackGiftAvailable || offerComeback
        )
        return nextLosses
    }

    fun claimStreakChest(): Boolean {
        if (!_state.value.hasPendingStreakChest) return false
        appPrefs?.edit()?.putBoolean(KEY_PENDING_STREAK_CHEST, false)?.apply()
        _state.value = _state.value.copy(hasPendingStreakChest = false)
        return true
    }

    fun claimComebackGift(): Boolean {
        if (!_state.value.hasComebackGiftAvailable) return false
        val today = System.currentTimeMillis() / TimeUnit.DAYS.toMillis(1)
        appPrefs?.edit()?.putLong(KEY_COMEBACK_CLAIMED_DAY, today)?.apply()
        _state.value = _state.value.copy(hasComebackGiftAvailable = false)
        return true
    }

    /**
     * Pure evaluator computing how close the player came on their final move.
     * Highlights exact remaining items/score so near-miss offers feel exciting, honest, and transparent.
     */
    fun evaluateNearMiss(
        level: LevelConfig,
        score: Int,
        objectiveProgress: Int
    ): NearMissEvaluation {
        return when (val obj = level.objective) {
            is LevelObjective.TargetScore -> {
                val target = obj.score.coerceAtLeast(1)
                val pct = ((score.toFloat() / target) * 100f).toInt().coerceIn(0, 99)
                val shy = (target - score).coerceAtLeast(1)
                val isNear = pct >= 60 || shy <= 750
                NearMissEvaluation(
                    completionPercent = pct,
                    isNearMiss = isNear,
                    shortfallCount = shy,
                    headline = if (isNear) "JUST MISSED BY A HAIR! 🔥" else "OUT OF MOVES! 💔",
                    detailMessage = if (isNear) {
                        "You were only $shy pts away ($pct% done)! Grab +5 Free Moves & a Striped Blast to clinch it!"
                    } else {
                        "$shy pts left to reach ${obj.score}. Continue with +5 Moves to keep your board!"
                    },
                    offerBonusStriped = isNear
                )
            }
            is LevelObjective.ClearAllJelly -> {
                val total = obj.total.coerceAtLeast(1)
                val pct = ((objectiveProgress.toFloat() / total) * 100f).toInt().coerceIn(0, 99)
                val shy = (total - objectiveProgress).coerceAtLeast(1)
                val isNear = pct >= 60 || shy <= 3
                val noun = if (shy == 1) "Jelly tile" else "Jelly tiles"
                NearMissEvaluation(
                    completionPercent = pct,
                    isNearMiss = isNear,
                    shortfallCount = shy,
                    headline = if (isNear) "ONLY $shy ${if (shy == 1) "JELLY" else "JELLIES"} LEFT! 🔥" else "OUT OF MOVES! 💔",
                    detailMessage = if (isNear) {
                        "So close! Just $shy $noun remaining ($pct% cleared) — +5 Moves + Striped Candy seals the win!"
                    } else {
                        "$shy $noun still remaining. Add +5 Moves to keep all your cleared progress!"
                    },
                    offerBonusStriped = isNear
                )
            }
            is LevelObjective.CollectCandy -> {
                val total = obj.count.coerceAtLeast(1)
                val pct = ((objectiveProgress.toFloat() / total) * 100f).toInt().coerceIn(0, 99)
                val shy = (total - objectiveProgress).coerceAtLeast(1)
                val isNear = pct >= 60 || shy <= 4
                NearMissEvaluation(
                    completionPercent = pct,
                    isNearMiss = isNear,
                    shortfallCount = shy,
                    headline = if (isNear) "ALMOST THERE! ONLY $shy LEFT! 🔥" else "OUT OF MOVES! 💔",
                    detailMessage = if (isNear) {
                        "Just $shy more ${obj.candyType.name} candies needed ($pct% done)! Watch a quick ad for +5 Moves & Striped Blast!"
                    } else {
                        "$shy ${obj.candyType.name} candies left to collect. Continue with +5 Moves!"
                    },
                    offerBonusStriped = isNear
                )
            }
        }
    }

    /** Test helper to reset in-memory state deterministically. */
    internal fun resetForTesting(state: EngagementState = EngagementState()) {
        appPrefs = null
        _state.value = state
    }
}
