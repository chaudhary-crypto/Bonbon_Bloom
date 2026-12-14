package com.example

import com.example.data.UserProfile
import com.example.game.BoosterType
import com.example.game.Candy
import com.example.game.CandyType
import com.example.game.Cell
import com.example.game.GameEngine
import com.example.game.GridPosition
import com.example.game.LevelCatalog
import com.example.game.LevelConfig
import com.example.game.LevelObjective
import com.example.game.ObstacleType
import com.example.intelligence.AntiFrustrationEngine
import com.example.intelligence.BoardPatternDiversity
import com.example.intelligence.BoardQualityValidator
import com.example.intelligence.BoosterRecommendationEngine
import com.example.intelligence.ComebackTier
import com.example.intelligence.DifficultyAdjustmentMode
import com.example.intelligence.DifficultyConfig
import com.example.intelligence.DifficultyMemoryEngine
import com.example.intelligence.FairDifficultyManager
import com.example.intelligence.LevelOutcome
import com.example.intelligence.MidLevelQuitDetector
import com.example.intelligence.PlayerBehaviourMemory
import com.example.intelligence.PlayerSegment
import com.example.intelligence.PlayerValueInput
import com.example.intelligence.PlayerValuePredictor
import com.example.intelligence.RecommendedDifficulty
import com.example.intelligence.RewardBalancer
import com.example.intelligence.SessionIntelligence
import com.example.intelligence.SmartAdController
import com.example.intelligence.SmartGameIntelligenceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Comprehensive unit & integration test suite for Bonbon Bloom Smart Match-3 Engine V2.0.
 *
 * Covers every test category specified in the V2.0 architecture specification:
 *  - Player Prediction (segments, missing/invalid inputs, country/device neutrality, zero-ad non-penalty)
 *  - Fair Adaptive Difficulty (2 fails -> +15% & +1 move, 3 wins -> -10%, short session, bounds & reset)
 *  - Board Quality Validation (deadlock detection, starting matches, objective feasibility, match-4 prep, fallback)
 *  - Smart Ad Controller (win-only interstitials, fail blocked, animation/reward blocked, 5-condition revive, 2-decline 3-level cooldown, callback integrity)
 *  - Session & Retention Intelligence (24h, 3d, 7d returns, duplicate claim prevention, clock-rollback protection, daily booster cap)
 *  - Booster Recommendations (>80% threshold, owned-only inventory, never auto-consume/purchase)
 *  - Mid-Level Quit Recovery & Anti-Frustration Engine
 *  - Developer-Only Debug Panel (Triple-D timing, non-admin production block, debug reward production block)
 *  - End-to-End Integration with existing GameEngine.loadLevel(...)
 */
class SmartGameIntelligenceV2Test {

    private var fakeClockMs = 1_700_000_000_000L

    @Before
    fun setUp() {
        fakeClockMs = 1_700_000_000_000L
        SmartGameIntelligenceEngine.resetForTesting(
            customMemory = PlayerBehaviourMemory(prefs = null, clock = { fakeClockMs })
        )
    }

    // =========================================================================
    // 1. PLAYER VALUE PREDICTION TESTS
    // =========================================================================

    @Test
    fun playerPrediction_newPlayerSegmentAndBounds() {
        val result = PlayerValuePredictor.predictPlayerValue(
            PlayerValueInput(
                country = "US",
                device = "Pixel 9",
                daysSinceInstall = 0,
                adsWatched24h = 0,
                avgSession = 4.0,
                failsInRow = 0,
                reviveRate = 0.0
            )
        )
        assertEquals(PlayerSegment.NEW_PLAYER, result.playerSegment)
        assertTrue(result.valueScore in 0..100)
        assertTrue(result.churnRisk in 0..100)
        assertTrue(result.explanation.contains("country/device neutral"))
    }

    @Test
    fun playerPrediction_returningPlayerSegment() {
        val result = PlayerValuePredictor.predictPlayerValue(
            PlayerValueInput(
                daysSinceInstall = 20,
                avgSession = 8.0,
                hoursSinceLastActive = 75.0
            )
        )
        assertEquals(PlayerSegment.RETURNING_PLAYER, result.playerSegment)
        assertTrue(result.retentionOpportunity.contains("3-day comeback"))
    }

