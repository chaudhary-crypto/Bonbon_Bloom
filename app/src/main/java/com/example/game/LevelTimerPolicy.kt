package com.example.game

enum class TimerUrgency {
    Normal,
    Warning,
    Critical
}

enum class GameOverReason {
    OutOfMoves,
    OutOfTime
}

data class SpeedBonusResult(
    val bonusCoins: Int = 0,
    val label: String = "",
    val remainingSeconds: Int = 0,
    val totalSeconds: Int = 0
)

/**
 * Pure per-level countdown timer calibration, urgency, and speed-bonus policy.
 *
 * Ensures every stage has a fair, exciting beat-the-clock budget:
 * - Scales cleanly with level move budget, objective complexity, onboarding protection,
 *   and active DynamicDifficultyProfile (Mercy Relief adds time; Boss/Hard trims slightly).
 * - Awards tiered Speed Bonus Coins on victory for beating the clock cleanly.
 * - Supports +30s clutch saves via Watch Ad, Coins, or Diamonds when time runs out.
 */
object LevelTimerPolicy {
    const val MIN_LEVEL_SECONDS = 75
    const val MAX_LEVEL_SECONDS = 210
    const val WARNING_THRESHOLD_SECONDS = 25
    const val CRITICAL_THRESHOLD_SECONDS = 10
    const val EXTRA_TIME_CLUTCH_SECONDS = 30

    fun computeLevelDurationSeconds(
        level: LevelConfig,
        difficultyProfile: DynamicDifficultyProfile = DynamicDifficultyProfile(),
        isTutorialOrTrail: Boolean = false
    ): Int {
        // ~5 seconds per move forms a natural rhythm, adjusted by objective complexity
        val baseFromMoves = (level.maxMoves * 5).coerceIn(85, 165)
        val objectivePadding = when (level.objective) {
            is LevelObjective.ClearAllJelly -> 15
            is LevelObjective.CollectCandy -> 10
            is LevelObjective.TargetScore -> 0
        }
        val onboardingCushion = if (level.id <= 3 || isTutorialOrTrail || difficultyProfile.isProtectedOnboarding) {
            30
        } else {
            0
        }
        val tierDelta = when (difficultyProfile.tier) {
            DynamicDifficultyTier.MercyRelief -> 20
            DynamicDifficultyTier.Balanced -> 0
            DynamicDifficultyTier.RisingHeat -> -5
            DynamicDifficultyTier.HotStreak -> -10
            DynamicDifficultyTier.SuddenDeathBoss -> -15
            DynamicDifficultyTier.HardModeChallenge -> -15
        }
        return (baseFromMoves + objectivePadding + onboardingCushion + tierDelta)
            .coerceIn(MIN_LEVEL_SECONDS, MAX_LEVEL_SECONDS)
    }

    fun evaluateUrgency(remainingSeconds: Int): TimerUrgency {
        return when {
            remainingSeconds <= CRITICAL_THRESHOLD_SECONDS -> TimerUrgency.Critical
            remainingSeconds <= WARNING_THRESHOLD_SECONDS -> TimerUrgency.Warning
            else -> TimerUrgency.Normal
        }
    }

    fun evaluateSpeedBonus(remainingSeconds: Int, totalSeconds: Int): SpeedBonusResult {
        val safeRemaining = remainingSeconds.coerceAtLeast(0)
        val safeTotal = totalSeconds.coerceAtLeast(1)
        if (safeRemaining <= 0) {
            return SpeedBonusResult(
                bonusCoins = 0,
                label = "",
                remainingSeconds = 0,
                totalSeconds = safeTotal
            )
        }
        val ratio = safeRemaining.toFloat() / safeTotal.toFloat()
        return when {
            ratio >= 0.50f -> SpeedBonusResult(
                bonusCoins = 3,
                label = "⚡ Lightning Speed Bonus",
                remainingSeconds = safeRemaining,
                totalSeconds = safeTotal
            )
            ratio >= 0.25f -> SpeedBonusResult(
                bonusCoins = 2,
                label = "🏃 Swift Clear Bonus",
                remainingSeconds = safeRemaining,
                totalSeconds = safeTotal
            )
            else -> SpeedBonusResult(
                bonusCoins = 1,
                label = "⏱️ On-Time Clear Bonus",
                remainingSeconds = safeRemaining,
                totalSeconds = safeTotal
            )
        }
    }

    fun formatSecondsMmSs(totalSeconds: Int): String {
        val clamped = totalSeconds.coerceAtLeast(0)
        val mins = clamped / 60
        val secs = clamped % 60
        return "%02d:%02d".format(mins, secs)
    }
}
