package com.example

import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.audio.SoundManager
import com.example.auth.GoogleAuthManager
import com.example.game.GameViewModel
import com.example.notifications.NotificationScheduler
import com.example.ui.screens.GameScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.HomeViewModel
import com.example.ui.screens.WorldMapScreen
import com.example.ui.theme.BonbonBloomTheme
import com.example.ads.ConsentManager
import com.example.ads.AdManager

class MainActivity : ComponentActivity() {

    companion object {
        var currentActivity: ComponentActivity? = null
    }

    val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            NotificationScheduler.scheduleDailyNotifications(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Android 15/16 Edge-to-Edge: call enableEdgeToEdge() before super.onCreate()
        // with transparent dark-scrim styles so full-bleed backdrops render cleanly behind system bars
        // without deprecated window bar color calls or focus-stealing immersive bar hiding.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        currentActivity = this

        // STEP 1: Initialize Firebase cleanly before any UI or ViewModels
        com.example.auth.configureAppCheck(this, intent)

        // Google Mobile Ads & UMP Consent flow:
        // Initialize SDK cleanly before preloading so Test Ads never race MobileAds.initialize().
        if (AdManager.supportsTestAdsMode || AdManager.isTestAdsActive(this)) {
            ConsentManager.initializeMobileAds(this) {
                AdManager.preloadAds(this)
            }
        }
        ConsentManager.requestConsent(this) { canRequest ->
            if (canRequest || AdManager.supportsTestAdsMode || AdManager.isTestAdsActive(this)) {
                AdManager.preloadAds(this)
            }
        }

        // Pre-Android 13 scheduling (Android 13+ deferred until level 1 complete)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            NotificationScheduler.scheduleDailyNotifications(this)
        }

        // Initialize Gameplay & Powers Trail, World Map Animated Themes, Play Age Signals & Smart Engine V2.0
        com.example.game.PlayerEngagementManager.initialize(this)
        com.example.game.MapThemeController.initialize(this)
        com.example.compliance.AgeAssuranceManager.checkOnLaunch(this)
        com.example.intelligence.SmartGameIntelligenceEngine.initialize(this)

        setContent {
            BonbonBloomTheme {
                BonbonBloomApp()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        currentActivity = this
        try {
            SoundManager.setAppInForeground(true)
            com.example.intelligence.SmartGameIntelligenceEngine.onAppForegrounded()
        } catch (_: Throwable) {}
    }

    override fun onResume() {
        super.onResume()
        currentActivity = this
        try {
            SoundManager.setAppInForeground(true)
            SoundManager.resume()
            GoogleAuthManager.notifyActivityResumed()
            com.example.payment.PlayBillingManager.queryAndRestorePurchases()
        } catch (_: Throwable) {}
    }

    override fun onPause() {
        super.onPause()
        try {
            SoundManager.setAppInForeground(false)
            SoundManager.stopAudioEngine()
        } catch (_: Throwable) {}
    }

    override fun onStop() {
        super.onStop()
        try {
            SoundManager.setAppInForeground(false)
            SoundManager.stopAudioEngine()
            com.example.intelligence.SmartGameIntelligenceEngine.onAppBackgrounded()
        } catch (_: Throwable) {}
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && event.keyCode == KeyEvent.KEYCODE_D) {
            val currentEmail = try {
                com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email
            } catch (_: Throwable) {
                null
            }
            com.example.intelligence.SmartGameIntelligenceEngine.handleDebugKeyPress(
                keyChar = 'D',
                userEmail = currentEmail
            )
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            SoundManager.setAppInForeground(false)
            SoundManager.stopAudioEngine()
        } catch (_: Throwable) {}
    }
}

