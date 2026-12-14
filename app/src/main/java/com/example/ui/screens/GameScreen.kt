package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import android.app.Activity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import com.example.R
import com.example.ads.AdManager
import com.example.audio.SoundManager
import com.example.compliance.AgeAssuranceManager
import com.example.game.BlastEffect
import com.example.game.BoosterType
import com.example.game.Candy
import com.example.game.Cell
import com.example.game.GameState
import com.example.game.GameViewModel
import com.example.game.GridPosition
import com.example.game.LevelCatalog
import com.example.game.LevelConfig
import com.example.game.LevelObjective
import com.example.game.Particle
import com.example.game.PlayerEngagementManager
import com.example.ui.components.AnimatedParticlesOverlay
import com.example.ui.components.BlastEffectsOverlay
import com.example.ui.components.CandyView
import com.example.ui.components.CellBackgroundView
import com.example.ui.components.GameplayBoardTargetOverlay
import com.example.ui.components.GameplayBoardTrailOverlay
import com.example.ui.components.GameplayTrailBanner
import com.example.ui.components.TrailMilestoneBanner
import com.example.ui.components.VipAndShopDialog
import kotlin.math.abs
import kotlin.random.Random

@Composable
fun GameScreen(
    viewModel: GameViewModel,
    levelId: Int,
    onNavigateBack: () -> Unit
) {
    LaunchedEffect(levelId) {
        viewModel.startLevel(levelId)
    }

    val board by viewModel.board.collectAsState()
    val score by viewModel.score.collectAsState()
    val movesLeft by viewModel.movesLeft.collectAsState()
    val gameState by viewModel.gameState.collectAsState()
    val level by viewModel.currentLevel.collectAsState()
    val objectiveProgress by viewModel.objectiveProgress.collectAsState()
    val comboBadges by viewModel.comboBadges.collectAsState()
    val floatingScores by viewModel.floatingScores.collectAsState()
    val particles by viewModel.particles.collectAsState()
    val blastEffects by viewModel.blastEffects.collectAsState()
    val shakeIntensity by viewModel.shakeIntensity.collectAsState()
    val hintCandies by viewModel.hintCandies.collectAsState()
    val suggestedMove by viewModel.suggestedMove.collectAsState()
    val clearingPositions by viewModel.clearingPositions.collectAsState()
    val activeBooster by viewModel.activeBooster.collectAsState()
    val profile by viewModel.userProfile.collectAsState()
    val engagementState by viewModel.engagementState.collectAsState()
    val activeDifficultyProfile by viewModel.activeDifficultyProfile.collectAsState()
    val movesUsed by viewModel.movesUsedInCurrentAttempt.collectAsState()
    val lastLevelCoinsEarned by viewModel.lastLevelCoinsEarned.collectAsState()
    val lastEarnedBossHammer by viewModel.lastEarnedBossHammer.collectAsState()
    val levelTimeRemainingSec by viewModel.levelTimeRemainingSec.collectAsState()
    val levelTotalTimeSec by viewModel.levelTotalTimeSec.collectAsState()
    val gameOverReason by viewModel.gameOverReason.collectAsState()
    val lastSpeedBonus by viewModel.lastSpeedBonus.collectAsState()
    val ageState by AgeAssuranceManager.state.collectAsState()
    val smartState by viewModel.smartIntelligenceState.collectAsState()
    val isRewardedReady by AdManager.isRewardedReady.collectAsState()
    val isRewardedInterstitialReady by AdManager.isRewardedInterstitialReady.collectAsState()

    val activeTutorialStage = remember(
        level.id,
        engagementState.tutorialStage,
        engagementState.tutorialDismissed,
        engagementState.trailPart1LevelId,
        engagementState.trailPart2LevelId
    ) {
        PlayerEngagementManager.getActiveTutorialStageForLevel(level.id)
    }
    val freeTrialBooster = remember(activeTutorialStage) {
        activeTutorialStage?.requiredBooster
    }
    val tutorialMove = if (activeTutorialStage?.isSwipeStep == true && gameState == GameState.Idle) suggestedMove else null
    val tutorialTargetCell: Pair<GridPosition, String>? = remember(activeTutorialStage, activeBooster, board, gameState) {
        if (gameState != GameState.Idle || activeTutorialStage == null || !activeTutorialStage.isTargetedPowerStep) {
            null
        } else if (activeBooster != activeTutorialStage.requiredBooster) {
            null
        } else {
            val pickedPos = pickSmartTrailTargetCell(board)
            val emoji = when (activeBooster) {
                BoosterType.Hammer -> "🔨"
                BoosterType.ColorBlast -> "🌈"
                BoosterType.MagicWand -> "🪄"
                else -> "👆"
            }
            pickedPos?.let { it to emoji }
        }
    }
    val isFinalMovesClutch = movesLeft in 1..3 && gameState != GameState.LevelComplete && gameState != GameState.GameOver

    LaunchedEffect(engagementState.trailMilestoneToast) {
        if (engagementState.trailMilestoneToast != null) {
            kotlinx.coroutines.delay(4200)
            viewModel.clearTrailMilestoneToast()
        }
    }

    var showWinDialogHandled by remember { mutableStateOf(false) }
    var showInGameShopDialog by remember { mutableStateOf(false) }
    var showQuitConfirmDialog by remember { mutableStateOf(false) }
    var showOutOfLivesDialog by remember { mutableStateOf(false) }
    var isLifecyclePaused by remember { mutableStateOf(false) }
    var inGameShopTab by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = remember(context) {
        var cur: android.content.Context? = context
        while (cur is android.content.ContextWrapper) {
            if (cur is Activity) return@remember cur
            cur = cur.baseContext
        }
        null
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> isLifecyclePaused = true
                Lifecycle.Event.ON_RESUME -> isLifecyclePaused = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setTimerPaused(true)
        }
    }

    LaunchedEffect(showInGameShopDialog, showQuitConfirmDialog, showOutOfLivesDialog, isLifecyclePaused) {
        val shouldPause = showInGameShopDialog || showQuitConfirmDialog || showOutOfLivesDialog || isLifecyclePaused
        viewModel.setTimerPaused(shouldPause)
    }

    val handleAttemptBack: () -> Unit = {
        when {
            gameState == GameState.LevelComplete -> onNavigateBack()
            gameState == GameState.GameOver -> {
                viewModel.finalizeLossAndDeductLife(context) { _, _ -> onNavigateBack() }
            }
            movesUsed > 0 -> {
                showQuitConfirmDialog = true
            }
            else -> onNavigateBack()
        }
    }

    BackHandler {
        handleAttemptBack()
    }

    LaunchedEffect(gameState, movesLeft) {
        if (gameState == GameState.LevelComplete && !showWinDialogHandled) {
            viewModel.onLevelCompleted()
            showWinDialogHandled = true
        }
        if (gameState == GameState.Idle) {
            showWinDialogHandled = false
            if (movesLeft <= 0) {
                kotlinx.coroutines.delay(180)
                viewModel.checkGameOutcome()
            }
        }
        if (movesLeft <= 0 && gameState != GameState.LevelComplete && gameState != GameState.GameOver) {
            kotlinx.coroutines.delay(220)
            if (gameState != GameState.LevelComplete && gameState != GameState.GameOver) {
                viewModel.checkGameOutcome()
            }
        }
    }

    val shakeX = remember(shakeIntensity) {
        if (shakeIntensity > 0f) (Random.nextFloat() * 2 - 1) * shakeIntensity else 0f
    }
    val shakeY = remember(shakeIntensity) {
        if (shakeIntensity > 0f) (Random.nextFloat() * 2 - 1) * shakeIntensity else 0f
    }

    // Unified Bonbon Bloom Candy Kingdom gameplay backdrop (consistent vibrant candy theme across all levels)
    val unifiedBonbonBgColors = remember {
        listOf(
            Color(0xFF42B5FF),
            Color(0xFF7D5CE6),
            Color(0xFFD849A8),
            Color(0xFF5A1D6E)
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = unifiedBonbonBgColors))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .offset(x = shakeX.dp, y = shakeY.dp)
    ) {
        BonbonUnifiedGameplayBackdrop(
            modifier = Modifier.fillMaxSize()
        )

        val isTwoPaneWide = maxWidth >= 700.dp && maxWidth > maxHeight
        val isCompactHeight = maxHeight < 520.dp

        if (isTwoPaneWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Control Pane: Header, Objectives, Active Booster, Boosters
                Column(
                    modifier = Modifier
                        .widthIn(min = 280.dp, max = 380.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    GameTopHeader(
                        levelId = level.id,
                        worldName = level.worldName,
                        score = score,
                        profile = profile,
                        soundEnabled = profile.soundEnabled,
                        musicEnabled = profile.musicEnabled,
                        onBack = handleAttemptBack,
                        onToggleSound = { viewModel.toggleSound() },
                        onToggleMusic = { viewModel.toggleMusic() },
                        onReplayTrail = { viewModel.replayGameplayTrailOnCurrentLevel() },
                        onOpenShop = { tab ->
                            inGameShopTab = tab
                            showInGameShopDialog = true
                        }
                    )

                    GameObjectiveShelf(
                        movesLeft = movesLeft,
                        score = score,
                        objective = level.objective,
                        objectiveProgress = objectiveProgress,
                        star1 = level.star1Score,
                        star2 = level.star2Score,
                        star3 = level.star3Score,
                        timeRemainingSec = levelTimeRemainingSec,
                        totalTimeSec = levelTotalTimeSec
                    )

                    if (activeTutorialStage != null) {
                        GameplayTrailBanner(
                            stage = activeTutorialStage,
                            activeBooster = activeBooster,
                            onSkip = { viewModel.skipGameplayTrail() }
                        )
                    } else if (engagementState.trailMilestoneToast != null) {
                        TrailMilestoneBanner(
                            message = engagementState.trailMilestoneToast!!,
                            onDismiss = { viewModel.clearTrailMilestoneToast() }
                        )
                    } else if (activeDifficultyProfile.badgeText.isNotBlank()) {
                        com.example.ui.components.DynamicDifficultyBanner(
                            profile = activeDifficultyProfile
                        )
                    } else if (engagementState.activeMercyBoostLevelId == level.id) {
                        EngagementBoostPill(
                            text = "🍀 Lucky Comeback Boost: +2 Moves & Striped Candy!",
                            containerColor = Color(0xFF00695C),
                            testTag = "mercy_boost_pill"
                        )
                    } else if (engagementState.isStreakBonusActive) {
                        EngagementBoostPill(
                            text = "🔥 ${engagementState.winStreak}-Win Streak Bonus: Starter Striped Candy!",
                            containerColor = Color(0xFFE65100),
                            testTag = "win_streak_pill"
                        )
                    }

                    if (isFinalMovesClutch) {
                        FinalMovesTensionBanner(movesLeft = movesLeft)
                    }

                    com.example.ui.components.SmartBoosterSuggestionBanner(
                        suggestion = if (activeBooster == BoosterType.None) smartState.activeBoosterSuggestion else null,
                        onSelectSuggestedBooster = { suggested ->
                            viewModel.dismissSmartBoosterHint()
                            viewModel.selectBooster(suggested)
                        },
                        onDismiss = { viewModel.dismissSmartBoosterHint() }
                    )

                    if (activeBooster != BoosterType.None) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFFFD54F),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = when (activeBooster) {
                                    BoosterType.Hammer -> "🔨 Tap or press Space on any candy!"
                                    BoosterType.ColorBlast -> "🌈 Tap any candy to blast its color!"
                                    BoosterType.MagicSwap -> "🪄 Tap two candies to swap freely!"
                                    BoosterType.MagicWand -> "🪄 Tap a candy to transform!"
                                    else -> ""
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF5D4037),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }

                    BoosterBottomBar(
                        profile = profile,
                        activeBooster = activeBooster,
                        highlightedTrailBooster = freeTrialBooster,
                        onSelectBooster = { booster -> viewModel.selectBooster(booster) },
                        onOpenShop = { tab ->
                            inGameShopTab = tab
                            showInGameShopDialog = true
                        }
                    )
                }

                // Right Arena Pane: Centered Proportional Match-3 Board
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    if (board.isNotEmpty()) {
                        GameBoardContainer(
                            board = board,
                            hintCandies = hintCandies,
                            tutorialMove = tutorialMove,
                            tutorialTargetCell = tutorialTargetCell,
                            isFinalMovesClutch = isFinalMovesClutch,
                            clearingPositions = clearingPositions,
                            activeBooster = activeBooster,
                            particles = particles,
                            blastEffects = blastEffects,
                            floatingScores = floatingScores,
                            comboBadges = comboBadges,
                            onSwap = { p1, p2 -> viewModel.swap(p1, p2) },
                            onCellClick = { p -> viewModel.onCellClicked(p) },
                            onClearBooster = { viewModel.selectBooster(BoosterType.None) }
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp)
                    .align(Alignment.Center)
                    .padding(horizontal = 12.dp, vertical = if (isCompactHeight) 2.dp else 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header Bar
                GameTopHeader(
                    levelId = level.id,
                    worldName = level.worldName,
                    score = score,
                    profile = profile,
                    soundEnabled = profile.soundEnabled,
                    musicEnabled = profile.musicEnabled,
                    onBack = handleAttemptBack,
                    onToggleSound = { viewModel.toggleSound() },
                    onToggleMusic = { viewModel.toggleMusic() },
                    onReplayTrail = { viewModel.replayGameplayTrailOnCurrentLevel() },
                    onOpenShop = { tab ->
                        inGameShopTab = tab
                        showInGameShopDialog = true
                    }
                )

                // Objectives, Moves & Countdown Timer Status Shelf
                GameObjectiveShelf(
                    movesLeft = movesLeft,
                    score = score,
                    objective = level.objective,
                    objectiveProgress = objectiveProgress,
                    star1 = level.star1Score,
                    star2 = level.star2Score,
                    star3 = level.star3Score,
                    timeRemainingSec = levelTimeRemainingSec,
                    totalTimeSec = levelTotalTimeSec
                )

                if (activeTutorialStage != null) {
                    GameplayTrailBanner(
                        stage = activeTutorialStage,
                        activeBooster = activeBooster,
                        onSkip = { viewModel.skipGameplayTrail() },
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                } else if (engagementState.trailMilestoneToast != null) {
                    TrailMilestoneBanner(
                        message = engagementState.trailMilestoneToast!!,
                        onDismiss = { viewModel.clearTrailMilestoneToast() },
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                } else if (activeDifficultyProfile.badgeText.isNotBlank()) {
                    com.example.ui.components.DynamicDifficultyBanner(
                        profile = activeDifficultyProfile,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                } else if (engagementState.activeMercyBoostLevelId == level.id) {
                    EngagementBoostPill(
                        text = "🍀 Lucky Comeback Boost: +2 Moves & Striped Candy!",
                        containerColor = Color(0xFF00695C),
                        testTag = "mercy_boost_pill"
                    )
                } else if (engagementState.isStreakBonusActive) {
                    EngagementBoostPill(
                        text = "🔥 ${engagementState.winStreak}-Win Streak Bonus: Starter Striped Candy!",
                        containerColor = Color(0xFFE65100),
                        testTag = "win_streak_pill"
                    )
                }

                if (isFinalMovesClutch) {
                    FinalMovesTensionBanner(movesLeft = movesLeft)
                }

                com.example.ui.components.SmartBoosterSuggestionBanner(
                    suggestion = if (activeBooster == BoosterType.None) smartState.activeBoosterSuggestion else null,
                    onSelectSuggestedBooster = { suggested ->
                        viewModel.dismissSmartBoosterHint()
                        viewModel.selectBooster(suggested)
                    },
                    onDismiss = { viewModel.dismissSmartBoosterHint() },
                    modifier = Modifier.padding(vertical = 2.dp)
                )

                // Active Booster Banner Indicator
                if (activeBooster != BoosterType.None) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFFD54F),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = when (activeBooster) {
                                BoosterType.Hammer -> "🔨 Tap any candy to smash it!"
                                BoosterType.ColorBlast -> "🌈 Tap any candy to blast all of that color!"
                                BoosterType.MagicSwap -> "🪄 Tap two candies to swap freely!"
                                BoosterType.MagicWand -> "🪄 Tap any candy to transform!"
                                else -> ""
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF5D4037),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }

                // Match-3 Game Board with Layered Rendering & Adaptive Weight
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = true)
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (board.isNotEmpty()) {
                        GameBoardContainer(
                            board = board,
                            hintCandies = hintCandies,
                            tutorialMove = tutorialMove,
                            tutorialTargetCell = tutorialTargetCell,
                            isFinalMovesClutch = isFinalMovesClutch,
                            clearingPositions = clearingPositions,
                            activeBooster = activeBooster,
                            particles = particles,
                            blastEffects = blastEffects,
                            floatingScores = floatingScores,
                            comboBadges = comboBadges,
                            onSwap = { p1, p2 -> viewModel.swap(p1, p2) },
                            onCellClick = { p -> viewModel.onCellClicked(p) },
                            onClearBooster = { viewModel.selectBooster(BoosterType.None) }
                        )
                    }
                }

                // Booster Tool Shelf
                BoosterBottomBar(
                    profile = profile,
                    activeBooster = activeBooster,
                    highlightedTrailBooster = freeTrialBooster,
                    onSelectBooster = { booster -> viewModel.selectBooster(booster) },
                    onOpenShop = { tab ->
                        inGameShopTab = tab
                        showInGameShopDialog = true
                    }
                )
            }
        }

        // Level Complete Dialog
        if (gameState == GameState.LevelComplete) {
            LevelWinDialog(
                levelId = level.id,
                score = score,
                star1 = level.star1Score,
                star2 = level.star2Score,
                star3 = level.star3Score,
                winStreak = engagementState.winStreak,
                hasPendingStreakChest = engagementState.hasPendingStreakChest,
                awardedCoinsOverride = lastLevelCoinsEarned.takeIf { it > 0 },
                difficultyProfile = activeDifficultyProfile,
                skillRank = engagementState.skillRank,
                earnedBossHammer = lastEarnedBossHammer,
                speedBonus = lastSpeedBonus,
                activity = activity,
                onClaimStreakChest = { viewModel.claimWinStreakChest() },
                onNextLevel = {
                    val proceed = {
                        if (level.id < 1000) {
                            viewModel.startLevel(level.id + 1)
                        } else {
                            onNavigateBack()
                        }
                    }
                    val adDecision = com.example.intelligence.SmartGameIntelligenceEngine.evaluateInterstitial(
                        levelId = level.id,
                        outcome = com.example.intelligence.LevelOutcome.WIN,
                        isBoardAnimating = false,
                        isCollectingReward = engagementState.hasPendingStreakChest,
                        hasRemoveAdsOrVip = profile.hasRemovedAds || profile.isVipActive,
                        profile = profile
                    )
                    activity?.let { act ->
                        AdManager.registerLevelCompleted(act, level.id)
                        if (adDecision.allowed) {
                            com.example.intelligence.SmartGameIntelligenceEngine.recordInterstitialShown()
                            AdManager.showInterstitial(act, currentLevelId = level.id) { proceed() }
                        } else {
                            proceed()
                        }
                    } ?: proceed()
                },
                onDoubleCoins = { extraCoins ->
                    viewModel.doubleLevelCoinReward(extraCoins)
                },
                onReplay = {
                    val adDecision = com.example.intelligence.SmartGameIntelligenceEngine.evaluateInterstitial(
                        levelId = level.id,
                        outcome = com.example.intelligence.LevelOutcome.WIN,
                        isBoardAnimating = false,
                        isCollectingReward = engagementState.hasPendingStreakChest,
                        hasRemoveAdsOrVip = profile.hasRemovedAds || profile.isVipActive,
                        profile = profile
                    )
                    activity?.let { act ->
                        if (adDecision.allowed) {
                            com.example.intelligence.SmartGameIntelligenceEngine.recordInterstitialShown()
                            AdManager.showInterstitial(act, currentLevelId = level.id) { viewModel.retryLevel() }
                        } else {
                            viewModel.retryLevel()
                        }
                    } ?: viewModel.retryLevel()
                },
                onBackToMap = onNavigateBack
            )
        }

        // Out of Moves OR Out of Time Dialog
        val isOutOfMoves = gameState == GameState.GameOver || (movesLeft <= 0 && gameState != GameState.LevelComplete && gameState != GameState.Matching && gameState != GameState.Falling && gameState != GameState.Swapping)
        if (isOutOfMoves && !showOutOfLivesDialog) {
            val reviveDecision = remember(
                level.id,
                score,
                objectiveProgress,
                isRewardedReady,
                isRewardedInterstitialReady,
                smartState.debugSnapshot.reviveCooldownLevels,
                smartState.debugSnapshot.churnRisk
            ) {
                viewModel.evaluateReviveOffer(
                    isRewardedAdAvailable = isRewardedReady || isRewardedInterstitialReady
                )
            }
            LevelGameOverDialog(
                levelId = level.id,
                level = level,
                score = score,
                objectiveProgress = objectiveProgress,
                profile = profile,
                gameOverReason = gameOverReason,
                isSafeMinorMode = ageState.blockRealMoneyPurchases,
                reviveDecision = reviveDecision,
                activity = activity,
                onReviveOffered = { viewModel.onReviveOffered() },
                onReviveDeclined = { viewModel.onReviveDeclined() },
                onBuyExtraMovesWithCoins = { viewModel.buyExtraMovesWithCoins(100) },
                onBuyMovesWithDiamonds = { viewModel.buyMovesWithDiamonds(5, 5) },
                onWatchAdForExtraTime = { viewModel.grantExtraTimeFromAd() },
                onBuyExtraTimeWithCoins = { viewModel.buyExtraTimeWithCoins(100) },
                onBuyExtraTimeWithDiamonds = { viewModel.buyExtraTimeWithDiamonds(5) },
                onSkipLevelWithDiamonds = { viewModel.skipLevelWithDiamonds(30) },
                onWatchAdForClutchSave = { offerStriped ->
                    viewModel.grantClutchSaveFromAd(moves = 5, withStripedBonus = offerStriped)
                },
                onOpenShop = { tab ->
                    inGameShopTab = tab
                    showInGameShopDialog = true
                },
                onRetry = {
                    // Deduct 1 life ONLY on actual loss (not on start or win), then retry if hearts remain.
                    // SmartAdController policy: NEVER show an interstitial advertisement after a failed level.
                    viewModel.finalizeLossAndDeductLife(context) { remainingLives, hasInfinite ->
                        if (remainingLives > 0 || hasInfinite) {
                            viewModel.retryLevel()
                        } else {
                            showOutOfLivesDialog = true
                        }
                    }
                },
                onBackToMap = {
                    viewModel.finalizeLossAndDeductLife(context) { _, _ ->
                        onNavigateBack()
                    }
                }
            )
        }

        // Mid-Game Quit Confirmation Dialog (protects against accidental -1 ❤️ forfeit)
        if (showQuitConfirmDialog) {
            com.example.ui.components.QuitLevelConfirmDialog(
                hasInfiniteLives = profile.hasInfiniteLives,
                currentLives = profile.lives,
                onKeepPlaying = { showQuitConfirmDialog = false },
                onConfirmQuit = {
                    showQuitConfirmDialog = false
                    viewModel.forfeitMidGameAndDeductLife(context) {
                        onNavigateBack()
                    }
                }
            )
        }

        // Out-of-Lives Popup (when retrying after losing last heart)
        if (showOutOfLivesDialog) {
            com.example.ui.components.OutOfLivesDialog(
                profile = profile,
                activity = activity,
                isSafeMinorMode = ageState.blockRealMoneyPurchases,
                onDismiss = {
                    showOutOfLivesDialog = false
                    if (profile.lives <= 0 && !profile.hasInfiniteLives) {
                        onNavigateBack()
                    }
                },
                onWatchAdForOneLife = {
                    viewModel.addSingleLifeFree(context) { updated ->
                        if (updated.lives > 0) {
                            showOutOfLivesDialog = false
                            viewModel.retryLevel()
                        }
                    }
                },
                onRefillAllWithCoins = {
                    viewModel.refillLivesWithCoins(context, 100) { ok ->
                        if (ok) {
                            showOutOfLivesDialog = false
                            viewModel.retryLevel()
                        }
                    }
                },
                onOpenVipShop = {
                    inGameShopTab = 0
                    showInGameShopDialog = true
                },
                onSyncLifeRegeneration = { viewModel.syncLifeRegeneration(context) }
            )
        }

        // In-Game VIP & Diamond Store Dialog
        if (showInGameShopDialog) {
            VipAndShopDialog(
                profile = profile,
                activity = activity,
                initialTab = inGameShopTab,
                onDismiss = { showInGameShopDialog = false },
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

    }
}

