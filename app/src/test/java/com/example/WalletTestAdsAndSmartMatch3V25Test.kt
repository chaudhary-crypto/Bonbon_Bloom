package com.example

import com.example.ads.AdManager
import com.example.data.UserProfile
import com.example.data.WalletReconciliationPolicy
import com.example.game.Candy
import com.example.game.CandyType
import com.example.game.Cell
import com.example.game.GridPosition
import com.example.game.LevelCatalog
import com.example.game.LevelConfig
import com.example.game.LevelObjective
import com.example.game.ObstacleType
import com.example.game.SpecialType
import com.example.intelligence.BoardQualityValidator
import com.example.intelligence.CascadeComboMomentumEngine
import com.example.intelligence.DynamicColorDistributionBalancer
import com.example.intelligence.MomentumState
import com.example.intelligence.PlayerBehaviourMemory
import com.example.intelligence.SmartGameIntelligenceEngine
import com.example.intelligence.SmartMoveHintAnalyzer
import com.example.intelligence.SmartShuffleOptimizer
import com.example.intelligence.StuckPlayerDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Pure-JVM regression suite covering the v12.11.35 upgrades:
 * 1. Exact Relogin Wallet Persistence (zero starter-coin / spent-booster resurrection).
 * 2. AdMob Test Ads vs Production resolution & exponential retry backoff.
 * 3. Smart Match-3 Engine V2.5 + 5 new tactical Match-3 algorithms.
 */
class WalletTestAdsAndSmartMatch3V25Test {

    // =========================================================================
    // PILLAR 1: EXACT RELOGIN WALLET PERSISTENCE
    // =========================================================================

    @Test
    fun relogin_cloudNewerThanLocal_preservesExactSpentZeroWallet_neverRestores500CoinsOrBoosters() {
        val staleLocal = UserProfile(
            email = "player@example.com",
            username = "PlayerOne",
            isLoggedIn = true,
            coins = 500,
            diamonds = 20,
            hammerCount = 5,
            shuffleCount = 3,
            colorBlastCount = 2,
            highestUnlockedLevel = 12,
            lastCloudSyncTime = 1_000_000L
        )
        val authoritativeCloud = UserProfile(
            email = "player@example.com",
            username = "PlayerOne",
            isLoggedIn = true,
            coins = 0,
            diamonds = 0,
            hammerCount = 0,
            shuffleCount = 0,
            colorBlastCount = 0,
            highestUnlockedLevel = 15,
            lastCloudSyncTime = 2_000_000L
        )
        // Guest profile sitting in Room right after logout with starter 15 coins / 1 diamond / 1 hammer
        val postLogoutGuest = UserProfile(
            email = null,
            isLoggedIn = false,
            coins = 15,
            diamonds = 1,
            hammerCount = 1,
            highestUnlockedLevel = 1,
            lastCloudSyncTime = 0L
        )

        val result = WalletReconciliationPolicy.reconcileCloudWithLocal(
            cloudProfile = authoritativeCloud,
            cloudUpdatedAtMs = 2_000_000L,
            sameAccountLocal = staleLocal,
            activeGuest = postLogoutGuest,
            nowMs = 2_005_000L
        )

        assertEquals("CLOUD_EXACT", result.walletSource)
        assertEquals(0, result.profile.coins)
        assertEquals(0, result.profile.diamonds)
        assertEquals(0, result.profile.hammerCount)
        assertEquals(0, result.profile.shuffleCount)
        assertEquals(0, result.profile.colorBlastCount)
        assertEquals(15, result.profile.highestUnlockedLevel)
        assertFalse(result.needsCloudPush)
    }

