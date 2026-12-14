package com.example.intelligence

import android.content.Context
import android.os.Build
import com.example.BuildConfig
import com.example.auth.AdminAuthManager
import com.example.data.UserProfile
import com.example.game.Cell
import com.example.game.LevelConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * SmartGameIntelligenceEngine (V2.0)
 *
 * Independent orchestration layer integrating cleanly with Bonbon Bloom's existing
 * GameEngine, GameViewModel, AdManager, and UserRepository without replacing any core engine.
 */
object SmartGameIntelligenceEngine {

    private var memory: PlayerBehaviourMemory = PlayerBehaviourMemory()
    private var difficultyManager: FairDifficultyManager = FairDifficultyManager()
    private var adController: SmartAdController = SmartAdController(memory)
    private var sessionIntelligence: SessionIntelligence = SessionIntelligence(memory)
    private var quitDetector: MidLevelQuitDetector = MidLevelQuitDetector(memory)
    private var rewardBalancer: RewardBalancer = RewardBalancer(memory)
    private val performanceMonitor: PerformanceMonitor = PerformanceMonitor()
    private val fairnessAnalytics: PlayerFairnessAnalytics = PlayerFairnessAnalytics()
    private val momentumEngine: CascadeComboMomentumEngine = CascadeComboMomentumEngine()
    private val stuckDetector: StuckPlayerDetector = StuckPlayerDetector()

    private var flags: AlgorithmFlags = AlgorithmFlags()
    private var lastAdjustment: FairDifficultyAdjustment = FairDifficultyAdjustment()
    private var lastBoardValidation: BoardValidationResult? = null
    private var lastBoosterSuggestion: BoosterSuggestion? = null
    private var lastComebackOffer: ComebackOffer? = null
    private var lastAdEligibilitySummary: String = "Win-only (Eligible)"
    private var lastTacticalMoveSummary: String = "Pending"
    private var lastColorBalanceScore: Float = 1f
    @Volatile
    private var activeBoardValidatorProvider: (() -> BoardValidationResult?)? = null
    private var initialized: Boolean = false

    // Triple-D developer debug panel activation tracker (3 presses within 2000 ms)
    private val dKeyPressTimestamps = ArrayDeque<Long>()
    const val TRIPLE_D_WINDOW_MS = 2000L

    private val _uiState = MutableStateFlow(SmartIntelligenceUiState())
    val uiState: StateFlow<SmartIntelligenceUiState> = _uiState.asStateFlow()

    fun initialize(context: Context) {
        if (!initialized) {
            memory = PlayerBehaviourMemory.fromContext(context)
            adController = SmartAdController(memory)
            sessionIntelligence = SessionIntelligence(memory)
            quitDetector = MidLevelQuitDetector(memory)
            rewardBalancer = RewardBalancer(memory)
            initialized = true
        }
        onAppForegrounded()
    }

    /**
     * Allows pure-JVM tests to inject an isolated in-memory store with deterministic clock.
     */
    internal fun resetForTesting(
        customMemory: PlayerBehaviourMemory = PlayerBehaviourMemory(),
        customConfig: DifficultyConfig = DifficultyConfig()
    ) {
        memory = customMemory
        difficultyManager = FairDifficultyManager(customConfig)
        adController = SmartAdController(memory)
        sessionIntelligence = SessionIntelligence(memory)
        quitDetector = MidLevelQuitDetector(memory)
        rewardBalancer = RewardBalancer(memory)
        performanceMonitor.reset()
        fairnessAnalytics.reset()
        momentumEngine.resetForLevel()
        stuckDetector.resetForLevel()
        flags = AlgorithmFlags()
        lastAdjustment = FairDifficultyAdjustment()
        lastBoardValidation = null
        lastBoosterSuggestion = null
        lastComebackOffer = null
        lastTacticalMoveSummary = "Pending"
        lastColorBalanceScore = 1f
        activeBoardValidatorProvider = null
        dKeyPressTimestamps.clear()
        initialized = true
        refreshState()
    }

    fun onAppForegrounded(nowMs: Long = System.currentTimeMillis()) {
        if (flags.sessionIntelligenceEnabled) {
            val offer = sessionIntelligence.onSessionStarted(nowMs)
            if (offer != null) {
                lastComebackOffer = offer
            }
        }
        refreshState(nowMs = nowMs)
    }