@Composable
fun GameTopHeader(
    levelId: Int,
    worldName: String,
    score: Int,
    profile: com.example.data.UserProfile,
    soundEnabled: Boolean,
    musicEnabled: Boolean,
    onBack: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleMusic: () -> Unit,
    onReplayTrail: (() -> Unit)? = null,
    onOpenShop: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.25f),
            modifier = Modifier.size(48.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp)
            ) {
                Text("◀", fontSize = 15.sp, color = Color.White)
            }
        }

        // Level Title & Currency Status
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "LEVEL $levelId",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }

            // Score Tracker
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFFFD54F).copy(alpha = 0.9f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🎯", fontSize = 11.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "$score",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF6A1B9A)
                    )
                }
            }

            // Lives
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.88f),
                modifier = Modifier.clickable { onOpenShop(0) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("❤️", fontSize = 11.sp)
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = if (profile.hasInfiniteLives) "♾️" else "${profile.lives}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFD81B60)
                    )
                }
            }

            // Coins
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.88f),
                modifier = Modifier.clickable { onOpenShop(3) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🟡", fontSize = 11.sp)
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "${profile.coins}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF57F17)
                    )
                }
            }

            // Diamonds
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF004D40),
                modifier = Modifier.clickable { onOpenShop(1) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("💎", fontSize = 11.sp)
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "${profile.diamonds}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF18FFFF)
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (onReplayTrail != null) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFFFD54F).copy(alpha = 0.92f),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("game_replay_trail_button")
                ) {
                    IconButton(
                        onClick = onReplayTrail,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Text("🎓", fontSize = 15.sp)
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = if (soundEnabled) Color(0xFF00E676) else Color.White.copy(alpha = 0.25f),
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(
                    onClick = onToggleSound,
                    modifier = Modifier.size(48.dp)
                ) {
                    Text(if (soundEnabled) "🔊" else "🔇", fontSize = 15.sp)
                }
            }

            Surface(
                shape = CircleShape,
                color = if (musicEnabled) Color(0xFFFF4081) else Color.White.copy(alpha = 0.25f),
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(
                    onClick = onToggleMusic,
                    modifier = Modifier.size(48.dp)
                ) {
                    Text(if (musicEnabled) "🎵" else "🔕", fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
fun GameObjectiveShelf(
    movesLeft: Int,
    score: Int,
    objective: LevelObjective,
    objectiveProgress: Int,
    star1: Int,
    star2: Int,
    star3: Int,
    timeRemainingSec: Int = 120,
    totalTimeSec: Int = 120
) {
    val timerUrgency = com.example.game.LevelTimerPolicy.evaluateUrgency(timeRemainingSec)
    val reducedMotion = com.example.util.DeviceCapability.isReducedMotionEnabled
    val timerPulseScale = if (timerUrgency == com.example.game.TimerUrgency.Critical && !reducedMotion) {
        val pulse = rememberInfiniteTransition(label = "level_timer_pulse")
        val s by pulse.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.09f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "timer_scale"
        )
        s
    } else 1f

    val timerBrush = when (timerUrgency) {
        com.example.game.TimerUrgency.Critical -> Brush.radialGradient(listOf(Color(0xFFFF1744), Color(0xFFB71C1C)))
        com.example.game.TimerUrgency.Warning -> Brush.radialGradient(listOf(Color(0xFFFFCA28), Color(0xFFE65100)))
        com.example.game.TimerUrgency.Normal -> Brush.radialGradient(listOf(Color(0xFF00E676), Color(0xFF00796B)))
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Prominent Moves Left Badge
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(
                        if (movesLeft <= 5) Brush.radialGradient(listOf(Color(0xFFFF5252), Color(0xFFC62828)))
                        else Brush.radialGradient(listOf(Color(0xFFFFEA00), Color(0xFFFF8F00)))
                    )
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$movesLeft",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                    Text(
                        text = "MOVES",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }

            // Simplified Target Objective Chip (Candy Icon + Plain Color Name + Remaining Count + Green Checkmark)
            val targetSummary = remember(objective, objectiveProgress, score) {
                describeSimplifiedTarget(objective, objectiveProgress, score)
            }
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SimpleLevelTargetChip(
                    objective = objective,
                    summary = targetSummary
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Score progress bar with Stars milestones
                val progressFraction = (score.toFloat() / star3.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                Box(modifier = Modifier.fillMaxWidth().height(16.dp), contentAlignment = Alignment.CenterStart) {
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFFFFD700),
                        trackColor = Color.White.copy(alpha = 0.25f),
                    )
                    // Star markers
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(if (score >= star1) "⭐" else "☆", fontSize = 12.sp)
                        Text(if (score >= star2) "⭐" else "☆", fontSize = 12.sp)
                        Text(if (score >= star3) "⭐" else "☆", fontSize = 12.sp)
                    }
                }
            }

            // Live Per-Level Countdown Timer Badge (⏱️ MM:SS)
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .scale(timerPulseScale)
                    .clip(CircleShape)
                    .background(timerBrush)
                    .border(
                        width = if (timerUrgency == com.example.game.TimerUrgency.Critical) 2.5.dp else 2.dp,
                        color = if (timerUrgency == com.example.game.TimerUrgency.Critical) Color(0xFFFFEA00) else Color.White,
                        shape = CircleShape
                    )
                    .testTag("level_timer_badge"),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = com.example.game.LevelTimerPolicy.formatSecondsMmSs(timeRemainingSec),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1
                    )
                    Text(
                        text = "⏱️ TIME",
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

internal data class SimplifiedTargetSummary(
    val colorLabel: String,
    val remaining: Int,
    val targetTotal: Int,
    val completed: Boolean,
    val accentColor: Color,
    val progressFraction: Float
)

internal fun simplifiedCandyColorName(candyType: com.example.game.CandyType): String = when (candyType) {
    com.example.game.CandyType.Strawberry -> "Red"
    com.example.game.CandyType.Mint -> "Green"
    com.example.game.CandyType.Lemon -> "Yellow"
    com.example.game.CandyType.Blueberry -> "Blue"
    com.example.game.CandyType.Grape -> "Purple"
    com.example.game.CandyType.Orange -> "Orange"
    com.example.game.CandyType.RainbowBomb -> "Rainbow"
    com.example.game.CandyType.Empty -> "Candy"
}

internal fun simplifiedCandyAccentColor(candyType: com.example.game.CandyType): Color = when (candyType) {
    com.example.game.CandyType.Strawberry -> Color(0xFFFF5252)
    com.example.game.CandyType.Mint -> Color(0xFF00E676)
    com.example.game.CandyType.Lemon -> Color(0xFFFFD600)
    com.example.game.CandyType.Blueberry -> Color(0xFF40C4FF)
    com.example.game.CandyType.Grape -> Color(0xFFE040FB)
    com.example.game.CandyType.Orange -> Color(0xFFFF9100)
    com.example.game.CandyType.RainbowBomb -> Color(0xFFFF80AB)
    com.example.game.CandyType.Empty -> Color(0xFFFFD54F)
}

internal fun describeSimplifiedTarget(
    objective: LevelObjective,
    objectiveProgress: Int,
    score: Int
): SimplifiedTargetSummary = when (objective) {
    is LevelObjective.CollectCandy -> {
        val total = objective.count.coerceAtLeast(1)
        val remaining = (total - objectiveProgress).coerceAtLeast(0)
        SimplifiedTargetSummary(
            colorLabel = simplifiedCandyColorName(objective.candyType),
            remaining = remaining,
            targetTotal = total,
            completed = remaining == 0,
            accentColor = simplifiedCandyAccentColor(objective.candyType),
            progressFraction = (objectiveProgress.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        )
    }
    is LevelObjective.ClearAllJelly -> {
        val total = objective.total.coerceAtLeast(1)
        val remaining = (total - objectiveProgress).coerceAtLeast(0)
        SimplifiedTargetSummary(
            colorLabel = "Jelly",
            remaining = remaining,
            targetTotal = total,
            completed = remaining == 0,
            accentColor = Color(0xFFFF80AB),
            progressFraction = (objectiveProgress.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        )
    }
    is LevelObjective.TargetScore -> {
        val total = objective.score.coerceAtLeast(1)
        val remaining = (total - score).coerceAtLeast(0)
        SimplifiedTargetSummary(
            colorLabel = "Points",
            remaining = remaining,
            targetTotal = total,
            completed = remaining == 0,
            accentColor = Color(0xFFFFD54F),
            progressFraction = (score.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        )
    }
}

@Composable
private fun SimpleLevelTargetChip(
    objective: LevelObjective,
    summary: SimplifiedTargetSummary
) {
    val borderColor = if (summary.completed) Color(0xFF00E676) else summary.accentColor
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (summary.completed) Color(0xFF1B5E20).copy(alpha = 0.85f) else Color(0xFF28124D).copy(alpha = 0.78f),
        border = androidx.compose.foundation.BorderStroke(2.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("simple_level_target_chip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // Clear visual icon (actual 3D CandyView for color targets!)
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                when (objective) {
                    is LevelObjective.CollectCandy -> {
                        CandyView(
                            candy = Candy(id = -1, type = objective.candyType),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    is LevelObjective.ClearAllJelly -> {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    Brush.linearGradient(listOf(Color(0xFFFF80AB), Color(0xFFE91E63)))
                                )
                                .border(1.5.dp, Color.White, RoundedCornerShape(7.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🍮", fontSize = 14.sp)
                        }
                    }
                    is LevelObjective.TargetScore -> {
                        Text("🏆", fontSize = 20.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = summary.colorLabel.uppercase(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        color = if (summary.completed) Color(0xFFB9F6CA) else summary.accentColor
                    )
                    if (summary.completed) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF00E676),
                            modifier = Modifier.testTag("target_completed_checkmark")
                        ) {
                            Text(
                                text = " ✓ DONE ",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF0A2E14),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "${summary.remaining} left",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            modifier = Modifier.testTag("target_remaining_count")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                LinearProgressIndicator(
                    progress = { summary.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (summary.completed) Color(0xFF00E676) else summary.accentColor,
                    trackColor = Color.White.copy(alpha = 0.22f)
                )
            }
        }
    }
}

@Composable
private fun BonbonUnifiedGameplayBackdrop(modifier: Modifier = Modifier) {
    val reducedMotion = com.example.util.DeviceCapability.isReducedMotionEnabled
    val drift = if (reducedMotion) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "bonbon_game_backdrop")
        val v by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(14000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cloud_drift"
        )
        v
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Soft sunlit clouds & candy hills silhouette that never distracts from the puzzle board
        val cloudColor = Color.White.copy(alpha = 0.14f)
        drawCircle(cloudColor, radius = w * 0.22f, center = Offset(w * (0.14f + drift * 0.08f), h * 0.10f))
        drawCircle(cloudColor, radius = w * 0.18f, center = Offset(w * (0.28f + drift * 0.08f), h * 0.09f))
        drawCircle(cloudColor, radius = w * 0.24f, center = Offset(w * (0.86f - drift * 0.06f), h * 0.12f))
        drawCircle(Color(0xFF81C784).copy(alpha = 0.20f), radius = w * 0.55f, center = Offset(w * 0.15f, h * 0.98f))
        drawCircle(Color(0xFFA5D6A7).copy(alpha = 0.18f), radius = w * 0.58f, center = Offset(w * 0.85f, h * 1.00f))
        drawCircle(Color(0xFFFF80AB).copy(alpha = 0.12f), radius = w * 0.30f, center = Offset(w * 0.50f, h * 0.92f))
    }
}

@Composable
fun GameBoardContainer(
    board: List<List<Cell>>,
    hintCandies: List<GridPosition>,
    tutorialMove: Pair<GridPosition, GridPosition>? = null,
    tutorialTargetCell: Pair<GridPosition, String>? = null,
    isFinalMovesClutch: Boolean = false,
    clearingPositions: Set<GridPosition>,
    activeBooster: BoosterType,
    particles: List<Particle>,
    blastEffects: List<BlastEffect>,
    floatingScores: List<com.example.game.FloatingScore>,
    comboBadges: List<com.example.game.ComboBadge>,
    onSwap: (GridPosition, GridPosition) -> Unit,
    onCellClick: (GridPosition) -> Unit,
    onClearBooster: () -> Unit = {}
) {
    val rows = board.size
    val cols = if (rows > 0) board[0].size else 8
    val reducedMotion = com.example.util.DeviceCapability.isReducedMotionEnabled
    val clutchBorderAlpha = if (isFinalMovesClutch && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "clutch_board_glow")
        val a by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 680, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "clutch_alpha"
        )
        a
    } else if (isFinalMovesClutch) {
        0.85f
    } else {
        0f
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val paddingAllowance = 12.dp
        val usableWidth = (maxWidth - paddingAllowance).coerceAtLeast(80.dp)
        val usableHeight = (maxHeight - paddingAllowance).coerceAtLeast(80.dp)
        val cellSize = minOf(usableWidth / cols, usableHeight / rows)
        val boardWidth = cellSize * cols
        val boardHeight = cellSize * rows

        Box(
            modifier = Modifier
                .width(boardWidth + paddingAllowance)
                .height(boardHeight + paddingAllowance)
                .let { mod ->
                    if (isFinalMovesClutch) {
                        mod.border(
                            width = 3.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    Color(0xFFFF1744).copy(alpha = clutchBorderAlpha),
                                    Color(0xFFFFD54F).copy(alpha = clutchBorderAlpha)
                                )
                            ),
                            shape = RoundedCornerShape(18.dp)
                        )
                    } else {
                        mod
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            GameBoardView(
                board = board,
                cellSize = cellSize,
                hintCandies = hintCandies,
                clearingPositions = clearingPositions,
                activeBooster = activeBooster,
                onSwap = onSwap,
                onCellClick = onCellClick,
                onClearBooster = onClearBooster
            )

            Box(modifier = Modifier.size(width = boardWidth, height = boardHeight)) {
                BlastEffectsOverlay(blastEffects = blastEffects, rows = rows, cols = cols)
                AnimatedParticlesOverlay(particles = particles)
                if (tutorialMove != null) {
                    GameplayBoardTrailOverlay(
                        fromPos = tutorialMove.first,
                        toPos = tutorialMove.second,
                        cellSize = cellSize
                    )
                } else if (tutorialTargetCell != null) {
                    GameplayBoardTargetOverlay(
                        targetPos = tutorialTargetCell.first,
                        powerEmoji = tutorialTargetCell.second,
                        cellSize = cellSize
                    )
                }
                FloatingScoresOverlay(floatingScores = floatingScores, cellSize = cellSize)
                ComboBadgesOverlay(comboBadges = comboBadges)
            }
        }
    }
}

private fun pickSmartTrailTargetCell(board: List<List<Cell>>): GridPosition? {
    if (board.isEmpty() || board[0].isEmpty()) return null
    // Prefer an obstacle or jelly tile first so the player sees maximum power impact
    for (r in board.indices) {
        for (c in board[r].indices) {
            val cell = board[r][c]
            if ((cell.jellyCount > 0 || cell.obstacle != com.example.game.ObstacleType.None) && cell.candy != null) {
                return GridPosition(r, c)
            }
        }
    }
    // Otherwise target a central candy for dramatic 3x3 / color blast visibility
    val midR = board.size / 2
    val midC = board[0].size / 2
    if (board[midR][midC].candy != null) return GridPosition(midR, midC)
    for (r in board.indices) {
        for (c in board[r].indices) {
            if (board[r][c].candy != null) return GridPosition(r, c)
        }
    }
    return null
}

@Composable
fun GameBoardView(
    board: List<List<Cell>>,
    cellSize: Dp = 42.dp,
    hintCandies: List<GridPosition>,
    clearingPositions: Set<GridPosition>,
    activeBooster: BoosterType,
    onSwap: (GridPosition, GridPosition) -> Unit,
    onCellClick: (GridPosition) -> Unit,
    onClearBooster: () -> Unit = {}
) {
    val rows = board.size
    val cols = if (rows > 0) board[0].size else 8
    var selectedCell by remember { mutableStateOf<GridPosition?>(null) }
    var hoveredCell by remember { mutableStateOf<GridPosition?>(null) }
    var keyboardCursor by remember { mutableStateOf<GridPosition?>(null) }
    val boardFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (com.example.util.DeviceCapability.isDesktopEnvironment) {
            try { boardFocusRequester.requestFocus() } catch (_: Throwable) {}
        }
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0x22000000))
            .padding(6.dp)
            .size(width = cellSize * cols, height = cellSize * rows)
            .focusRequester(boardFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown || rows <= 0 || cols <= 0) {
                    return@onPreviewKeyEvent false
                }
                val cur = keyboardCursor ?: GridPosition(rows / 2, cols / 2)
                when (keyEvent.key) {
                    Key.DirectionUp, Key.W -> {
                        val next = GridPosition((cur.row - 1).coerceIn(0, rows - 1), cur.col)
                        val sel = selectedCell
                        if (sel != null && abs(sel.row - next.row) + abs(sel.col - next.col) == 1) {
                            selectedCell = null
                            onSwap(sel, next)
                        }
                        keyboardCursor = next
                        true
                    }
                    Key.DirectionDown, Key.S -> {
                        val next = GridPosition((cur.row + 1).coerceIn(0, rows - 1), cur.col)
                        val sel = selectedCell
                        if (sel != null && abs(sel.row - next.row) + abs(sel.col - next.col) == 1) {
                            selectedCell = null
                            onSwap(sel, next)
                        }
                        keyboardCursor = next
                        true
                    }
                    Key.DirectionLeft, Key.A -> {
                        val next = GridPosition(cur.row, (cur.col - 1).coerceIn(0, cols - 1))
                        val sel = selectedCell
                        if (sel != null && abs(sel.row - next.row) + abs(sel.col - next.col) == 1) {
                            selectedCell = null
                            onSwap(sel, next)
                        }
                        keyboardCursor = next
                        true
                    }
                    Key.DirectionRight, Key.D -> {
                        val next = GridPosition(cur.row, (cur.col + 1).coerceIn(0, cols - 1))
                        val sel = selectedCell
                        if (sel != null && abs(sel.row - next.row) + abs(sel.col - next.col) == 1) {
                            selectedCell = null
                            onSwap(sel, next)
                        }
                        keyboardCursor = next
                        true
                    }
                    Key.Enter, Key.Spacebar -> {
                        if (activeBooster != BoosterType.None) {
                            onCellClick(cur)
                        } else {
                            val sel = selectedCell
                            if (sel == null) {
                                selectedCell = cur
                                SoundManager.playButtonClick()
                            } else if (sel == cur) {
                                selectedCell = null
                            } else if (abs(sel.row - cur.row) + abs(sel.col - cur.col) == 1) {
                                selectedCell = null
                                onSwap(sel, cur)
                            } else {
                                selectedCell = cur
                                SoundManager.playButtonClick()
                            }
                        }
                        keyboardCursor = cur
                        true
                    }
                    Key.Escape -> {
                        selectedCell = null
                        if (activeBooster != BoosterType.None) {
                            onClearBooster()
                        }
                        true
                    }
                    else -> false
                }
            }
            .pointerInput(rows, cols) {
                val cellWidthPx = (size.width.toFloat() / cols).coerceAtLeast(1f)
                val cellHeightPx = (size.height.toFloat() / rows).coerceAtLeast(1f)
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pos = event.changes.firstOrNull()?.position
                        when (event.type) {
                            PointerEventType.Enter,
                            PointerEventType.Move -> {
                                if (pos != null) {
                                    val c = (pos.x / cellWidthPx).toInt().coerceIn(0, cols - 1)
                                    val r = (pos.y / cellHeightPx).toInt().coerceIn(0, rows - 1)
                                    hoveredCell = GridPosition(r, c)
                                }
                            }
                            PointerEventType.Exit -> hoveredCell = null
                            else -> Unit
                        }
                    }
                }
            }
            .pointerInput(rows, cols, activeBooster) {
                val cellWidthPx = (size.width.toFloat() / cols).coerceAtLeast(1f)
                val cellHeightPx = (size.height.toFloat() / rows).coerceAtLeast(1f)
                val minSwipeDistancePx = (cellWidthPx * 0.25f).coerceIn(16f, 40f)

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    val startY = down.position.y
                    val startCol = (startX / cellWidthPx).toInt().coerceIn(0, cols - 1)
                    val startRow = (startY / cellHeightPx).toInt().coerceIn(0, rows - 1)
                    keyboardCursor = GridPosition(startRow, startCol)
                    var hasSwapped = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break

                        if (change.pressed && !hasSwapped) {
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY

                            if (abs(dx) >= minSwipeDistancePx || abs(dy) >= minSwipeDistancePx) {
                                hasSwapped = true
                                change.consume()

                                if (activeBooster != BoosterType.None) {
                                    onCellClick(GridPosition(startRow, startCol))
                                } else {
                                    val target = if (abs(dx) >= abs(dy)) {
                                        if (dx > 0 && startCol < cols - 1) GridPosition(startRow, startCol + 1)
                                        else if (dx < 0 && startCol > 0) GridPosition(startRow, startCol - 1)
                                        else null
                                    } else {
                                        if (dy > 0 && startRow < rows - 1) GridPosition(startRow + 1, startCol)
                                        else if (dy < 0 && startRow > 0) GridPosition(startRow - 1, startCol)
                                        else null
                                    }

                                    if (target != null) {
                                        selectedCell = null
                                        onSwap(GridPosition(startRow, startCol), target)
                                    }
                                }
                            }
                        } else if (!change.pressed) {
                            if (!hasSwapped) {
                                change.consume()
                                val clickedPos = GridPosition(startRow, startCol)
                                if (activeBooster != BoosterType.None) {
                                    onCellClick(clickedPos)
                                } else {
                                    val currentSelected = selectedCell
                                    if (currentSelected == null) {
                                        selectedCell = clickedPos
                                        SoundManager.playButtonClick()
                                    } else if (currentSelected == clickedPos) {
                                        selectedCell = null
                                    } else {
                                        val isAdjacent = (abs(currentSelected.row - clickedPos.row) == 1 && currentSelected.col == clickedPos.col) ||
                                                         (abs(currentSelected.col - clickedPos.col) == 1 && currentSelected.row == clickedPos.row)
                                        if (isAdjacent) {
                                            selectedCell = null
                                            onSwap(currentSelected, clickedPos)
                                        } else {
                                            selectedCell = clickedPos
                                            SoundManager.playButtonClick()
                                        }
                                    }
                                }
                            }
                            break
                        }
                    }
                }
            },
        contentAlignment = Alignment.TopStart
    ) {
        // Layer 1: Background Cells (Jelly, Ice, Chocolate) + Hover/Cursor highlight
        Column {
            for (r in 0 until rows) {
                Row {
                    for (c in 0 until cols) {
                        val cell = board[r][c]
                        val pos = GridPosition(r, c)
                        val isCursorOrHover = (hoveredCell == pos || keyboardCursor == pos) && selectedCell != pos
                        Box(
                            modifier = Modifier
                                .size(cellSize)
                                .then(
                                    if (isCursorOrHover) {
                                        Modifier.border(
                                            width = 2.dp,
                                            color = Color.White.copy(alpha = 0.75f),
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            CellBackgroundView(
                                obstacle = cell.obstacle,
                                jellyCount = cell.jellyCount
                            )
                        }
                    }
                }
            }
        }

        // Layer 2: Candies Floating Overlay with smooth removal pop animation
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val cell = board[r][c]
                val candy = cell.candy
                if (candy != null) {
                    val pos = GridPosition(r, c)
                    val isHinted = hintCandies.contains(pos)
                    val isSelected = selectedCell == pos
                    val isClearing = clearingPositions.contains(pos)
                    key(candy.id) {
                        AnimatedCandyTile(
                            candy = candy,
                            row = r,
                            col = c,
                            cellSize = cellSize,
                            isHinted = isHinted,
                            isSelected = isSelected,
                            isClearing = isClearing
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AnimatedCandyTile(
    candy: Candy,
    row: Int,
    col: Int,
    cellSize: Dp,
    isHinted: Boolean,
    isSelected: Boolean,
    isClearing: Boolean
) {
    val animatedX by animateDpAsState(
        targetValue = cellSize * col,
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "x"
    )
    val animatedY by animateDpAsState(
        targetValue = cellSize * row,
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "y"
    )
    val tileScale by animateFloatAsState(
        targetValue = when {
            isClearing -> 0.0f
            isSelected -> 1.18f
            else -> 1f
        },
        animationSpec = if (isClearing) tween(200, easing = FastOutLinearInEasing) else tween(140),
        label = "tile_scale"
    )
    val tileAlpha by animateFloatAsState(
        targetValue = if (isClearing) 0.0f else 1f,
        animationSpec = if (isClearing) tween(180) else tween(100),
        label = "tile_alpha"
    )

    Box(
        modifier = Modifier
            .offset { IntOffset(animatedX.roundToPx(), animatedY.roundToPx()) }
            .size(cellSize)
            .scale(tileScale)
            .alpha(tileAlpha)
    ) {
        CandyView(candy = candy, isHinted = isHinted || isSelected)
        if (isClearing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.7f))
            )
        }
    }
}

@Composable
fun ParticlesOverlay(particles: List<Particle>) {
    AnimatedParticlesOverlay(particles = particles)
}

@Composable
fun FloatingScoresOverlay(
    floatingScores: List<com.example.game.FloatingScore>,
    cellSize: Dp = 42.dp
) {
    for (item in floatingScores) {
        key(item.id) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = cellSize * item.col, y = cellSize * item.row - 18.dp)
            ) {
                Text(
                    text = item.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = item.color
                )
            }
        }
    }
}

@Composable
fun ComboBadgesOverlay(comboBadges: List<com.example.game.ComboBadge>) {
    for (badge in comboBadges) {
        key(badge.id) {
            AnimatedVisibility(
                visible = true,
                enter = scaleIn() + fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(32.dp),
                        color = badge.color,
                        shadowElevation = 8.dp
                    ) {
                        Text(
                            text = "  ${badge.text}  ",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BoosterBottomBar(
    profile: com.example.data.UserProfile,
    activeBooster: BoosterType,
    highlightedTrailBooster: BoosterType? = null,
    onSelectBooster: (BoosterType) -> Unit,
    onOpenShop: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        BoosterItem(
            icon = "🔨",
            name = "Hammer",
            count = profile.hammerCount,
            isSelected = activeBooster == BoosterType.Hammer,
            isFreeTrialHighlight = highlightedTrailBooster == BoosterType.Hammer,
            testTag = "booster_button_hammer",
            onClick = {
                if (highlightedTrailBooster == BoosterType.Hammer || profile.hammerCount > 0) {
                    onSelectBooster(BoosterType.Hammer)
                } else {
                    onOpenShop(3)
                }
            }
        )
        BoosterItem(
            icon = "🔄",
            name = "Shuffle",
            count = profile.shuffleCount,
            isSelected = activeBooster == BoosterType.Shuffle,
            isFreeTrialHighlight = highlightedTrailBooster == BoosterType.Shuffle,
            testTag = "booster_button_shuffle",
            onClick = {
                if (highlightedTrailBooster == BoosterType.Shuffle || profile.shuffleCount > 0) {
                    onSelectBooster(BoosterType.Shuffle)
                } else {
                    onOpenShop(3)
                }
            }
        )
        BoosterItem(
            icon = "🌈",
            name = "Color",
            count = profile.colorBlastCount,
            isSelected = activeBooster == BoosterType.ColorBlast,
            isFreeTrialHighlight = highlightedTrailBooster == BoosterType.ColorBlast,
            testTag = "booster_button_color",
            onClick = {
                if (highlightedTrailBooster == BoosterType.ColorBlast || profile.colorBlastCount > 0) {
                    onSelectBooster(BoosterType.ColorBlast)
                } else {
                    onOpenShop(3)
                }
            }
        )
        // High-Value Diamond Booster: Magic Wand
        BoosterItem(
            icon = "🪄",
            name = "Wand",
            count = profile.magicWandCount,
            isSelected = activeBooster == BoosterType.MagicWand,
            isHighValue = true,
            isFreeTrialHighlight = highlightedTrailBooster == BoosterType.MagicWand,
            testTag = "booster_button_wand",
            onClick = {
                if (highlightedTrailBooster == BoosterType.MagicWand || profile.magicWandCount > 0) {
                    onSelectBooster(BoosterType.MagicWand)
                } else {
                    onOpenShop(2)
                }
            }
        )
        // High-Value Diamond Booster: Cosmic Blast
        BoosterItem(
            icon = "🌌",
            name = "Cosmic",
            count = profile.cosmicBlastCount,
            isSelected = activeBooster == BoosterType.CosmicBlast,
            isHighValue = true,
            isFreeTrialHighlight = highlightedTrailBooster == BoosterType.CosmicBlast,
            testTag = "booster_button_cosmic",
            onClick = {
                if (highlightedTrailBooster == BoosterType.CosmicBlast || profile.cosmicBlastCount > 0) {
                    onSelectBooster(BoosterType.CosmicBlast)
                } else {
                    onOpenShop(2)
                }
            }
        )
        BoosterItem(
            icon = "➕",
            name = "+5",
            count = profile.extraMovesCount,
            isSelected = false,
            isFreeTrialHighlight = highlightedTrailBooster == BoosterType.ExtraMoves,
            testTag = "booster_button_extra_moves",
            onClick = {
                if (highlightedTrailBooster == BoosterType.ExtraMoves || profile.extraMovesCount > 0) {
                    onSelectBooster(BoosterType.ExtraMoves)
                } else {
                    onOpenShop(3)
                }
            }
        )
    }
}

@Composable
fun BoosterItem(
    icon: String,
    name: String,
    count: Int,
    isSelected: Boolean,
    isHighValue: Boolean = false,
    isFreeTrialHighlight: Boolean = false,
    testTag: String = "",
    onClick: () -> Unit
) {
    val reducedMotion = com.example.util.DeviceCapability.isReducedMotionEnabled
    val trialPulseScale = if (isFreeTrialHighlight && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "booster_trial_$name")
        val s by transition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 620, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "booster_trial_scale"
        )
        s
    } else 1f

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it }
            .clickable(onClick = onClick)
    ) {
        if (isFreeTrialHighlight) {
            Text(
                text = "👇",
                fontSize = 13.sp,
                modifier = Modifier.offset(y = if (reducedMotion) 0.dp else ((trialPulseScale - 1f) * 18f).dp)
            )
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .scale(trialPulseScale)
                .clip(CircleShape)
                .background(
                    when {
                        isFreeTrialHighlight -> Color(0xFF00C853)
                        isSelected -> Color(0xFFFFD54F)
                        isHighValue -> Color(0xFF311B92).copy(alpha = 0.6f)
                        else -> Color.White.copy(alpha = 0.25f)
                    }
                )
                .border(
                    width = when {
                        isFreeTrialHighlight -> 3.dp
                        isSelected -> 2.5.dp
                        isHighValue -> 1.5.dp
                        else -> 1.dp
                    },
                    color = when {
                        isFreeTrialHighlight -> Color(0xFFFFEA00)
                        isSelected -> Color.White
                        isHighValue -> Color(0xFF00E5FF)
                        else -> Color.White.copy(alpha = 0.5f)
                    },
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(icon, fontSize = 18.sp)
        }
        if (isFreeTrialHighlight) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFFFFEA00)
            ) {
                Text(
                    text = "FREE",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF1B5E20),
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isHighValue && count == 0) {
                    Text("💎", fontSize = 8.sp)
                }
                Text(
                    text = "x$count",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isHighValue) Color(0xFF18FFFF) else Color.White
                )
            }
        }
    }
}

