package com.example.intelligence

/**
 * SmartAdController & AdFatigueProtection
 *
 * Strictly enforces Google Play & AdMob compliant ad timing:
 * Interstitial rules:
 *  - Eligible ONLY after a successful level WIN (NEVER after a failed level or mid-level quit).
 *  - Never interrupts active match, animations, or reward collection.
 *  - Respects existing AdMob frequency caps, tutorial immunity (levels 1..10), Remove Ads / VIP,
 *    and AdFatigueProtection (suppresses pressure when player churn risk is high).
 *  - Gameplay always continues smoothly even if an ad fails to load.
 *
 * Revive rules (ALL 5 required):
 *  1. Player is 1 move away from winning.
 *  2. ChurnRisk > 70.
 *  3. Valid rewarded ad is available.
 *  4. Existing game supports a legitimate extra-move revive.
 *  5. Player has not exceeded configured revive limits and is not in revive cooldown.
 *
 * Cooldown rule:
 *  - Rejecting revive twice hides revive offers for the next 3 levels (persisted across restarts)
 *    and restores eligibility automatically once cooldown completes.
 */
class SmartAdController(
    private val memory: PlayerBehaviourMemory,
    private val minInterstitialIntervalMs: Long = DEFAULT_INTERSTITIAL_INTERVAL_MS,
    private val minWinsBetweenInterstitials: Int = DEFAULT_MIN_WINS_BETWEEN_INTERSTITIALS,
    private val tutorialProtectedMaxLevel: Int = DEFAULT_TUTORIAL_MAX_LEVEL,
    private val maxRevivesPerAttempt: Int = DEFAULT_MAX_REVIVES_PER_ATTEMPT
) {

    fun evaluateInterstitial(
        levelId: Int,
        outcome: LevelOutcome,
        isBoardAnimating: Boolean,
        isCollectingReward: Boolean,
        hasRemoveAdsOrVip: Boolean,
        churnRisk: Int,
        antiFrustrationReduceAds: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): InterstitialEligibilityDecision {
        if (outcome != LevelOutcome.WIN) {
            return InterstitialEligibilityDecision(
                allowed = false,
                reason = "Blocked: interstitials are eligible ONLY after a level win (never after fail/quit)"
            )
        }
        if (hasRemoveAdsOrVip) {
            return InterstitialEligibilityDecision(
                allowed = false,
                reason = "Blocked: player holds Remove Ads or VIP entitlement"
            )
        }
        if (levelId <= tutorialProtectedMaxLevel) {
            return InterstitialEligibilityDecision(
                allowed = false,
                reason = "Blocked: onboarding levels 1..$tutorialProtectedMaxLevel are ad-free"
            )
        }
        if (isBoardAnimating || isCollectingReward) {
            return InterstitialEligibilityDecision(
                allowed = false,
                reason = "Blocked: never interrupt active match, animation, or reward collection"
            )
        }
        if (AdFatigueProtection.shouldSuppressInterstitial(churnRisk, antiFrustrationReduceAds, memory.snapshot(nowMs))) {
            return InterstitialEligibilityDecision(
                allowed = false,
                reason = "Blocked by AdFatigueProtection (high churn risk / frustration relief)"
            )
        }

        val snap = memory.snapshot(nowMs)
        val lastShown = memory.getLastInterstitialShownMs()
        if (lastShown > 0L && (nowMs - lastShown) < minInterstitialIntervalMs) {
            return InterstitialEligibilityDecision(
                allowed = false,
                reason = "Blocked: interstitial cooldown active (${(minInterstitialIntervalMs - (nowMs - lastShown)) / 1000}s remaining)"
            )
        }
        if (snap.winsSinceLastInterstitial < minWinsBetweenInterstitials) {
            return InterstitialEligibilityDecision(
                allowed = false,
                reason = "Blocked: frequency cap (${snap.winsSinceLastInterstitial}/$minWinsBetweenInterstitials wins since last interstitial)"
            )
        }

        return InterstitialEligibilityDecision(
            allowed = true,
            reason = "Eligible: post-win interstitial approved"
        )
    }

    /**
     * Evaluates whether the rewarded revive offer may be displayed.
     * Strictly requires ALL 5 conditions plus no active 3-level decline cooldown.
     */
    fun evaluateRevive(
        isOneMoveAwayFromWinning: Boolean,
        churnRisk: Int,
        isRewardedAdAvailable: Boolean,
        supportsLegitimateExtraMoveRevive: Boolean = true,
        revivesUsedThisAttempt: Int = 0
    ): ReviveEligibilityDecision {
        val snap = memory.snapshot()
        if (snap.reviveCooldownLevelsRemaining > 0) {
            return ReviveEligibilityDecision(
                allowed = false,
                reason = "Hidden: revive cooldown active (${snap.reviveCooldownLevelsRemaining} levels remaining after 2 declines)",
                isCooldownActive = true,
                cooldownLevelsRemaining = snap.reviveCooldownLevelsRemaining
            )
        }
        if (!isOneMoveAwayFromWinning) {
            return ReviveEligibilityDecision(
                allowed = false,
                reason = "Hidden: player is not within 1 move of winning"
            )
        }
        if (churnRisk <= REVIVE_CHURN_THRESHOLD) {
            return ReviveEligibilityDecision(
                allowed = false,
                reason = "Hidden: churn risk ($churnRisk) must be > $REVIVE_CHURN_THRESHOLD"
            )
        }
        if (!isRewardedAdAvailable) {
            return ReviveEligibilityDecision(
                allowed = false,
                reason = "Hidden: no valid rewarded ad is currently loaded"
            )
        }
        if (!supportsLegitimateExtraMoveRevive) {
            return ReviveEligibilityDecision(
                allowed = false,
                reason = "Hidden: extra-move revive unsupported for current mode"
            )
        }
        if (revivesUsedThisAttempt >= maxRevivesPerAttempt) {
            return ReviveEligibilityDecision(
                allowed = false,
                reason = "Hidden: per-attempt revive limit ($maxRevivesPerAttempt) reached"
            )
        }
        return ReviveEligibilityDecision(
            allowed = true,
            reason = "Eligible: 1 move away, churnRisk=$churnRisk (>70), rewarded ad ready"
        )
    }

    fun recordInterstitialShown(nowMs: Long = System.currentTimeMillis()) {
        memory.recordInterstitialShown(nowMs)
    }

    fun recordReviveOffered() {
        memory.recordReviveOffered()
    }

    fun recordReviveAccepted(nowMs: Long = System.currentTimeMillis()) {
        memory.recordReviveAccepted(nowMs)
    }

    /**
     * Records a player declining an offered revive.
     * After 2 declines, hides revive offers for the next 3 levels.
     */
    fun recordReviveDeclined(): Int {
        return memory.recordReviveDeclined()
    }

    /**
     * Never reward players for invalid, empty, or unverified ad callbacks.
     */
    fun verifyRewardedAdCallback(transactionId: String?, verifiedByAdSdk: Boolean): Boolean {
        if (!verifiedByAdSdk || transactionId.isNullOrBlank()) return false
        return memory.tryMarkRewardEventClaimed("ad_tx_$transactionId")
    }

    companion object {
        const val DEFAULT_INTERSTITIAL_INTERVAL_MS = 120_000L
        const val DEFAULT_MIN_WINS_BETWEEN_INTERSTITIALS = 3
        const val DEFAULT_TUTORIAL_MAX_LEVEL = 10
        const val DEFAULT_MAX_REVIVES_PER_ATTEMPT = 1
        const val REVIVE_CHURN_THRESHOLD = 70
    }
}

/**
 * AdFatigueProtection: suppresses unnecessary ad pressure when churn risk is high,
 * anti-frustration relief is active, or recent 24h ad count is already elevated.
 */
object AdFatigueProtection {
    private const val MAX_INTERSTITIAL_PRESSURE_ADS_24H = 12

    fun shouldSuppressInterstitial(
        churnRisk: Int,
        antiFrustrationReduceAds: Boolean,
        memorySnapshot: BehaviourMemorySnapshot
    ): Boolean {
        return churnRisk >= 75 ||
            antiFrustrationReduceAds ||
            memorySnapshot.recentFailureStreak >= 2 ||
            memorySnapshot.adsWatched24h >= MAX_INTERSTITIAL_PRESSURE_ADS_24H
    }
}