    fun onAppBackgrounded(nowMs: Long = System.currentTimeMillis()) {
        if (flags.sessionIntelligenceEnabled) {
            sessionIntelligence.onSessionEnded(nowMs)
        }
        refreshState(nowMs = nowMs)
    }

    /**
     * Developer-only restriction: debug panel is NEVER exposed to regular Play Store players.
     */
    fun isDeveloperDebugAllowed(
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        userEmail: String? = null
    ): Boolean {
        if (isDebugBuild) return true
        return AdminAuthManager.isOwnerOrAdmin(userEmail)
    }

    /**
     * Triple-D activation handler: returns true when D is pressed 3 times within 2 seconds
     * AND developer debug access is authorized.
     */
    fun handleDebugKeyPress(
        keyChar: Char,
        nowMs: Long = System.currentTimeMillis(),
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        userEmail: String? = null
    ): Boolean {
        if (!isDeveloperDebugAllowed(isDebugBuild, userEmail)) {
            dKeyPressTimestamps.clear()
            return false
        }
        if (keyChar.lowercaseChar() != 'd') {
            dKeyPressTimestamps.clear()
            return false
        }
        while (dKeyPressTimestamps.isNotEmpty() && (nowMs - dKeyPressTimestamps.first()) > TRIPLE_D_WINDOW_MS) {
            dKeyPressTimestamps.removeFirst()
        }
        dKeyPressTimestamps.addLast(nowMs)
        if (dKeyPressTimestamps.size >= 3) {
            dKeyPressTimestamps.clear()
            toggleDebugPanel(isDebugBuild = isDebugBuild, userEmail = userEmail)
            return true
        }
        return false
    }

    fun setDebugPanelVisible(
        visible: Boolean,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        userEmail: String? = null
    ) {
        val allowedVisible = visible && isDeveloperDebugAllowed(isDebugBuild, userEmail)
        _uiState.value = _uiState.value.copy(isDebugPanelVisible = allowedVisible)
        if (allowedVisible) refreshState()
    }

    fun toggleDebugPanel(
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        userEmail: String? = null
    ) {
        setDebugPanelVisible(!_uiState.value.isDebugPanelVisible, isDebugBuild, userEmail)
    }

    fun updateAlgorithmFlags(transform: (AlgorithmFlags) -> AlgorithmFlags) {
        flags = transform(flags)
        refreshState()
    }

    fun predictCurrentPlayer(profile: UserProfile? = null, nowMs: Long = System.currentTimeMillis()): PlayerValuePrediction {
        val snap = memory.snapshot(nowMs)
        val basePrediction = if (flags.playerPredictionEnabled) {
            PlayerValuePredictor.predictPlayerValue(
                PlayerValueInput(
                    country = profile?.countryCode?.ifBlank { Locale.getDefault().country },
                    device = Build.MODEL,
                    daysSinceInstall = snap.daysSinceInstall,
                    adsWatched24h = snap.adsWatched24h,
                    avgSession = snap.averageSessionDurationSec / 60.0,
                    failsInRow = snap.recentFailureStreak,
                    reviveRate = snap.reviveAcceptanceRate,
                    recentWinStreak = snap.recentWinStreak,
                    midLevelQuits = snap.midLevelQuitCount,
                    hoursSinceLastActive = snap.lastAbsenceHours.toDouble(),
                    hasActivePurchases = (profile?.totalPurchasesCount ?: 0) > 0 || (profile?.isVipActive == true)
                )
            )
        } else {
            PlayerValuePrediction(
                valueScore = 50,
                churnRisk = 25,
                playerSegment = PlayerSegment.CASUAL_PLAYER,
                recommendedDifficulty = RecommendedDifficulty.BALANCED,
                boosterRecommendation = "Prediction paused",
                adEligibility = true,
                retentionOpportunity = "Standard",
                explanation = "Prediction algorithm disabled in debug settings"
            )
        }

        val overrideChurn = memory.simulatedChurnRiskOverride
        return if (overrideChurn != null) {
            val clamped = overrideChurn.coerceIn(0, 100)
            basePrediction.copy(
                churnRisk = clamped,
                playerSegment = if (clamped >= 68) PlayerSegment.AT_RISK_PLAYER else basePrediction.playerSegment,
                adEligibility = clamped < 75,
                explanation = "${basePrediction.explanation} [DEBUG churnOverride=$clamped]"
            )
        } else {
            basePrediction
        }
    }

