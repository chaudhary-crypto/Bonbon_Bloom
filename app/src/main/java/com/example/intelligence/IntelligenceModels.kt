package com.example.intelligence

import com.example.game.BoosterType
import com.example.game.GridPosition

enum class PlayerSegment {
    NEW_PLAYER,
    CASUAL_PLAYER,
    ENGAGED_PLAYER,
    HIGH_VALUE_PLAYER,
    AT_RISK_PLAYER,
    RETURNING_PLAYER
}

enum class RecommendedDifficulty {
    GENTLE,
    BALANCED,
    CHALLENGING
}

enum class DifficultyAdjustmentMode {
    EASIER_FAIL_STREAK,
    EASIER_SHORT_SESSION,
    EASIER_COMEBACK,
    BALANCED,
    SLIGHTLY_HARDER_WIN_STREAK
}

enum class LevelOutcome {
    WIN,
    FAIL,
    QUIT
}

enum class ComebackTier(
    val minAbsenceHours: Long,
    val title: String,
    val subtitle: String,
    val bonusCoins: Int,
    val rewardBooster: BoosterType?
) {
    NONE(
        minAbsenceHours = 0L,
        title = "",
        subtitle = "",
        bonusCoins = 0,
        rewardBooster = null
    ),
    RETURN_24H_FREE_BOOSTER(
        minAbsenceHours = 24L,
        title = "Welcome Back! Free Booster",
        subtitle = "Thanks for returning after a break — enjoy 1 free Hammer!",
        bonusCoins = 0,
        rewardBooster = BoosterType.Hammer
    ),
    RETURN_3D_COMEBACK_OPPORTUNITY(
        minAbsenceHours = 72L,
        title = "Comeback Opportunity!",
        subtitle = "Welcome back after 3+ days! Claim +1 Hammer, +15 Coins & a gentler first stage.",
        bonusCoins = 15,
        rewardBooster = BoosterType.Hammer
    ),
    RETURN_7D_WELCOME_BACK_REWARD(
        minAbsenceHours = 168L,
        title = "Grand Welcome-Back Gift!",
        subtitle = "We missed you! Claim your optional gift: +1 Color Blast & +25 Coins.",
        bonusCoins = 25,
        rewardBooster = BoosterType.ColorBlast
    )
}

data class PlayerValueInput(
    val country: String? = null,
    val device: String? = null,
    val daysSinceInstall: Int? = null,
    val adsWatched24h: Int? = null,
    val avgSession: Double? = null, // Average session duration in minutes
    val failsInRow: Int? = null,
    val reviveRate: Double? = null, // 0.0..1.0
    val recentWinStreak: Int = 0,
    val midLevelQuits: Int = 0,
    val hoursSinceLastActive: Double = 0.0,
    val hasActivePurchases: Boolean = false
)

/**
 * Configurable weights for deterministic local player value & churn prediction.
 * Country and device are intentionally excluded from value weighting to guarantee fairness.
 * Refusing ads (adsWatched24h == 0) never incurs a penalty.
 */
data class PredictionWeights(
    val tenureWeight: Double = 0.20,
    val sessionEngagementWeight: Double = 0.35,
    val consistencyWeight: Double = 0.25,
    val optionalAdEngagementWeight: Double = 0.10,
    val reviveAffinityWeight: Double = 0.10,
    val churnFailStreakWeight: Double = 0.42,
    val churnShortSessionWeight: Double = 0.23,
    val churnMidQuitWeight: Double = 0.20,
    val churnInactivityWeight: Double = 0.15
)

data class PlayerValuePrediction(
    val valueScore: Int,
    val churnRisk: Int,
    val playerSegment: PlayerSegment,
    val recommendedDifficulty: RecommendedDifficulty,
    val boosterRecommendation: String,
    val adEligibility: Boolean,
    val retentionOpportunity: String,
    val explanation: String
)