    @Test
    fun playerPrediction_highlyEngagedAndHighValuePlayers() {
        val engaged = PlayerValuePredictor.predictPlayerValue(
            PlayerValueInput(
                daysSinceInstall = 14,
                adsWatched24h = 0, // Zero ads watched — must NOT be penalized!
                avgSession = 12.0,
                failsInRow = 0,
                recentWinStreak = 4,
                reviveRate = 0.2
            )
        )
        assertTrue(
            "Engaged non-ad player should be ENGAGED or HIGH_VALUE, got ${engaged.playerSegment}",
            engaged.playerSegment == PlayerSegment.ENGAGED_PLAYER ||
                engaged.playerSegment == PlayerSegment.HIGH_VALUE_PLAYER
        )
        assertTrue(engaged.valueScore >= 56)

        val highValue = PlayerValuePredictor.predictPlayerValue(
            PlayerValueInput(
                daysSinceInstall = 45,
                adsWatched24h = 4,
                avgSession = 18.0,
                failsInRow = 0,
                recentWinStreak = 5,
                reviveRate = 0.8,
                hasActivePurchases = true
            )
        )
        assertEquals(PlayerSegment.HIGH_VALUE_PLAYER, highValue.playerSegment)
        assertTrue(highValue.valueScore >= 78)
        assertTrue(highValue.churnRisk < 30)
    }

    @Test
    fun playerPrediction_highChurnRiskPlayer() {
        val atRisk = PlayerValuePredictor.predictPlayerValue(
            PlayerValueInput(
                daysSinceInstall = 10,
                avgSession = 1.5,
                failsInRow = 4,
                midLevelQuits = 3,
                hoursSinceLastActive = 12.0
            )
        )
        assertEquals(PlayerSegment.AT_RISK_PLAYER, atRisk.playerSegment)
        assertTrue("Expected churnRisk > 70, got ${atRisk.churnRisk}", atRisk.churnRisk > 70)
        assertEquals(RecommendedDifficulty.GENTLE, atRisk.recommendedDifficulty)
        assertFalse("High churn risk player should not face heavy ad eligibility", atRisk.adEligibility)
    }

    @Test
    fun playerPrediction_missingAndInvalidInputsStayValid() {
        val missing = PlayerValuePredictor.predictPlayerValue(PlayerValueInput())
        assertTrue(missing.valueScore in 0..100)
        assertTrue(missing.churnRisk in 0..100)

        val invalid = PlayerValuePredictor.predictPlayerValue(
            PlayerValueInput(
                daysSinceInstall = -500,
                adsWatched24h = -10,
                avgSession = Double.NaN,
                failsInRow = -99,
                reviveRate = Double.POSITIVE_INFINITY,
                hoursSinceLastActive = Double.NEGATIVE_INFINITY
            )
        )
        assertTrue(invalid.valueScore in 0..100)
        assertTrue(invalid.churnRisk in 0..100)
    }

    @Test
    fun playerPrediction_countryAndDeviceStrictlyNeutralAndNoAdRefusalPenalty() {
        val a = PlayerValuePredictor.predictPlayerValue(
            PlayerValueInput(country = "US", device = "Pixel 9 Pro", daysSinceInstall = 10, adsWatched24h = 0, avgSession = 10.0)
        )
        val b = PlayerValuePredictor.predictPlayerValue(
            PlayerValueInput(country = "IN", device = "Budget Phone", daysSinceInstall = 10, adsWatched24h = 0, avgSession = 10.0)
        )
        assertEquals(a.valueScore, b.valueScore)
        assertEquals(a.churnRisk, b.churnRisk)
        assertEquals(a.playerSegment, b.playerSegment)
        // Refusing ads (0 ads) keeps a healthy non-penalized score
        assertTrue("Watching 0 ads must not penalize player into low value", a.valueScore >= 50)
    }

    // =========================================================================
    // 2. FAIR ADAPTIVE DIFFICULTY TESTS
    // =========================================================================

    @Test
    fun fairDifficulty_twoConsecutiveFailuresGrants15PercentAndOneExtraMove() {
        val manager = FairDifficultyManager()
        val adj = manager.evaluateAdjustment(
            levelId = 15,
            consecutiveFailures = 2,
            consecutiveWins = 0,
            currentSessionDurationSec = 300L,
            shortSessionBoostAlreadyUsed = true
        )
        assertEquals(DifficultyAdjustmentMode.EASIER_FAIL_STREAK, adj.mode)
        assertEquals(0.15f, adj.easyMatchDeltaPercent, 0.0001f)
        assertEquals(1, adj.extraMoves)

        val base = LevelCatalog.getLevel(15)
        val adjustedConfig = manager.applyMoveAllowance(base, adj)
        assertEquals(base.maxMoves + 1, adjustedConfig.maxMoves)
        assertEquals("Original level objective must be preserved", base.objective, adjustedConfig.objective)
    }

