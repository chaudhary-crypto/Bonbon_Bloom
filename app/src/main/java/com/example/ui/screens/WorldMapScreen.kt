package com.example.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.BuildConfig
import com.example.R
import com.example.ads.AdManager
import com.example.audio.SoundManager
import com.example.compliance.AgeAssuranceManager
import com.example.data.LevelProgress
import com.example.data.UserProfile
import com.example.game.AdaptiveDifficultyDirector
import com.example.game.Candy
import com.example.game.ChapterInfo
import com.example.game.LevelCatalog
import com.example.game.LevelObjective
import com.example.game.LifeRegenCalculator
import com.example.game.PlayerEngagementManager
import com.example.ui.components.BonbonCandyKingdomScene
import com.example.ui.components.CandyView
import com.example.ui.components.DynamicDifficultyBanner
import com.example.ui.components.LEVELS_PER_CANDY_SCENE
import com.example.ui.components.LuckyWheelDialog
import com.example.ui.components.OutOfLivesDialog
import com.example.ui.components.SettingsDialog
import com.example.ui.components.VipAndShopDialog
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun WorldMapScreen(
    viewModel: HomeViewModel,
    onLevelSelected: (Int) -> Unit,
    onBackToHome: () -> Unit
) {
    val profile by viewModel.userProfile.collectAsState()
    val progressList by viewModel.allLevelProgress.collectAsState(emptyList())
    val progressMap = remember(progressList) { progressList.associateBy { it.levelId } }
    val ageState by AgeAssuranceManager.state.collectAsState()

    val context = LocalContext.current
    val activity = remember(context) { com.example.auth.GoogleAuthManager.findActivity(context) }

    var selectedLevelForDialog by remember { mutableStateOf<Int?>(null) }
    var showShopDialog by remember { mutableStateOf(false) }
    var showOutOfLivesDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showChaptersDrawer by remember { mutableStateOf(false) }
    var showFlowerEventWheel by remember { mutableStateOf(false) }
    var shopInitialTab by remember { mutableIntStateOf(0) }
    var roadmapTipMessage by remember { mutableStateOf<String?>(null) }

    // 100 scenic Candy Kingdom pages across 1,000 levels (10 levels per iconic scene)
    val maxScenePage = (1000 - 1) / LEVELS_PER_CANDY_SCENE
    var scenePageIndex by remember {
        mutableIntStateOf(((profile.highestUnlockedLevel - 1) / LEVELS_PER_CANDY_SCENE).coerceIn(0, maxScenePage))
    }

    LaunchedEffect(Unit) {
        viewModel.syncLifeRegeneration(context)
    }

    LaunchedEffect(profile.highestUnlockedLevel) {
        val targetPage = ((profile.highestUnlockedLevel - 1) / LEVELS_PER_CANDY_SCENE).coerceIn(0, maxScenePage)
        scenePageIndex = targetPage
    }

    LaunchedEffect(roadmapTipMessage) {
        if (roadmapTipMessage != null) {
            delay(3000L)
            roadmapTipMessage = null
        }
    }

    val sceneStartLevel = scenePageIndex * LEVELS_PER_CANDY_SCENE + 1
    val sceneEndLevel = (sceneStartLevel + LEVELS_PER_CANDY_SCENE - 1).coerceAtMost(1000)
    val sceneLevels = remember(sceneStartLevel, sceneEndLevel) {
        (sceneStartLevel..sceneEndLevel).toList()
    }
    val currentWorldNumber = remember(sceneStartLevel) { LevelCatalog.getWorldNumber(sceneStartLevel) }
    val currentChapter = remember(currentWorldNumber) {
        LevelCatalog.CHAPTERS.find { it.chapterNumber == currentWorldNumber } ?: LevelCatalog.CHAPTERS[0]
    }
    val totalStarsEarned = remember(progressList, profile.highestUnlockedLevel) {
        val trackedStars = progressList.sumOf { it.stars }
        val minFallback = ((profile.highestUnlockedLevel - 1) * 2).coerceAtLeast(0)
        maxOf(trackedStars, minFallback)
    }
    val activePlayLevel = profile.highestUnlockedLevel.coerceIn(1, 1000)
    val activePlayGoalCaption = remember(activePlayLevel) {
        val cfg = LevelCatalog.getLevel(activePlayLevel)
        when (val obj = cfg.objective) {
            is LevelObjective.TargetScore -> "Goal: ${obj.score} Pts"
            is LevelObjective.ClearAllJelly -> "Goal: ${obj.total} Jelly"
            is LevelObjective.CollectCandy -> "Goal: ${obj.count} ${simplifiedCandyColorName(obj.candyType)}"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF5EB8FF))
            .testTag("world_map_screen")
    ) {
        // Layer 1: Full-Bleed Animated 3D Bonbon Bloom Candy Kingdom Roadmap
        BonbonCandyKingdomScene(
            sceneLevels = sceneLevels,
            highestUnlockedLevel = profile.highestUnlockedLevel,
            progressMap = progressMap,
            onLevelTapped = { levelId, isUnlocked ->
                SoundManager.playButtonClick()
                if (isUnlocked) {
                    roadmapTipMessage = null
                    selectedLevelForDialog = levelId
                } else {
                    roadmapTipMessage = "🔒 Clear Level ${profile.highestUnlockedLevel} first to unlock Level $levelId!"
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Layer 2: Top Floating HUD (Avatar + Level + Hearts/Timer | BONBON BLOOM Crown Logo | Stars + Coins)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .align(Alignment.TopCenter)
        ) {
            BonbonRoadmapTopHud(
                profile = profile,
                totalStars = totalStarsEarned,
                onBackToHome = onBackToHome,
                onOpenLives = { showOutOfLivesDialog = true },
                onSyncLifeRegeneration = { viewModel.syncLifeRegeneration(context) },
                onOpenCoinsShop = {
                    shopInitialTab = 3
                    showShopDialog = true
                }
            )

            // Compact inline locked-level toast banner (auto-hides)
            roadmapTipMessage?.let { tip ->
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF3E1C61).copy(alpha = 0.92f),
                    border = BorderStroke(1.5.dp, Color(0xFFFFD54F)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tip,
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFFD54F),
                            modifier = Modifier.clickable {
                                SoundManager.playButtonClick()
                                roadmapTipMessage = null
                                scenePageIndex = ((profile.highestUnlockedLevel - 1) / LEVELS_PER_CANDY_SCENE)
                                    .coerceIn(0, maxScenePage)
                            }
                        ) {
                            Text(
                                text = "Jump ▶",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF3E2723),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Layer 3: Subtle Left/Right Trail Navigation Pagers (allows browsing all 1,000 levels smoothly)
        if (scenePageIndex > 0) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF4A148C).copy(alpha = 0.72f),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.8f)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp)
                    .size(48.dp)
                    .clickable {
                        SoundManager.playButtonClick()
                        scenePageIndex = (scenePageIndex - 1).coerceAtLeast(0)
                    }
                    .testTag("roadmap_prev_page_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("◀", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        if (scenePageIndex < maxScenePage) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF4A148C).copy(alpha = 0.72f),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.8f)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
                    .size(48.dp)
                    .clickable {
                        SoundManager.playButtonClick()
                        scenePageIndex = (scenePageIndex + 1).coerceAtMost(maxScenePage)
                    }
                    .testTag("roadmap_next_page_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("▶", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        // Layer 4: Bottom Floating Overlay (Flower Power Event + World Title | Glossy Purple PLAY! + Goal | Settings & Map)
        BonbonRoadmapBottomOverlay(
            worldNumber = currentChapter.chapterNumber,
            worldName = currentChapter.name,
            activeLevel = activePlayLevel,
            goalCaption = activePlayGoalCaption,
            isSafeMinorMode = ageState.disableRandomizedWheel,
            onFlowerEventClick = {
                SoundManager.playButtonClick()
                showFlowerEventWheel = true
            },
            onPlayActiveLevel = {
                SoundManager.playButtonClick()
                val liveSnap = LifeRegenCalculator.compute(
                    currentLives = profile.lives,
                    maxLives = profile.maxLives,
                    lastLifeUpdateMs = profile.lastLifeUpdate,
                    hasInfiniteLives = profile.hasInfiniteLives
                )
                if (liveSnap.effectiveLives > 0 || liveSnap.hasInfiniteLives) {
                    onLevelSelected(activePlayLevel)
                } else {
                    showOutOfLivesDialog = true
                }
            },
            onOpenSettings = {
                SoundManager.playButtonClick()
                showSettingsDialog = true
            },
            onOpenMapChapters = {
                SoundManager.playButtonClick()
                showChaptersDrawer = true
            },
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        )

        // --- Interactive Dialogs ---

        selectedLevelForDialog?.let { lvlId ->
            LevelPreviewDialog(
                levelId = lvlId,
                profile = profile,
                progress = progressMap[lvlId],
                activity = activity,
                onDismiss = { selectedLevelForDialog = null },
                onPlay = {
                    selectedLevelForDialog = null
                    onLevelSelected(lvlId)
                },
                onRefillLives = { viewModel.refillLives(context) },
                onAddSingleLifeFree = {
                    viewModel.addSingleLifeFromAd(context)
                    android.widget.Toast.makeText(context, "❤️ +1 Free Heart added!", android.widget.Toast.LENGTH_SHORT).show()
                },
                onSkipLevel = {
                    viewModel.skipLevel(lvlId)
                    selectedLevelForDialog = null
                },
                onOpenDiamonds = {
                    shopInitialTab = 1
                    showShopDialog = true
                }
            )
        }

        if (showOutOfLivesDialog) {
            OutOfLivesDialog(
                profile = profile,
                activity = activity,
                isSafeMinorMode = ageState.blockRealMoneyPurchases,
                onDismiss = { showOutOfLivesDialog = false },
                onWatchAdForOneLife = {
                    viewModel.addSingleLifeFromAd(context)
                    android.widget.Toast.makeText(context, "❤️ +1 Free Heart added!", android.widget.Toast.LENGTH_SHORT).show()
                },
                onRefillAllWithCoins = {
                    viewModel.refillLives(context)
                    android.widget.Toast.makeText(context, "❤️ All 5/5 Hearts Refilled!", android.widget.Toast.LENGTH_SHORT).show()
                },
                onOpenVipShop = {
                    shopInitialTab = 0
                    showShopDialog = true
                },
                onSyncLifeRegeneration = { viewModel.syncLifeRegeneration(context) }
            )
        }

        if (showShopDialog) {
            VipAndShopDialog(
                profile = profile,
                activity = activity,
                initialTab = shopInitialTab,
                onDismiss = { showShopDialog = false },
                onSubscribeVip = { days -> viewModel.subscribeVip(days) },
                onClaimVipDailyDiamonds = { viewModel.claimVipDailyDiamonds() },
                onBuyDiamondsPack = { dia, coins -> viewModel.buyDiamondsPack(dia, coins) },
                onBuyCoinsWithDiamonds = { coins, dia -> viewModel.buyCoinsWithDiamonds(coins, dia) },
                onBuyHighValueBooster = { booster, count, dia -> viewModel.buyHighValueBooster(booster, count, dia) },
                onActivateInfiniteLives = { hours, dia -> viewModel.activateInfiniteLives(hours, dia) },
                onBuyBoosterWithCoins = { booster, cost -> viewModel.buyBooster(booster, cost) },
                onGrantFreeReward = { booster -> viewModel.grantBoosterReward(booster, 1) },
                onAddFreeCoins = { amount -> viewModel.addCoins(amount) },
                onRefillLivesFree = { viewModel.refillLivesFree(context) }
            )
        }

        if (showFlowerEventWheel) {
            LuckyWheelDialog(
                profile = profile,
                activity = activity,
                onDismiss = { showFlowerEventWheel = false },
                onClaimReward = { prizeIdx, callback -> viewModel.claimLuckyWheelReward(prizeIdx, callback) },
                onGrantFreeSpin = { viewModel.grantFreeLuckySpin() }
            )
        }

        if (showSettingsDialog) {
            SettingsDialog(
                profile = profile,
                activity = activity,
                onDismiss = { showSettingsDialog = false },
                onToggleSound = { viewModel.toggleSound() },
                onToggleMusic = { viewModel.toggleMusic() },
                onToggleHaptics = { viewModel.toggleHaptics(it) },
                onLanguageSelected = { viewModel.setLanguage(it) },
                onReplayGameplayTrail = {
                    PlayerEngagementManager.resetTutorialForReplay()
                    showSettingsDialog = false
                    onLevelSelected(1)
                },
                onDeleteMyData = {
                    viewModel.deleteAccount { success, errorMsg ->
                        if (!success) {
                            android.widget.Toast.makeText(context, errorMsg ?: "Account deletion failed.", android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onSecretAdminUnlocked = if (BuildConfig.DEBUG) ({ viewModel.loginAsAdmin() }) else null,
                onSandboxAddCoins = if (BuildConfig.DEBUG) ({ viewModel.addCoins(5000) }) else null,
                onSandboxAddDiamonds = if (BuildConfig.DEBUG) ({ viewModel.addDiamonds(200) }) else null,
                onSandboxRefillLives = if (BuildConfig.DEBUG) ({ viewModel.refillLivesFree() }) else null,
                onSandboxGrantInfiniteLives = if (BuildConfig.DEBUG) ({ viewModel.grantInfiniteLives(2) }) else null,
                onSandboxGrantBoosters = if (BuildConfig.DEBUG) ({ viewModel.grantAllBoosters(5) }) else null,
                onSandboxUnlockAllLevels = if (BuildConfig.DEBUG) ({ viewModel.unlockLevels(1000) }) else null,
                onSandboxRemoveAds = if (BuildConfig.DEBUG) ({ viewModel.grantSandboxRemoveAds() }) else null,
                onSandboxGrantVip = if (BuildConfig.DEBUG) ({ viewModel.subscribeVip(7) }) else null
            )
        }

        if (showChaptersDrawer) {
            WorldChaptersPickerDialog(
                currentChapterNum = currentChapter.chapterNumber,
                highestUnlockedLevel = profile.highestUnlockedLevel,
                progressMap = progressMap,
                onSelectChapter = { chap ->
                    scenePageIndex = ((chap.startLevel - 1) / LEVELS_PER_CANDY_SCENE).coerceIn(0, maxScenePage)
                    showChaptersDrawer = false
                },
                onJumpToCurrent = {
                    scenePageIndex = ((profile.highestUnlockedLevel - 1) / LEVELS_PER_CANDY_SCENE).coerceIn(0, maxScenePage)
                    showChaptersDrawer = false
                },
                onDismiss = { showChaptersDrawer = false }
            )
        }
    }
}

@Composable
private fun BonbonRoadmapTopHud(
    profile: UserProfile,
    totalStars: Int,
    onBackToHome: () -> Unit,
    onOpenLives: () -> Unit,
    onSyncLifeRegeneration: () -> Unit,
    onOpenCoinsShop: () -> Unit
) {
    // Live debounced 30-minute heart recharge ticker
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastSyncedLives by remember(profile.lives, profile.lastLifeUpdate) { mutableIntStateOf(profile.lives) }
    LaunchedEffect(profile.lives, profile.maxLives, profile.lastLifeUpdate, profile.hasInfiniteLives) {
        nowMs = System.currentTimeMillis()
        if (!profile.hasInfiniteLives && profile.lives < profile.maxLives) {
            while (true) {
                delay(1000L)
                nowMs = System.currentTimeMillis()
                val snap = LifeRegenCalculator.compute(
                    currentLives = profile.lives,
                    maxLives = profile.maxLives,
                    lastLifeUpdateMs = profile.lastLifeUpdate,
                    nowMs = nowMs,
                    hasInfiniteLives = false
                )
                if (snap.effectiveLives > lastSyncedLives) {
                    lastSyncedLives = snap.effectiveLives
                    onSyncLifeRegeneration()
                }
            }
        }
    }
    val lifeSnap = remember(profile.lives, profile.maxLives, profile.lastLifeUpdate, nowMs, profile.hasInfiniteLives) {
        LifeRegenCalculator.compute(
            currentLives = profile.lives,
            maxLives = profile.maxLives,
            lastLifeUpdateMs = profile.lastLifeUpdate,
            nowMs = nowMs,
            hasInfiniteLives = profile.hasInfiniteLives
        )
    }
    val coinStr = remember(profile.coins) { NumberFormat.getIntegerInstance(Locale.US).format(profile.coins) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        // Left cluster: Avatar + Level Badge + Name AND Glossy Heart Pill with MM:SS underneath
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Avatar with back tap (returns to Home cleanly)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clickable {
                        SoundManager.playButtonClick()
                        onBackToHome()
                    }
                    .semantics { contentDescription = "Return to Home" }
                    .testTag("world_map_back_avatar")
            ) {
                Box(modifier = Modifier.size(50.dp)) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .shadow(4.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Brush.verticalGradient(listOf(Color(0xFFF3E5F5), Color(0xFFCE93D8))))
                            .border(2.5.dp, Color(0xFF8E24AA), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(profile.avatarEmoji.ifBlank { "🍬" }, fontSize = 24.sp)
                    }
                    // Purple level badge at bottom-right of avatar
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF8E24AA))
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${profile.highestUnlockedLevel}",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = "◀ ${profile.username.ifBlank { "Player" }.take(8)}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF2D1048),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Glossy Heart Pill + Timer directly underneath
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clickable {
                        SoundManager.playButtonClick()
                        onOpenLives()
                    }
                    .testTag("world_map_hearts_pill")
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF6B3D7A).copy(alpha = 0.88f),
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                    shadowElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (lifeSnap.effectiveLives == 0 && !lifeSnap.hasInfiniteLives) "💔" else "❤️", fontSize = 14.sp)
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (lifeSnap.hasInfiniteLives) "♾️ VIP" else "${lifeSnap.effectiveLives}/${lifeSnap.maxLives}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                    }
                }
                if (!lifeSnap.hasInfiniteLives && !lifeSnap.isFull) {
                    Text(
                        text = LifeRegenCalculator.formatMmSs(lifeSnap.msUntilNextLife),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF3E1C61),
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .testTag("world_map_heart_countdown")
                    )
                }
            }
        }

        // Center: Stacked BONBON BLOOM Candy Logo with golden crown
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 2.dp)
        ) {
            Text("👑", fontSize = 11.sp, modifier = Modifier.offset(y = 4.dp))
            Box {
                Text(
                    text = "BONBON",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF4A148C),
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.offset(x = 1.2.dp, y = 1.5.dp)
                )
                Text(
                    text = "BONBON",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFFF80AB),
                    letterSpacing = 0.8.sp
                )
            }
            Box(modifier = Modifier.offset(y = (-4).dp)) {
                Text(
                    text = "BLOOM",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF4A148C),
                    letterSpacing = 1.sp,
                    modifier = Modifier.offset(x = 1.2.dp, y = 1.5.dp)
                )
                Text(
                    text = "BLOOM",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFFFEA00),
                    letterSpacing = 1.sp
                )
            }
        }

        // Right cluster: Stacked glossy Star Pill & Coin Pill (matching reference!)
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(top = 4.dp)
        ) {
            // Star Pill
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF6B3D7A).copy(alpha = 0.88f),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                shadowElevation = 3.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("⭐", fontSize = 13.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "$totalStars",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                }
            }
            // Coin Pill
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF6B3D7A).copy(alpha = 0.88f),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .clickable {
                        SoundManager.playButtonClick()
                        onOpenCoinsShop()
                    }
                    .testTag("world_map_coins_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🪙", fontSize = 13.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = coinStr,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun BonbonRoadmapBottomOverlay(
    worldNumber: Int,
    worldName: String,
    activeLevel: Int,
    goalCaption: String,
    isSafeMinorMode: Boolean,
    onFlowerEventClick: () -> Unit,
    onPlayActiveLevel: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMapChapters: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        // Left: Flower Power Event circular medallion + World Title
        Column(
            horizontalAlignment = Alignment.Start,
            modifier = Modifier.weight(0.95f)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFFAB47BC), Color(0xFF4A148C))))
                    .border(2.5.dp, Color(0xFFFFD54F), CircleShape)
                    .clickable(onClick = onFlowerEventClick)
                    .semantics { contentDescription = "Open Flower Power Event" }
                    .testTag("world_map_flower_event_button"),
                contentAlignment = Alignment.Center
            ) {
                Text("🌸", fontSize = 26.sp)
            }
            Text(
                text = if (isSafeMinorMode) "Daily Bonus" else "Flower Power",
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .background(Color(0xFF3E1C61).copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "World $worldNumber",
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                color = Color.White
            )
            Text(
                text = "$worldNumber: $worldName",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFFFF8E1),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Center: Glossy 3D Purple PLAY! Level N Pill + Goal Caption
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1.3f)
                .padding(horizontal = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .shadow(10.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFF48FB1),
                                Color(0xFFCE54EB),
                                Color(0xFF8E24AA),
                                Color(0xFF5E1782)
                            )
                        )
                    )
                    .border(2.5.dp, Color.White, RoundedCornerShape(22.dp))
                    .clickable(onClick = onPlayActiveLevel)
                    .testTag("world_map_play_cta_button"),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "PLAY!",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "Level $activeLevel",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFFFF59D)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF2D1048).copy(alpha = 0.72f)
            ) {
                Text(
                    text = "🏆 $goalCaption",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFFFF8E1),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        // Right: Glossy Lavender Settings & Map Buttons resting over bottom-right clouds
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(0.65f)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .shadow(6.dp, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFFB39DDB), Color(0xFF7E57C2))))
                    .border(2.dp, Color.White, RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenSettings)
                    .semantics { contentDescription = "Open Settings" }
                    .testTag("world_map_settings_button"),
                contentAlignment = Alignment.Center
            ) {
                Text("⚙️", fontSize = 22.sp)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .shadow(6.dp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFB39DDB), Color(0xFF7E57C2))))
                        .border(2.dp, Color.White, RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenMapChapters)
                        .semantics { contentDescription = "Open World Chapters Map" }
                        .testTag("world_map_chapters_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🗺️", fontSize = 22.sp)
                }
                Text(
                    text = "Map",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF3E1C61)
                )
            }
        }
    }
}

