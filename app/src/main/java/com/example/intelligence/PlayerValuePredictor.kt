package com.example.intelligence

import kotlin.math.roundToInt

/**
 * Deterministic, explainable local Player Value & Churn Risk prediction engine.
 *
 * Strict fairness guarantees:
 * - Never assigns player value based on country or device tier.
 * - Never penalizes players for declining or watching 0 ads.
 * - Never relies solely on revenue/purchases to measure player value.
 * - Safely normalizes missing, NaN, infinite, or negative inputs.
 * - Runs 100% locally with zero external API calls.
 */
object PlayerValuePredictor {

    fun predictPlayerValue(
        input: PlayerValueInput,
        weights: PredictionWeights = PredictionWeights()
    ): PlayerValuePrediction {
        val days = (input.daysSinceInstall ?: 0).coerceIn(0, 3650)
        val ads24h = (input.adsWatched24h ?: 0).coerceIn(0, 50)
        val avgSessionMin = sanitizeDouble(input.avgSession, default = 4.0).coerceIn(0.0, 180.0)
        val failsInRow = (input.failsInRow ?: 0).coerceIn(0, 30)
        val reviveRate = sanitizeDouble(input.reviveRate, default = 0.0).coerceIn(0.0, 1.0)
        val winStreak = input.recentWinStreak.coerceIn(0, 30)
        val midQuits = input.midLevelQuits.coerceIn(0, 20)
        val absenceHours = sanitizeDouble(input.hoursSinceLastActive, default = 0.0).coerceIn(0.0, 8760.0)

        // Normalized feature scores in [0.0, 1.0]
        val tenureNorm = (days / 30.0).coerceIn(0.0, 1.0)
        val sessionNorm = (avgSessionMin / 15.0).coerceIn(0.0, 1.0)
        val consistencyNorm = (0.50 +
            (winStreak / 5.0).coerceIn(0.0, 0.50) -
            (failsInRow / 6.0).coerceIn(0.0, 0.50)).coerceIn(0.0, 1.0)
        // Optional ad engagement provides a small positive signal above a neutral baseline (0.5)
        // so watching 0 ads NEVER penalizes valueScore!
        val optionalAdNorm = 0.5 + (ads24h / 10.0).coerceIn(0.0, 0.5)
        val reviveNorm = 0.5 + (reviveRate * 0.5)

        val valueWeightSum = (
            weights.tenureWeight +
                weights.sessionEngagementWeight +
                weights.consistencyWeight +
                weights.optionalAdEngagementWeight +
                weights.reviveAffinityWeight
            ).coerceAtLeast(0.001)

        val rawValue = (
            tenureNorm * weights.tenureWeight +
                sessionNorm * weights.sessionEngagementWeight +
                consistencyNorm * weights.consistencyWeight +
                optionalAdNorm * weights.optionalAdEngagementWeight +
                reviveNorm * weights.reviveAffinityWeight
            ) / valueWeightSum

        // Small engagement bonus if player supports the game via purchases (never required for high value)
        val purchaseBoost = if (input.hasActivePurchases) 0.08 else 0.0
        val valueScore = ((rawValue + purchaseBoost) * 100.0).roundToInt().coerceIn(0, 100)

        // Deterministic Churn Risk calculation (0..100)
        val failRiskNorm = (failsInRow / 4.0).coerceIn(0.0, 1.0)
        val shortSessionRiskNorm = when {
            avgSessionMin < 2.0 -> 0.85
            avgSessionMin < 3.0 -> 0.55
            avgSessionMin < 6.0 -> 0.20
            else -> 0.05
        }
        val midQuitRiskNorm = (midQuits / 3.0).coerceIn(0.0, 1.0)
        val inactivityRiskNorm = when {
            absenceHours >= 168.0 -> 1.0
            absenceHours >= 72.0 -> 0.78
            absenceHours >= 24.0 -> 0.45
            else -> 0.05
        }

        val churnWeightSum = (
            weights.churnFailStreakWeight +
                weights.churnShortSessionWeight +
                weights.churnMidQuitWeight +
                weights.churnInactivityWeight
            ).coerceAtLeast(0.001)

        val rawChurn = (
            failRiskNorm * weights.churnFailStreakWeight +
                shortSessionRiskNorm * weights.churnShortSessionWeight +
                midQuitRiskNorm * weights.churnMidQuitWeight +
                inactivityRiskNorm * weights.churnInactivityWeight
            ) / churnWeightSum

        val momentumRelief = (winStreak * 0.05).coerceAtMost(0.20)
        val churnRisk = ((rawChurn - momentumRelief) * 100.0).roundToInt().coerceIn(0, 100)

        val segment = when {
            absenceHours >= 24.0 -> PlayerSegment.RETURNING_PLAYER
            churnRisk >= 68 -> PlayerSegment.AT_RISK_PLAYER
            days <= 2 && avgSessionMin < 10.0 -> PlayerSegment.NEW_PLAYER
            valueScore >= 78 -> PlayerSegment.HIGH_VALUE_PLAYER
            valueScore >= 56 -> PlayerSegment.ENGAGED_PLAYER
            else -> PlayerSegment.CASUAL_PLAYER
        }

        val recommendedDifficulty = when {
            failsInRow >= 2 || churnRisk >= 65 || avgSessionMin < 3.0 -> RecommendedDifficulty.GENTLE
            winStreak >= 3 && churnRisk < 35 -> RecommendedDifficulty.CHALLENGING
            else -> RecommendedDifficulty.BALANCED
        }

        val boosterRecommendation = when {
            failsInRow >= 2 -> "Suggest owned Color Blast or Hammer if level risk > 80%"
            midQuits >= 2 -> "Offer gentle board recovery + optional booster hint"
            else -> "Standby (hints appear only if fail probability > 80%)"
        }

        // Reduce ad pressure when player is frustrated / high churn risk
        val adEligibility = churnRisk < 75 && failsInRow < 2

        val retentionOpportunity = when {
            absenceHours >= 168.0 -> "7-day welcome-back reward available"
            absenceHours >= 72.0 -> "3-day comeback opportunity active"
            absenceHours >= 24.0 -> "24-hour free booster return reward"
            churnRisk >= 70 -> "Anti-frustration relief & clutch revive ready"
            avgSessionMin < 3.0 -> "Short-session gentle first stage"
            else -> "Maintain balanced flow"
        }

        val explanation = buildString {
            append("segment=$segment, value=$valueScore, churn=$churnRisk ")
            append("(days=$days, avgSess=${"%.1f".format(avgSessionMin)}m, fails=$failsInRow, wins=$winStreak, quits=$midQuits, absent=${"%.0f".format(absenceHours)}h; ")
            append("country/device neutral)")
        }

        return PlayerValuePrediction(
            valueScore = valueScore,
            churnRisk = churnRisk,
            playerSegment = segment,
            recommendedDifficulty = recommendedDifficulty,
            boosterRecommendation = boosterRecommendation,
            adEligibility = adEligibility,
            retentionOpportunity = retentionOpportunity,
            explanation = explanation
        )
    }

    private fun sanitizeDouble(value: Double?, default: Double): Double {
        if (value == null || value.isNaN() || value.isInfinite()) return default
        return value
    }
}