@Composable
fun EngagementBoostPill(
    text: String,
    containerColor: Color,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor.copy(alpha = 0.92f),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFD54F)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .testTag(testTag)
    ) {
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun FinalMovesTensionBanner(movesLeft: Int) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFD50000).copy(alpha = 0.92f),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFFFD54F)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .testTag("final_moves_tension_banner")
    ) {
        Text(
            text = if (movesLeft == 1) {
                "🔥 LAST MOVE! Watch the smart glowing hint or fire a booster!"
            } else {
                "⚡ FINAL $movesLeft MOVES! Smart Clutch Hint & specials ready!"
            },
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun LevelWinDialog(
    levelId: Int,
    score: Int,
    star1: Int,
    star2: Int,
    star3: Int,
    winStreak: Int = 0,
    hasPendingStreakChest: Boolean = false,
    awardedCoinsOverride: Int? = null,
    difficultyProfile: com.example.game.DynamicDifficultyProfile = com.example.game.DynamicDifficultyProfile(),
    skillRank: com.example.game.SkillRank = com.example.game.SkillRank.SweetNovice,
    earnedBossHammer: Boolean = false,
    speedBonus: com.example.game.SpeedBonusResult = com.example.game.SpeedBonusResult(),
    activity: Activity?,
    onClaimStreakChest: () -> Unit = {},
    onNextLevel: () -> Unit,
    onDoubleCoins: (Int) -> Unit,
    onReplay: () -> Unit,
    onBackToMap: () -> Unit
) {
    val stars = when {
        score >= star3 -> 3
        score >= star2 -> 2
        else -> 1
    }
    val bonusCoins = awardedCoinsOverride ?: (2 + stars)
    var hasClaimedDouble by remember { mutableStateOf(false) }
    var hasClaimedChestLocally by remember { mutableStateOf(false) }
    val bossIn = 50 - ((levelId - 1) % 50) - 1

    Dialog(onDismissRequest = {}) {
        Card(
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_candy_celebration),
                    contentDescription = "Victory Celebration",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(105.dp)
                        .padding(bottom = 6.dp),
                    contentScale = ContentScale.Fit
                )
                Text(
                    text = "SWEET VICTORY! 🏆",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFE91E63)
                )
                Text(
                    text = "Level $levelId Cleared • ❤️ Heart Saved!",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF2E7D32)
                )

                Spacer(modifier = Modifier.height(6.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(skillRank.accentHex).copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "${skillRank.emoji} Rank: ${skillRank.title}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF4A148C),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Stars Display
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(3) { index ->
                        val earned = index < stars
                        Text(
                            text = if (earned) "⭐" else "☆",
                            fontSize = if (index == 1) 48.sp else 36.sp,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Score: $score",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF333333)
                )
                val multTag = if (difficultyProfile.coinRewardMultiplier > 1.0f) {
                    " (${"%.2f".format(difficultyProfile.coinRewardMultiplier).trimEnd('0').trimEnd('.')}× ${difficultyProfile.tier.displayName}!)"
                } else ""
                Text(
                    text = if (hasClaimedDouble) {
                        "+${bonusCoins * 2} Candy Coins 🟡 (DOUBLED!)"
                    } else {
                        "+$bonusCoins Candy Coins 🟡$multTag"
                    },
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF57F17),
                    textAlign = TextAlign.Center
                )
                if (speedBonus.bonusCoins > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFE0F2F1)
                    ) {
                        Text(
                            text = "${speedBonus.label}: +${speedBonus.bonusCoins} 🟡 (${com.example.game.LevelTimerPolicy.formatSecondsMmSs(speedBonus.remainingSeconds)} left)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF00695C),
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("win_speed_bonus_badge")
                        )
                    }
                }
                if (earnedBossHammer) {
                    Text(
                        text = "👑 BOSS CHALLENGE BONUS: +1 🔨 Hammer!",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF8E24AA)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFF3E0),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "🐷 +2 🟡 tucked safely into Piggy Bank",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE65100)
                        )
                        Text(
                            text = if (levelId % 50 == 0) {
                                "👑 Chapter Boss Conquered! Next world awaits!"
                            } else {
                                "👑 Chapter Boss Stage in $bossIn levels"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF6A1B9A)
                        )
                        if (winStreak >= 2) {
                            Text(
                                text = "🔥 Win Streak: $winStreak in a row! ${if (winStreak >= 5) "(Boss Challenge Active!)" else if (winStreak >= PlayerEngagementManager.WIN_STREAK_BONUS_THRESHOLD) "(Streak Multiplier Active!)" else "(3 wins = Bonus Chest!)"}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFD84315),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                if (hasPendingStreakChest && !hasClaimedChestLocally) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            hasClaimedChestLocally = true
                            onClaimStreakChest()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("claim_win_streak_chest_button"),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8E24AA))
                    ) {
                        Text(
                            text = "🎁 CLAIM WIN-STREAK CHEST (+25 🟡 + 1 🔨)",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFFFD54F)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (!hasClaimedDouble) {
                    val winContext = LocalContext.current
                    val adUnavailableMsg = winContext.getString(R.string.bonbon_ad_unavailable)
                    Button(
                        onClick = {
                            val act = activity ?: com.example.auth.GoogleAuthManager.findActivity(winContext)
                            if (act != null) {
                                AdManager.showRewarded(
                                    activity = act,
                                    onRewardEarned = {
                                        SoundManager.playLevelWin()
                                        onDoubleCoins(bonusCoins)
                                        hasClaimedDouble = true
                                    },
                                    onUnavailable = {
                                        android.widget.Toast.makeText(winContext, adUnavailableMsg, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                )
                            } else {
                                android.widget.Toast.makeText(winContext, adUnavailableMsg, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9100))
                    ) {
                        Text("📺 2X COINS WITH AD (+${bonusCoins} 🟡)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                }

                Button(
                    onClick = onNextLevel,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(27.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676))
                ) {
                    Text("NEXT LEVEL ▶", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Button(
                        onClick = onReplay,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFF176))
                    ) {
                        Text("🔄 Restart", color = Color(0xFFF57F17), fontWeight = FontWeight.Black, fontSize = 13.sp)
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = onBackToMap,
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE0E0E0))
                    ) {
                        Text("🏠 Main Menu", color = Color.DarkGray, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

internal fun computeNearMissMessage(
    level: LevelConfig,
    score: Int,
    objectiveProgress: Int
): Pair<Int, String> {
    val eval = PlayerEngagementManager.evaluateNearMiss(level, score, objectiveProgress)
    return eval.completionPercent to eval.detailMessage
}

@Composable
fun LevelGameOverDialog(
    levelId: Int,
    level: LevelConfig = LevelCatalog.getLevel(levelId),
    score: Int = 0,
    objectiveProgress: Int = 0,
    profile: com.example.data.UserProfile,
    gameOverReason: com.example.game.GameOverReason = com.example.game.GameOverReason.OutOfMoves,
    isSafeMinorMode: Boolean = false,
    reviveDecision: com.example.intelligence.ReviveEligibilityDecision = com.example.intelligence.ReviveEligibilityDecision(
        allowed = true,
        reason = "Default"
    ),
    activity: Activity?,
    onReviveOffered: () -> Unit = {},
    onReviveDeclined: () -> Unit = {},
    onBuyExtraMovesWithCoins: () -> Unit,
    onBuyMovesWithDiamonds: () -> Unit,
    onWatchAdForExtraTime: () -> Unit = {},
    onBuyExtraTimeWithCoins: () -> Unit = {},
    onBuyExtraTimeWithDiamonds: () -> Unit = {},
    onSkipLevelWithDiamonds: () -> Unit,
    onWatchAdForClutchSave: (offerBonusStriped: Boolean) -> Unit,
    onOpenShop: (Int) -> Unit,
    onRetry: () -> Unit,
    onBackToMap: () -> Unit
) {
    val isOutOfTime = gameOverReason == com.example.game.GameOverReason.OutOfTime
    val showRewardedReviveCta = isOutOfTime || reviveDecision.allowed
    val playerCoins = profile.coins
    val playerDiamonds = profile.diamonds
    val hasInfiniteLives = profile.hasInfiniteLives
    val nearMiss = remember(levelId, score, objectiveProgress) {
        PlayerEngagementManager.evaluateNearMiss(level, score, objectiveProgress)
    }
    val reducedMotion = com.example.util.DeviceCapability.isReducedMotionEnabled
    val ctaScale = if ((nearMiss.isNearMiss || isOutOfTime) && !reducedMotion) {
        val pulse = rememberInfiniteTransition(label = "near_miss_cta_pulse")
        val s by pulse.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.035f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cta_scale"
        )
        s
    } else {
        1.0f
    }

    var exitActionSubmitted by remember(levelId, score, gameOverReason) { mutableStateOf(false) }
    var reviveAccepted by remember(levelId, score, gameOverReason) { mutableStateOf(false) }

    LaunchedEffect(levelId, score, gameOverReason, reviveDecision.allowed) {
        if (!isOutOfTime && reviveDecision.allowed) {
            onReviveOffered()
        }
    }

    Dialog(
        onDismissRequest = {
            if (!exitActionSubmitted) {
                exitActionSubmitted = true
                if (!isOutOfTime && reviveDecision.allowed && !reviveAccepted) {
                    onReviveDeclined()
                }
                onBackToMap()
            }
        }
    ) {
        Card(
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(16.dp)
                .testTag("level_game_over_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isOutOfTime || nearMiss.isNearMiss) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isOutOfTime) Color(0xFFE65100) else Color(0xFFFF1744),
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Text(
                            text = if (isOutOfTime) "⏱️ EXTRA TIME SAVE AVAILABLE" else "⚡ CLUTCH SAVE AVAILABLE",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = if (isOutOfTime) "⏱️ TIME'S UP! 💔" else nearMiss.headline,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFD32F2F),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isOutOfTime || nearMiss.isNearMiss) Color(0xFFFFF3E0) else Color(0xFFF5F5F5),
                    border = androidx.compose.foundation.BorderStroke(
                        width = if (isOutOfTime || nearMiss.isNearMiss) 1.5.dp else 1.dp,
                        color = if (isOutOfTime || nearMiss.isNearMiss) Color(0xFFFF9100) else Color(0xFFE0E0E0)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Stage Progress: ${nearMiss.completionPercent}% Complete",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFE65100)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (nearMiss.completionPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            color = if (isOutOfTime || nearMiss.isNearMiss) Color(0xFFFF3D00) else Color(0xFFFF9100),
                            trackColor = Color(0xFFFFE0B2)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isOutOfTime) {
                                "Clock hit 00:00! Add +30s Extra Time to keep your board & save your heart!"
                            } else {
                                nearMiss.detailMessage
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF4E342E),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Primary Clutch Save CTA: SmartAdController gates Out-of-Moves Revive behind all 5 eligibility checks
                if (showRewardedReviveCta) {
                    val overContext = LocalContext.current
                    val overAdUnavailable = overContext.getString(R.string.bonbon_ad_unavailable)
                    Button(
                        onClick = {
                            val act = activity ?: com.example.auth.GoogleAuthManager.findActivity(overContext)
                            if (act != null) {
                                AdManager.showRewarded(
                                    activity = act,
                                    onRewardEarned = {
                                        reviveAccepted = true
                                        SoundManager.playLevelWin()
                                        if (isOutOfTime) {
                                            onWatchAdForExtraTime()
                                        } else {
                                            onWatchAdForClutchSave(nearMiss.offerBonusStriped)
                                        }
                                    },
                                    onUnavailable = {
                                        android.widget.Toast.makeText(overContext, overAdUnavailable, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                )
                            } else {
                                android.widget.Toast.makeText(overContext, overAdUnavailable, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .scale(ctaScale)
                            .testTag(if (isOutOfTime) "out_of_time_watch_ad_button" else "near_miss_watch_ad_button"),
                        shape = RoundedCornerShape(26.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A))
                    ) {
                        Text(
                            text = when {
                                isOutOfTime -> "📺 WATCH AD: +30s EXTRA TIME ⏱️"
                                nearMiss.offerBonusStriped -> "📺 WATCH AD: +5 MOVES + STRIPED BLAST ⚡"
                                else -> "📺 WATCH AD: +5 FREE MOVES"
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFFFD54F),
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Buy Extra Time or Moves with Earned Coins
                Button(
                    onClick = {
                        if (playerCoins >= 100) {
                            if (isOutOfTime) onBuyExtraTimeWithCoins() else onBuyExtraMovesWithCoins()
                        } else {
                            onOpenShop(3)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag(if (isOutOfTime) "out_of_time_coins_button" else "near_miss_coins_button"),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (playerCoins >= 100) Color(0xFFFF9100) else Color(0xFFFB8C00)
                    )
                ) {
                    Text(
                        text = if (isOutOfTime) {
                            if (playerCoins >= 100) "+30s TIME (100 🟡)" else "+30s TIME (Need 100 🟡)"
                        } else {
                            if (playerCoins >= 100) "+5 MOVES (100 🟡)" else "+5 MOVES (Need 100 🟡)"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Buy Extra Time or Moves with Diamonds (hide paid shop upsell in Safe Minor Mode if short on diamonds)
                if (!isSafeMinorMode || playerDiamonds >= 5) {
                    Button(
                        onClick = {
                            if (playerDiamonds >= 5) {
                                if (isOutOfTime) onBuyExtraTimeWithDiamonds() else onBuyMovesWithDiamonds()
                            } else {
                                onOpenShop(1)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0091EA))
                    ) {
                        Text(
                            text = if (isOutOfTime) {
                                if (playerDiamonds >= 5) "+30s TIME (5 💎)" else "+30s TIME (Get 5 💎)"
                            } else {
                                if (playerDiamonds >= 5) "+5 MOVES (5 💎)" else "+5 MOVES (Get 5 💎)"
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // High Value Diamond Skip
                if (levelId < 1000 && (!isSafeMinorMode || playerDiamonds >= 30)) {
                    androidx.compose.material3.OutlinedButton(
                        onClick = {
                            if (playerDiamonds >= 30) {
                                onSkipLevelWithDiamonds()
                            } else {
                                onOpenShop(1)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF00B0FF))
                    ) {
                        Text(
                            text = if (playerDiamonds >= 30) "💎 Instant Win Level (30 💎)" else "💎 Instant Win (Get 30 💎)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Button(
                    onClick = {
                        if (!exitActionSubmitted) {
                            exitActionSubmitted = true
                            if (!isOutOfTime && reviveDecision.allowed && !reviveAccepted) {
                                onReviveDeclined()
                            }
                            onRetry()
                        }
                    },
                    enabled = !exitActionSubmitted,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("game_over_retry_button"),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFF176))
                ) {
                    Text(
                        text = if (hasInfiniteLives) "🔄 Restart Level (♾️ VIP FREE)" else "🔄 Restart Level (-1 ❤️)",
                        color = Color(0xFFE65100),
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        if (!exitActionSubmitted) {
                            exitActionSubmitted = true
                            if (!isOutOfTime && reviveDecision.allowed && !reviveAccepted) {
                                onReviveDeclined()
                            }
                            onBackToMap()
                        }
                    },
                    enabled = !exitActionSubmitted,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("game_over_quit_button"),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEEEEEE))
                ) {
                    Text(
                        text = if (hasInfiniteLives) "🏠 Return to Main Menu" else "🏠 Quit to Menu (-1 ❤️)",
                        color = Color.DarkGray,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
