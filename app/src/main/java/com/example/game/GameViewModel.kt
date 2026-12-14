package com.example.game

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.GameApplication
import com.example.audio.SoundManager
import com.example.data.UserProfile
import com.example.data.UserRepository
import com.example.notifications.NotificationScheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

class GameViewModel(
    private val repository: UserRepository
) : ViewModel() {
    private val engine = GameEngine()

    val board = engine.board
    val score = engine.score
    val movesLeft = engine.movesLeft
    val gameState = engine.gameState
    val currentLevel = engine.currentLevel
    val objectiveProgress = engine.objectiveProgress
    val comboBadges = engine.comboBadges
    val floatingScores = engine.floatingScores
    val particles = engine.particles
    val blastEffects = engine.blastEffects
    val shakeIntensity = engine.shakeIntensity
    val hintCandies = engine.hintCandies
    val suggestedMove = engine.suggestedMove
    val clearingPositions = engine.clearingPositions
    val activeBooster = engine.activeBooster
    val engagementState = PlayerEngagementManager.state

    private val _activeDifficultyProfile = MutableStateFlow(DynamicDifficultyProfile())
    val activeDifficultyProfile: StateFlow<DynamicDifficultyProfile> = _activeDifficultyProfile.asStateFlow()

    private val _movesUsedInCurrentAttempt = MutableStateFlow(0)
    val movesUsedInCurrentAttempt: StateFlow<Int> = _movesUsedInCurrentAttempt.asStateFlow()

    private val _lastLevelCoinsEarned = MutableStateFlow(0)
    val lastLevelCoinsEarned: StateFlow<Int> = _lastLevelCoinsEarned.asStateFlow()

    private val _lastEarnedBossHammer = MutableStateFlow(false)
    val lastEarnedBossHammer: StateFlow<Boolean> = _lastEarnedBossHammer.asStateFlow()

    private val _levelTotalTimeSec = MutableStateFlow(120)
    val levelTotalTimeSec: StateFlow<Int> = _levelTotalTimeSec.asStateFlow()

    private val _levelTimeRemainingSec = MutableStateFlow(120)
    val levelTimeRemainingSec: StateFlow<Int> = _levelTimeRemainingSec.asStateFlow()

    private val _gameOverReason = MutableStateFlow(GameOverReason.OutOfMoves)
    val gameOverReason: StateFlow<GameOverReason> = _gameOverReason.asStateFlow()

    private val _lastSpeedBonus = MutableStateFlow(SpeedBonusResult())
    val lastSpeedBonus: StateFlow<SpeedBonusResult> = _lastSpeedBonus.asStateFlow()

    val userProfile = repository.userProfile.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserProfile()
    )

    private val attemptLifeDeducted = AtomicBoolean(false)
    private val attemptLossRecorded = AtomicBoolean(false)
    private val activeAttemptId = AtomicLong(0L)
    private var revivesUsedThisAttempt: Int = 0
    private var timerJob: Job? = null
    @Volatile
    private var isTimerPaused: Boolean = false

    val smartIntelligenceState = com.example.intelligence.SmartGameIntelligenceEngine.uiState

    init {
        viewModelScope.launch {
            var previousState = engine.gameState.value
            engine.gameState.collect { nextState ->
                val settledFromActiveMove = nextState == GameState.Idle &&
                    (previousState == GameState.Swapping ||
                        previousState == GameState.Matching ||
                        previousState == GameState.Falling ||
                        previousState == GameState.SpecialAction)
                if (settledFromActiveMove) {
                    evaluateSmartBoosterHint()
                } else if (nextState == GameState.LevelComplete || nextState == GameState.GameOver) {
                    com.example.intelligence.SmartGameIntelligenceEngine.dismissBoosterSuggestion()
                }
                previousState = nextState
            }
        }
    }

    fun startLevel(levelId: Int) {
        // Synchronously reset state & arm a fresh single-deduction attempt token BEFORE launching coroutine
        // so stale dialogs, back presses, or rapid taps can NEVER deduct a second heart.
        timerJob?.cancel()
        activeAttemptId.incrementAndGet()
        attemptLifeDeducted.set(false)
        attemptLossRecorded.set(false)
        revivesUsedThisAttempt = 0
        isTimerPaused = false
        engine.setGameState(GameState.Idle)
        _movesUsedInCurrentAttempt.value = 0
        _lastLevelCoinsEarned.value = 0
        _lastEarnedBossHammer.value = false
        _gameOverReason.value = GameOverReason.OutOfMoves
        _lastSpeedBonus.value = SpeedBonusResult()
        com.example.intelligence.SmartGameIntelligenceEngine.registerActiveBoardValidator {
            engine.validateActiveBoard()
        }

        viewModelScope.launch {
            // Sync any 30-minute regenerated hearts — NEVER deduct a life on level start!
            repository.syncLifeRegeneration()

            val difficultyProfile = PlayerEngagementManager.onLevelStartedWithDifficulty(levelId)
            _activeDifficultyProfile.value = difficultyProfile

            // Smart Engine V2.0 pre-display fair difficulty & mid-level quit match-4 recovery check
            val (fairAdjustment, preferMatch4) = com.example.intelligence.SmartGameIntelligenceEngine.prepareLevelStart(
                levelId = levelId,
                profile = userProfile.value
            )

            // Always load the level with adaptive difficulty, fair V2 adjustment & pre-display board validation
            engine.loadLevel(
                levelId = levelId,
                difficultyProfile = difficultyProfile,
                fairAdjustment = fairAdjustment,
                preferMatch4Recovery = preferMatch4
            )
            com.example.monitoring.SentryCrashReporter.setGameplayContext(
                levelId = levelId,
                difficultyMode = fairAdjustment.mode.name
            )
            com.example.monitoring.SentryCrashReporter.addBreadcrumb(
                category = "gameplay",
                message = "Started Level $levelId",
                data = mapOf("difficulty_mode" to fairAdjustment.mode.name)
            )

            // Start calibrated per-level countdown timer
            val loadedLevel = engine.currentLevel.value
            val trailActive = PlayerEngagementManager.shouldShowTutorialForLevel(levelId)
            val totalSeconds = LevelTimerPolicy.computeLevelDurationSeconds(
                level = loadedLevel,
                difficultyProfile = difficultyProfile,
                isTutorialOrTrail = trailActive
            )
            _levelTotalTimeSec.value = totalSeconds
            _levelTimeRemainingSec.value = totalSeconds
            startCountdownTicker()
        }
    }

    fun setTimerPaused(paused: Boolean) {
        isTimerPaused = paused
    }

    private fun startCountdownTicker() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val state = gameState.value
                if (state == GameState.LevelComplete || state == GameState.GameOver) {
                    continue
                }
                if (isTimerPaused) continue

                val next = (_levelTimeRemainingSec.value - 1).coerceAtLeast(0)
                _levelTimeRemainingSec.value = next
                if (next <= 0) {
                    _gameOverReason.value = GameOverReason.OutOfTime
                    engine.setGameState(GameState.GameOver)
                    SoundManager.playLevelFail()
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        com.example.intelligence.SmartGameIntelligenceEngine.registerActiveBoardValidator(null)
    }

    /**
     * Robust adjacency detection: ensures exactly Manhattan distance of 1 (horizontal or vertical)
     */
    fun areCandiesAdjacent(pos1: GridPosition, pos2: GridPosition): Boolean {
        val rowDiff = kotlin.math.abs(pos1.row - pos2.row)
        val colDiff = kotlin.math.abs(pos1.col - pos2.col)
        return (rowDiff == 1 && colDiff == 0) || (rowDiff == 0 && colDiff == 1)
    }

    /**
     * Detects all 3+, 4+, 5+, T-shape and L-shape match groups across the board
     */
    fun detectMatches(boardState: List<List<Cell>>): List<GameEngine.MatchGroup> {
        return engine.findMatchGroups(boardState)
    }

    /**
     * Determines whether swapping two adjacent candies will produce a valid match or combo
     */
    fun willSwapProduceMatch(pos1: GridPosition, pos2: GridPosition): Boolean {
        if (!areCandiesAdjacent(pos1, pos2)) return false
        val currentBoard = board.value
        if (pos1.row !in currentBoard.indices || pos1.col !in currentBoard[0].indices) return false
        if (pos2.row !in currentBoard.indices || pos2.col !in currentBoard[0].indices) return false

        val c1 = currentBoard[pos1.row][pos1.col].candy ?: return false
        val c2 = currentBoard[pos2.row][pos2.col].candy ?: return false

        // Special candies always trigger actions
        if (c1.specialType != SpecialType.None || c2.specialType != SpecialType.None ||
            c1.type == CandyType.RainbowBomb || c2.type == CandyType.RainbowBomb) {
            return true
        }

        // Simulate swap
        val simulated = currentBoard.map { it.toMutableList() }
        simulated[pos1.row][pos1.col] = simulated[pos1.row][pos1.col].copy(candy = c2)
        simulated[pos2.row][pos2.col] = simulated[pos2.row][pos2.col].copy(candy = c1)

        return detectMatches(simulated).isNotEmpty()
    }

    /**
     * Robust swap handler: verifies adjacency, initiates removal animation for matched candies,
     * and coordinates the cascade refilling sequence.
     */
    fun swap(pos1: GridPosition, pos2: GridPosition) {
        if (!areCandiesAdjacent(pos1, pos2)) return

        val booster = activeBooster.value
        if (booster == BoosterType.MagicSwap) {
            // Magic swap bypasses match condition!
            viewModelScope.launch {
                val success = repository.useBooster(BoosterType.MagicSwap)
                if (success) {
                    _movesUsedInCurrentAttempt.value += 1
                    SoundManager.playBooster()
                    engine.setActiveBooster(BoosterType.None)
                    // Perform swap freely
                    engine.swapCandies(pos1, pos2)
                }
            }
            return
        }
        val levelId = currentLevel.value.id
        val producesMatch = willSwapProduceMatch(pos1, pos2)
        com.example.intelligence.SmartGameIntelligenceEngine.recordMoveResult(producesMatch)
        if (producesMatch) {
            _movesUsedInCurrentAttempt.value += 1
            if (PlayerEngagementManager.shouldShowTutorialForLevel(levelId)) {
                PlayerEngagementManager.onPlayerCompletedTutorialMove(levelId)
            }
        }
        engine.swapCandies(pos1, pos2)
    }

    fun evaluateSmartBoosterHint() {
        val currentBoard = board.value
        val currentMoves = movesLeft.value
        if (currentBoard.isEmpty() || currentMoves <= 0 || gameState.value == GameState.LevelComplete || gameState.value == GameState.GameOver) {
            com.example.intelligence.SmartGameIntelligenceEngine.dismissBoosterSuggestion()
            return
        }
        com.example.intelligence.SmartGameIntelligenceEngine.evaluateBoosterHint(
            level = currentLevel.value,
            board = currentBoard,
            score = score.value,
            objectiveProgress = objectiveProgress.value,
            movesLeft = currentMoves,
            profile = userProfile.value
        )
    }

    fun dismissSmartBoosterHint() {
        com.example.intelligence.SmartGameIntelligenceEngine.dismissBoosterSuggestion()
    }

    fun evaluateReviveOffer(isRewardedAdAvailable: Boolean): com.example.intelligence.ReviveEligibilityDecision {
        return com.example.intelligence.SmartGameIntelligenceEngine.evaluateRevive(
            level = currentLevel.value,
            score = score.value,
            objectiveProgress = objectiveProgress.value,
            isRewardedAdAvailable = isRewardedAdAvailable,
            revivesUsedThisAttempt = revivesUsedThisAttempt,
            profile = userProfile.value
        )
    }

    fun onReviveOffered() {
        com.example.intelligence.SmartGameIntelligenceEngine.recordReviveOffered()
    }

    fun onReviveDeclined() {
        com.example.intelligence.SmartGameIntelligenceEngine.recordReviveDeclined()
    }

    fun validateActiveBoardForDebug(): com.example.intelligence.BoardValidationResult {
        return com.example.intelligence.SmartGameIntelligenceEngine.validateActiveBoardForDebug(
            board = board.value,
            level = currentLevel.value
        )
    }

    fun skipGameplayTrail() {
        engine.setActiveBooster(BoosterType.None)
        PlayerEngagementManager.skipTutorial()
    }

    fun replayGameplayTrailOnCurrentLevel() {
        engine.setActiveBooster(BoosterType.None)
        PlayerEngagementManager.startReplayOnCurrentLevel(currentLevel.value.id)
    }

    fun clearTrailMilestoneToast() {
        PlayerEngagementManager.clearMilestoneToast()
    }

    fun checkGameOutcome() {
        engine.evaluateGameOutcome()
    }

    fun onCellClicked(pos: GridPosition) {
        val booster = activeBooster.value
        if (booster != BoosterType.None) {
            val levelId = currentLevel.value.id
            if (PlayerEngagementManager.isFreeTrialBoosterActive(levelId, booster)) {
                // Free single-use demo activation during the Play & Powers Trail — zero inventory deducted!
                engine.onCellClicked(pos)
                PlayerEngagementManager.onPlayerUsedTrailBooster(levelId, booster)
                return
            }
            viewModelScope.launch {
                val used = repository.useBooster(booster)
                if (used) {
                    _movesUsedInCurrentAttempt.value += 1
                    com.example.intelligence.SmartGameIntelligenceEngine.recordBoosterUsed()
                    engine.onCellClicked(pos)
                }
            }
        }
    }

    fun selectBooster(booster: BoosterType) {
        SoundManager.playButtonClick()
        val levelId = currentLevel.value.id

        // Free single-use trial activation for all 6 boosters during the Play & Powers Trail
        if (PlayerEngagementManager.isFreeTrialBoosterActive(levelId, booster)) {
            when (booster) {
                BoosterType.ExtraMoves -> {
                    engine.addExtraMoves(5)
                    PlayerEngagementManager.onPlayerUsedTrailBooster(levelId, BoosterType.ExtraMoves)
                }
                BoosterType.Shuffle -> {
                    engine.applyShuffle()
                    PlayerEngagementManager.onPlayerUsedTrailBooster(levelId, BoosterType.Shuffle)
                }
                BoosterType.CosmicBlast -> {
                    engine.applyCosmicBlast()
                    PlayerEngagementManager.onPlayerUsedTrailBooster(levelId, BoosterType.CosmicBlast)
                }
                BoosterType.Hammer,
                BoosterType.ColorBlast,
                BoosterType.MagicWand -> {
                    engine.setActiveBooster(booster)
                }
                else -> {}
            }
            return
        }

        val profile = userProfile.value
        when (booster) {
            BoosterType.ExtraMoves -> {
                if (profile.extraMovesCount > 0) {
                    viewModelScope.launch {
                        if (repository.useBooster(BoosterType.ExtraMoves)) {
                            SoundManager.playBooster()
                            com.example.intelligence.SmartGameIntelligenceEngine.recordBoosterUsed()
                            com.example.intelligence.SmartGameIntelligenceEngine.dismissBoosterSuggestion()
                            engine.addExtraMoves(5)
                        }
                    }
                }
            }
            BoosterType.Shuffle -> {
                if (profile.shuffleCount > 0) {
                    viewModelScope.launch {
                        if (repository.useBooster(BoosterType.Shuffle)) {
                            SoundManager.playBooster()
                            com.example.intelligence.SmartGameIntelligenceEngine.recordBoosterUsed()
                            com.example.intelligence.SmartGameIntelligenceEngine.dismissBoosterSuggestion()
                            engine.applyShuffle()
                        }
                    }
                }
            }
            BoosterType.Hammer -> {
                if (profile.hammerCount > 0) {
                    engine.setActiveBooster(BoosterType.Hammer)
                }
            }
            BoosterType.ColorBlast -> {
                if (profile.colorBlastCount > 0) {
                    engine.setActiveBooster(BoosterType.ColorBlast)
                }
            }
            BoosterType.MagicWand -> {
                if (profile.magicWandCount > 0) {
                    engine.setActiveBooster(BoosterType.MagicWand)
                }
            }
            BoosterType.CosmicBlast -> {
                if (profile.cosmicBlastCount > 0) {
                    viewModelScope.launch {
                        if (repository.useBooster(BoosterType.CosmicBlast)) {
                            SoundManager.playBooster()
                            com.example.intelligence.SmartGameIntelligenceEngine.recordBoosterUsed()
                            com.example.intelligence.SmartGameIntelligenceEngine.dismissBoosterSuggestion()
                            engine.applyCosmicBlast()
                        }
                    }
                }
            }
            BoosterType.MagicSwap -> {
                engine.setActiveBooster(BoosterType.MagicSwap)
            }
            BoosterType.None -> {
                engine.setActiveBooster(BoosterType.None)
            }
        }
    }

    fun buyExtraMovesWithCoins(cost: Int = 100) {
        viewModelScope.launch {
            val profile = userProfile.value
            if (profile.coins >= cost) {
                repository.addCoins(-cost)
                _gameOverReason.value = GameOverReason.OutOfMoves
                engine.addExtraMoves(5)
                if (_levelTimeRemainingSec.value <= 0) {
                    _levelTimeRemainingSec.value = LevelTimerPolicy.EXTRA_TIME_CLUTCH_SECONDS
                }
            }
        }
    }

    fun grantFreeMovesFromAd(moves: Int = 5) {
        attemptLossRecorded.set(false)
        attemptLifeDeducted.set(false)
        _gameOverReason.value = GameOverReason.OutOfMoves
        engine.addExtraMoves(moves)
        if (_levelTimeRemainingSec.value <= 0) {
            _levelTimeRemainingSec.value = LevelTimerPolicy.EXTRA_TIME_CLUTCH_SECONDS
        }
    }

    fun grantClutchSaveFromAd(moves: Int = 5, withStripedBonus: Boolean = true) {
        attemptLossRecorded.set(false)
        attemptLifeDeducted.set(false)
        revivesUsedThisAttempt += 1
        com.example.intelligence.SmartGameIntelligenceEngine.recordReviveAccepted()
        _gameOverReason.value = GameOverReason.OutOfMoves
        engine.grantClutchSaveFromAd(extraMoves = moves, injectStripedBonus = withStripedBonus)
        if (_levelTimeRemainingSec.value <= 0) {
            _levelTimeRemainingSec.value = LevelTimerPolicy.EXTRA_TIME_CLUTCH_SECONDS
        }
    }

    /** Clutch Save for Out-of-Time: Watch Ad grants +30s extra time and resumes immediately without losing a heart. */
    fun grantExtraTimeFromAd(extraSeconds: Int = LevelTimerPolicy.EXTRA_TIME_CLUTCH_SECONDS) {
        attemptLossRecorded.set(false)
        attemptLifeDeducted.set(false)
        _gameOverReason.value = GameOverReason.OutOfMoves
        _levelTimeRemainingSec.value += extraSeconds.coerceAtLeast(10)
        if (movesLeft.value <= 0) {
            engine.addExtraMoves(3)
        } else {
            engine.setGameState(GameState.Idle)
        }
        startCountdownTicker()
    }

    fun buyExtraTimeWithCoins(cost: Int = 100, extraSeconds: Int = LevelTimerPolicy.EXTRA_TIME_CLUTCH_SECONDS) {
        viewModelScope.launch {
            val profile = userProfile.value
            if (profile.coins >= cost) {
                repository.addCoins(-cost)
                grantExtraTimeFromAd(extraSeconds)
            }
        }
    }

    fun buyExtraTimeWithDiamonds(diamondCost: Int = 5, extraSeconds: Int = LevelTimerPolicy.EXTRA_TIME_CLUTCH_SECONDS) {
        viewModelScope.launch {
            if (repository.deductDiamonds(diamondCost)) {
                grantExtraTimeFromAd(extraSeconds)
            }
        }
    }

    fun claimWinStreakChest() {
        if (PlayerEngagementManager.claimStreakChest()) {
            viewModelScope.launch {
                SoundManager.playLevelWin()
                repository.addCoins(25)
                repository.grantBoosterReward(BoosterType.Hammer, 1)
            }
        }
    }

    fun buyMovesWithDiamonds(diamondCost: Int = 5, moves: Int = 5) {
        viewModelScope.launch {
            if (repository.deductDiamonds(diamondCost)) {
                _gameOverReason.value = GameOverReason.OutOfMoves
                engine.addExtraMoves(moves)
                if (_levelTimeRemainingSec.value <= 0) {
                    _levelTimeRemainingSec.value = LevelTimerPolicy.EXTRA_TIME_CLUTCH_SECONDS
                }
            }
        }
    }

    fun skipLevelWithDiamonds(diamondCost: Int = 30) {
        viewModelScope.launch {
            val lvl = currentLevel.value
            if (repository.skipLevelWithDiamonds(lvl.id, diamondCost)) {
                engine.setGameState(GameState.LevelComplete)
            }
        }
    }

    fun subscribeVip(days: Int = 7) {
        viewModelScope.launch {
            repository.subscribeVip(days)
        }
    }

    fun claimVipDailyDiamonds() {
        viewModelScope.launch {
            repository.claimVipDailyDiamonds()
        }
    }

    fun buyDiamondsPack(diamonds: Int, bonusCoins: Int = 0) {
        viewModelScope.launch {
            repository.buyDiamondsPack(diamonds, bonusCoins)
        }
    }

    fun buyCoinsWithDiamonds(coinsAmount: Int, diamondCost: Int) {
        viewModelScope.launch {
            repository.buyCoinsWithDiamonds(coinsAmount, diamondCost)
        }
    }

    fun buyHighValueBooster(booster: BoosterType, count: Int, diamondCost: Int) {
        viewModelScope.launch {
            repository.buyHighValueBoosterWithDiamonds(booster, count, diamondCost)
        }
    }

    fun activateInfiniteLives(hours: Int = 2, diamondCost: Int = 15) {
        viewModelScope.launch {
            repository.activateInfiniteLivesWithDiamonds(hours, diamondCost)
        }
    }

    fun buyBooster(booster: BoosterType, cost: Int) {
        viewModelScope.launch {
            repository.buyBooster(booster, cost)
        }
    }

    fun grantBoosterReward(booster: BoosterType, count: Int = 1) {
        viewModelScope.launch {
            repository.grantBoosterReward(booster, count)
        }
    }

    fun addCoins(amount: Int) {
        viewModelScope.launch {
            repository.addCoins(amount)
        }
    }

    fun refillLivesFree(context: Context? = null) {
        viewModelScope.launch {
            val updated = repository.refillLivesFree()
            context?.let { NotificationScheduler.syncFullLivesNotification(it, updated) }
        }
    }

    fun addSingleLifeFree(context: Context? = null, onUpdated: (UserProfile) -> Unit = {}) {
        viewModelScope.launch {
            val updated = repository.addSingleLifeFree()
            context?.let { NotificationScheduler.syncFullLivesNotification(it, updated) }
            onUpdated(updated)
        }
    }

    fun refillLivesWithCoins(context: Context? = null, coinCost: Int = 100, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = repository.refillLives(coinCost)
            if (ok && context != null) {
                NotificationScheduler.cancelFullLivesNotification(context)
            }
            onResult(ok)
        }
    }

    fun syncLifeRegeneration(context: Context? = null) {
        viewModelScope.launch {
            val updated = repository.syncLifeRegeneration()
            context?.let { NotificationScheduler.syncFullLivesNotification(it, updated) }
        }
    }

    fun doubleLevelCoinReward(extraCoins: Int) {
        viewModelScope.launch {
            repository.addCoins(extraCoins)
        }
    }

    fun onLevelCompleted() {
        viewModelScope.launch {
            timerJob?.cancel()
            val lvl = currentLevel.value
            val sc = score.value
            val stars = when {
                sc >= lvl.star3Score -> 3
                sc >= lvl.star2Score -> 2
                else -> 1
            }
            val diffProfile = _activeDifficultyProfile.value
            val baseCoins = 2 + stars
            val multipliedCoins = (baseCoins * diffProfile.coinRewardMultiplier)
                .roundToInt()
                .coerceAtLeast(baseCoins)
            val speedBonus = LevelTimerPolicy.evaluateSpeedBonus(
                remainingSeconds = _levelTimeRemainingSec.value,
                totalSeconds = _levelTotalTimeSec.value
            )
            val totalCoinsEarned = multipliedCoins + speedBonus.bonusCoins

            _lastSpeedBonus.value = speedBonus
            _lastLevelCoinsEarned.value = totalCoinsEarned
            _lastEarnedBossHammer.value = diffProfile.bonusBossWinHammer

            repository.completeLevel(lvl.id, stars, sc, totalCoinsEarned)
            if (diffProfile.bonusBossWinHammer) {
                repository.grantBoosterReward(BoosterType.Hammer, 1)
            }
            PlayerEngagementManager.recordLevelWin(
                levelId = lvl.id,
                movesLeft = movesLeft.value,
                maxMoves = lvl.maxMoves
            )
            com.example.intelligence.SmartGameIntelligenceEngine.onLevelCompleted()
            com.example.monitoring.SentryCrashReporter.addBreadcrumb(
                category = "gameplay",
                message = "Completed Level ${lvl.id} ($stars stars, score $sc)"
            )
            // Winning NEVER deducts a life!
            attemptLifeDeducted.set(false)
            attemptLossRecorded.set(false)
        }
    }

    fun onLevelFailed() {
        // Defer life deduction & streak reset until the player actually forfeits/retries
        // (so continuing via +5 moves or +30s doesn't unfairly deduct a heart!).
    }

    /**
     * Called when the player gives up or taps Restart from Out-of-Moves / Out-of-Time.
     * Uses synchronous AtomicBoolean.compareAndSet(false, true) on the caller thread so even
     * rapid multi-taps, BackHandler + Dialog dismiss races, or recompositions can NEVER deduct
     * more than strictly ONE (1) heart per failed attempt.
     */
    fun finalizeLossAndDeductLife(
        context: Context?,
        onAfterDeduct: (remainingLives: Int, hasInfiniteLives: Boolean) -> Unit = { _, _ -> }
    ) {
        val shouldRecordLoss = attemptLossRecorded.compareAndSet(false, true)
        val shouldDeductLife = attemptLifeDeducted.compareAndSet(false, true)

        viewModelScope.launch {
            if (shouldRecordLoss) {
                PlayerEngagementManager.recordLevelLoss(currentLevel.value.id)
                com.example.intelligence.SmartGameIntelligenceEngine.onLevelFailed()
                com.example.monitoring.SentryCrashReporter.addBreadcrumb(
                    category = "gameplay",
                    message = "Failed Level ${currentLevel.value.id} (${_gameOverReason.value.name})"
                )
            }
            val updatedProfile = if (shouldDeductLife) {
                repository.deductLifeAndGetProfile() ?: repository.syncLifeRegeneration()
            } else {
                repository.syncLifeRegeneration()
            }
            if (context != null) {
                NotificationScheduler.syncFullLivesNotification(context, updatedProfile)
            }
            onAfterDeduct(updatedProfile.lives, updatedProfile.hasInfiniteLives)
        }
    }

    /**
     * Called when the player confirms quitting mid-level after making >= 1 move.
     * Atomically deducts strictly 1 heart at most once per attempt and arms the 30-min push notification.
     */
    fun forfeitMidGameAndDeductLife(context: Context, onComplete: () -> Unit) {
        val eligibleToDeduct = _movesUsedInCurrentAttempt.value > 0 &&
            gameState.value != GameState.LevelComplete
        val shouldDeductLife = eligibleToDeduct && attemptLifeDeducted.compareAndSet(false, true)
        val shouldRecordLoss = shouldDeductLife && attemptLossRecorded.compareAndSet(false, true)

        viewModelScope.launch {
            if (shouldRecordLoss) {
                PlayerEngagementManager.recordLevelLoss(currentLevel.value.id)
                com.example.intelligence.SmartGameIntelligenceEngine.onMidLevelQuit()
            }
            if (shouldDeductLife) {
                val updated = repository.deductLifeAndGetProfile() ?: repository.syncLifeRegeneration()
                NotificationScheduler.syncFullLivesNotification(context, updated)
            }
            onComplete()
        }
    }

    fun retryLevel() {
        startLevel(currentLevel.value.id)
    }

    fun toggleSound() {
        viewModelScope.launch {
            repository.toggleSound()
        }
    }

    fun toggleMusic() {
        viewModelScope.launch {
            repository.toggleMusic()
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as GameApplication)
                GameViewModel(UserRepository(app.database.userDao()))
            }
        }
    }
}