    /**
     * Called right before a level board is generated (pre-display).
     * Returns the FairDifficultyAdjustment and whether a genuine match-4 recovery should be prepared.
     */
    fun prepareLevelStart(
        levelId: Int,
        profile: UserProfile? = null,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<FairDifficultyAdjustment, Boolean> {
        memory.recordLevelStart(nowMs)
        LevelRecoveryEngine.markLevelActive(levelId)
        momentumEngine.resetForLevel()
        stuckDetector.resetForLevel()
        lastBoosterSuggestion = null
        lastTacticalMoveSummary = "Analyzing..."
        lastColorBalanceScore = 1f

        val snap = memory.snapshot(nowMs)
        val isComeback = snap.lastAbsenceHours >= ComebackIntelligence.HOURS_3_DAYS
        val adjustment = if (flags.fairDifficultyEnabled) {
            difficultyManager.evaluateAdjustment(
                levelId = levelId,
                consecutiveFailures = snap.recentFailureStreak,
                consecutiveWins = snap.recentWinStreak,
                currentSessionDurationSec = snap.currentSessionDurationSec,
                shortSessionBoostAlreadyUsed = snap.shortSessionBoostUsedThisSession,
                isReturningComeback = isComeback,
                recentHistory = memory.getRecentDifficultyHistory()
            )
        } else {
            FairDifficultyAdjustment(reason = "FairDifficultyManager disabled in debug settings")
        }

        if (adjustment.mode == DifficultyAdjustmentMode.EASIER_SHORT_SESSION) {
            memory.markShortSessionBoostUsed()
        }
        memory.recordDifficultyAdjustment(adjustment.mode)
        lastAdjustment = adjustment

        val preferMatch4 = flags.midLevelQuitRecoveryEnabled && quitDetector.isRecoveryArmed()
        refreshState(profile = profile, nowMs = nowMs)
        return adjustment to preferMatch4
    }

    fun recordBoardGenerated(
        validation: BoardValidationResult,
        elapsedMs: Long,
        match4Requested: Boolean
    ) {
        lastBoardValidation = validation
        memory.recordBoardPatternHash(validation.patternHash)
        performanceMonitor.recordBoardGeneration(
            elapsedMs = elapsedMs,
            attempts = validation.attemptsUsed,
            usedFallback = validation.usedSafeFallback
        )
        fairnessAnalytics.recordAdjustment(
            adjustment = lastAdjustment,
            match4Prepared = match4Requested && validation.hasMatch4Opportunity
        )
        refreshState()
    }

    fun getRecentBoardPatternHashes(): Set<Int> = memory.getRecentBoardPatternHashes()

    fun isBoardValidationEnabled(): Boolean = flags.boardValidationEnabled

    fun recordMoveResult(producedMatch: Boolean) {
        stuckDetector.recordSwapAttempt(producedMatch)
        if (producedMatch) {
            memory.recordSuccessfulMove()
        } else {
            memory.recordUnsuccessfulMove()
            refreshState()
        }
    }

    /**
     * Called by GameEngine once a move and all resulting cascades/refills have settled on the board.
     * Updates Combo Momentum, Move Efficiency, Tactical Best Move summary, and Color Balance telemetry.
     */
    fun recordSettledMove(
        board: List<List<Cell>>,
        level: LevelConfig,
        cascadeDepth: Int,
        objectiveDelta: Int,
        remainingObjective: Int,
        movesLeft: Int,
        totalLevelObjective: Int,
        maxMoves: Int
    ): MomentumTelemetry {
        val telemetry = momentumEngine.recordSettledMove(
            cascadeDepth = cascadeDepth,
            objectiveDelta = objectiveDelta,
            remainingObjective = remainingObjective,
            movesLeft = movesLeft,
            totalLevelObjective = totalLevelObjective,
            maxMoves = maxMoves
        )
        updateBoardTacticalTelemetry(board, level)
        refreshState()
        return telemetry
    }

    fun updateBoardTacticalTelemetry(board: List<List<Cell>>, level: LevelConfig) {
        if (board.isEmpty()) return
        val topMove = SmartMoveHintAnalyzer.findBestTacticalMove(board, level)
        lastTacticalMoveSummary = if (topMove != null) {
            "${topMove.tacticalReason} (score ${topMove.score})"
        } else {
            "No legal move"
        }
        val balance = DynamicColorDistributionBalancer.analyzeBoardDistribution(
            board = board,
            level = level,
            easyMatchDeltaPercent = lastAdjustment.easyMatchDeltaPercent
        )
        lastColorBalanceScore = balance.balanceScore
    }

    fun computeAdaptiveHintDelayMs(movesLeft: Int): Long {
        return stuckDetector.computeAdaptiveHintDelayMs(
            movesLeft = movesLeft,
            momentumState = momentumEngine.snapshot().state
        )
    }

    fun getActiveEasyMatchDeltaPercent(): Float = lastAdjustment.easyMatchDeltaPercent

    fun getMomentumTelemetry(): MomentumTelemetry = momentumEngine.snapshot()

    fun registerActiveBoardValidator(provider: (() -> BoardValidationResult?)?) {
        activeBoardValidatorProvider = provider
    }

    fun validateLiveActiveBoard(profile: UserProfile? = null): BoardValidationResult? {
        val live = activeBoardValidatorProvider?.invoke()
        if (live != null) {
            lastBoardValidation = live
        }
        refreshState(profile)
        return live ?: lastBoardValidation
    }

    fun recordBoosterUsed() {
        memory.recordBoosterUsed()
        lastBoosterSuggestion = null
        refreshState()
    }

    fun evaluateBoosterHint(
        level: LevelConfig,
        board: List<List<Cell>>,
        score: Int,
        objectiveProgress: Int,
        movesLeft: Int,
        profile: UserProfile
    ): BoosterSuggestion? {
        updateBoardTacticalTelemetry(board, level)
        if (!flags.boosterRecommendationsEnabled) {
            lastBoosterSuggestion = null
            refreshState(profile)
            return null
        }
        val legalMoves = BoardQualityValidator.findAllLegalMoves(board).size
        val suggestion = BoosterRecommendationEngine.recommendBooster(
            level = level,
            board = board,
            score = score,
            objectiveProgress = objectiveProgress,
            movesLeft = movesLeft,
            legalMoveCount = legalMoves,
            profile = profile
        )
        lastBoosterSuggestion = suggestion
        refreshState(profile)
        return suggestion
    }

    fun dismissBoosterSuggestion() {
        lastBoosterSuggestion = null
        refreshState()
    }

    fun onLevelCompleted(nowMs: Long = System.currentTimeMillis()) {
        memory.recordLevelWin(nowMs)
        LevelRecoveryEngine.markLevelFinished()
        lastBoosterSuggestion = null
        refreshState(nowMs = nowMs)
    }

    fun onLevelFailed(nowMs: Long = System.currentTimeMillis()) {
        memory.recordLevelFailure(nowMs)
        LevelRecoveryEngine.markLevelFinished()
        lastBoosterSuggestion = null
        refreshState(nowMs = nowMs)
    }

    fun onMidLevelQuit(nowMs: Long = System.currentTimeMillis()): Boolean {
        val armed = if (flags.midLevelQuitRecoveryEnabled) {
            quitDetector.recordMidLevelQuit(nowMs)
        } else {
            false
        }
        LevelRecoveryEngine.markLevelFinished()
        lastBoosterSuggestion = null
        refreshState(nowMs = nowMs)
        return armed
    }

    fun evaluateInterstitial(
        levelId: Int,
        outcome: LevelOutcome,
        isBoardAnimating: Boolean,
        isCollectingReward: Boolean,
        hasRemoveAdsOrVip: Boolean,
        profile: UserProfile? = null,
        nowMs: Long = System.currentTimeMillis()
    ): InterstitialEligibilityDecision {
        val prediction = predictCurrentPlayer(profile, nowMs)
        val antiFrustration = AntiFrustrationEngine.assess(memory.snapshot(nowMs), memory.getRecentDifficultyHistory())
        val decision = if (flags.smartAdTimingEnabled) {
            adController.evaluateInterstitial(
                levelId = levelId,
                outcome = outcome,
                isBoardAnimating = isBoardAnimating,
                isCollectingReward = isCollectingReward,
                hasRemoveAdsOrVip = hasRemoveAdsOrVip,
                churnRisk = prediction.churnRisk,
                antiFrustrationReduceAds = flags.antiFrustrationEnabled && antiFrustration.shouldReduceAdPressure,
                nowMs = nowMs
            )
        } else {
            InterstitialEligibilityDecision(outcome == LevelOutcome.WIN && !hasRemoveAdsOrVip, "SmartAdController bypassed in debug")
        }
        lastAdEligibilitySummary = if (decision.allowed) "Eligible (${decision.reason})" else decision.reason
        refreshState(profile, nowMs)
        return decision
    }

    fun recordInterstitialShown(nowMs: Long = System.currentTimeMillis()) {
        adController.recordInterstitialShown(nowMs)
        refreshState(nowMs = nowMs)
    }

    fun evaluateRevive(
        level: LevelConfig,
        score: Int,
        objectiveProgress: Int,
        isRewardedAdAvailable: Boolean,
        revivesUsedThisAttempt: Int,
        profile: UserProfile? = null,
        nowMs: Long = System.currentTimeMillis()
    ): ReviveEligibilityDecision {
        val isOneMoveAway = BoosterRecommendationEngine.isOneMoveAwayFromWinning(level, score, objectiveProgress)
        val prediction = predictCurrentPlayer(profile, nowMs)
        val decision = adController.evaluateRevive(
            isOneMoveAwayFromWinning = isOneMoveAway,
            churnRisk = prediction.churnRisk,
            isRewardedAdAvailable = isRewardedAdAvailable,
            supportsLegitimateExtraMoveRevive = true,
            revivesUsedThisAttempt = revivesUsedThisAttempt
        )
        refreshState(profile, nowMs)
        return decision
    }

    fun recordReviveOffered() {
        adController.recordReviveOffered()
        refreshState()
    }

    fun recordReviveAccepted(nowMs: Long = System.currentTimeMillis()) {
        adController.recordReviveAccepted(nowMs)
        refreshState(nowMs = nowMs)
    }

    fun recordReviveDeclined(): Int {
        val cooldown = adController.recordReviveDeclined()
        refreshState()
        return cooldown
    }

    fun claimComebackReward(nowMs: Long = System.currentTimeMillis()): Pair<ComebackOffer?, RewardGrantResult?> {
        val offer = lastComebackOffer ?: sessionIntelligence.evaluateCurrentComebackOffer(nowMs) ?: return null to null
        val result = rewardBalancer.tryClaimComebackReward(offer, nowMs)
        if (result.granted) {
            lastComebackOffer = offer.copy(isClaimed = true)
        }
        refreshState(nowMs = nowMs)
        return offer to result
    }

    fun dismissComebackBanner() {
        lastComebackOffer = null
        refreshState()
    }

    fun validateActiveBoardForDebug(board: List<List<Cell>>, level: LevelConfig): BoardValidationResult {
        val seed = lastBoardValidation?.boardSeed ?: 0L
        val validation = BoardQualityValidator.validateBoard(board, level, boardSeed = seed)
        lastBoardValidation = validation
        refreshState()
        return validation
    }

    // --- Developer Debug Simulation Actions (strictly blocked for normal users) ---

    fun debugResetStats(isDebugBuild: Boolean = BuildConfig.DEBUG, userEmail: String? = null) {
        if (!isDeveloperDebugAllowed(isDebugBuild, userEmail)) return
        memory.resetTestStats()
        performanceMonitor.reset()
        fairnessAnalytics.reset()
        momentumEngine.resetForLevel()
        stuckDetector.resetForLevel()
        lastAdjustment = FairDifficultyAdjustment()
        lastBoosterSuggestion = null
        lastComebackOffer = null
        lastTacticalMoveSummary = "Pending"
        lastColorBalanceScore = 1f
        refreshState()
    }

    fun debugSimulateFailure(isDebugBuild: Boolean = BuildConfig.DEBUG, userEmail: String? = null) {
        if (!isDeveloperDebugAllowed(isDebugBuild, userEmail)) return
        memory.recordLevelFailure()
        refreshState()
    }

    fun debugSimulateWin(isDebugBuild: Boolean = BuildConfig.DEBUG, userEmail: String? = null) {
        if (!isDeveloperDebugAllowed(isDebugBuild, userEmail)) return
        memory.recordLevelWin()
        refreshState()
    }

    fun debugSimulateReturningPlayer(daysAway: Long = 3L, isDebugBuild: Boolean = BuildConfig.DEBUG, userEmail: String? = null) {
        if (!isDeveloperDebugAllowed(isDebugBuild, userEmail)) return
        val hours = daysAway * 24L
        memory.simulatedAbsenceHoursOverride = hours
        lastComebackOffer = ComebackIntelligence.evaluateComebackOffer(
            absenceHours = hours,
            previousActiveTimestampMs = System.currentTimeMillis() - hours * 3_600_000L,
            memory = memory
        )
        refreshState()
    }

    fun debugSimulateHighChurnRisk(isDebugBuild: Boolean = BuildConfig.DEBUG, userEmail: String? = null) {
        if (!isDeveloperDebugAllowed(isDebugBuild, userEmail)) return
        memory.simulatedChurnRiskOverride = 85
        refreshState()
    }

    fun debugTestReviveCooldown(isDebugBuild: Boolean = BuildConfig.DEBUG, userEmail: String? = null) {
        if (!isDeveloperDebugAllowed(isDebugBuild, userEmail)) return
        memory.recordReviveDeclined()
        memory.recordReviveDeclined()
        refreshState()
    }

    fun refreshState(profile: UserProfile? = null, nowMs: Long = System.currentTimeMillis()) {
        val snap = memory.snapshot(nowMs)
        val prediction = predictCurrentPlayer(profile, nowMs)
        val antiFrustration = AntiFrustrationEngine.assess(snap, memory.getRecentDifficultyHistory())
        val validation = lastBoardValidation
        val validationLabel = when {
            validation == null -> "Pending board load"
            validation.isValid && validation.usedSafeFallback -> "Valid (Safe Fallback, ${validation.legalMoveCount} moves)"
            validation.isValid -> "Valid (${validation.legalMoveCount} moves, match4=${validation.hasMatch4Opportunity})"
            else -> "Invalid (${validation.issues.joinToString()})"
        }
        val comebackLabel = when {
            lastComebackOffer == null -> "None (away ${snap.lastAbsenceHours}h)"
            lastComebackOffer!!.isClaimed -> "Claimed (${lastComebackOffer!!.tier.name})"
            else -> "Ready: ${lastComebackOffer!!.tier.name}"
        }

        val momentum = momentumEngine.snapshot()
        val debugSnap = SmartIntelligenceDebugSnapshot(
            valueScore = prediction.valueScore,
            churnRisk = prediction.churnRisk,
            playerSegment = prediction.playerSegment,
            difficultyMode = lastAdjustment.mode,
            consecutiveFailures = snap.recentFailureStreak,
            consecutiveWins = snap.recentWinStreak,
            reviveDeclineCount = snap.reviveDeclineStreak,
            reviveCooldownLevels = snap.reviveCooldownLevelsRemaining,
            boosterRecommendation = lastBoosterSuggestion?.message ?: prediction.boosterRecommendation,
            easyMatchAdjustmentPercent = lastAdjustment.easyMatchDeltaPercent * 100f,
            extraMoves = lastAdjustment.extraMoves,
            legalMovesCount = validation?.legalMoveCount ?: 0,
            boardSeed = validation?.boardSeed ?: 0L,
            boardValidationStatus = validationLabel,
            adEligibility = lastAdEligibilitySummary,
            interstitialFrequencyCounter = snap.winsSinceLastInterstitial,
            comebackRewardStatus = comebackLabel,
            midLevelQuitCounter = snap.midLevelQuitCount,
            antiFrustrationScore = antiFrustration.frustrationScore,
            performance = performanceMonitor.snapshot(),
            fairness = fairnessAnalytics.snapshot(),
            flags = flags,
            bestTacticalMoveSummary = lastTacticalMoveSummary,
            momentumState = "${momentum.state.name} (peak ${momentum.peakCascadeDepth}x)",
            moveEfficiencyPercent = (momentum.moveEfficiencyRatio * 100f).toInt().coerceIn(0, 300),
            colorBalancePercent = (lastColorBalanceScore * 100f).toInt().coerceIn(0, 100),
            consecutiveInvalidSwaps = stuckDetector.consecutiveInvalidCount(),
            activeRefillBiasPercent = lastAdjustment.easyMatchDeltaPercent * 100f
        )

        _uiState.value = _uiState.value.copy(
            prediction = prediction,
            activeFairAdjustment = lastAdjustment,
            activeBoosterSuggestion = lastBoosterSuggestion,
            activeComebackOffer = lastComebackOffer?.takeUnless { it.isClaimed },
            lastBoardValidation = validation,
            debugSnapshot = debugSnap
        )
    }
}