@Composable
fun BonbonBloomApp() {
    val navController = rememberNavController()
    val homeViewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory)
    val isAdLoading by com.example.ads.AdManager.isAdLoading.collectAsState()

    androidx.compose.foundation.layout.Box(modifier = androidx.compose.ui.Modifier.fillMaxSize()) {
        NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            androidx.compose.runtime.LaunchedEffect(Unit) {
                com.example.monitoring.SentryCrashReporter.addBreadcrumb("navigation", "Opened HomeScreen")
            }
            HomeScreen(
                viewModel = homeViewModel,
                onAdventureClicked = {
                    navController.navigate("map")
                },
                onQuickPlayClicked = { levelId ->
                    navController.navigate("game/$levelId")
                }
            )
        }

        composable("map") {
            androidx.compose.runtime.LaunchedEffect(Unit) {
                com.example.monitoring.SentryCrashReporter.addBreadcrumb("navigation", "Opened WorldMapScreen")
            }
            WorldMapScreen(
                viewModel = homeViewModel,
                onLevelSelected = { levelId ->
                    navController.navigate("game/$levelId")
                },
                onBackToHome = {
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = "game/{levelId}",
            arguments = listOf(navArgument("levelId") { type = NavType.IntType; defaultValue = 1 })
        ) { backStackEntry ->
            val levelId = backStackEntry.arguments?.getInt("levelId") ?: 1
            androidx.compose.runtime.LaunchedEffect(levelId) {
                com.example.monitoring.SentryCrashReporter.setGameplayContext(levelId)
                com.example.monitoring.SentryCrashReporter.addBreadcrumb("navigation", "Opened GameScreen level $levelId")
            }
            val gameViewModel: GameViewModel = viewModel(factory = GameViewModel.Factory)
            GameScreen(
                viewModel = gameViewModel,
                levelId = levelId,
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
    }

    val smartUiState by com.example.intelligence.SmartGameIntelligenceEngine.uiState.collectAsState()
    val currentProfile by homeViewModel.userProfile.collectAsState()

    androidx.compose.runtime.LaunchedEffect(currentProfile.authUid, currentProfile.isLoggedIn, currentProfile.highestUnlockedLevel) {
        com.example.monitoring.SentryCrashReporter.setUserContext(
            authUid = currentProfile.authUid,
            isLoggedIn = currentProfile.isLoggedIn,
            highestUnlockedLevel = currentProfile.highestUnlockedLevel
        )
    }

    if (isAdLoading) {
        com.example.ui.components.AdLoadingOverlay()
    }

    if (smartUiState.isDebugPanelVisible &&
        com.example.intelligence.SmartGameIntelligenceEngine.isDeveloperDebugAllowed(userEmail = currentProfile.email)
    ) {
        com.example.ui.components.SmartDebugPanelDialog(
            snapshot = smartUiState.debugSnapshot,
            onDismiss = {
                com.example.intelligence.SmartGameIntelligenceEngine.setDebugPanelVisible(
                    visible = false,
                    userEmail = currentProfile.email
                )
            },
            onResetStats = {
                com.example.intelligence.SmartGameIntelligenceEngine.debugResetStats(userEmail = currentProfile.email)
            },
            onSimulateFailure = {
                com.example.intelligence.SmartGameIntelligenceEngine.debugSimulateFailure(userEmail = currentProfile.email)
            },
            onSimulateWin = {
                com.example.intelligence.SmartGameIntelligenceEngine.debugSimulateWin(userEmail = currentProfile.email)
            },
            onSimulateReturning = {
                com.example.intelligence.SmartGameIntelligenceEngine.debugSimulateReturningPlayer(
                    daysAway = 3L,
                    userEmail = currentProfile.email
                )
            },
            onSimulateHighChurn = {
                com.example.intelligence.SmartGameIntelligenceEngine.debugSimulateHighChurnRisk(userEmail = currentProfile.email)
            },
            onTestReviveCooldown = {
                com.example.intelligence.SmartGameIntelligenceEngine.debugTestReviveCooldown(userEmail = currentProfile.email)
            },
            onValidateCurrentBoard = {
                com.example.intelligence.SmartGameIntelligenceEngine.validateLiveActiveBoard(currentProfile)
            },
            onUpdateFlags = { transform ->
                com.example.intelligence.SmartGameIntelligenceEngine.updateAlgorithmFlags(transform)
            }
        )
    }
}
}