    @Test
    fun fairDifficulty_threeConsecutiveWinsReducesEasyMatchesBy10PercentBounded() {
        val manager = FairDifficultyManager()
        val adj = manager.evaluateAdjustment(
            levelId = 20,
            consecutiveFailures = 0,
            consecutiveWins = 3,
            currentSessionDurationSec = 400L,
            shortSessionBoostAlreadyUsed = true
        )
        assertEquals(DifficultyAdjustmentMode.SLIGHTLY_HARDER_WIN_STREAK, adj.mode)
        assertEquals(-0.10f, adj.easyMatchDeltaPercent, 0.0001f)
        assertEquals(0, adj.extraMoves)

        // Onboarding levels (1..3) are protected from harder adjustment
        val onboardingAdj = manager.evaluateAdjustment(
            levelId = 2,
            consecutiveFailures = 0,
            consecutiveWins = 5,
            currentSessionDurationSec = 400L,
            shortSessionBoostAlreadyUsed = true
        )
        assertEquals(DifficultyAdjustmentMode.BALANCED, onboardingAdj.mode)

        // DifficultyMemoryEngine prevents 3 consecutive harder boards
        val repeatedHardHistory = listOf(
            DifficultyAdjustmentMode.SLIGHTLY_HARDER_WIN_STREAK.name,
            DifficultyAdjustmentMode.SLIGHTLY_HARDER_WIN_STREAK.name
        )
        assertTrue(DifficultyMemoryEngine.hasExcessiveRecentHardBoards(repeatedHardHistory))
        val dampedAdj = manager.evaluateAdjustment(
            levelId = 20,
            consecutiveFailures = 0,
            consecutiveWins = 5,
            currentSessionDurationSec = 400L,
            shortSessionBoostAlreadyUsed = true,
            recentHistory = repeatedHardHistory
        )
        assertEquals(DifficultyAdjustmentMode.BALANCED, dampedAdj.mode)
    }

    @Test
    fun fairDifficulty_shortSessionUnder3MinutesMakesFirstLevelEasier() {
        val manager = FairDifficultyManager()
        val first = manager.evaluateAdjustment(
            levelId = 12,
            consecutiveFailures = 0,
            consecutiveWins = 0,
            currentSessionDurationSec = 90L,
            shortSessionBoostAlreadyUsed = false
        )
        assertEquals(DifficultyAdjustmentMode.EASIER_SHORT_SESSION, first.mode)
        assertTrue(first.easyMatchDeltaPercent > 0f)

        val second = manager.evaluateAdjustment(
            levelId = 13,
            consecutiveFailures = 0,
            consecutiveWins = 0,
            currentSessionDurationSec = 120L,
            shortSessionBoostAlreadyUsed = true
        )
        assertEquals(DifficultyAdjustmentMode.BALANCED, second.mode)
    }

    @Test
    fun fairDifficulty_enforcesConfigurableBoundsAndResetsAfterWin() {
        val extremeConfig = DifficultyConfig(
            failStreakEasyBoost = 0.99f,
            failStreakExtraMoves = 10,
            winStreakEasyReduction = -0.99f,
            minEasyAdjustment = -0.10f,
            maxEasyAdjustment = 0.15f,
            maxExtraMoves = 1
        )
        val manager = FairDifficultyManager(extremeConfig)
        val clampedFail = manager.evaluateAdjustment(10, 5, 0, 300L, true)
        assertEquals(0.15f, clampedFail.easyMatchDeltaPercent, 0.0001f)
        assertEquals(1, clampedFail.extraMoves)

        val clampedWin = manager.evaluateAdjustment(10, 0, 8, 300L, true)
        assertEquals(-0.10f, clampedWin.easyMatchDeltaPercent, 0.0001f)

        // Verify failure streak resets after winning via PlayerBehaviourMemory
        val mem = PlayerBehaviourMemory(clock = { fakeClockMs })
        mem.recordLevelFailure(fakeClockMs)
        mem.recordLevelFailure(fakeClockMs)
        assertEquals(2, mem.snapshot(fakeClockMs).recentFailureStreak)
        mem.recordLevelWin(fakeClockMs)
        assertEquals(0, mem.snapshot(fakeClockMs).recentFailureStreak)
        assertEquals(1, mem.snapshot(fakeClockMs).recentWinStreak)
    }