data class DifficultyConfig(
    val consecutiveFailuresThreshold: Int = 2,
    val failStreakEasyBoost: Float = 0.15f,
    val failStreakExtraMoves: Int = 1,
    val consecutiveWinsThreshold: Int = 3,
    val winStreakEasyReduction: Float = -0.10f,
    val shortSessionThresholdSec: Long = 180L,
    val shortSessionEasyBoost: Float = 0.10f,
    val comebackEasyBoost: Float = 0.12f,
    val minEasyAdjustment: Float = -0.10f,
    val maxEasyAdjustment: Float = 0.15f,
    val maxExtraMoves: Int = 1,
    val onboardingProtectedMaxLevel: Int = 3
)

data class FairDifficultyAdjustment(
    val mode: DifficultyAdjustmentMode = DifficultyAdjustmentMode.BALANCED,
    val easyMatchDeltaPercent: Float = 0f,
    val extraMoves: Int = 0,
    val reason: String = "Standard balanced level",
    val respectsExistingRules: Boolean = true
)

data class BoardValidationResult(
    val isValid: Boolean,
    val legalMoveCount: Int,
    val possibleMatchCount: Int,
    val hasMatch4Opportunity: Boolean,
    val match4Move: Pair<GridPosition, GridPosition>? = null,
    val hasAccidentalStartingMatches: Boolean,
    val isObjectiveFeasible: Boolean,
    val isDeadlock: Boolean,
    val boardSeed: Long,
    val attemptsUsed: Int,
    val usedSafeFallback: Boolean = false,
    val patternHash: Int = 0,
    val issues: List<String> = emptyList()
)

data class InterstitialEligibilityDecision(
    val allowed: Boolean,
    val reason: String
)

data class ReviveEligibilityDecision(
    val allowed: Boolean,
    val reason: String,
    val isCooldownActive: Boolean = false,
    val cooldownLevelsRemaining: Int = 0
)

data class BoosterSuggestion(
    val boosterType: BoosterType,
    val estimatedFailProbability: Float,
    val message: String,
    val reason: String
)

data class AntiFrustrationAssessment(
    val frustrationScore: Int,
    val shouldEaseDifficulty: Boolean,
    val shouldReduceAdPressure: Boolean,
    val shouldBoostHints: Boolean,
    val shouldArmMatch4Recovery: Boolean,
    val reasons: List<String>
)

data class ComebackOffer(
    val tier: ComebackTier,
    val eventId: String,
    val absenceHours: Long,
    val isClaimed: Boolean = false
)

data class RewardGrantResult(
    val granted: Boolean,
    val reason: String,
    val transactionId: String,
    val isFreeReward: Boolean = true
)

data class AlgorithmFlags(
    val playerPredictionEnabled: Boolean = true,
    val fairDifficultyEnabled: Boolean = true,
    val boardValidationEnabled: Boolean = true,
    val smartAdTimingEnabled: Boolean = true,
    val sessionIntelligenceEnabled: Boolean = true,
    val boosterRecommendationsEnabled: Boolean = true,
    val midLevelQuitRecoveryEnabled: Boolean = true,
    val antiFrustrationEnabled: Boolean = true
)

data class PerformanceSnapshot(
    val lastBoardGenerationMs: Long = 0L,
    val averageBoardGenerationMs: Long = 0L,
    val totalBoardsGenerated: Int = 0,
    val totalValidationRetries: Int = 0,
    val fallbackBoardsCount: Int = 0,
    val approxMemoryUsedMb: Long = 0L,
    val recordedNonFatalErrors: Int = 0
)

data class FairnessAnalyticsSnapshot(
    val easierAdjustmentsCount: Int = 0,
    val harderAdjustmentsCount: Int = 0,
    val balancedBoardsCount: Int = 0,
    val extraMovesGrantedTotal: Int = 0,
    val match4RecoveriesPrepared: Int = 0
)

