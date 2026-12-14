package com.example.intelligence

import com.example.data.UserProfile
import com.example.game.BoosterType
import com.example.game.Cell
import com.example.game.LevelConfig
import com.example.game.LevelObjective
import com.example.game.ObstacleType
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * SessionIntelligence & ComebackIntelligence
 *
 * Tracks session duration, level durations, attempts, mid-level exits, inactivity,
 * and returning-player milestones (24h, 3d, 7d) with anti-clock-manipulation protection
 * and once-per-return-event transactional claim tracking.
 */
class SessionIntelligence(
    private val memory: PlayerBehaviourMemory
) {
    fun onSessionStarted(nowMs: Long = System.currentTimeMillis()): ComebackOffer? {
        if (memory.isClockTampered(nowMs)) {
            return null
        }
        val previousActiveTs = memory.getLastActiveTimestampMs()
        val absenceHours = memory.startSession(nowMs)
        return ComebackIntelligence.evaluateComebackOffer(
            absenceHours = absenceHours,
            previousActiveTimestampMs = previousActiveTs,
            memory = memory
        )
    }

    fun onSessionEnded(nowMs: Long = System.currentTimeMillis()) {
        memory.endSession(nowMs)
    }

    fun isShortSessionEligibleForEase(
        nowMs: Long = System.currentTimeMillis(),
        thresholdSec: Long = 180L
    ): Boolean {
        val snap = memory.snapshot(nowMs)
        return !snap.shortSessionBoostUsedThisSession && snap.currentSessionDurationSec < thresholdSec
    }

    fun evaluateCurrentComebackOffer(nowMs: Long = System.currentTimeMillis()): ComebackOffer? {
        if (memory.isClockTampered(nowMs)) return null
        val snap = memory.snapshot(nowMs)
        return ComebackIntelligence.evaluateComebackOffer(
            absenceHours = snap.lastAbsenceHours,
            previousActiveTimestampMs = snap.lastActiveTimestampMs,
            memory = memory
        )
    }
}

object ComebackIntelligence {
    const val HOURS_24 = 24L
    const val HOURS_3_DAYS = 72L
    const val HOURS_7_DAYS = 168L

    fun evaluateComebackOffer(
        absenceHours: Long,
        previousActiveTimestampMs: Long,
        memory: PlayerBehaviourMemory
    ): ComebackOffer? {
        val tier = when {
            absenceHours >= HOURS_7_DAYS -> ComebackTier.RETURN_7D_WELCOME_BACK_REWARD
            absenceHours >= HOURS_3_DAYS -> ComebackTier.RETURN_3D_COMEBACK_OPPORTUNITY
            absenceHours >= HOURS_24 -> ComebackTier.RETURN_24H_FREE_BOOSTER
            else -> ComebackTier.NONE
        }
        if (tier == ComebackTier.NONE) return null

        // Deterministic event ID anchored to the return bucket prevents double claims across restarts
        val anchorDay = if (previousActiveTimestampMs > 0L) {
            previousActiveTimestampMs / TimeUnit.HOURS.toMillis(6)
        } else {
            absenceHours
        }
        val eventId = "comeback_${tier.name}_$anchorDay"
        if (memory.isRewardEventClaimed(eventId)) return null

        return ComebackOffer(
            tier = tier,
            eventId = eventId,
            absenceHours = absenceHours,
            isClaimed = false
        )
    }
}

/**
 * BoosterRecommendationEngine
 *
 * Calculates failure probability on the live board and recommends the single most useful
 * AVAILABLE booster ONLY when estimated failure probability > 80%.
 * Never auto-consumes or auto-purchases any booster.
 */
object BoosterRecommendationEngine {
    const val RECOMMENDATION_FAIL_PROBABILITY_THRESHOLD = 0.80f