    // =========================================================================
    // 3. BOARD QUALITY VALIDATION TESTS
    // =========================================================================

    @Test
    fun boardValidation_detectsDeadlockAndAccidentalStartingMatches() {
        val level = LevelCatalog.getLevel(1)

        // 1. Zero legal moves deadlock board (checkerboard of 6 alternating colors across 4x4)
        val types = listOf(
            CandyType.Strawberry, CandyType.Lemon, CandyType.Blueberry,
            CandyType.Grape, CandyType.Orange, CandyType.Mint
        )
        var id = 1
        val deadlockBoard = List(4) { r ->
            List(4) { c ->
                val color = types[(r * 3 + c) % types.size]
                Cell(GridPosition(r, c), Candy(id++, color))
            }
        }
        val deadlockResult = BoardQualityValidator.validateBoard(deadlockBoard, level, boardSeed = 101L)
        assertFalse(deadlockResult.isValid)
        assertTrue(deadlockResult.isDeadlock)
        assertEquals(0, deadlockResult.legalMoveCount)

        // 2. Accidental starting match (row 0 has 3 Strawberries in a row)
        val startingMatchBoard = deadlockBoard.mapIndexed { r, row ->
            row.mapIndexed { c, cell ->
                if (r == 0 && c in 0..2) cell.copy(candy = Candy(id++, CandyType.Strawberry)) else cell
            }
        }
        val matchResult = BoardQualityValidator.validateBoard(startingMatchBoard, level, boardSeed = 102L)
        assertFalse(matchResult.isValid)
        assertTrue(matchResult.hasAccidentalStartingMatches)
    }

    @Test
    fun boardValidation_generatedBoardIsValidSeededAndSupportsMatch4Preparation() {
        val idGen = AtomicInteger(1)
        val level = LevelCatalog.getLevel(8)

        val pkg = BoardQualityValidator.generateValidatedBoard(
            config = level,
            baseSeed = 42_000L,
            easyMatchDeltaPercent = 0.15f,
            preferMatch4Opportunity = true,
            nextCandyId = { idGen.getAndIncrement() }
        )
        assertTrue("Generated board must pass all quality checks", pkg.validation.isValid)
        assertFalse("Must have zero accidental starting matches", pkg.validation.hasAccidentalStartingMatches)
        assertFalse("Must never present a deadlock board", pkg.validation.isDeadlock)
        assertTrue("Must have at least 1 legal move", pkg.validation.legalMoveCount >= 1)
        assertTrue("Objective must be feasible", pkg.validation.isObjectiveFeasible)
        assertTrue("Must prepare a genuine legal match-4 swap when requested", pkg.validation.hasMatch4Opportunity)
        assertNotNull(pkg.validation.match4Move)
        assertNotEquals(0L, pkg.validation.boardSeed)
        assertTrue(pkg.validation.attemptsUsed in 1..BoardQualityValidator.DEFAULT_MAX_ATTEMPTS)
    }

    @Test
    fun boardValidation_safeShuffleRepairsDeadlockWithoutInfiniteLoops() {
        val idGen = AtomicInteger(500)
        val scoreLevel = LevelCatalog.getLevel(1)
        val types = listOf(
            CandyType.Strawberry, CandyType.Lemon, CandyType.Blueberry,
            CandyType.Grape, CandyType.Orange, CandyType.Mint
        )
        val deadlockBoard = List(8) { r ->
            List(8) { c ->
                val color = types[(r * 3 + c) % types.size]
                Cell(GridPosition(r, c), Candy(idGen.getAndIncrement(), color))
            }
        }
        val repaired = BoardQualityValidator.safeShuffleBoard(
            board = deadlockBoard,
            config = scoreLevel,
            seed = 777L,
            nextCandyId = { idGen.getAndIncrement() }
        )
        assertTrue(repaired.validation.isValid)
        assertFalse(repaired.validation.isDeadlock)
        assertTrue(repaired.validation.legalMoveCount >= 1)
        assertNotEquals(
            BoardPatternDiversity.computePatternHash(deadlockBoard),
            repaired.validation.patternHash
        )

        // Objective feasibility check: ClearAllJelly level with zero jelly cells on board must fail feasibility
        val jellyLevel = LevelCatalog.getLevel(5)
        if (jellyLevel.objective is LevelObjective.ClearAllJelly && jellyLevel.initialJellyPositions.isNotEmpty()) {
            val infeasible = BoardQualityValidator.validateBoard(repaired.board, jellyLevel, boardSeed = 778L)
            assertFalse("Board missing required jelly must fail objective feasibility", infeasible.isObjectiveFeasible)
            assertFalse(infeasible.isValid)
        }
    }