data class BehaviourMemorySnapshot(
    val recentWinStreak: Int = 0,
    val recentFailureStreak: Int = 0,
    val averageSessionDurationSec: Long = 0L,
    val currentSessionDurationSec: Long = 0L,
    val sessionCount: Int = 0,
    val daysSinceInstall: Int = 0,
    val adsWatched24h: Int = 0,
    val reviveOfferedCount: Int = 0,
    val reviveAcceptedCount: Int = 0,
    val reviveDeclineStreak: Int = 0,
    val reviveCooldownLevelsRemaining: Int = 0,
    val midLevelQuitCount: Int = 0,
    val midLevelRecoveryArmed: Boolean = false,
    val unsuccessfulMovesInLevel: Int = 0,
    val interstitialShownCount: Int = 0,
    val winsSinceLastInterstitial: Int = 0,
    val lastActiveTimestampMs: Long = 0L,
    val lastAbsenceHours: Long = 0L,
    val shortSessionBoostUsedThisSession: Boolean = false,
    val recentBoosterUsageCount: Int = 0,
    val dailyFreeBoostersGranted: Int = 0
) {
    val reviveAcceptanceRate: Double
        get() = if (reviveOfferedCount <= 0) 0.0 else (reviveAcceptedCount.toDouble() / reviveOfferedCount.toDouble()).coerceIn(0.0, 1.0)
}

data class SmartIntelligenceDebugSnapshot(
    val valueScore: Int = 50,
    val churnRisk: Int = 20,
    val playerSegment: PlayerSegment = PlayerSegment.NEW_PLAYER,
    val difficultyMode: DifficultyAdjustmentMode = DifficultyAdjustmentMode.BALANCED,
    val consecutiveFailures: Int = 0,
    val consecutiveWins: Int = 0,
    val reviveDeclineCount: Int = 0,
    val reviveCooldownLevels: Int = 0,
    val boosterRecommendation: String = "None",
    val easyMatchAdjustmentPercent: Float = 0f,
    val extraMoves: Int = 0,
    val legalMovesCount: Int = 0,
    val boardSeed: Long = 0L,
    val boardValidationStatus: String = "Not validated yet",
    val adEligibility: String = "Win-only (Eligible)",
    val interstitialFrequencyCounter: Int = 0,
    val comebackRewardStatus: String = "None",
    val midLevelQuitCounter: Int = 0,
    val antiFrustrationScore: Int = 0,
    val performance: PerformanceSnapshot = PerformanceSnapshot(),
    val fairness: FairnessAnalyticsSnapshot = FairnessAnalyticsSnapshot(),
    val flags: AlgorithmFlags = AlgorithmFlags(),
    val bestTacticalMoveSummary: String = "Pending",
    val momentumState: String = MomentumState.STEADY_FLOW.name,
    val moveEfficiencyPercent: Int = 100,
    val colorBalancePercent: Int = 100,
    val consecutiveInvalidSwaps: Int = 0,
    val activeRefillBiasPercent: Float = 0f
)

data class SmartIntelligenceUiState(
    val prediction: PlayerValuePrediction = PlayerValuePrediction(
        valueScore = 50,
        churnRisk = 20,
        playerSegment = PlayerSegment.NEW_PLAYER,
        recommendedDifficulty = RecommendedDifficulty.BALANCED,
        boosterRecommendation = "None",
        adEligibility = true,
        retentionOpportunity = "Smooth onboarding",
        explanation = "Initial default state"
    ),
    val activeFairAdjustment: FairDifficultyAdjustment = FairDifficultyAdjustment(),
    val activeBoosterSuggestion: BoosterSuggestion? = null,
    val activeComebackOffer: ComebackOffer? = null,
    val lastBoardValidation: BoardValidationResult? = null,
    val debugSnapshot: SmartIntelligenceDebugSnapshot = SmartIntelligenceDebugSnapshot(),
    val isDebugPanelVisible: Boolean = false
)
