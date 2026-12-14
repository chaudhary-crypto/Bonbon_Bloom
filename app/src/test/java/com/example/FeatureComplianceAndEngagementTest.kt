package com.example

import android.app.Activity
import android.os.Looper
import com.example.compliance.AgeAccessStatus
import com.example.compliance.AgeAssuranceManager
import com.example.compliance.AgeAssuranceState
import com.example.game.BoosterType
import com.example.game.CandyType
import com.example.game.LevelCatalog
import com.example.game.LevelConfig
import com.example.game.LevelObjective
import com.example.game.MapBiome
import com.example.game.MapThemeController
import com.example.game.PlayerEngagementManager
import com.example.game.TutorialTrailStage
import com.example.game.WorldMapTheme
import com.example.ui.components.LandmarkSceneKind
import com.example.ui.components.landmarkSceneForLevel
import com.example.ui.components.worldMapRoadColors
import com.example.ui.components.worldMapThemeGradient
import com.google.android.play.agesignals.AgeSignalsAccessResult
import com.google.android.play.agesignals.AgeSignalsException
import com.google.android.play.agesignals.AgeSignalsResult
import com.google.android.play.agesignals.model.AgeRangeSource
import com.google.android.play.agesignals.model.AgeSignalsErrorCode
import com.google.android.play.agesignals.model.AgeSignalsStatus
import com.google.android.play.agesignals.model.SignificantChangeStatus
import com.google.android.play.agesignals.testing.FakeAgeSignalsManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Unit & Robolectric verification for:
 * 1. Google Play Age Signals API 0.0.4 (U.S. & Brazil Age Assurance / Safe Minor Mode) using FakeAgeSignalsManager
 * 2. All-User 2-Level Play & All-6-Powers Trail (new & returning players) + Retention Mechanics
 * 3. World Map Animated Themes & 3D Floating Islands Theme + Difficulty-Aware Biome Landmarks
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeatureComplianceAndEngagementTest {

    private lateinit var testActivity: Activity

    @Before
    fun setUp() {
        AgeAssuranceManager.resetForTesting()
        PlayerEngagementManager.resetForTesting()
        MapThemeController.resetForTesting()
        testActivity = Robolectric.buildActivity(Activity::class.java).create().get()
    }

    private fun runPlayAgeCheck(fakeManager: FakeAgeSignalsManager): AgeAssuranceState {
        var result: AgeAssuranceState? = null
        AgeAssuranceManager.checkAgeAssurance(
            activity = testActivity,
            manager = fakeManager,
            onComplete = { result = it }
        )
        shadowOf(Looper.getMainLooper()).idle()
        return result ?: AgeAssuranceManager.state.value
    }

    // -------------------------------------------------------------------------
    // 1. Google Play Age Signals API 0.0.4 (FakeAgeSignalsManager)
    // -------------------------------------------------------------------------

    @Test
    fun ageSignals_verifiedAdult_keepsStandardMode() {
        val fakeManager = FakeAgeSignalsManager()
        fakeManager.setNextAgeSignalsAccessResult(
            AgeSignalsAccessResult.builder()
                .setAgeSignalsStatus(AgeSignalsStatus.SHARED)
                .build()
        )
        fakeManager.setNextAgeSignalsResult(
            AgeSignalsResult.builder()
                .setAgeLower(18)
                .setAgeRangeSource(AgeRangeSource.TIER_D)
                .build()
        )

        val state = runPlayAgeCheck(fakeManager)

        assertTrue(state.hasChecked)
        assertEquals(AgeAccessStatus.SHARED, state.accessStatus)
        assertFalse("Verified 18+ adult should not trigger Safe Minor Mode", state.isSafeMinorMode)
        assertFalse(state.blockRealMoneyPurchases)
        assertFalse(state.disableRandomizedWheel)
        assertFalse(state.restrictPublicSocial)
        assertFalse(state.requiresPlayStoreVerification)
    }

    @Test
    fun ageSignals_supervisedMinorTierB_activatesSafeMinorMode() {
        val fakeManager = FakeAgeSignalsManager()
        fakeManager.setNextAgeSignalsAccessResult(
            AgeSignalsAccessResult.builder()
                .setAgeSignalsStatus(AgeSignalsStatus.SHARED)
                .build()
        )
        fakeManager.setNextAgeSignalsResult(
            AgeSignalsResult.builder()
                .setAgeLower(13)
                .setAgeUpper(15)
                .setAgeRangeSource(AgeRangeSource.TIER_B)
                .build()
        )

        val state = runPlayAgeCheck(fakeManager)

        assertTrue(state.hasChecked)
        assertEquals(AgeAccessStatus.SHARED, state.accessStatus)
        assertTrue("Supervised 13-15 minor must activate Safe Minor Mode", state.isSafeMinorMode)
        assertTrue(state.blockRealMoneyPurchases)
        assertTrue(state.disableRandomizedWheel)
        assertTrue(state.restrictPublicSocial)
        assertEquals(13, state.ageLower)
        assertEquals(15, state.ageUpper)
    }

    @Test
    fun ageSignals_significantChangePendingOrDeclined_activatesSafeMinorMode() {
        for (status in listOf(SignificantChangeStatus.PENDING, SignificantChangeStatus.DECLINED)) {
            AgeAssuranceManager.resetForTesting()
            val fakeManager = FakeAgeSignalsManager()
            fakeManager.setNextAgeSignalsAccessResult(
                AgeSignalsAccessResult.builder()
                    .setAgeSignalsStatus(AgeSignalsStatus.SHARED)
                    .build()
            )
            fakeManager.setNextAgeSignalsResult(
                AgeSignalsResult.builder()
                    .setAgeLower(16)
                    .setAgeUpper(17)
                    .setAgeRangeSource(AgeRangeSource.TIER_B)
                    .setSignificantChangeStatus(status)
                    .build()
            )

            val state = runPlayAgeCheck(fakeManager)

            assertTrue("Status $status must activate Safe Minor Mode", state.isSafeMinorMode)
            assertTrue("Status $status must flag pending parental approval", state.hasPendingParentalApproval)
            assertTrue(state.blockRealMoneyPurchases)
            assertTrue(state.disableRandomizedWheel)
            assertTrue(state.restrictPublicSocial)
        }
    }

    @Test
    fun ageSignals_notShared_staysStandardWithoutBlocking() {
        val fakeManager = FakeAgeSignalsManager()
        fakeManager.setNextAgeSignalsAccessResult(
            AgeSignalsAccessResult.builder()
                .setAgeSignalsStatus(AgeSignalsStatus.NOT_SHARED)
                .build()
        )

        val state = runPlayAgeCheck(fakeManager)

        assertTrue(state.hasChecked)
        assertEquals(AgeAccessStatus.NOT_SHARED, state.accessStatus)
        assertFalse(state.isSafeMinorMode)
        assertFalse(state.requiresPlayStoreVerification)
    }

    @Test
    fun ageSignals_verificationRequired_activatesSafeMinorModeAndShowsPlayStorePrompt() {
        val fakeManager = FakeAgeSignalsManager()
        fakeManager.setNextAgeSignalsAccessResult(
            AgeSignalsAccessResult.builder()
                .setAgeSignalsStatus(AgeSignalsStatus.VERIFICATION_REQUIRED)
                .build()
        )

        val state = runPlayAgeCheck(fakeManager)

        assertTrue(state.hasChecked)
        assertEquals(AgeAccessStatus.VERIFICATION_REQUIRED, state.accessStatus)
        assertTrue(state.isSafeMinorMode)
        assertTrue(state.requiresPlayStoreVerification)
        assertTrue(state.blockRealMoneyPurchases)
        assertTrue(state.disableRandomizedWheel)
        assertTrue(state.restrictPublicSocial)
    }

    @Test
    fun ageSignals_networkError_fallsBackGracefully() {
        val fakeManager = FakeAgeSignalsManager()
        fakeManager.setNextAgeSignalsAccessResult(
            AgeSignalsAccessResult.builder()
                .setAgeSignalsStatus(AgeSignalsStatus.SHARED)
                .build()
        )
        fakeManager.setNextAgeSignalsException(
            AgeSignalsException(AgeSignalsErrorCode.NETWORK_ERROR)
        )

        val state = runPlayAgeCheck(fakeManager)

        assertTrue(state.hasChecked)
        assertEquals(AgeAccessStatus.UNAVAILABLE, state.accessStatus)
        assertEquals(AgeSignalsErrorCode.NETWORK_ERROR, state.lastErrorCode)
        assertFalse(state.isSafeMinorMode)
    }

    // -------------------------------------------------------------------------
    // 2. All-User 2-Level Play & All-6-Powers Trail + Retention Mechanics
    // -------------------------------------------------------------------------

    @Test
    fun allUserPlayAndPowersTrail_teachesAll6BoostersAcross2Levels_forReturningAndNewPlayers() {
        // Verify returning player on Level 25 gets Part 1 automatically!
        PlayerEngagementManager.onLevelStarted(25)
        assertEquals(TutorialTrailStage.MatchBasicsSwipe, PlayerEngagementManager.getActiveTutorialStageForLevel(25))
        assertNull(PlayerEngagementManager.getFreeTrialBoosterForLevel(25))

        // Step 1 -> Step 2 (Swipe basics -> Special Candy tip)
        PlayerEngagementManager.onPlayerCompletedTutorialMove(25)
        assertEquals(TutorialTrailStage.SpecialCandyTip, PlayerEngagementManager.getActiveTutorialStageForLevel(25))

        // Step 2 -> Step 3 (Hammer Free Trial)
        PlayerEngagementManager.onPlayerCompletedTutorialMove(25)
        assertEquals(TutorialTrailStage.PowerHammer, PlayerEngagementManager.getActiveTutorialStageForLevel(25))
        assertTrue(PlayerEngagementManager.isFreeTrialBoosterActive(25, BoosterType.Hammer))
        assertFalse(PlayerEngagementManager.isFreeTrialBoosterActive(25, BoosterType.Shuffle))

        // Step 3 -> Step 4 (Shuffle Free Trial)
        PlayerEngagementManager.onPlayerUsedTrailBooster(25, BoosterType.Hammer)
        assertEquals(TutorialTrailStage.PowerShuffle, PlayerEngagementManager.getActiveTutorialStageForLevel(25))
        assertTrue(PlayerEngagementManager.isFreeTrialBoosterActive(25, BoosterType.Shuffle))

        // Step 4 -> Step 5 (Color Blast Free Trial)
        PlayerEngagementManager.onPlayerUsedTrailBooster(25, BoosterType.Shuffle)
        assertEquals(TutorialTrailStage.PowerColorBlast, PlayerEngagementManager.getActiveTutorialStageForLevel(25))
        assertTrue(PlayerEngagementManager.isFreeTrialBoosterActive(25, BoosterType.ColorBlast))

        // Step 5 -> Part 1 Complete (awaits next level for Part 2)
        PlayerEngagementManager.onPlayerUsedTrailBooster(25, BoosterType.ColorBlast)
        assertEquals(TutorialTrailStage.Part1CompleteWaitNextLevel, PlayerEngagementManager.state.value.tutorialStage)
        assertNull(PlayerEngagementManager.getActiveTutorialStageForLevel(25))

        // Next level (Level 26) automatically launches Part 2: Magic Wand -> Cosmic Blast -> +5 Extra Moves
        PlayerEngagementManager.onLevelStarted(26)
        assertEquals(TutorialTrailStage.PowerMagicWand, PlayerEngagementManager.getActiveTutorialStageForLevel(26))
        assertTrue(PlayerEngagementManager.isFreeTrialBoosterActive(26, BoosterType.MagicWand))

        PlayerEngagementManager.onPlayerUsedTrailBooster(26, BoosterType.MagicWand)
        assertEquals(TutorialTrailStage.PowerCosmicBlast, PlayerEngagementManager.getActiveTutorialStageForLevel(26))
        assertTrue(PlayerEngagementManager.isFreeTrialBoosterActive(26, BoosterType.CosmicBlast))

        PlayerEngagementManager.onPlayerUsedTrailBooster(26, BoosterType.CosmicBlast)
        assertEquals(TutorialTrailStage.PowerExtraMoves, PlayerEngagementManager.getActiveTutorialStageForLevel(26))
        assertTrue(PlayerEngagementManager.isFreeTrialBoosterActive(26, BoosterType.ExtraMoves))

        PlayerEngagementManager.onPlayerUsedTrailBooster(26, BoosterType.ExtraMoves)
        assertEquals(TutorialTrailStage.Completed, PlayerEngagementManager.state.value.tutorialStage)
        assertFalse(PlayerEngagementManager.shouldShowTutorialForLevel(26))

        // Live replay on current level & skip work cleanly
        PlayerEngagementManager.startReplayOnCurrentLevel(42)
        assertEquals(TutorialTrailStage.MatchBasicsSwipe, PlayerEngagementManager.getActiveTutorialStageForLevel(42))

        PlayerEngagementManager.skipTutorial()
        assertFalse(PlayerEngagementManager.shouldShowTutorialForLevel(42))
    }

    @Test
    fun nearMissEvaluation_detectsCloseShortfallsAcrossAllObjectiveTypes() {
        val scoreLevel = LevelConfig(
            id = 10,
            worldNumber = 1,
            worldName = "Candy Meadow",
            targetScore = 5000,
            maxMoves = 20,
            objective = LevelObjective.TargetScore(5000),
            star1Score = 5000,
            star2Score = 7000,
            star3Score = 9000
        )
        val closeScore = PlayerEngagementManager.evaluateNearMiss(scoreLevel, score = 4650, objectiveProgress = 0)
        assertTrue(closeScore.isNearMiss)
        assertEquals(350, closeScore.shortfallCount)
        assertTrue(closeScore.offerBonusStriped)
        assertTrue(closeScore.completionPercent >= 90)

        val jellyLevel = LevelConfig(
            id = 12,
            worldNumber = 1,
            worldName = "Candy Meadow",
            targetScore = 3000,
            maxMoves = 22,
            objective = LevelObjective.ClearAllJelly(12),
            star1Score = 3000,
            star2Score = 5000,
            star3Score = 7000
        )
        val closeJelly = PlayerEngagementManager.evaluateNearMiss(jellyLevel, score = 3000, objectiveProgress = 11)
        assertTrue(closeJelly.isNearMiss)
        assertEquals(1, closeJelly.shortfallCount)
        assertTrue(closeJelly.headline.contains("ONLY 1 JELLY"))

        val collectLevel = LevelConfig(
            id = 15,
            worldNumber = 1,
            worldName = "Candy Meadow",
            targetScore = 3500,
            maxMoves = 20,
            objective = LevelObjective.CollectCandy(CandyType.Strawberry, 20),
            star1Score = 3500,
            star2Score = 5500,
            star3Score = 7500
        )
        val farCollect = PlayerEngagementManager.evaluateNearMiss(collectLevel, score = 1000, objectiveProgress = 5)
        assertFalse(farCollect.isNearMiss)
        assertEquals(15, farCollect.shortfallCount)
    }

    @Test
    fun mercyBoost_andWinStreakChest_triggerAndResetFairly() {
        PlayerEngagementManager.recordLevelLoss(14)
        assertFalse(PlayerEngagementManager.shouldApplyMercyBoost(14))

        PlayerEngagementManager.recordLevelLoss(14)
        assertTrue(PlayerEngagementManager.shouldApplyMercyBoost(14))

        val (bonusMoves, seedStriped) = PlayerEngagementManager.onLevelStarted(14)
        assertEquals(PlayerEngagementManager.MERCY_BONUS_MOVES, bonusMoves)
        assertTrue(seedStriped)
        assertEquals(14, PlayerEngagementManager.state.value.activeMercyBoostLevelId)

        assertFalse(PlayerEngagementManager.recordLevelWin(14))
        assertEquals(1, PlayerEngagementManager.state.value.winStreak)
        assertFalse(PlayerEngagementManager.recordLevelWin(15))
        assertEquals(2, PlayerEngagementManager.state.value.winStreak)
        assertTrue(PlayerEngagementManager.recordLevelWin(16))
        assertEquals(3, PlayerEngagementManager.state.value.winStreak)
        assertTrue(PlayerEngagementManager.state.value.hasPendingStreakChest)
        assertTrue(PlayerEngagementManager.state.value.isStreakBonusActive)

        assertTrue(PlayerEngagementManager.claimStreakChest())
        assertFalse(PlayerEngagementManager.state.value.hasPendingStreakChest)
    }

    // -------------------------------------------------------------------------
    // 3. Animated & 3D World Map Themes + Difficulty-Aware Landmarks
    // -------------------------------------------------------------------------

    @Test
    fun worldMapThemes_coverAuto3DAndAll10AnimatedThemes() {
        assertEquals(12, WorldMapTheme.entries.size)
        assertTrue("3D Floating Islands must enable 3D depth", WorldMapTheme.Isometric3DIslands.is3DDepthEnabled)
        assertFalse(WorldMapTheme.AutoBiome.is3DDepthEnabled)

        // AutoBiome adapts dynamically to chapter biome
        assertEquals(WorldMapTheme.EmeraldJungle, MapThemeController.resolveThemeForChapter(1, WorldMapTheme.AutoBiome))
        assertEquals(WorldMapTheme.WinterAlpine, MapThemeController.resolveThemeForChapter(2, WorldMapTheme.AutoBiome))
        assertEquals(WorldMapTheme.VolcanoDragonfire, MapThemeController.resolveThemeForChapter(6, WorldMapTheme.AutoBiome))

        // Selecting 3D Floating Islands overrides chapter theme cleanly
        MapThemeController.selectTheme(WorldMapTheme.Isometric3DIslands)
        assertEquals(WorldMapTheme.Isometric3DIslands, MapThemeController.selectedTheme.value)
        assertEquals(WorldMapTheme.Isometric3DIslands, MapThemeController.resolveThemeForChapter(4))
        assertEquals(MapBiome.Ocean, MapThemeController.resolveLandmarkBiome(WorldMapTheme.Isometric3DIslands, 4))

        // Every theme exposes non-empty gradient & road palettes
        WorldMapTheme.entries.forEach { theme ->
            assertTrue(worldMapThemeGradient(theme).size >= 2)
            assertTrue(worldMapRoadColors(theme).size >= 2)
        }
    }

    @Test
    fun worldMapLandmarks_mapEveryDifficultyTierToExpectedScene() {
        assertEquals(
            LandmarkSceneKind.RiverAndTrees,
            landmarkSceneForLevel(1, LevelCatalog.LevelDifficulty.Tutorial)
        )
        assertEquals(
            LandmarkSceneKind.CottageAndTrees,
            landmarkSceneForLevel(2, LevelCatalog.LevelDifficulty.Easy)
        )
        assertEquals(
            LandmarkSceneKind.CottageAndTrees,
            landmarkSceneForLevel(4, LevelCatalog.LevelDifficulty.Relief)
        )
        assertEquals(
            LandmarkSceneKind.WatchtowerGrove,
            landmarkSceneForLevel(7, LevelCatalog.LevelDifficulty.Normal)
        )
        assertEquals(
            LandmarkSceneKind.BridgeWaterfall,
            landmarkSceneForLevel(8, LevelCatalog.LevelDifficulty.Normal)
        )
        assertEquals(
            LandmarkSceneKind.FortressRapids,
            landmarkSceneForLevel(15, LevelCatalog.LevelDifficulty.Hard)
        )
        assertEquals(
            LandmarkSceneKind.DragonLairCastle,
            landmarkSceneForLevel(20, LevelCatalog.LevelDifficulty.Boss)
        )
    }
}