    // =========================================================================
    // 4. SMART ADVERTISEMENT TIMING & REVIVE TESTS
    // =========================================================================

    @Test
    fun smartAdController_interstitialEligibleOnlyOnWinNeverOnFailOrInterruptions() {
        val mem = PlayerBehaviourMemory(clock = { fakeClockMs })
        val controller = SmartAdController(mem)

        // Win 3 levels to satisfy frequency cap (3 wins between interstitials)
        mem.recordLevelWin(fakeClockMs)
        mem.recordLevelWin(fakeClockMs)
        mem.recordLevelWin(fakeClockMs)

        // 1. After a failed level -> ALWAYS BLOCKED
        val afterFail = controller.evaluateInterstitial(
            levelId = 15,
            outcome = LevelOutcome.FAIL,
            isBoardAnimating = false,
            isCollectingReward = false,
            hasRemoveAdsOrVip = false,
            churnRisk = 20,
            nowMs = fakeClockMs
        )
        assertFalse("Interstitial must NEVER show after a failed level", afterFail.allowed)

        // 2. During active animation or reward collection -> BLOCKED
        val duringAnim = controller.evaluateInterstitial(
            levelId = 15,
            outcome = LevelOutcome.WIN,
            isBoardAnimating = true,
            isCollectingReward = false,
            hasRemoveAdsOrVip = false,
            churnRisk = 20,
            nowMs = fakeClockMs
        )
        assertFalse(duringAnim.allowed)

        val duringReward = controller.evaluateInterstitial(
            levelId = 15,
            outcome = LevelOutcome.WIN,
            isBoardAnimating = false,
            isCollectingReward = true,
            hasRemoveAdsOrVip = false,
            churnRisk = 20,
            nowMs = fakeClockMs
        )
        assertFalse(duringReward.allowed)

        // 3. Clean level win outside onboarding with caps met -> ALLOWED
        val onWin = controller.evaluateInterstitial(
            levelId = 15,
            outcome = LevelOutcome.WIN,
            isBoardAnimating = false,
            isCollectingReward = false,
            hasRemoveAdsOrVip = false,
            churnRisk = 20,
            nowMs = fakeClockMs
        )
        assertTrue("Expected eligible win interstitial, got: ${onWin.reason}", onWin.allowed)

        // 4. Immediately after showing -> cooldown blocks next interstitial
        controller.recordInterstitialShown(fakeClockMs)
        val tooSoon = controller.evaluateInterstitial(
            levelId = 16,
            outcome = LevelOutcome.WIN,
            isBoardAnimating = false,
            isCollectingReward = false,
            hasRemoveAdsOrVip = false,
            churnRisk = 20,
            nowMs = fakeClockMs + 30_000L
        )
        assertFalse(tooSoon.allowed)
    }

