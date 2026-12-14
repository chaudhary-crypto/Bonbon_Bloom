package com.example

import com.example.game.AdaptiveDifficultyDirector
import com.example.game.DynamicDifficultyTier
import com.example.game.EngagementState
import com.example.game.GameEngine
import com.example.game.LevelCatalog
import com.example.game.LevelConfig
import com.example.game.LevelObjective
import com.example.game.LifeRegenCalculator
import com.example.game.ObstacleType
import com.example.game.PlayerEngagementManager
import com.example.game.SkillRank
import com.example.game.TutorialTrailStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LivesAndDynamicDifficultyTest {

    @Before
    fun setUp() {
        PlayerEngagementManager.resetForTesting(
            EngagementState(
                tutorialStage = TutorialTrailStage.Completed,
                tutorialDismissed = true,
                winStreak = 0,
                bestWinStreak = 0,
                masteryRating = 10,
                dominantClearsCount = 0,
                hardModeEnabled = false
            )
        )
    }

    @Test
    fun lifeRegen_exact30MinuteBoundaryAndMultiHeartCatchup() {
        val baseTime = 1_700_000_000_000L
        val interval = LifeRegenCalculator.LIFE_REGEN_INTERVAL_MS
        assertEquals(30L * 60L * 1000L, interval)

        // 29m 59s elapsed -> 0 hearts recovered, 1s until next heart
        val justBefore = LifeRegenCalculator.compute(
            currentLives = 2,
            maxLives = 5,
            lastLifeUpdateMs = baseTime,
            nowMs = baseTime + interval - 1000L
        )
        assertEquals(2, justBefore.effectiveLives)
        assertEquals(0, justBefore.livesRecovered)
        assertEquals("00:01", LifeRegenCalculator.formatMmSs(justBefore.msUntilNextLife))

        // Exactly 30m 00s elapsed -> 1 heart recovered (2 -> 3), 30:00 until 4th heart
        val exact30 = LifeRegenCalculator.compute(
            currentLives = 2,
            maxLives = 5,
            lastLifeUpdateMs = baseTime,
            nowMs = baseTime + interval
        )
        assertEquals(3, exact30.effectiveLives)
        assertEquals(1, exact30.livesRecovered)
        assertEquals("30:00", LifeRegenCalculator.formatMmSs(exact30.msUntilNextLife))
        assertEquals(2 * interval, exact30.msUntilFullLives)

        // 95 minutes elapsed from 0 lives -> 3 hearts recovered, 25:00 until 4th heart, 55m until 5/5
        val catchUp = LifeRegenCalculator.compute(
            currentLives = 0,
            maxLives = 5,
            lastLifeUpdateMs = baseTime,
            nowMs = baseTime + (95L * 60L * 1000L)
        )
        assertEquals(3, catchUp.effectiveLives)
        assertEquals(3, catchUp.livesRecovered)
        assertEquals("25:00", LifeRegenCalculator.formatMmSs(catchUp.msUntilNextLife))
        assertEquals("55m 0s", LifeRegenCalculator.formatFullDuration(catchUp.msUntilFullLives))
    }

    @Test
    fun lifeRegen_clampsAtMax5AndHandlesInfiniteVip() {
        val baseTime = 1_700_000_000_000L
        val fullSnap = LifeRegenCalculator.compute(
            currentLives = 1,
            maxLives = 5,
            lastLifeUpdateMs = baseTime,
            nowMs = baseTime + (6L * 60L * 60L * 1000L) // 6 hours
        )
        assertEquals(5, fullSnap.effectiveLives)
        assertTrue(fullSnap.isFull)
        assertEquals(0L, fullSnap.msUntilNextLife)
        assertEquals(0L, fullSnap.msUntilFullLives)

        val vipSnap = LifeRegenCalculator.compute(
            currentLives = 0,
            maxLives = 5,
            lastLifeUpdateMs = baseTime,
            nowMs = baseTime,
            hasInfiniteLives = true
        )
        assertTrue(vipSnap.isFull)
        assertTrue(vipSnap.hasInfiniteLives)
        assertEquals(0L, vipSnap.msUntilFullLives)
    }

    @Test
    fun adaptiveDifficulty_protectsOnboardingLevels1To3AndActiveTrail() {
        val level2Profile = AdaptiveDifficultyDirector.computeDifficultyProfile(
            levelId = 2,
            winStreak = 8,
            consecutiveLosses = 0,
            masteryRating = 95,
            dominantClearsCount = 5,
            hardModeEnabled = true,
            isTutorialOrTrailActive = false
        )
        assertEquals(DynamicDifficultyTier.Balanced, level2Profile.tier)
        assertTrue(level2Profile.isProtectedOnboarding)
        assertEquals(0, level2Profile.moveDelta)
        assertEquals(0, level2Profile.extraIceCount)

        val trailActiveProfile = AdaptiveDifficultyDirector.computeDifficultyProfile(
            levelId = 15,
            winStreak = 6,
            consecutiveLosses = 0,
            masteryRating = 90,
            dominantClearsCount = 4,
            hardModeEnabled = true,
            isTutorialOrTrailActive = true
        )
        assertEquals(DynamicDifficultyTier.Balanced, trailActiveProfile.tier)
        assertTrue(trailActiveProfile.isProtectedOnboarding)
    }

    @Test
    fun adaptiveDifficulty_escalatesAcrossTiersWhenWinningEasily() {
        val balanced = AdaptiveDifficultyDirector.computeDifficultyProfile(
            levelId = 12, winStreak = 1, consecutiveLosses = 0,
            masteryRating = 20, dominantClearsCount = 0, hardModeEnabled = false, isTutorialOrTrailActive = false
        )
        assertEquals(DynamicDifficultyTier.Balanced, balanced.tier)
        assertEquals(1.0f, balanced.coinRewardMultiplier, 0.001f)

        val rising = AdaptiveDifficultyDirector.computeDifficultyProfile(
            levelId = 12, winStreak = 2, consecutiveLosses = 0,
            masteryRating = 35, dominantClearsCount = 1, hardModeEnabled = false, isTutorialOrTrailActive = false
        )
        assertEquals(DynamicDifficultyTier.RisingHeat, rising.tier)
        assertEquals(-1, rising.moveDelta)
        assertEquals(2, rising.extraIceCount)
        assertEquals(1.25f, rising.coinRewardMultiplier, 0.001f)

        val hot = AdaptiveDifficultyDirector.computeDifficultyProfile(
            levelId = 12, winStreak = 4, consecutiveLosses = 0,
            masteryRating = 65, dominantClearsCount = 2, hardModeEnabled = false, isTutorialOrTrailActive = false
        )
        assertEquals(DynamicDifficultyTier.HotStreak, hot.tier)
        assertEquals(-2, hot.moveDelta)
        assertEquals(3, hot.extraIceCount)
        assertEquals(2, hot.extraChocolateCount)
        assertEquals(1.50f, hot.coinRewardMultiplier, 0.001f)

        val boss = AdaptiveDifficultyDirector.computeDifficultyProfile(
            levelId = 12, winStreak = 5, consecutiveLosses = 0,
            masteryRating = 80, dominantClearsCount = 3, hardModeEnabled = false, isTutorialOrTrailActive = false
        )
        assertEquals(DynamicDifficultyTier.SuddenDeathBoss, boss.tier)
        assertEquals(-3, boss.moveDelta)
        assertEquals(4, boss.extraIceCount)
        assertEquals(3, boss.extraChocolateCount)
        assertEquals(1.75f, boss.coinRewardMultiplier, 0.001f)
        assertTrue(boss.bonusBossWinHammer)
    }

    @Test
    fun adaptiveDifficulty_hardModeAndMercyAndMinSafeMovesFloor() {
        val hard = AdaptiveDifficultyDirector.computeDifficultyProfile(
            levelId = 20, winStreak = 0, consecutiveLosses = 0,
            masteryRating = 30, dominantClearsCount = 0, hardModeEnabled = true, isTutorialOrTrailActive = false
        )
        assertEquals(DynamicDifficultyTier.HardModeChallenge, hard.tier)
        assertEquals(2.0f, hard.coinRewardMultiplier, 0.001f)

        val mercy = AdaptiveDifficultyDirector.computeDifficultyProfile(
            levelId = 20, winStreak = 0, consecutiveLosses = 2,
            masteryRating = 15, dominantClearsCount = 0, hardModeEnabled = false, isTutorialOrTrailActive = false
        )
        assertEquals(DynamicDifficultyTier.MercyRelief, mercy.tier)
        assertEquals(2, mercy.moveDelta)
        assertTrue(mercy.seedStarterStriped)

        // Verify minimum 10-move floor even on tight levels under Boss Challenge (-3 moves)
        val tightBase = LevelConfig(
            id = 50,
            worldNumber = 1,
            worldName = "Test World",
            maxMoves = 11,
            targetScore = 2000,
            objective = LevelObjective.TargetScore(2000),
            star1Score = 2000,
            star2Score = 3000,
            star3Score = 4000
        )
        val boss = AdaptiveDifficultyDirector.computeDifficultyProfile(
            levelId = 50, winStreak = 6, consecutiveLosses = 0,
            masteryRating = 90, dominantClearsCount = 4, hardModeEnabled = false, isTutorialOrTrailActive = false
        )
        val modified = AdaptiveDifficultyDirector.applyDifficultyToLevelConfig(tightBase, boss)
        assertEquals(AdaptiveDifficultyDirector.MIN_SAFE_MOVES, modified.maxMoves)
        assertEquals(4, modified.initialIcePositions.size)
        assertEquals(3, modified.initialChocolatePositions.size)
        assertTrue((modified.objective as LevelObjective.TargetScore).score > 2000)
        // Top spawn rows (0..1) remain unobstructed
        assertTrue(modified.initialIcePositions.all { it.row >= 2 })
        assertTrue(modified.initialChocolatePositions.all { it.row >= 2 })
    }

    @Test
    fun skillRank_andEngagementManagerMasteryAndHardModeToggle() {
        assertEquals(SkillRank.SweetNovice, AdaptiveDifficultyDirector.computeSkillRank(5, 0))
        assertEquals(SkillRank.CandyTactician, AdaptiveDifficultyDirector.computeSkillRank(25, 2))
        assertEquals(SkillRank.SugarMaster, AdaptiveDifficultyDirector.computeSkillRank(50, 3))
        assertEquals(SkillRank.Grandmaster, AdaptiveDifficultyDirector.computeSkillRank(70, 5))
        assertEquals(SkillRank.CandyLegend, AdaptiveDifficultyDirector.computeSkillRank(85, 6))

        assertFalse(PlayerEngagementManager.state.value.hardModeEnabled)
        assertTrue(PlayerEngagementManager.toggleHardMode())
        assertEquals(2.0f, PlayerEngagementManager.state.value.currentCoinMultiplier, 0.001f)
        assertFalse(PlayerEngagementManager.toggleHardMode())

        // Dominant fast win (12/20 moves remaining = 60% >= 40%) boosts mastery & dominant clears
        val beforeMastery = PlayerEngagementManager.state.value.masteryRating
        PlayerEngagementManager.recordLevelWin(levelId = 10, movesLeft = 12, maxMoves = 20)
        assertTrue(PlayerEngagementManager.state.value.masteryRating > beforeMastery)
        assertEquals(1, PlayerEngagementManager.state.value.dominantClearsCount)

        // Loss resets win streak & dominant clears and lowers mastery
        val peakMastery = PlayerEngagementManager.state.value.masteryRating
        PlayerEngagementManager.recordLevelLoss(levelId = 10)
        assertEquals(0, PlayerEngagementManager.state.value.winStreak)
        assertEquals(0, PlayerEngagementManager.state.value.dominantClearsCount)
        assertTrue(PlayerEngagementManager.state.value.masteryRating < peakMastery)
    }

    @Test
    fun gameEngine_loadsDynamicBossBoardWithExtraBlockersAndZeroInitialMatches() {
        val engine = GameEngine()
        val baseLevel = LevelCatalog.getLevel(15)
        val bossProfile = AdaptiveDifficultyDirector.computeDifficultyProfile(
            levelId = 15,
            winStreak = 5,
            consecutiveLosses = 0,
            masteryRating = 80,
            dominantClearsCount = 3,
            hardModeEnabled = false,
            isTutorialOrTrailActive = false
        )
        engine.loadLevel(levelId = 15, difficultyProfile = bossProfile)

        val board = engine.board.value
        assertEquals(10, board.size)
        assertEquals(8, board[0].size)
        assertTrue(engine.findMatchGroups(board).isEmpty())

        val iceCount = board.flatten().count { it.obstacle == ObstacleType.Ice }
        val chocCount = board.flatten().count { it.obstacle == ObstacleType.Chocolate }
        assertTrue(iceCount >= baseLevel.initialIcePositions.size + bossProfile.extraIceCount)
        assertTrue(chocCount >= baseLevel.initialChocolatePositions.size + bossProfile.extraChocolateCount)
        assertTrue(engine.movesLeft.value >= AdaptiveDifficultyDirector.MIN_SAFE_MOVES)
        assertTrue(engine.movesLeft.value <= baseLevel.maxMoves)
    }

    @Test
    fun lifeRegen_currentHeartProgressTracks30MinuteFill() {
        val baseTime = 1_700_000_000_000L
        val interval = LifeRegenCalculator.LIFE_REGEN_INTERVAL_MS

        val startSnap = LifeRegenCalculator.compute(
            currentLives = 3,
            maxLives = 5,
            lastLifeUpdateMs = baseTime,
            nowMs = baseTime
        )
        assertEquals(0f, startSnap.currentHeartProgress, 0.005f)

        val halfSnap = LifeRegenCalculator.compute(
            currentLives = 3,
            maxLives = 5,
            lastLifeUpdateMs = baseTime,
            nowMs = baseTime + (interval / 2L)
        )
        assertEquals(0.5f, halfSnap.currentHeartProgress, 0.01f)

        val fullSnap = LifeRegenCalculator.compute(
            currentLives = 5,
            maxLives = 5,
            lastLifeUpdateMs = baseTime,
            nowMs = baseTime
        )
        assertEquals(1f, fullSnap.currentHeartProgress, 0.001f)
    }

    @Test
    fun levelTimerPolicy_calibratesDurationUrgencyAndSpeedBonus() {
        val level1 = LevelCatalog.getLevel(1)
        val level10 = LevelCatalog.getLevel(10)
        val level50 = LevelCatalog.getLevel(50)

        val balanced = com.example.game.DynamicDifficultyProfile(tier = DynamicDifficultyTier.Balanced)
        val hard = com.example.game.DynamicDifficultyProfile(tier = DynamicDifficultyTier.HardModeChallenge)
        val mercy = com.example.game.DynamicDifficultyProfile(tier = DynamicDifficultyTier.MercyRelief)

        val durTutorial = com.example.game.LevelTimerPolicy.computeLevelDurationSeconds(level1, balanced, isTutorialOrTrail = true)
        val durNormal = com.example.game.LevelTimerPolicy.computeLevelDurationSeconds(level10, balanced)
        val durHard = com.example.game.LevelTimerPolicy.computeLevelDurationSeconds(level10, hard)
        val durMercy = com.example.game.LevelTimerPolicy.computeLevelDurationSeconds(level10, mercy)
        val durBoss = com.example.game.LevelTimerPolicy.computeLevelDurationSeconds(level50, balanced)

        assertTrue(durTutorial in com.example.game.LevelTimerPolicy.MIN_LEVEL_SECONDS..com.example.game.LevelTimerPolicy.MAX_LEVEL_SECONDS)
        assertTrue(durNormal in com.example.game.LevelTimerPolicy.MIN_LEVEL_SECONDS..com.example.game.LevelTimerPolicy.MAX_LEVEL_SECONDS)
        assertTrue(durHard <= durNormal)
        assertTrue(durMercy >= durNormal)
        assertTrue(durBoss >= com.example.game.LevelTimerPolicy.MIN_LEVEL_SECONDS)

        assertEquals("02:05", com.example.game.LevelTimerPolicy.formatSecondsMmSs(125))
        assertEquals("00:00", com.example.game.LevelTimerPolicy.formatSecondsMmSs(-5))

        assertEquals(com.example.game.TimerUrgency.Normal, com.example.game.LevelTimerPolicy.evaluateUrgency(60))
        assertEquals(com.example.game.TimerUrgency.Warning, com.example.game.LevelTimerPolicy.evaluateUrgency(25))
        assertEquals(com.example.game.TimerUrgency.Critical, com.example.game.LevelTimerPolicy.evaluateUrgency(10))

        val lightning = com.example.game.LevelTimerPolicy.evaluateSpeedBonus(remainingSeconds = 60, totalSeconds = 120)
        assertEquals(3, lightning.bonusCoins)
        val swift = com.example.game.LevelTimerPolicy.evaluateSpeedBonus(remainingSeconds = 35, totalSeconds = 120)
        assertEquals(2, swift.bonusCoins)
        val onTime = com.example.game.LevelTimerPolicy.evaluateSpeedBonus(remainingSeconds = 10, totalSeconds = 120)
        assertEquals(1, onTime.bonusCoins)
        val expired = com.example.game.LevelTimerPolicy.evaluateSpeedBonus(remainingSeconds = 0, totalSeconds = 120)
        assertEquals(0, expired.bonusCoins)
    }
}