    @Test
    fun relogin_localSpendNewerThanCloud_preservesLowerLocalWalletAndSchedulesCloudPush() {
        val olderCloud = UserProfile(
            email = "spender@example.com",
            username = "Spender",
            isLoggedIn = true,
            coins = 500,
            diamonds = 10,
            hammerCount = 4,
            extraMovesCount = 3,
            highestUnlockedLevel = 22,
            lastCloudSyncTime = 5_000_000L
        )
        // Player spent coins down to 35 and used all 4 hammers offline before relogin
        val newerLocal = olderCloud.copy(
            coins = 35,
            diamonds = 2,
            hammerCount = 0,
            extraMovesCount = 1,
            lastCloudSyncTime = 6_000_000L
        )

        val result = WalletReconciliationPolicy.reconcileCloudWithLocal(
            cloudProfile = olderCloud,
            cloudUpdatedAtMs = 5_000_000L,
            sameAccountLocal = newerLocal,
            activeGuest = null,
            nowMs = 6_010_000L
        )

        assertEquals("LOCAL_NEWER_EXACT", result.walletSource)
        assertEquals(35, result.profile.coins)
        assertEquals(2, result.profile.diamonds)
        assertEquals(0, result.profile.hammerCount)
        assertEquals(1, result.profile.extraMovesCount)
        assertEquals(22, result.profile.highestUnlockedLevel)
        assertTrue(result.needsCloudPush)
    }

    @Test
    fun relogin_localFallbackAfterLogout_neverMergesGuestStarterCoinsIntoReturningZeroWallet() {
        val savedReturningAccount = UserProfile(
            email = "returning@example.com",
            username = "ReturningHero",
            isLoggedIn = true,
            coins = 0,
            diamonds = 0,
            hammerCount = 0,
            shuffleCount = 0,
            colorBlastCount = 0,
            highestUnlockedLevel = 30,
            lastCloudSyncTime = 9_000_000L
        )
        val guestAfterLogout = UserProfile(
            email = null,
            isLoggedIn = false,
            coins = 15,
            diamonds = 1,
            hammerCount = 1,
            highestUnlockedLevel = 1,
            lastCloudSyncTime = 0L
        )

        val restored = WalletReconciliationPolicy.reconcileLocalFallback(
            email = "returning@example.com",
            displayName = "ReturningHero",
            photoUrl = null,
            authUid = "uid-123",
            savedAccount = savedReturningAccount,
            currentRoom = guestAfterLogout,
            isSameAccountInRoom = false,
            switchingFromDifferentAccount = false,
            highestFromLevels = 30,
            nowMs = 9_010_000L
        )

        assertEquals(0, restored.coins)
        assertEquals(0, restored.diamonds)
        assertEquals(0, restored.hammerCount)
        assertEquals(30, restored.highestUnlockedLevel)
        assertTrue(restored.isLoggedIn)
    }

    @Test
    fun firstTimeSignIn_fromGuest_carriesOverExactGuestWalletAndProgress() {
        val activeGuest = UserProfile(
            email = null,
            username = "CandyGuest",
            isLoggedIn = false,
            coins = 42,
            diamonds = 3,
            hammerCount = 2,
            highestUnlockedLevel = 6,
            lastCloudSyncTime = 1_500_000L
        )

        val created = WalletReconciliationPolicy.reconcileLocalFallback(
            email = "brandnew@example.com",
            displayName = "Brand New",
            photoUrl = null,
            authUid = "uid-new",
            savedAccount = null,
            currentRoom = activeGuest,
            isSameAccountInRoom = false,
            switchingFromDifferentAccount = false,
            highestFromLevels = 6,
            nowMs = 1_600_000L
        )

        assertEquals(42, created.coins)
        assertEquals(3, created.diamonds)
        assertEquals(2, created.hammerCount)
        assertEquals(6, created.highestUnlockedLevel)
        assertEquals("brandnew@example.com", created.email)
    }

    // =========================================================================
    // PILLAR 2: TEST ADS MODE, AD UNIT RESOLUTION & RETRY BACKOFF
    // =========================================================================