    @Test
    fun smartAdController_reviveRequiresAllFiveConditionsAndTwoDeclinesTriggerThreeLevelCooldown() {
        val mem = PlayerBehaviourMemory(clock = { fakeClockMs })
        val controller = SmartAdController(mem)

        // ChurnRisk <= 70 -> blocked
        assertFalse(
            controller.evaluateRevive(
                isOneMoveAwayFromWinning = true,
                churnRisk = 70,
                isRewardedAdAvailable = true,
                supportsLegitimateExtraMoveRevive = true,
                revivesUsedThisAttempt = 0
            ).allowed
        )

        // Ad failed to load (unavailable) -> blocked
        assertFalse(
            controller.evaluateRevive(
                isOneMoveAwayFromWinning = true,
                churnRisk = 82,
                isRewardedAdAvailable = false,
                supportsLegitimateExtraMoveRevive = true,
                revivesUsedThisAttempt = 0
            ).allowed
        )

        // Not 1 move away -> blocked
        assertFalse(
            controller.evaluateRevive(
                isOneMoveAwayFromWinning = false,
                churnRisk = 82,
                isRewardedAdAvailable = true,
                supportsLegitimateExtraMoveRevive = true,
                revivesUsedThisAttempt = 0
            ).allowed
        )

        // All 5 conditions satisfied -> allowed
        val eligible = controller.evaluateRevive(
            isOneMoveAwayFromWinning = true,
            churnRisk = 82,
            isRewardedAdAvailable = true,
            supportsLegitimateExtraMoveRevive = true,
            revivesUsedThisAttempt = 0
        )
        assertTrue(eligible.allowed)

        // Decline revive TWICE -> hides revive for the next 3 levels!
        assertEquals(0, controller.recordReviveDeclined())
        assertEquals(3, controller.recordReviveDeclined())

        val cooledDown = controller.evaluateRevive(
            isOneMoveAwayFromWinning = true,
            churnRisk = 90,
            isRewardedAdAvailable = true,
            supportsLegitimateExtraMoveRevive = true,
            revivesUsedThisAttempt = 0
        )
        assertFalse(cooledDown.allowed)
        assertTrue(cooledDown.isCooldownActive)
        assertEquals(3, cooledDown.cooldownLevelsRemaining)

        // Progress 3 levels -> cooldown decrements 3 -> 2 -> 1 -> 0 and restores eligibility
        mem.recordLevelWin(fakeClockMs)
        assertEquals(2, mem.snapshot(fakeClockMs).reviveCooldownLevelsRemaining)
        mem.recordLevelFailure(fakeClockMs)
        assertEquals(1, mem.snapshot(fakeClockMs).reviveCooldownLevelsRemaining)
        mem.recordLevelWin(fakeClockMs)
        assertEquals(0, mem.snapshot(fakeClockMs).reviveCooldownLevelsRemaining)

        val restored = controller.evaluateRevive(
            isOneMoveAwayFromWinning = true,
            churnRisk = 85,
            isRewardedAdAvailable = true,
            supportsLegitimateExtraMoveRevive = true,
            revivesUsedThisAttempt = 0
        )
        assertTrue("Revive must restore eligibility after 3-level cooldown", restored.allowed)

        // Callback integrity: unverified or duplicate callbacks must be rejected
        assertFalse(controller.verifyRewardedAdCallback("tx_1", verifiedByAdSdk = false))
        assertFalse(controller.verifyRewardedAdCallback("", verifiedByAdSdk = true))
        assertTrue(controller.verifyRewardedAdCallback("tx_valid_1", verifiedByAdSdk = true))
        assertFalse("Duplicate ad callback must be blocked", controller.verifyRewardedAdCallback("tx_valid_1", verifiedByAdSdk = true))
    }

    // =========================================================================
    // 5. SESSION INTELLIGENCE, COMEBACK REWARDS & ANTI-TAMPERING TESTS
    // =========================================================================

    @Test
    fun sessionIntelligence_returnMilestones24h3d7dAndDuplicateAndClockTamperProtection() {
        val mem = PlayerBehaviourMemory(clock = { fakeClockMs })
        val session = SessionIntelligence(mem)
        val balancer = RewardBalancer(mem)

        // First active timestamp
        mem.setLastActiveTimestampForTesting(fakeClockMs)

        // 1. Return after 24 hours -> Free Booster
        val t24h = fakeClockMs + TimeUnit.HOURS.toMillis(25)
        val offer24h = session.onSessionStarted(t24h)
        assertNotNull(offer24h)
        assertEquals(ComebackTier.RETURN_24H_FREE_BOOSTER, offer24h!!.tier)

        val firstClaim = balancer.tryClaimComebackReward(offer24h, t24h)
        assertTrue(firstClaim.granted)
        val duplicateClaim = balancer.tryClaimComebackReward(offer24h, t24h)
        assertFalse("Duplicate comeback reward claim must be blocked", duplicateClaim.granted)

        // 2. Return after 3 days -> Comeback Opportunity
        val t3d = t24h + TimeUnit.HOURS.toMillis(75)
        val offer3d = session.onSessionStarted(t3d)
        assertNotNull(offer3d)
        assertEquals(ComebackTier.RETURN_3D_COMEBACK_OPPORTUNITY, offer3d!!.tier)
        assertTrue(balancer.tryClaimComebackReward(offer3d, t3d).granted)

        // 3. Return after 7 days -> Optional Welcome-Back Reward
        val t7d = t3d + TimeUnit.DAYS.toMillis(8)
        val offer7d = session.onSessionStarted(t7d)
        assertNotNull(offer7d)
        assertEquals(ComebackTier.RETURN_7D_WELCOME_BACK_REWARD, offer7d!!.tier)
        assertTrue(balancer.tryClaimComebackReward(offer7d, t7d).granted)

        // 4. Clock rollback manipulation -> blocked!
        val rolledBackTime = t7d - TimeUnit.HOURS.toMillis(48)
        assertTrue(mem.isClockTampered(rolledBackTime))
        assertNull("Clock rollback must never generate comeback rewards", session.onSessionStarted(rolledBackTime))
        assertFalse(balancer.tryClaimComebackReward(offer7d.copy(eventId = "tampered_event"), rolledBackTime).granted)

        // 5. Production debug reward grant strictly blocked
        assertFalse(balancer.canGrantDebugReward(isDebugBuild = false))
        assertTrue(balancer.canGrantDebugReward(isDebugBuild = true))
    }

