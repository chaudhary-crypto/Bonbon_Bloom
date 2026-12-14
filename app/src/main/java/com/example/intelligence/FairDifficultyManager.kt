package com.example.intelligence

import com.example.game.AdaptiveDifficultyDirector
import com.example.game.LevelConfig

/**
 * FairDifficultyManager (with integrated AdaptiveMoveEngine & DifficultyMemoryEngine)
 *
 * Computes bounded, deterministic, transparent difficulty adjustments:
 * - 2+ consecutive failures -> +15% easy-match opportunity target + 1 extra move on eligible level
 * - 3+ consecutive victories -> -10% easy-match opportunity target (never impossible, never abrupt)
 * - Short session (< 3 minutes) -> gentler first eligible level
 * - Comeback return (3+ days) -> gentle welcome stage
 * - Always preserves original level objectives, respects onboarding protection, and clamps adjustments.
 */
class FairDifficultyManager(
    private val config: DifficultyConfig = DifficultyConfig()
) {
    /**
     * Evaluates the fair difficulty adjustment for the upcoming level before board display.
     */
    fun evaluateAdjustment(
        levelId: Int,
        consecutiveFailures: Int,
        consecutiveWins: Int,
        currentSessionDurationSec: Long,
        shortSessionBoostAlreadyUsed: Boolean,
        isReturningComeback: Boolean = false,
        recentHistory: List<String> = emptyList()
    ): FairDifficultyAdjustment {
        val safeFails = consecutiveFailures.coerceAtLeast(0)
        val safeWins = consecutiveWins.coerceAtLeast(0)
        val isOnboardingProtected = levelId <= config.onboardingProtectedMaxLevel

        // Rule A: Consecutive failures (>= 2) take highest fairness priority
        if (safeFails >= config.consecutiveFailuresThreshold) {
            return FairDifficultyAdjustment(
                mode = DifficultyAdjustmentMode.EASIER_FAIL_STREAK,
                easyMatchDeltaPercent = clampEasyDelta(config.failStreakEasyBoost),
                extraMoves = AdaptiveMoveEngine.computeBoundedExtraMoves(
                    requestedExtraMoves = config.failStreakExtraMoves,
                    maxAllowedExtraMoves = config.maxExtraMoves,
                    isEligibleLevel = levelId >= 1
                ),
                reason = "2+ consecutive failures: +15% easy-match target & +1 extra move"
            )
        }

        // Rule C: Short session (< 3 minutes) makes first eligible level easier
        if (!shortSessionBoostAlreadyUsed && currentSessionDurationSec in 0L until config.shortSessionThresholdSec) {
            return FairDifficultyAdjustment(
                mode = DifficultyAdjustmentMode.EASIER_SHORT_SESSION,
                easyMatchDeltaPercent = clampEasyDelta(config.shortSessionEasyBoost),
                extraMoves = 0,
                reason = "Short session (< 3 min): gentler first eligible level"
            )
        }

        // Returning comeback boost after 3+ days away
        if (isReturningComeback) {
            return FairDifficultyAdjustment(
                mode = DifficultyAdjustmentMode.EASIER_COMEBACK,
                easyMatchDeltaPercent = clampEasyDelta(config.comebackEasyBoost),
                extraMoves = 0,
                reason = "Returning player comeback: gently eased opening board"
            )
        }

        // Rule B: Consecutive victories (>= 3) gently reduces easy-match opportunities by 10%
        // Never applied abruptly on onboarding levels or if recent difficulty memory shows repeated harder boards
        if (safeWins >= config.consecutiveWinsThreshold &&
            !isOnboardingProtected &&
            !DifficultyMemoryEngine.hasExcessiveRecentHardBoards(recentHistory)
        ) {
            return FairDifficultyAdjustment(
                mode = DifficultyAdjustmentMode.SLIGHTLY_HARDER_WIN_STREAK,
                easyMatchDeltaPercent = clampEasyDelta(config.winStreakEasyReduction),
                extraMoves = 0,
                reason = "3+ consecutive wins: -10% easy-match target (fair & bounded)"
            )
        }

        return FairDifficultyAdjustment(
            mode = DifficultyAdjustmentMode.BALANCED,
            easyMatchDeltaPercent = 0f,
            extraMoves = 0,
            reason = "Standard balanced level"
        )
    }

    /**
     * Applies only bounded move adjustments to an existing LevelConfig without altering the original objective.
     */
    fun applyMoveAllowance(baseConfig: LevelConfig, adjustment: FairDifficultyAdjustment): LevelConfig {
        val extra = AdaptiveMoveEngine.computeBoundedExtraMoves(
            requestedExtraMoves = adjustment.extraMoves,
            maxAllowedExtraMoves = config.maxExtraMoves,
            isEligibleLevel = baseConfig.id >= 1
        )
        if (extra <= 0) return baseConfig
        val newMaxMoves = (baseConfig.maxMoves + extra).coerceAtLeast(AdaptiveDifficultyDirector.MIN_SAFE_MOVES)
        return baseConfig.copy(maxMoves = newMaxMoves)
    }

    private fun clampEasyDelta(delta: Float): Float {
        return delta.coerceIn(config.minEasyAdjustment, config.maxEasyAdjustment)
    }
}

/**
 * AdaptiveMoveEngine: guarantees extra move allowances remain strictly bounded
 * and never violate existing level floors or paid extra-move purchase rules.
 */
object AdaptiveMoveEngine {
    fun computeBoundedExtraMoves(
        requestedExtraMoves: Int,
        maxAllowedExtraMoves: Int = 1,
        isEligibleLevel: Boolean = true
    ): Int {
        if (!isEligibleLevel) return 0
        return requestedExtraMoves.coerceIn(0, maxAllowedExtraMoves.coerceAtLeast(0))
    }
}

/**
 * DifficultyMemoryEngine: inspects recent difficulty history so players never
 * experience consecutive punitive difficulty spikes.
 */
object DifficultyMemoryEngine {
    private const val MAX_CONSECUTIVE_HARD_BOARDS = 2

    fun hasExcessiveRecentHardBoards(recentModes: List<String>): Boolean {
        if (recentModes.size < MAX_CONSECUTIVE_HARD_BOARDS) return false
        return recentModes.takeLast(MAX_CONSECUTIVE_HARD_BOARDS)
            .all { it == DifficultyAdjustmentMode.SLIGHTLY_HARDER_WIN_STREAK.name }
    }
}