    @Test
    fun adManager_resolveAdUnitForMode_switchesCleanlyBetweenGoogleTestAndProductionIds() {
        val testBanner = AdManager.resolveAdUnitForMode(
            isTestMode = true,
            configuredId = AdManager.PROD_BANNER_AD_UNIT_ID,
            testId = AdManager.TEST_BANNER_AD_UNIT_ID,
            productionFallbackId = AdManager.PROD_BANNER_AD_UNIT_ID
        )
        assertEquals(AdManager.TEST_BANNER_AD_UNIT_ID, testBanner)

        val prodBanner = AdManager.resolveAdUnitForMode(
            isTestMode = false,
            configuredId = AdManager.PROD_BANNER_AD_UNIT_ID,
            testId = AdManager.TEST_BANNER_AD_UNIT_ID,
            productionFallbackId = AdManager.PROD_BANNER_AD_UNIT_ID
        )
        assertEquals(AdManager.PROD_BANNER_AD_UNIT_ID, prodBanner)

        // Even if BuildConfig accidentally held a test ID, Production mode falls back to PROD unit
        val prodFallback = AdManager.resolveAdUnitForMode(
            isTestMode = false,
            configuredId = AdManager.TEST_REWARDED_AD_UNIT_ID,
            testId = AdManager.TEST_REWARDED_AD_UNIT_ID,
            productionFallbackId = AdManager.PROD_REWARDED_AD_UNIT_ID
        )
        assertEquals(AdManager.PROD_REWARDED_AD_UNIT_ID, prodFallback)
    }

    @Test
    fun adManager_exponentialRetryBackoff_scalesAndCapsSafely() {
        assertEquals(3_000L, AdManager.computeRetryDelayMs(1))
        assertEquals(6_000L, AdManager.computeRetryDelayMs(2))
        assertEquals(12_000L, AdManager.computeRetryDelayMs(3))
        assertEquals(24_000L, AdManager.computeRetryDelayMs(4))
        assertEquals(24_000L, AdManager.computeRetryDelayMs(99))
    }

    // =========================================================================
    // PILLAR 3: SMART MATCH-3 ENGINE V2.5 & 5 NEW ALGORITHMS
    // =========================================================================

    @Test
    fun smartMoveHintAnalyzer_prioritizesSpecialComboAndMatch4OverPlainMatch3() {
        val level = LevelCatalog.getLevel(5).copy(
            maxMoves = 20,
            objective = LevelObjective.TargetScore(5000)
        )
        // Build a 5x5 board with a plain Match-3 at row 0 AND a Match-4 at row 3
        val types = arrayOf(
            arrayOf(CandyType.Lemon, CandyType.Lemon, CandyType.Mint, CandyType.Lemon, CandyType.Grape),
            arrayOf(CandyType.Grape, CandyType.Orange, CandyType.Lemon, CandyType.Blueberry, CandyType.Mint),
            arrayOf(CandyType.Orange, CandyType.Mint, CandyType.Grape, CandyType.Orange, CandyType.Blueberry),
            arrayOf(CandyType.Strawberry, CandyType.Strawberry, CandyType.Blueberry, CandyType.Strawberry, CandyType.Strawberry),
            arrayOf(CandyType.Blueberry, CandyType.Grape, CandyType.Strawberry, CandyType.Mint, CandyType.Orange)
        )
        var cid = 1
        val board = List(5) { r ->
            List(5) { c ->
                Cell(
                    position = GridPosition(r, c),
                    candy = Candy(cid++, types[r][c], SpecialType.None)
                )
            }
        }

        val ranked = SmartMoveHintAnalyzer.rankAllMoves(board, level)
        assertTrue("Expected at least 2 legal moves", ranked.size >= 2)
        val best = ranked.first()
        assertTrue("Top move should create special (Match-5/Match-4)", best.createsSpecial)
        assertTrue("Match-5/Match-4 run expected", best.maxRunLength >= 4)

        // Now add a Rainbow+Bomb special swap and confirm it outranks everything
        val withSpecial = board.map { it.toMutableList() }
        withSpecial[2][1] = withSpecial[2][1].copy(candy = Candy(cid++, CandyType.RainbowBomb, SpecialType.Rainbow))
        withSpecial[2][2] = withSpecial[2][2].copy(candy = Candy(cid++, CandyType.Grape, SpecialType.Bomb))
        val topWithSpecial = SmartMoveHintAnalyzer.findBestTacticalMove(withSpecial.map { it.toList() }, level)
        assertNotNull(topWithSpecial)
        assertTrue(topWithSpecial!!.tacticalReason.contains("Rainbow", ignoreCase = true))
        assertTrue(topWithSpecial.score > best.score)
    }