    fun estimateFailureProbability(
        level: LevelConfig,
        score: Int,
        objectiveProgress: Int,
        movesLeft: Int,
        legalMoveCount: Int
    ): Float {
        if (movesLeft <= 0) return 1.0f

        val progressRatio = when (val obj = level.objective) {
            is LevelObjective.TargetScore ->
                (score.toFloat() / obj.score.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            is LevelObjective.ClearAllJelly ->
                (objectiveProgress.toFloat() / obj.total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            is LevelObjective.CollectCandy ->
                (objectiveProgress.toFloat() / obj.count.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        }
        if (progressRatio >= 1.0f) return 0f

        val remainingWork = (1.0f - progressRatio).coerceIn(0f, 1f)
        val moveRatio = (movesLeft.toFloat() / level.maxMoves.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

        // Expected work achievable per remaining move fraction
        val paceGap = (remainingWork - (moveRatio * 1.15f)).coerceIn(-0.5f, 1.0f)
        var failProb = 0.25f + (paceGap * 0.95f)

        if (movesLeft <= 3 && remainingWork > 0.20f) {
            failProb += 0.28f
        } else if (movesLeft <= 5 && remainingWork > 0.35f) {
            failProb += 0.16f
        }

        if (legalMoveCount <= 2) {
            failProb += 0.14f
        }
        return failProb.coerceIn(0f, 0.99f)
    }

    /**
     * Checks whether the player is effectively one move away from winning (used by Revive gate).
     */
    fun isOneMoveAwayFromWinning(
        level: LevelConfig,
        score: Int,
        objectiveProgress: Int
    ): Boolean {
        return when (val obj = level.objective) {
            is LevelObjective.TargetScore -> {
                val gap = (obj.score - score).coerceAtLeast(0)
                val ratio = score.toFloat() / obj.score.coerceAtLeast(1).toFloat()
                gap > 0 && (gap <= 600 || ratio >= 0.85f)
            }
            is LevelObjective.ClearAllJelly -> {
                val remaining = (obj.total - objectiveProgress).coerceAtLeast(0)
                remaining in 1..2
            }
            is LevelObjective.CollectCandy -> {
                val remaining = (obj.count - objectiveProgress).coerceAtLeast(0)
                remaining in 1..3
            }
        }
    }

    fun recommendBooster(
        level: LevelConfig,
        board: List<List<Cell>>,
        score: Int,
        objectiveProgress: Int,
        movesLeft: Int,
        legalMoveCount: Int,
        profile: UserProfile
    ): BoosterSuggestion? {
        val failProb = estimateFailureProbability(level, score, objectiveProgress, movesLeft, legalMoveCount)
        if (failProb <= RECOMMENDATION_FAIL_PROBABILITY_THRESHOLD) return null

        val hasBlockedObstacles = board.any { row ->
            row.any { it.obstacle == ObstacleType.Ice || it.obstacle == ObstacleType.Chocolate || it.jellyCount > 0 }
        }

        // Choose the most helpful booster ONLY from what the player actually owns in inventory!
        val candidateOrder: List<BoosterType> = when {
            movesLeft <= 2 -> listOf(
                BoosterType.ExtraMoves,
                BoosterType.ColorBlast,
                BoosterType.CosmicBlast,
                BoosterType.MagicWand,
                BoosterType.Hammer,
                BoosterType.Shuffle
            )
            level.objective is LevelObjective.CollectCandy -> listOf(
                BoosterType.ColorBlast,
                BoosterType.CosmicBlast,
                BoosterType.MagicWand,
                BoosterType.Hammer,
                BoosterType.ExtraMoves,
                BoosterType.Shuffle
            )
            level.objective is LevelObjective.ClearAllJelly || hasBlockedObstacles -> listOf(
                BoosterType.Hammer,
                BoosterType.MagicWand,
                BoosterType.CosmicBlast,
                BoosterType.ColorBlast,
                BoosterType.ExtraMoves,
                BoosterType.Shuffle
            )
            legalMoveCount <= 2 -> listOf(
                BoosterType.Shuffle,
                BoosterType.ColorBlast,
                BoosterType.Hammer,
                BoosterType.MagicWand,
                BoosterType.ExtraMoves,
                BoosterType.CosmicBlast
            )
            else -> listOf(
                BoosterType.ColorBlast,
                BoosterType.MagicWand,
                BoosterType.Hammer,
                BoosterType.ExtraMoves,
                BoosterType.CosmicBlast,
                BoosterType.Shuffle
            )
        }

        val ownedBest = candidateOrder.firstOrNull { hasOwnedBooster(profile, it) } ?: return null
        val displayName = when (ownedBest) {
            BoosterType.ColorBlast -> "Color Blast"
            BoosterType.Hammer -> "Hammer"
            BoosterType.Shuffle -> "Shuffle"
            BoosterType.ExtraMoves -> "+5 Extra Moves"
            BoosterType.MagicWand -> "Magic Wand"
            BoosterType.CosmicBlast -> "Cosmic Blast"
            else -> "Booster"
        }

        val message = when (ownedBest) {
            BoosterType.ColorBlast -> "Need a little help? Try your Color Blast!"
            BoosterType.Hammer -> "Need a little help? Try your Hammer on a tough tile!"
            BoosterType.ExtraMoves -> "Almost there! Try your +5 Extra Moves booster!"
            else -> "One booster could make this level easier — try your $displayName!"
        }

        return BoosterSuggestion(
            boosterType = ownedBest,
            estimatedFailProbability = failProb,
            message = message,
            reason = "Estimated fail risk ${(failProb * 100).roundToInt()}% (>80%), player owns $displayName"
        )
    }

    private fun hasOwnedBooster(profile: UserProfile, booster: BoosterType): Boolean = when (booster) {
        BoosterType.Hammer -> profile.hammerCount > 0
        BoosterType.Shuffle -> profile.shuffleCount > 0
        BoosterType.ColorBlast -> profile.colorBlastCount > 0
        BoosterType.ExtraMoves -> profile.extraMovesCount > 0
        BoosterType.MagicWand -> profile.magicWandCount > 0
        BoosterType.CosmicBlast -> profile.cosmicBlastCount > 0
        else -> false
    }
}

/**
 * MidLevelQuitDetector
 *
 * Tracks abandoned mid-level quits; after 3 mid-level quits, arms a recovery opportunity
 * that asks BoardQualityValidator/PredictiveBoardEngine to prepare a genuine legal match-4
 * swap on the next fresh board (without mutating displayed boards or altering level objectives).
 */
class MidLevelQuitDetector(
    private val memory: PlayerBehaviourMemory
) {
    fun recordMidLevelQuit(nowMs: Long = System.currentTimeMillis()): Boolean {
        return memory.recordMidLevelQuit(nowMs)
    }

    fun isRecoveryArmed(): Boolean = memory.snapshot().midLevelRecoveryArmed

    fun markRecoveryConsumed() {
        memory.consumeMidLevelRecovery()
    }
}

/**
 * AntiFrustrationEngine
 *
 * Monitors consecutive failures, repeated difficult boards, unsuccessful moves,
 * short sessions, mid-level quitting, booster usage, and inactivity to recommend
 * fair, non-manipulative protective adjustments.
 */
object AntiFrustrationEngine {
    fun assess(
        memorySnapshot: BehaviourMemorySnapshot,
        recentDifficultyHistory: List<String>
    ): AntiFrustrationAssessment {
        var score = 0
        val reasons = mutableListOf<String>()

        if (memorySnapshot.recentFailureStreak >= 2) {
            score += (memorySnapshot.recentFailureStreak * 20).coerceAtMost(45)
            reasons.add("${memorySnapshot.recentFailureStreak} consecutive failures")
        }
        if (memorySnapshot.midLevelQuitCount >= 2) {
            score += (memorySnapshot.midLevelQuitCount * 12).coerceAtMost(30)
            reasons.add("${memorySnapshot.midLevelQuitCount} mid-level quits")
        }
        if (memorySnapshot.unsuccessfulMovesInLevel >= 4) {
            score += 15
            reasons.add("${memorySnapshot.unsuccessfulMovesInLevel} repeated unsuccessful swaps")
        }
        if (memorySnapshot.currentSessionDurationSec in 1L..179L && memorySnapshot.recentFailureStreak >= 1) {
            score += 12
            reasons.add("Short session with early friction")
        }
        if (DifficultyMemoryEngine.hasExcessiveRecentHardBoards(recentDifficultyHistory)) {
            score += 15
            reasons.add("Repeated challenging boards detected")
        }
        if (memorySnapshot.lastAbsenceHours >= 72L) {
            score += 12
            reasons.add("Returning after extended inactivity")
        }

        val clamped = score.coerceIn(0, 100)
        return AntiFrustrationAssessment(
            frustrationScore = clamped,
            shouldEaseDifficulty = clamped >= 35 || memorySnapshot.recentFailureStreak >= 2,
            shouldReduceAdPressure = clamped >= 40 || memorySnapshot.recentFailureStreak >= 2,
            shouldBoostHints = clamped >= 30 || memorySnapshot.unsuccessfulMovesInLevel >= 3,
            shouldArmMatch4Recovery = memorySnapshot.midLevelRecoveryArmed || memorySnapshot.midLevelQuitCount >= 3,
            reasons = reasons
        )
    }
}

/**
 * RewardBalancer & RewardIntegrityEngine
 *
 * Guards free booster distribution, keeps free vs paid rewards strictly separate,
 * prevents duplicate claims across restarts, validates callbacks, and blocks
 * debug reward grants in production builds.
 */
class RewardBalancer(
    private val memory: PlayerBehaviourMemory,
    private val maxDailyFreeBoosters: Int = MAX_DAILY_FREE_BOOSTERS
) {
    fun tryClaimComebackReward(
        offer: ComebackOffer,
        nowMs: Long = System.currentTimeMillis()
    ): RewardGrantResult {
        if (memory.isClockTampered(nowMs)) {
            return RewardGrantResult(
                granted = false,
                reason = "Blocked: device clock rollback detected",
                transactionId = offer.eventId
            )
        }
        val boosterCount = if (offer.tier.rewardBooster != null) 1 else 0
        if (boosterCount > 0 && memory.getDailyFreeBoostersGranted(nowMs) + boosterCount > maxDailyFreeBoosters) {
            return RewardGrantResult(
                granted = false,
                reason = "Daily free booster balance limit ($maxDailyFreeBoosters) reached",
                transactionId = offer.eventId
            )
        }
        val claimedNow = RewardIntegrityEngine.tryCommitAtomicTransaction(memory, offer.eventId)
        if (!claimedNow) {
            return RewardGrantResult(
                granted = false,
                reason = "Duplicate comeback reward blocked (${offer.eventId})",
                transactionId = offer.eventId
            )
        }
        if (boosterCount > 0) {
            memory.incrementDailyFreeBoostersGranted(boosterCount, nowMs)
        }
        return RewardGrantResult(
            granted = true,
            reason = "Comeback reward granted (${offer.tier.name})",
            transactionId = offer.eventId,
            isFreeReward = true
        )
    }

    fun canGrantDebugReward(isDebugBuild: Boolean): Boolean = isDebugBuild

    companion object {
        const val MAX_DAILY_FREE_BOOSTERS = 3
    }
}

object RewardIntegrityEngine {
    fun tryCommitAtomicTransaction(memory: PlayerBehaviourMemory, transactionId: String): Boolean {
        if (transactionId.isBlank()) return false
        return memory.tryMarkRewardEventClaimed(transactionId)
    }
}

/**
 * PerformanceMonitor: lightweight runtime telemetry for board generation speed,
 * validation retries, fallback rates, memory footprint, and non-fatal errors.
 */
class PerformanceMonitor {
    private val lock = Any()
    private var lastGenMs: Long = 0L
    private var totalGenMs: Long = 0L
    private var totalBoards: Int = 0
    private var totalRetries: Int = 0
    private var fallbacks: Int = 0
    private var errors: Int = 0

    fun recordBoardGeneration(elapsedMs: Long, attempts: Int, usedFallback: Boolean) = synchronized(lock) {
        lastGenMs = elapsedMs.coerceAtLeast(0L)
        totalGenMs += lastGenMs
        totalBoards += 1
        totalRetries += (attempts - 1).coerceAtLeast(0)
        if (usedFallback) fallbacks += 1
    }

    fun recordNonFatalError() = synchronized(lock) {
        errors += 1
    }

    fun reset() = synchronized(lock) {
        lastGenMs = 0L
        totalGenMs = 0L
        totalBoards = 0
        totalRetries = 0
        fallbacks = 0
        errors = 0
    }

    fun snapshot(): PerformanceSnapshot = synchronized(lock) {
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).coerceAtLeast(0L)
        PerformanceSnapshot(
            lastBoardGenerationMs = lastGenMs,
            averageBoardGenerationMs = if (totalBoards == 0) 0L else totalGenMs / totalBoards,
            totalBoardsGenerated = totalBoards,
            totalValidationRetries = totalRetries,
            fallbackBoardsCount = fallbacks,
            approxMemoryUsedMb = usedMb,
            recordedNonFatalErrors = errors
        )
    }
}

/**
 * PlayerFairnessAnalytics: audits whether adaptive adjustments remain fair and balanced
 * without creating persistent advantage or disadvantage.
 */
class PlayerFairnessAnalytics {
    private val lock = Any()
    private var easierCount: Int = 0
    private var harderCount: Int = 0
    private var balancedCount: Int = 0
    private var extraMovesTotal: Int = 0
    private var match4Recoveries: Int = 0

    fun recordAdjustment(adjustment: FairDifficultyAdjustment, match4Prepared: Boolean) = synchronized(lock) {
        when (adjustment.mode) {
            DifficultyAdjustmentMode.EASIER_FAIL_STREAK,
            DifficultyAdjustmentMode.EASIER_SHORT_SESSION,
            DifficultyAdjustmentMode.EASIER_COMEBACK -> easierCount++
            DifficultyAdjustmentMode.SLIGHTLY_HARDER_WIN_STREAK -> harderCount++
            DifficultyAdjustmentMode.BALANCED -> balancedCount++
        }
        extraMovesTotal += adjustment.extraMoves.coerceAtLeast(0)
        if (match4Prepared) match4Recoveries++
    }

    fun reset() = synchronized(lock) {
        easierCount = 0
        harderCount = 0
        balancedCount = 0
        extraMovesTotal = 0
        match4Recoveries = 0
    }

    fun snapshot(): FairnessAnalyticsSnapshot = synchronized(lock) {
        FairnessAnalyticsSnapshot(
            easierAdjustmentsCount = easierCount,
            harderAdjustmentsCount = harderCount,
            balancedBoardsCount = balancedCount,
            extraMovesGrantedTotal = extraMovesTotal,
            match4RecoveriesPrepared = match4Recoveries
        )
    }
}