    // =========================================================================
    // 6. BOOSTER RECOMMENDATION, MID-LEVEL QUIT & ANTI-FRUSTRATION TESTS
    // =========================================================================

    @Test
    fun boosterRecommendation_onlyAbove80PercentAndOnlyOwnedBoosters() {
        val level = LevelCatalog.getLevel(25).copy(
            maxMoves = 20,
            targetScore = 5000,
            objective = LevelObjective.TargetScore(5000),
            star1Score = 5000,
            star2Score = 7000,
            star3Score = 9000
        )
        val emptyBoard = emptyList<List<Cell>>()

        // Comfortable state (<= 80% fail probability) -> null
        val ownedProfile = UserProfile(colorBlastCount = 2, hammerCount = 1, extraMovesCount = 0)
        val comfortable = BoosterRecommendationEngine.recommendBooster(
            level = level,
            board = emptyBoard,
            score = 4000,
            objectiveProgress = 4000,
            movesLeft = 15,
            legalMoveCount = 10,
            profile = ownedProfile
        )
        assertNull(comfortable)

        // Critical state (> 80% fail probability) with owned Color Blast -> recommends Color Blast
        val urgent = BoosterRecommendationEngine.recommendBooster(
            level = level,
            board = emptyBoard,
            score = 600,
            objectiveProgress = 600,
            movesLeft = 2,
            legalMoveCount = 2,
            profile = ownedProfile
        )
        assertNotNull(urgent)
        assertEquals(BoosterType.ColorBlast, urgent!!.boosterType)
        assertTrue(urgent.estimatedFailProbability > 0.80f)
        assertTrue(urgent.message.contains("Color Blast"))

        // Zero inventory -> NEVER auto-purchases or suggests unowned boosters
        val emptyInventoryProfile = UserProfile(
            hammerCount = 0,
            shuffleCount = 0,
            colorBlastCount = 0,
            extraMovesCount = 0,
            magicWandCount = 0,
            cosmicBlastCount = 0
        )
        val noOwned = BoosterRecommendationEngine.recommendBooster(
            level = level,
            board = emptyBoard,
            score = 600,
            objectiveProgress = 600,
            movesLeft = 2,
            legalMoveCount = 2,
            profile = emptyInventoryProfile
        )
        assertNull("Must return null when player owns no eligible booster", noOwned)
    }

    @Test
    fun midLevelQuitDetector_armsRecoveryAfterThreeQuitsAndAntiFrustrationResponds() {
        val mem = PlayerBehaviourMemory(clock = { fakeClockMs })
        val detector = MidLevelQuitDetector(mem)

        assertFalse(detector.recordMidLevelQuit(fakeClockMs))
        assertFalse(detector.recordMidLevelQuit(fakeClockMs))
        assertTrue("3rd mid-level quit must arm match-4 recovery", detector.recordMidLevelQuit(fakeClockMs))
        assertTrue(detector.isRecoveryArmed())

        val assessment = AntiFrustrationEngine.assess(mem.snapshot(fakeClockMs), emptyList())
        assertTrue(assessment.shouldArmMatch4Recovery)
        assertTrue(assessment.frustrationScore >= 30)

        // Winning consumes & resets recovery cleanly
        mem.recordLevelWin(fakeClockMs)
        assertFalse(detector.isRecoveryArmed())
    }

    // =========================================================================
    // 7. DEBUG PANEL ACTIVATION & PRODUCTION SECURITY TESTS
    // =========================================================================