    @Test
    fun dynamicColorDistributionBalancer_protectsStarvedTargetColorWithoutEliminatingOtherColors() {
        val level = LevelCatalog.getLevel(10).copy(
            maxMoves = 20,
            objective = LevelObjective.CollectCandy(CandyType.Strawberry, 20)
        )
        // Board completely starved of Strawberry (0% Strawberry, evenly split across other 5 colors)
        val others = listOf(
            CandyType.Lemon,
            CandyType.Blueberry,
            CandyType.Grape,
            CandyType.Orange,
            CandyType.Mint
        )
        var cid = 1
        val board = List(8) { r ->
            List(8) { c ->
                Cell(GridPosition(r, c), Candy(cid++, others[(r * 8 + c) % others.size]))
            }
        }

        val snapshot = DynamicColorDistributionBalancer.analyzeBoardDistribution(board, level, easyMatchDeltaPercent = 0.15f)
        assertEquals(CandyType.Strawberry, snapshot.starvedTargetColor)

        val rng = Random(42L)
        val counts = mutableMapOf<CandyType, Int>()
        repeat(600) {
            val chosen = DynamicColorDistributionBalancer.selectRefillCandyType(
                board = board,
                row = 0,
                col = 0,
                level = level,
                easyMatchDeltaPercent = 0.15f,
                tightDropBias = 0f,
                rng = rng
            )
            counts[chosen] = (counts[chosen] ?: 0) + 1
        }
        val strawberryCount = counts[CandyType.Strawberry] ?: 0
        val avgOther = others.map { counts[it] ?: 0 }.average()
        assertTrue("Starved target color ($strawberryCount) should spawn more often than non-target average ($avgOther)", strawberryCount > avgOther * 1.25)
        assertEquals("All 6 standard colors must remain active (fairness invariant)", 6, counts.size)
    }

    @Test
    fun smartShuffleOptimizer_preservesExactCandyMultisetAndGuaranteesValidMove() {
        val level = LevelCatalog.getLevel(4)
        var cid = 1
        val generated = BoardQualityValidator.generateValidatedBoard(
            config = level,
            baseSeed = 987654L,
            nextCandyId = { ++cid }
        )
        val originalCounts = generated.board.flatten()
            .filter { it.obstacle == ObstacleType.None && it.candy != null }
            .groupingBy { it.candy!!.type }
            .eachCount()

        val shuffled = SmartShuffleOptimizer.optimizeShuffle(
            board = generated.board,
            level = level,
            seed = 123456L,
            nextCandyId = { ++cid }
        )

        val shuffledCounts = shuffled.board.flatten()
            .filter { it.obstacle == ObstacleType.None && it.candy != null }
            .groupingBy { it.candy!!.type }
            .eachCount()

        assertTrue("Smart shuffle must yield valid zero-starting-match board", shuffled.validation.isValid)
        assertTrue("Smart shuffle must yield >= 1 legal move", shuffled.validation.legalMoveCount >= 1)
        assertTrue("Top tactical move score must be positive", shuffled.topMoveScore > 0)
        assertEquals("Smart shuffle must preserve exact candy multiset", originalCounts, shuffledCounts)
    }

    @Test
    fun cascadeComboMomentumAndStuckDetector_trackFlowAndAccelerateHints() {
        val momentum = CascadeComboMomentumEngine()
        val stuck = StuckPlayerDetector()

        // Hot streak: deep 3x cascade with strong objective progress
        val hot = momentum.recordSettledMove(
            cascadeDepth = 3,
            objectiveDelta = 5,
            remainingObjective = 15,
            movesLeft = 19,
            totalLevelObjective = 20,
            maxMoves = 20
        )
        assertEquals(MomentumState.HOT_STREAK, hot.state)
        assertEquals(3, hot.peakCascadeDepth)

        // Simulate stalling: 4 consecutive zero-progress moves
        momentum.resetForLevel()
        repeat(4) { i ->
            momentum.recordSettledMove(
                cascadeDepth = 1,
                objectiveDelta = 0,
                remainingObjective = 20,
                movesLeft = 19 - i,
                totalLevelObjective = 20,
                maxMoves = 20
            )
        }
        val stalled = momentum.snapshot()
        assertEquals(MomentumState.CRITICAL_STALL, stalled.state)
        assertEquals(4, stalled.consecutiveZeroProgressMoves)

        // Stuck player detector accelerates hints cleanly
        assertEquals(4_000L, stuck.computeAdaptiveHintDelayMs(movesLeft = 12, momentumState = MomentumState.STEADY_FLOW))
        stuck.recordSwapAttempt(validMatch = false)
        assertEquals(2_800L, stuck.computeAdaptiveHintDelayMs(movesLeft = 12, momentumState = MomentumState.STEADY_FLOW))
        stuck.recordSwapAttempt(validMatch = false)
        assertEquals(2_100L, stuck.computeAdaptiveHintDelayMs(movesLeft = 12, momentumState = MomentumState.STEADY_FLOW))
        assertEquals(1_500L, stuck.computeAdaptiveHintDelayMs(movesLeft = 2, momentumState = MomentumState.STEADY_FLOW))
        stuck.recordSwapAttempt(validMatch = true)
        assertEquals(0, stuck.consecutiveInvalidCount())
    }

