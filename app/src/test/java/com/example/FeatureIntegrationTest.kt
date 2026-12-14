package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.UserProfile
import com.example.data.UserRepository
import com.example.game.BoosterType
import com.example.payment.PlayBillingManager
import com.example.security.AntiCheatManager
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.HomeViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class FeatureIntegrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var repository: UserRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = UserRepository(db.userDao())
        runBlocking {
            repository.saveProfile(UserProfile(coins = 500, diamonds = 50), syncCloud = false)
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun homeScreenLobby_opensAndClosesTopPlayersDialog(): Unit = runBlocking {
        val viewModel = HomeViewModel(repository)

        composeRule.setContent {
            HomeScreen(
                viewModel = viewModel,
                onAdventureClicked = {},
                onQuickPlayClicked = {}
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("lobby_top_players_card")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("top_players_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("top_players_unauthenticated").assertIsDisplayed()

        composeRule.onNodeWithTag("top_players_close_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("top_players_dialog").assertDoesNotExist()
    }

    @Test
    fun gameplayEconomy_levelCompletionPiggyBankBoostersAndVipWorkEndToEnd(): Unit = runBlocking {
        // Level completion advances progression, accumulates coins/piggy bank, and tracks max score
        repository.completeLevel(levelId = 1, stars = 3, score = 18_500, coinReward = 100)
        repository.completeLevel(levelId = 2, stars = 2, score = 11_200, coinReward = 80)

        val afterLevels = repository.userProfile.first()
        assertEquals(3, afterLevels.highestUnlockedLevel)
        assertEquals(500 + 100 + 80, afterLevels.coins)
        assertEquals(4, afterLevels.piggyBankCoins)
        assertEquals(18_500, db.userDao().getMaxHighScore())

        // Piggy bank smash empties piggy bank and credits coins
        val smashed = repository.smashPiggyBank()
        assertEquals(4, smashed)
        val afterSmash = repository.userProfile.first()
        assertEquals(0, afterSmash.piggyBankCoins)
        assertEquals(500 + 180 + 4, afterSmash.coins)

        // Buying & using booster preserves anti-cheat signature integrity (default hammerCount = 1)
        assertTrue(repository.buyBooster(BoosterType.Hammer, cost = 150))
        assertTrue(repository.useBooster(BoosterType.Hammer))
        val afterBooster = repository.userProfile.first()
        assertEquals(1 + 3 - 1, afterBooster.hammerCount)
        assertTrue(AntiCheatManager.verifySignature(afterBooster))

        // VIP purchase enables 1x daily diamond claim (idempotent same day)
        assertEquals(0, repository.claimVipDailyDiamonds())
        assertTrue(
            repository.applyVerifiedPlayPurchase(
                purchaseToken = "tok_vip_weekly_feature_test",
                orderId = "GPA.VIP.100",
                productId = PlayBillingManager.PRODUCT_VIP_WEEKLY,
                isSubscription = true,
                verificationSource = "CLOUD_FUNCTION"
            )
        )
        assertTrue(repository.userProfile.first().isVipActive)
        assertEquals(25, repository.claimVipDailyDiamonds())
        assertEquals(0, repository.claimVipDailyDiamonds())
        assertFalse(repository.deductDiamonds(999_999))
    }

    @Test
    fun loginWithGoogle_restoresSavedAccountHistoryAndDailyWheelScarcePayouts(): Unit = runBlocking {
        // Seed a saved Google account in AccountStorage with progress where the user left off
        val savedUser = UserProfile(
            username = "ReturningPlayer",
            email = "returning_player@example.com",
            authProvider = "GOOGLE",
            isLoggedIn = true,
            highestUnlockedLevel = 17,
            coins = 135,
            diamonds = 9,
            piggyBankCoins = 40,
            hammerCount = 4,
            shuffleCount = 2
        )
        com.example.data.AccountStorage.saveAccountProfile(savedUser)

        // Reset local session to fresh starter guest (50 coins, Lv 1)
        repository.saveProfile(UserProfile(), syncCloud = false)

        // Sign in via loginWithGoogle — must restore ReturningPlayer's exact coins/diamonds/level/boosters
        repository.loginWithGoogle(
            email = "returning_player@example.com",
            displayName = "ReturningPlayer",
            photoUrl = null,
            authUid = "uid_returning"
        )
        val restored = repository.userProfile.first()
        assertEquals(17, restored.highestUnlockedLevel)
        assertEquals(135, restored.coins)
        assertEquals(9, restored.diamonds)
        assertEquals(40, restored.piggyBankCoins)
        assertEquals(4, restored.hammerCount)
        assertEquals(2, restored.shuffleCount)

        // Daily claim is once per day (+5 coins base, plus optional +5 ad bonus)
        assertTrue(repository.claimDailyReward(baseCoins = 5, extraAdCoins = 0))
        assertFalse(repository.claimDailyReward(baseCoins = 5, extraAdCoins = 0))
        assertEquals(135 + 5, repository.userProfile.first().coins)

        // Lucky wheel scarce payouts
        val wheel0 = repository.claimLuckyWheelReward(0)
        assertEquals("3 Coins" to 3, wheel0)
        val wheel1 = repository.claimLuckyWheelReward(1)
        assertEquals("1 Diamond" to 1, wheel1)
        val wheel4 = repository.claimLuckyWheelReward(4)
        assertEquals("8 Coins" to 8, wheel4)
        val afterWheel = repository.userProfile.first()
        assertEquals(135 + 5 + 3 + 8, afterWheel.coins)
        assertEquals(9 + 1, afterWheel.diamonds)
    }
}