@Composable
private fun WorldChaptersPickerDialog(
    currentChapterNum: Int,
    highestUnlockedLevel: Int,
    progressMap: Map<Int, LevelProgress>,
    onSelectChapter: (ChapterInfo) -> Unit,
    onJumpToCurrent: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF28124D)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp)
                .heightIn(max = 560.dp)
                .testTag("world_chapters_picker_dialog")
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "🗺️ CANDY KINGDOM WORLDS",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFFFD54F)
                        )
                        Text(
                            text = "1,000 Levels • 20 Chapters",
                            fontSize = 11.5.sp,
                            color = Color(0xFFCE93D8)
                        )
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = onJumpToCurrent,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Text(
                        text = "🎯 Jump to Current Level ($highestUnlockedLevel)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF0A2E14)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(LevelCatalog.CHAPTERS, key = { it.chapterNumber }) { chap ->
                        val isSelected = chap.chapterNumber == currentChapterNum
                        val isUnlocked = chap.startLevel <= highestUnlockedLevel
                        val starsInChap = (chap.startLevel..chap.endLevel).sumOf { progressMap[it]?.stars ?: 0 }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = when {
                                isSelected -> Color(0xFF6A1B9A)
                                isUnlocked -> Color(0xFF391C66)
                                else -> Color(0xFF1F0F3B)
                            },
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    SoundManager.playButtonClick()
                                    onSelectChapter(chap)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Text(chap.emoji, fontSize = 22.sp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "World ${chap.chapterNumber}: ${chap.name}",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Levels ${chap.startLevel}–${chap.endLevel} • ⭐ $starsInChap/150",
                                            fontSize = 11.sp,
                                            color = Color(0xFFE1BEE7)
                                        )
                                    }
                                }
                                Text(
                                    text = if (isUnlocked) "▶" else "🔒",
                                    fontSize = 14.sp,
                                    color = if (isUnlocked) Color(0xFFFFD54F) else Color(0xFF90A4AE)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LevelPreviewDialog(
    levelId: Int,
    profile: UserProfile,
    progress: LevelProgress?,
    activity: Activity?,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onRefillLives: () -> Unit,
    onAddSingleLifeFree: () -> Unit,
    onSkipLevel: () -> Unit,
    onOpenDiamonds: () -> Unit
) {
    val engagementSnapshot by PlayerEngagementManager.state.collectAsState()
    val previewDifficulty = remember(
        levelId,
        engagementSnapshot.winStreak,
        engagementSnapshot.hardModeEnabled,
        engagementSnapshot.masteryRating,
        engagementSnapshot.dominantClearsCount
    ) {
        PlayerEngagementManager.previewDifficultyForLevel(levelId)
    }
    val level = remember(levelId, previewDifficulty) {
        AdaptiveDifficultyDirector.applyDifficultyToLevelConfig(
            LevelCatalog.getLevel(levelId),
            previewDifficulty
        )
    }
    val liveSnap = remember(profile.lives, profile.maxLives, profile.lastLifeUpdate, profile.hasInfiniteLives) {
        LifeRegenCalculator.compute(
            currentLives = profile.lives,
            maxLives = profile.maxLives,
            lastLifeUpdateMs = profile.lastLifeUpdate,
            hasInfiniteLives = profile.hasInfiniteLives
        )
    }
    val playerLives = liveSnap.effectiveLives
    val hasInfiniteLives = liveSnap.hasInfiniteLives

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp).padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFEBEE),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    Text(
                        text = LevelCatalog.getDifficultyLabel(levelId),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFC2185B),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                if (previewDifficulty.badgeText.isNotBlank()) {
                    DynamicDifficultyBanner(
                        profile = previewDifficulty,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                Text(
                    text = "LEVEL $levelId",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFD81B60)
                )
                Text(
                    text = level.worldName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.Gray
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Clear Simplified Target Display (Candy Icon + Plain Color Name)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF3E5F5),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("LEVEL GOAL", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF8E24AA))
                        Spacer(modifier = Modifier.height(8.dp))
                        when (val obj = level.objective) {
                            is LevelObjective.TargetScore -> {
                                Text("🏆 Score ${obj.score} Points", fontSize = 17.sp, fontWeight = FontWeight.Black, color = Color(0xFF4A148C))
                            }
                            is LevelObjective.ClearAllJelly -> {
                                Text("🍮 Clear ${obj.total} Jelly Tiles", fontSize = 17.sp, fontWeight = FontWeight.Black, color = Color(0xFFC2185B))
                            }
                            is LevelObjective.CollectCandy -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    CandyView(
                                        candy = Candy(id = -1, type = obj.candyType),
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Collect ${obj.count} ${simplifiedCandyColorName(obj.candyType)}",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF3E1C61)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Moves: ${level.maxMoves}", fontSize = 14.sp, color = Color.Gray)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Best Stars", fontSize = 12.sp, color = Color.Gray)
                        Row {
                            repeat(3) { starIdx ->
                                val earned = starIdx < (progress?.stars ?: 0)
                                Text(if (earned) "⭐" else "☆", fontSize = 18.sp)
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("High Score", fontSize = 12.sp, color = Color.Gray)
                        Text(
                            text = "${progress?.highScore ?: 0}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF333333)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                if (playerLives > 0 || hasInfiniteLives) {
                    Button(
                        onClick = onPlay,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8E24AA))
                    ) {
                        Text(
                            text = if (hasInfiniteLives) "PLAY! ▶ (♾️ VIP)" else "PLAY! ▶ (Win = Keep ❤️)",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "💔 0/5 Hearts • Next ❤️ in ${LifeRegenCalculator.formatMmSs(liveSnap.msUntilNextLife)}",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFC2185B)
                        )
                        val previewContext = LocalContext.current
                        val previewAdMsg = previewContext.getString(R.string.bonbon_ad_unavailable)
                        Button(
                            onClick = {
                                val act = activity ?: com.example.auth.GoogleAuthManager.findActivity(previewContext)
                                if (act != null) {
                                    AdManager.showRewarded(
                                        activity = act,
                                        onRewardEarned = {
                                            SoundManager.playLevelWin()
                                            onAddSingleLifeFree()
                                        },
                                        onUnavailable = {
                                            android.widget.Toast.makeText(previewContext, previewAdMsg, android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                } else {
                                    android.widget.Toast.makeText(previewContext, previewAdMsg, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF673AB7))
                        ) {
                            Text("📺 Watch Ad: +1 Free Heart ❤️", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD54F))
                        }

                        Button(
                            onClick = onRefillLives,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9100))
                        ) {
                            Text("🪙 Refill All 5 ❤️ (100 🟡)", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }

                if (levelId == profile.highestUnlockedLevel && levelId < 100) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            if (profile.diamonds >= 30) {
                                onSkipLevel()
                            } else {
                                onOpenDiamonds()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF00B0FF))
                    ) {
                        Text(
                            text = if (profile.diamonds >= 30) "💎 Skip Level with 30 Diamonds" else "💎 Skip Level (Get 30 💎)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