    @Test
    fun boardQualityValidatorV25_sculptedReliefBoardsAverageHigherLegalMovesThanChallengeBoards() {
        val level = LevelCatalog.getLevel(6)
        var cid = 1
        var reliefTotalMoves = 0
        var challengeTotalMoves = 0

        repeat(10) { idx ->
            val seed = 500_000L + idx * 77_777L
            val relief = BoardQualityValidator.generateValidatedBoard(
                config = level,
                baseSeed = seed,
                easyMatchDeltaPercent = 0.15f,
                nextCandyId = { ++cid }
            )
            val challenge = BoardQualityValidator.generateValidatedBoard(
                config = level,
                baseSeed = seed,
                easyMatchDeltaPercent = -0.10f,
                nextCandyId = { ++cid }
            )
            assertTrue("Relief board must be valid", relief.validation.isValid)
            assertFalse("Relief board must have 0 accidental starting matches", relief.validation.hasAccidentalStartingMatches)
            assertTrue("Challenge board must be valid", challenge.validation.isValid)
            assertFalse("Challenge board must have 0 accidental starting matches", challenge.validation.hasAccidentalStartingMatches)
            reliefTotalMoves += relief.validation.legalMoveCount
            challengeTotalMoves += challenge.validation.legalMoveCount
        }

        assertTrue(
            "Relief (+15%) legal moves ($reliefTotalMoves) should exceed Challenge (-10%) legal moves ($challengeTotalMoves)",
            reliefTotalMoves > challengeTotalMoves
        )
    }

    @Test
    fun smartGameIntelligenceEngine_liveBoardValidatorAndSettledMoveTelemetryUpdateDebugSnapshot() {
        SmartGameIntelligenceEngine.resetForTesting(PlayerBehaviourMemory())
        val level = LevelCatalog.getLevel(3)
        var cid = 1
        val pkg = BoardQualityValidator.generateValidatedBoard(
            config = level,
            baseSeed = 44_444L,
            nextCandyId = { ++cid }
        )

        SmartGameIntelligenceEngine.registerActiveBoardValidator {
            BoardQualityValidator.validateBoard(pkg.board, level, boardSeed = pkg.validation.boardSeed)
        }
        val liveValidation = SmartGameIntelligenceEngine.validateLiveActiveBoard()
        assertNotNull(liveValidation)
        assertTrue(liveValidation!!.isValid)

        SmartGameIntelligenceEngine.recordSettledMove(
            board = pkg.board,
            level = level,
            cascadeDepth = 3,
            objectiveDelta = 400,
            remainingObjective = 600,
            movesLeft = 17,
            totalLevelObjective = 1000,
            maxMoves = 20
        )

        val snap = SmartGameIntelligenceEngine.uiState.value.debugSnapshot
        assertTrue("Debug snapshot should include tactical best move", snap.bestTacticalMoveSummary.isNotBlank() && snap.bestTacticalMoveSummary != "Pending")
        assertTrue("Debug snapshot should include HOT_STREAK momentum", snap.momentumState.contains("HOT_STREAK"))
        assertTrue("Color balance percent should be populated", snap.colorBalancePercent in 1..100)
    }
}