    @Test
    fun debugPanel_tripleDWithin2SecondsActivatesForDeveloperOnlyNeverNormalProdUser() {
        // 1. Normal Play Store production user (isDebugBuild=false, non-admin email) -> ALWAYS BLOCKED
        assertFalse(
            SmartGameIntelligenceEngine.isDeveloperDebugAllowed(
                isDebugBuild = false,
                userEmail = "regularplayer@gmail.com"
            )
        )
        assertFalse(SmartGameIntelligenceEngine.handleDebugKeyPress('D', 1000L, isDebugBuild = false, userEmail = "regularplayer@gmail.com"))
        assertFalse(SmartGameIntelligenceEngine.handleDebugKeyPress('D', 1200L, isDebugBuild = false, userEmail = "regularplayer@gmail.com"))
        assertFalse(SmartGameIntelligenceEngine.handleDebugKeyPress('D', 1400L, isDebugBuild = false, userEmail = "regularplayer@gmail.com"))
        assertFalse(SmartGameIntelligenceEngine.uiState.value.isDebugPanelVisible)

        // 2. Developer with wrong timing (> 2000ms spread) -> NOT triggered
        assertFalse(SmartGameIntelligenceEngine.handleDebugKeyPress('D', 1000L, isDebugBuild = true))
        assertFalse(SmartGameIntelligenceEngine.handleDebugKeyPress('D', 2500L, isDebugBuild = true))
        assertFalse(SmartGameIntelligenceEngine.handleDebugKeyPress('D', 4600L, isDebugBuild = true))
        assertFalse(SmartGameIntelligenceEngine.uiState.value.isDebugPanelVisible)

        // 3. Wrong key resets sequence
        assertFalse(SmartGameIntelligenceEngine.handleDebugKeyPress('D', 10_000L, isDebugBuild = true))
        assertFalse(SmartGameIntelligenceEngine.handleDebugKeyPress('A', 10_200L, isDebugBuild = true))
        assertFalse(SmartGameIntelligenceEngine.handleDebugKeyPress('D', 10_400L, isDebugBuild = true))
        assertFalse(SmartGameIntelligenceEngine.uiState.value.isDebugPanelVisible)

        // 4. 3x 'D' within 2 seconds in debug build -> ACTIVATES & toggles cleanly
        assertFalse(SmartGameIntelligenceEngine.handleDebugKeyPress('D', 20_000L, isDebugBuild = true))
        assertFalse(SmartGameIntelligenceEngine.handleDebugKeyPress('D', 20_400L, isDebugBuild = true))
        assertTrue(SmartGameIntelligenceEngine.handleDebugKeyPress('D', 20_900L, isDebugBuild = true))
        assertTrue(SmartGameIntelligenceEngine.uiState.value.isDebugPanelVisible)
    }

    // =========================================================================
    // 8. END-TO-END INTEGRATION WITH EXISTING GAMEENGINE
    // =========================================================================

    @Test
    fun endToEndIntegration_gameEngineLoadLevelUsesFairDifficultyAndBoardQualityValidator() {
        val engine = GameEngine()

        // Simulate 2 consecutive failures + 3 mid-level quits -> fail streak boost + match-4 recovery armed
        SmartGameIntelligenceEngine.onLevelFailed(fakeClockMs)
        SmartGameIntelligenceEngine.onLevelFailed(fakeClockMs)
        SmartGameIntelligenceEngine.onMidLevelQuit(fakeClockMs)
        SmartGameIntelligenceEngine.onMidLevelQuit(fakeClockMs)
        val armed = SmartGameIntelligenceEngine.onMidLevelQuit(fakeClockMs)
        assertTrue(armed)

        val (fairAdj, preferMatch4) = SmartGameIntelligenceEngine.prepareLevelStart(
            levelId = 14,
            profile = UserProfile(hammerCount = 2, colorBlastCount = 1),
            nowMs = fakeClockMs
        )
        assertEquals(DifficultyAdjustmentMode.EASIER_FAIL_STREAK, fairAdj.mode)
        assertEquals(1, fairAdj.extraMoves)
        assertTrue(preferMatch4)

        val baseMoves = LevelCatalog.getLevel(14).maxMoves
        engine.loadLevel(
            levelId = 14,
            fairAdjustment = fairAdj,
            preferMatch4Recovery = preferMatch4
        )

        assertEquals(baseMoves + 1, engine.movesLeft.value)
        val boardValidation = engine.validateActiveBoard()
        assertTrue("Loaded board must pass BoardQualityValidator", boardValidation.isValid)
        assertFalse(boardValidation.isDeadlock)
        assertTrue(boardValidation.legalMoveCount >= 1)
        assertTrue("Recovery level must prepare a genuine legal match-4 move", boardValidation.hasMatch4Opportunity)

        // Telemetry populated
        val snap = SmartGameIntelligenceEngine.uiState.value.debugSnapshot
        assertTrue(snap.legalMovesCount >= 1)
        assertNotEquals(0L, snap.boardSeed)
        assertTrue(snap.performance.totalBoardsGenerated >= 1)
        assertTrue(snap.fairness.easierAdjustmentsCount >= 1)
    }
}
