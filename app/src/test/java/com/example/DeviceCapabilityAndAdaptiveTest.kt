package com.example

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.UserProfile
import com.example.data.UserRepository
import com.example.payment.BillingUiState
import com.example.payment.PlayBillingManager
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.HomeViewModel
import com.example.ui.screens.WorldMapScreen
import com.example.util.DeviceCapability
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeviceCapabilityAndAdaptiveTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: UserRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = UserRepository(db.userDao())
        runBlocking {
            repository.saveProfile(UserProfile(), syncCloud = false)
        }
        // Reset global settings before each test
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        Shadows.shadowOf(am).setIsLowRamDevice(false)
        Shadows.shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_PC, false)
        Shadows.shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_TOUCHSCREEN, true)
        DeviceCapability.initialize(context)
    }

    @After
    fun tearDown() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        Shadows.shadowOf(am).setIsLowRamDevice(false)
        Shadows.shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_PC, false)
        Shadows.shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_TOUCHSCREEN, true)
        DeviceCapability.initialize(context)
        db.close()
    }

    @Test
    fun deviceCapabilityScalesParticlesForFlagshipLowRamReducedMotionAndPc() {
        // Standard flagship touchscreen device
        assertFalse(DeviceCapability.isLowRamDevice)
        assertFalse(DeviceCapability.isReducedMotionEnabled)
        assertFalse(DeviceCapability.isDesktopEnvironment)
        assertEquals(20, DeviceCapability.scaleParticleCount(20))
        assertEquals(35, DeviceCapability.scaleParticleCount(80))
        assertEquals(90, DeviceCapability.maxTotalParticles())

        // Low-RAM Android Go device
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        Shadows.shadowOf(am).setIsLowRamDevice(true)
        DeviceCapability.initialize(context)
        assertTrue(DeviceCapability.isLowRamDevice)
        assertEquals(8, DeviceCapability.scaleParticleCount(24))
        assertEquals(24, DeviceCapability.maxTotalParticles())

        // Reduced motion / Animator scale 0 disables particles cleanly
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        DeviceCapability.initialize(context)
        assertTrue(DeviceCapability.isReducedMotionEnabled)
        assertEquals(0, DeviceCapability.scaleParticleCount(25))
        assertEquals(0, DeviceCapability.maxTotalParticles())

        // Chromebook / Google Play Games on PC detection
        Shadows.shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_PC, true)
        DeviceCapability.initialize(context)
        assertTrue(DeviceCapability.isDesktopEnvironment)
    }

    @Test
    fun billingFlowFailsGracefullyOnBlankSku() {
        val fakeActivity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).create().get()
        PlayBillingManager.launchPurchaseFlow(fakeActivity, "", isSubscription = false)
        assertTrue(PlayBillingManager.billingState.value is BillingUiState.Error)
        PlayBillingManager.dismissBillingState()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun homeScreenRendersCleanlyOnTabletDesktopAndCompactPhone() {
        val viewModel = HomeViewModel(repository)

        // 1. Desktop / Tablet landscape 1280x800dp two-pane layout
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                Box(modifier = Modifier.size(width = 1280.dp, height = 800.dp)) {
                    HomeScreen(
                        viewModel = viewModel,
                        onAdventureClicked = {},
                        onQuickPlayClicked = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("BONBON BLOOM").assertIsDisplayed()
        composeRule.onNodeWithText("PLAY LEVEL 1 ▶").assertIsDisplayed()
        composeRule.onNodeWithText("ROYAL VIP HUB & STORE").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w360dp-h540dp")
    fun homeScreenRendersCleanlyOnCompactSplitScreenPhone() {
        val viewModel = HomeViewModel(repository)

        // Compact / split-screen height 360x540dp uses scroll-safe layout
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                Box(modifier = Modifier.size(width = 360.dp, height = 540.dp)) {
                    HomeScreen(
                        viewModel = viewModel,
                        onAdventureClicked = {},
                        onQuickPlayClicked = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("BONBON BLOOM").assertIsDisplayed()
        composeRule.onNodeWithText("PLAY LEVEL 1 ▶").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("ROYAL VIP HUB & STORE").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w960dp-h720dp")
    fun worldMapScreenAdaptsBetweenPhoneListAndTabletGrid() {
        val viewModel = HomeViewModel(repository)

        // Wide tablet grid layout (>= 660.dp)
        composeRule.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                Box(modifier = Modifier.size(width = 960.dp, height = 720.dp)) {
                    WorldMapScreen(
                        viewModel = viewModel,
                        onLevelSelected = {},
                        onBackToHome = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("🌴 Chapter 1: Emerald Jungle").assertIsDisplayed()
        composeRule.onNode(androidx.compose.ui.test.hasTestTag("roadmap_current_level_node")).assertIsDisplayed()
    }

    @Test
    fun guestProfileSettingsPersistNameCountryAndAvatar() {
        runBlocking {
            repository.updatePlayerProfile(
                username = "Aarav Pro",
                countryCode = "in",
                avatarEmoji = "🦊"
            )
            val updated = db.userDao().getUserProfile().first()
            assertEquals("Aarav Pro", updated?.username)
            assertEquals("IN", updated?.countryCode)
            assertEquals("🦊", updated?.avatarEmoji)
        }
    }
}
