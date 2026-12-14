package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.audio.SoundManager
import com.example.security.AntiCheatManager
import com.example.security.MoveValidationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

class GameEngine {
    private val _board = MutableStateFlow<List<List<Cell>>>(emptyList())
    val board: StateFlow<List<List<Cell>>> = _board.asStateFlow()

    private val _score = MutableStateFlow(0)
    val score: StateFlow<Int> = _score.asStateFlow()

    private val _movesLeft = MutableStateFlow(20)
    val movesLeft: StateFlow<Int> = _movesLeft.asStateFlow()

    private val _gameState = MutableStateFlow(GameState.Idle)
    val gameState: StateFlow<GameState> = _gameState.asStateFlow()

    private val _currentLevel = MutableStateFlow(LevelCatalog.getLevel(1))
    val currentLevel: StateFlow<LevelConfig> = _currentLevel.asStateFlow()

    private val _objectiveProgress = MutableStateFlow(0)
    val objectiveProgress: StateFlow<Int> = _objectiveProgress.asStateFlow()

    private val _comboBadges = MutableStateFlow<List<ComboBadge>>(emptyList())
    val comboBadges: StateFlow<List<ComboBadge>> = _comboBadges.asStateFlow()

    private val _floatingScores = MutableStateFlow<List<FloatingScore>>(emptyList())
    val floatingScores: StateFlow<List<FloatingScore>> = _floatingScores.asStateFlow()

    private val _particles = MutableStateFlow<List<Particle>>(emptyList())
    val particles: StateFlow<List<Particle>> = _particles.asStateFlow()

    private val _blastEffects = MutableStateFlow<List<BlastEffect>>(emptyList())
    val blastEffects: StateFlow<List<BlastEffect>> = _blastEffects.asStateFlow()

    private val _shakeIntensity = MutableStateFlow(0f)
    val shakeIntensity: StateFlow<Float> = _shakeIntensity.asStateFlow()

    private val _hintCandies = MutableStateFlow<List<GridPosition>>(emptyList())
    val hintCandies: StateFlow<List<GridPosition>> = _hintCandies.asStateFlow()

    private val _suggestedMove = MutableStateFlow<Pair<GridPosition, GridPosition>?>(null)
    val suggestedMove: StateFlow<Pair<GridPosition, GridPosition>?> = _suggestedMove.asStateFlow()

    private val _clearingPositions = MutableStateFlow<Set<GridPosition>>(emptySet())
    val clearingPositions: StateFlow<Set<GridPosition>> = _clearingPositions.asStateFlow()

    private val _activeBooster = MutableStateFlow(BoosterType.None)
    val activeBooster: StateFlow<BoosterType> = _activeBooster.asStateFlow()

    private var candyIdCounter = 0
    private var effectIdCounter = 0L
    private val engineScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var lastStateChangeTimestamp: Long = System.currentTimeMillis()
    private var width = 8
    private var height = 8
    private var comboCount = 0
    private var hintJob: Job? = null
    private var activeTightDropBias: Float = 0f
    private var activeFairEasyDeltaPercent: Float = 0f
    private var preMoveObjectiveUnits: Int = 0

    private var lastBoardSeed: Long = 0L

    fun loadLevel(
        levelId: Int,
        bonusMoves: Int = 0,
        seedStarterStriped: Boolean = false,
        difficultyProfile: DynamicDifficultyProfile? = null,
        fairAdjustment: com.example.intelligence.FairDifficultyAdjustment? = null,
        preferMatch4Recovery: Boolean = false
    ) {
        val baseConfig = LevelCatalog.getLevel(levelId)
        val adaptiveConfig = if (difficultyProfile != null) {
            AdaptiveDifficultyDirector.applyDifficultyToLevelConfig(baseConfig, difficultyProfile)
        } else {
            baseConfig
        }
        val config = if (fairAdjustment != null && fairAdjustment.extraMoves > 0) {
            com.example.intelligence.FairDifficultyManager().applyMoveAllowance(adaptiveConfig, fairAdjustment)
        } else {
            adaptiveConfig
        }
        activeTightDropBias = difficultyProfile?.tightDropBias?.coerceIn(0f, 0.45f) ?: 0f
        activeFairEasyDeltaPercent = fairAdjustment?.easyMatchDeltaPercent?.coerceIn(-0.10f, 0.15f) ?: 0f
        _currentLevel.value = config
        width = 8
        height = 10
        val extraBonus = if (difficultyProfile != null) 0 else bonusMoves.coerceAtLeast(0)
        _movesLeft.value = (config.maxMoves + extraBonus).coerceAtLeast(1)
        _score.value = 0
        _objectiveProgress.value = 0
        preMoveObjectiveUnits = 0
        _gameState.value = GameState.Idle
        _comboBadges.value = emptyList()
        _floatingScores.value = emptyList()
        _particles.value = emptyList()
        _blastEffects.value = emptyList()
        _clearingPositions.value = emptySet()
        _activeBooster.value = BoosterType.None

        // Pre-display board quality validation & predictive candidate evaluation
        val genStartMs = System.currentTimeMillis()
        val baseBoard = if (com.example.intelligence.SmartGameIntelligenceEngine.isBoardValidationEnabled()) {
            val seed = (levelId.toLong() * 1_000_003L) xor System.nanoTime()
            val generated = com.example.intelligence.BoardQualityValidator.generateValidatedBoard(
                config = config,
                rows = height,
                cols = width,
                baseSeed = seed,
                easyMatchDeltaPercent = activeFairEasyDeltaPercent,
                preferMatch4Opportunity = preferMatch4Recovery,
                recentPatternHashes = com.example.intelligence.SmartGameIntelligenceEngine.getRecentBoardPatternHashes(),
                nextCandyId = { ++candyIdCounter }
            )
            lastBoardSeed = generated.validation.boardSeed
            com.example.intelligence.SmartGameIntelligenceEngine.recordBoardGenerated(
                validation = generated.validation,
                elapsedMs = System.currentTimeMillis() - genStartMs,
                match4Requested = preferMatch4Recovery
            )
            generated.board
        } else {
            createMatchFreeBoard(config)
        }

        val shouldSeedStriped = seedStarterStriped || (difficultyProfile?.seedStarterStriped == true)
        val initialBoard = if (shouldSeedStriped) {
            injectStarterStripedCandy(baseBoard)
        } else {
            baseBoard
        }
        _board.value = initialBoard
        com.example.intelligence.SmartGameIntelligenceEngine.updateBoardTacticalTelemetry(initialBoard, config)
        _suggestedMove.value = findBestMove(initialBoard, config, preferSpecial = shouldSeedStriped)
        resetHintTimer()
    }

    /**
     * Read-only validation of the active board for developer telemetry (never mutates displayed board).
     */
    fun validateActiveBoard(): com.example.intelligence.BoardValidationResult {
        return com.example.intelligence.BoardQualityValidator.validateBoard(
            board = _board.value,
            config = _currentLevel.value,
            boardSeed = lastBoardSeed
        )
    }

    private fun injectStarterStripedCandy(board: List<List<Cell>>): List<List<Cell>> {
        val mutable = board.map { it.toMutableList() }
        val preferredCoords = listOf(
            GridPosition(height / 2, width / 2),
            GridPosition(height / 2, width / 2 - 1),
            GridPosition(height / 2 - 1, width / 2),
            GridPosition(3, 3),
            GridPosition(4, 4),
            GridPosition(5, 3)
        )
        val target = preferredCoords.firstOrNull { pos ->
            pos.row in 0 until height &&
                pos.col in 0 until width &&
                mutable[pos.row][pos.col].obstacle == ObstacleType.None &&
                mutable[pos.row][pos.col].candy != null
        } ?: (0 until height).flatMap { r ->
            (0 until width).map { c -> GridPosition(r, c) }
        }.firstOrNull { pos ->
            mutable[pos.row][pos.col].obstacle == ObstacleType.None &&
                mutable[pos.row][pos.col].candy != null
        }

        if (target != null) {
            val cell = mutable[target.row][target.col]
            val candy = cell.candy
            if (candy != null) {
                mutable[target.row][target.col] = cell.copy(
                    candy = candy.copy(specialType = SpecialType.RocketRow)
                )
            }
        }
        return mutable.map { it.toList() }
    }

    fun setGameState(state: GameState) {
        _gameState.value = state
    }

    private fun createMatchFreeBoard(config: LevelConfig): List<List<Cell>> {
        val jellySet = config.initialJellyPositions.toSet()
        val iceSet = config.initialIcePositions.toSet()
        val chocSet = config.initialChocolatePositions.toSet()

        val standardTypes = listOf(
            CandyType.Strawberry,
            CandyType.Lemon,
            CandyType.Blueberry,
            CandyType.Grape,
            CandyType.Orange,
            CandyType.Mint
        )

        val grid = Array(height) { r ->
            Array(width) { c ->
                val pos = GridPosition(r, c)
                val isChoc = chocSet.contains(pos)
                val isIce = iceSet.contains(pos)
                val hasJelly = jellySet.contains(pos)

                Cell(
                    position = pos,
                    candy = null,
                    obstacle = when {
                        isChoc -> ObstacleType.Chocolate
                        isIce -> ObstacleType.Ice
                        else -> ObstacleType.None
                    },
                    jellyCount = if (hasJelly) 1 else 0
                )
            }
        }

        // Fill candies single-pass avoiding 3-in-a-row matches
        for (r in 0 until height) {
            for (c in 0 until width) {
                if (grid[r][c].obstacle == ObstacleType.Chocolate) continue

                val excludedTypes = mutableSetOf<CandyType>()
                // Check horizontal match (left 2 cells)
                if (c >= 2) {
                    val left1 = grid[r][c - 1].candy?.type
                    val left2 = grid[r][c - 2].candy?.type
                    if (left1 != null && left1 == left2) {
                        excludedTypes.add(left1)
                    }
                }
                // Check vertical match (top 2 cells)
                if (r >= 2) {
                    val up1 = grid[r - 1][c].candy?.type
                    val up2 = grid[r - 2][c].candy?.type
                    if (up1 != null && up1 == up2) {
                        excludedTypes.add(up1)
                    }
                }

                val availableTypes = standardTypes.filterNot { excludedTypes.contains(it) }
                val chosenType = if (availableTypes.isNotEmpty()) {
                    availableTypes[Random.nextInt(availableTypes.size)]
                } else {
                    standardTypes[Random.nextInt(standardTypes.size)]
                }

                grid[r][c] = grid[r][c].copy(
                    candy = Candy(
                        id = ++candyIdCounter,
                        type = chosenType,
                        specialType = SpecialType.None
                    )
                )
            }
        }

        val resultBoard = grid.map { it.toList() }
        // Ensure at least one valid move exists right off the bat with zero initial matches
        if (!hasAnyValidMove(resultBoard) || findMatchGroups(resultBoard).isNotEmpty()) {
            for (attempt in 0 until 50) {
                val candidateGrid = List(height) { r ->
                    MutableList(width) { c -> grid[r][c].copy() }
                }
                for (r in 0 until height) {
                    for (c in 0 until width) {
                        if (candidateGrid[r][c].obstacle == ObstacleType.Chocolate) continue
                        val excluded = mutableSetOf<CandyType>()
                        if (c >= 2) {
                            val l1 = candidateGrid[r][c - 1].candy?.type
                            val l2 = candidateGrid[r][c - 2].candy?.type
                            if (l1 != null && l1 == l2) excluded.add(l1)
                        }
                        if (r >= 2) {
                            val u1 = candidateGrid[r - 1][c].candy?.type
                            val u2 = candidateGrid[r - 2][c].candy?.type
                            if (u1 != null && u1 == u2) excluded.add(u1)
                        }
                        val avail = standardTypes.filterNot { excluded.contains(it) }
                        val chosen = if (avail.isNotEmpty()) avail[Random.nextInt(avail.size)] else standardTypes.random()
                        candidateGrid[r][c] = candidateGrid[r][c].copy(
                            candy = Candy(id = ++candyIdCounter, type = chosen, specialType = SpecialType.None)
                        )
                    }
                }
                val candidateBoard = candidateGrid.map { it.toList() }
                if (findMatchGroups(candidateBoard).isEmpty() && hasAnyValidMove(candidateBoard)) {
                    return candidateBoard
                }
            }
        }
        return resultBoard
    }

    fun setActiveBooster(booster: BoosterType) {
        if (_activeBooster.value == booster) {
            _activeBooster.value = BoosterType.None
        } else {
            _activeBooster.value = booster
        }
    }

    fun onCellClicked(pos: GridPosition) {
        val booster = _activeBooster.value
        if (booster == BoosterType.None || _gameState.value != GameState.Idle) return

        when (booster) {
            BoosterType.Hammer -> {
                applyHammer(pos)
            }
            BoosterType.ColorBlast -> {
                val candy = _board.value[pos.row][pos.col].candy
                if (candy != null && candy.type != CandyType.RainbowBomb) {
                    applyColorBlast(candy.type)
                }
            }
            BoosterType.MagicWand -> {
                applyMagicWand(pos)
            }
            else -> {}
        }
        _activeBooster.value = BoosterType.None
    }

    fun applyMagicWand(center: GridPosition) {
        engineScope.launch {
            _gameState.value = GameState.SpecialAction
            SoundManager.playBooster()
            triggerScreenShake(10f)

            val b = _board.value.map { it.toMutableList() }.toMutableList()

            // Turn center into RainbowBomb
            b[center.row][center.col] = b[center.row][center.col].copy(
                candy = Candy(candyIdCounter++, CandyType.RainbowBomb, SpecialType.Rainbow),
                obstacle = ObstacleType.None
            )

            // Turn surrounding cells into explosive wrapped candies and rockets
            val deltas = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1, -1 to -1, 1 to 1, -1 to 1, 1 to -1)
            for ((dr, dc) in deltas) {
                val nr = center.row + dr
                val nc = center.col + dc
                if (nr in 0 until height && nc in 0 until width) {
                    val rndType = listOf(CandyType.Strawberry, CandyType.Lemon, CandyType.Blueberry, CandyType.Grape, CandyType.Orange, CandyType.Mint).random()
                    val rndSpecial = listOf(SpecialType.Bomb, SpecialType.RocketRow, SpecialType.RocketCol).random()
                    b[nr][nc] = b[nr][nc].copy(
                        candy = Candy(candyIdCounter++, rndType, rndSpecial),
                        obstacle = ObstacleType.None
                    )
                    spawnParticles(nr, nc, Color(0xFFE040FB), 15)
                }
            }

            spawnParticles(center.row, center.col, Color(0xFF00E5FF), 35)
            spawnFloatingScore(center.row, center.col, "+2500 🪄 MAGIC WAND!", Color(0xFF00E5FF))
            _score.value += 2500
            _board.value = b.map { it.toList() }

            delay(350)
            applyCascadesAndRefill(b)
        }
    }

    fun applyCosmicBlast() {
        engineScope.launch {
            _gameState.value = GameState.SpecialAction
            SoundManager.playRainbowBlast()
            triggerScreenShake(16f)

            val b = _board.value.map { it.toMutableList() }.toMutableList()

            // Destroy all obstacles on the entire board
            for (r in 0 until height) {
                for (c in 0 until width) {
                    val cell = b[r][c]
                    if (cell.obstacle != ObstacleType.None || cell.jellyCount > 0) {
                        damageCell(b, GridPosition(r, c), isDirectMatch = true)
                    }
                }
            }

            // Clear cross pattern across entire board
            val midR = height / 2
            val midC = width / 2
            spawnBlastEffect(BlastEffectType.RainbowWave, midR, midC, Color(0xFFFF4081))
            spawnBlastEffect(BlastEffectType.MegaCrossBeam, midR, midC, Color(0xFF00E5FF))
            for (c in 0 until width) {
                damageCell(b, GridPosition(midR, c), isDirectMatch = true)
                spawnParticles(midR, c, Color(0xFF00E5FF), 10)
            }
            for (r in 0 until height) {
                damageCell(b, GridPosition(r, midC), isDirectMatch = true)
                spawnParticles(r, midC, Color(0xFFFF4081), 10)
            }

            spawnFloatingScore(midR, midC, "+5000 🌌 COSMIC BLAST!", Color(0xFFFFD700))
            _score.value += 5000
            _board.value = b.map { it.toList() }

            delay(450)
            applyCascadesAndRefill(b)
        }
    }

    fun applyHammer(pos: GridPosition) {
        engineScope.launch {
            _gameState.value = GameState.SpecialAction
            SoundManager.playBooster()
            triggerScreenShake(8f)

            val b = _board.value.map { it.toMutableList() }.toMutableList()
            spawnBlastEffect(BlastEffectType.BombBoom, pos.row, pos.col, Color(0xFFFFD700))
            damageCell(b, pos, isDirectMatch = true)
            spawnParticles(pos.row, pos.col, Color(0xFFFFD700), 25)
            spawnFloatingScore(pos.row, pos.col, "+500 🔨", Color(0xFFFFD700))
            _score.value += 500
            _board.value = b.map { it.toList() }

            delay(250)
            applyCascadesAndRefill(b)
        }
    }

    fun applyShuffle(attemptCount: Int = 0) {
        engineScope.launch {
            lastStateChangeTimestamp = System.currentTimeMillis()
            _gameState.value = GameState.SpecialAction
            SoundManager.playBooster()
            val currentSnapshot = _board.value
            val optimized = com.example.intelligence.SmartShuffleOptimizer.optimizeShuffle(
                board = currentSnapshot,
                level = _currentLevel.value,
                seed = System.nanoTime() + attemptCount * 31L,
                nextCandyId = { ++candyIdCounter }
            )
            val b = optimized.board.map { it.toMutableList() }.toMutableList()
            _board.value = optimized.board
            com.example.intelligence.SmartGameIntelligenceEngine.updateBoardTacticalTelemetry(
                board = optimized.board,
                level = _currentLevel.value
            )
            delay(250)
            val matches = findMatchGroups(b)
            if (matches.isNotEmpty()) {
                comboCount = 0
                processMatches(b, matches, pivotPos = matches.first().positions.first())
            } else {
                _gameState.value = GameState.Idle
                ensureValidMovesExist(b, attemptCount)
                resetHintTimer()
            }
            lastStateChangeTimestamp = System.currentTimeMillis()
        }
    }

    fun applyColorBlast(type: CandyType) {
        engineScope.launch {
            _gameState.value = GameState.SpecialAction
            SoundManager.playRainbowBlast()
            triggerScreenShake(12f)

            val b = _board.value.map { it.toMutableList() }.toMutableList()
            var count = 0
            for (r in 0 until height) {
                for (c in 0 until width) {
                    if (b[r][c].candy?.type == type) {
                        damageCell(b, GridPosition(r, c), isDirectMatch = true)
                        spawnParticles(r, c, getColorForCandy(type), 15)
                        count++
                    }
                }
            }
            val pts = count * 150
            _score.value += pts
            spawnFloatingScore(4, 4, "+$pts 🌈", Color(0xFFFF4081))
            _board.value = b.map { it.toList() }

            delay(350)
            applyCascadesAndRefill(b)
        }
    }

    fun addExtraMoves(count: Int = 5) {
        SoundManager.playBooster()
        _movesLeft.value += count
        if (_gameState.value == GameState.GameOver) {
            _gameState.value = GameState.Idle
            resetHintTimer()
        }
    }

    /**
     * Clutch-save continuation from a Rewarded Ad: awards extra moves and optionally converts
     * an active board candy into a Striped Line Blast so the player feels a thrilling comeback!
     */
    fun grantClutchSaveFromAd(extraMoves: Int = 5, injectStripedBonus: Boolean = true) {
        SoundManager.playBooster()
        _movesLeft.value += extraMoves.coerceAtLeast(1)
        if (injectStripedBonus && _board.value.isNotEmpty()) {
            val updated = injectStarterStripedCandy(_board.value)
            _board.value = updated
            spawnParticles(height / 2, width / 2, Color(0xFFFFD54F), 18)
            showComboBadge("CLUTCH SAVE! +$extraMoves MOVES & STRIPED ⚡", Color(0xFF00E5FF))
        } else {
            showComboBadge("+$extraMoves FREE MOVES! ✨", Color(0xFF00E676))
        }
        if (_gameState.value == GameState.GameOver) {
            _gameState.value = GameState.Idle
        }
        resetHintTimer()
    }

    fun swapCandies(pos1: GridPosition, pos2: GridPosition) {
        val now = System.currentTimeMillis()
        if (_gameState.value != GameState.Idle) {
            // Watchdog: If state has been non-idle for > 2000ms, force recovery to prevent deadlock!
            if (now - lastStateChangeTimestamp > 2000L) {
                _gameState.value = GameState.Idle
            } else {
                return
            }
        }
        if (_movesLeft.value <= 0) {
            checkGameOutcome()
            return
        }

        // Coordinate adjacency check
        val isAdjacent = (abs(pos1.row - pos2.row) == 1 && pos1.col == pos2.col) ||
                         (abs(pos1.col - pos2.col) == 1 && pos1.row == pos2.row)
        if (!isAdjacent) return

        try {
            val b = _board.value.map { it.toMutableList() }.toMutableList()
            val c1 = b[pos1.row][pos1.col].candy ?: return
            val c2 = b[pos2.row][pos2.col].candy ?: return

            // Cancel hint timer while playing
            hintJob?.cancel()
            _hintCandies.value = emptyList()

            engineScope.launch {
                lastStateChangeTimestamp = System.currentTimeMillis()
                try {
                    _gameState.value = GameState.Swapping
                    SoundManager.playSwap()

                    // Visual swap
                    b[pos1.row][pos1.col] = b[pos1.row][pos1.col].copy(candy = c2)
                    b[pos2.row][pos2.col] = b[pos2.row][pos2.col].copy(candy = c1)
                    _board.value = b.map { it.toList() }
                    delay(160)

                    preMoveObjectiveUnits = currentObjectiveUnits()

                    // Check Special Combinations
                    val isSpecialCombo = handleSpecialCombos(b, pos1, pos2, c1, c2)
                    if (isSpecialCombo) {
                        return@launch
                    }

                    // Normal match check
                    val matchGroups = findMatchGroups(b)
                    if (matchGroups.isEmpty()) {
                        // Invalid swap: Revert back without deducting moves
                        SoundManager.playInvalidSwap()
                        val bBack = b.map { it.toMutableList() }.toMutableList()
                        bBack[pos1.row][pos1.col] = bBack[pos1.row][pos1.col].copy(candy = c1)
                        bBack[pos2.row][pos2.col] = bBack[pos2.row][pos2.col].copy(candy = c2)
                        _board.value = bBack.map { it.toList() }
                        delay(160)
                        _gameState.value = GameState.Idle
                        resetHintTimer()
                    } else {
                        _movesLeft.value = (_movesLeft.value - 1).coerceAtLeast(0)
                        comboCount = 0
                        processMatches(b, matchGroups, pivotPos = pos2)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.e("GameEngine", "Error during swap", e)
                    com.example.monitoring.SentryCrashReporter.captureException(
                        throwable = e,
                        subsystem = "game_engine_swap",
                        extras = mapOf("level_id" to _currentLevel.value.id, "moves_left" to _movesLeft.value)
                    )
                    checkGameOutcome()
                } finally {
                    lastStateChangeTimestamp = System.currentTimeMillis()
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("GameEngine", "Error validating swap", e)
            com.example.monitoring.SentryCrashReporter.captureException(
                throwable = e,
                subsystem = "game_engine_swap_validate",
                extras = mapOf("level_id" to _currentLevel.value.id)
            )
            checkGameOutcome()
        }
    }

    /**
     * Handles Original Bonbon Bloom Blossom Combinations:
     * - Rainbow Sprinkle Bomb + Rainbow Sprinkle Bomb: Clears whole board!
     * - Rainbow Sprinkle Bomb + Stripe Bonbon: All bonbons of stripe color become stripes and detonate!
     * - Rainbow Sprinkle Bomb + Wrapped Bonbon: All bonbons of wrapped color become wrapped bombs and explode!
     * - Rainbow Sprinkle Bomb + Normal: Clears all of that color!
     * - Stripe Bonbon + Wrapped Bonbon: 3-row & 3-column mega blast!
     * - Stripe + Stripe: Row + Column cross blast!
     * - Wrapped + Wrapped: 5x5 massive bloom blast!
     */
    private suspend fun handleSpecialCombos(
        board: List<MutableList<Cell>>,
        pos1: GridPosition,
        pos2: GridPosition,
        c1: Candy,
        c2: Candy
    ): Boolean {
        val isRainbow1 = c1.specialType == SpecialType.Rainbow || c1.type == CandyType.RainbowBomb
        val isRainbow2 = c2.specialType == SpecialType.Rainbow || c2.type == CandyType.RainbowBomb

        val isRocket1 = c1.specialType == SpecialType.RocketRow || c1.specialType == SpecialType.RocketCol
        val isRocket2 = c2.specialType == SpecialType.RocketRow || c2.specialType == SpecialType.RocketCol

        val isBomb1 = c1.specialType == SpecialType.Bomb
        val isBomb2 = c2.specialType == SpecialType.Bomb

        when {
            // Rainbow + Rainbow: Complete board wipe!
            isRainbow1 && isRainbow2 -> {
                _gameState.value = GameState.SpecialAction
                SoundManager.playRainbowBlast()
                triggerScreenShake(20f)
                showComboBadge("SUPER RAINBOW WIPEOUT! 🌈", Color(0xFFFF4081))
                spawnBlastEffect(BlastEffectType.RainbowWave, pos2.row, pos2.col, Color(0xFFFF4081))
                spawnBlastEffect(BlastEffectType.MegaBoom, pos2.row, pos2.col, Color(0xFFFFD54F))

                val allPositions = (0 until height).flatMap { r -> (0 until width).map { c -> GridPosition(r, c) } }.toSet()
                _clearingPositions.value = allPositions
                _board.value = board.map { it.toList() }

                for (r in 0 until height) {
                    for (c in 0 until width) {
                        spawnParticles(r, c, Color(0xFFFFEB3B), 6)
                    }
                }
                delay(240) // Removal animation duration

                for (pos in allPositions) {
                    board[pos.row][pos.col].candy?.let { checkObjectiveOnCandyCleared(it.type) }
                    damageCell(board, pos, isDirectMatch = true)
                }
                _clearingPositions.value = emptySet()
                _score.value += 10000
                _board.value = board.map { it.toList() }
                delay(120)
                _movesLeft.value = (_movesLeft.value - 1).coerceAtLeast(0)
                applyCascadesAndRefill(board)
                return true
            }

            // Rainbow + Rocket: Transforms all of that color into rockets and fires them!
            (isRainbow1 && isRocket2) || (isRainbow2 && isRocket1) -> {
                val rocket = if (isRocket1) c1 else c2
                val targetColor = rocket.type
                _gameState.value = GameState.SpecialAction
                SoundManager.playRainbowBlast()
                triggerScreenShake(14f)
                showComboBadge("RAINBOW ROCKET STRIKE! 🚀", Color(0xFF00E5FF))
                spawnBlastEffect(BlastEffectType.RainbowWave, pos2.row, pos2.col, Color(0xFF00E5FF))

                // Transform
                for (r in 0 until height) {
                    for (c in 0 until width) {
                        if (board[r][c].candy?.type == targetColor) {
                            val special = if (Random.nextBoolean()) SpecialType.RocketRow else SpecialType.RocketCol
                            board[r][c] = board[r][c].copy(candy = board[r][c].candy?.copy(specialType = special))
                        }
                    }
                }
                // Clear the rainbow candy
                board[pos1.row][pos1.col] = board[pos1.row][pos1.col].copy(candy = null)
                board[pos2.row][pos2.col] = board[pos2.row][pos2.col].copy(candy = null)
                _board.value = board.map { it.toList() }
                delay(280)

                // Detonate all transformed rockets with animated beams
                detonateAllRockets(board)
                _board.value = board.map { it.toList() }
                delay(320)
                _movesLeft.value = (_movesLeft.value - 1).coerceAtLeast(0)
                applyCascadesAndRefill(board)
                return true
            }

            // Rainbow + Bomb: Transforms all of that color into wrapped bombs!
            (isRainbow1 && isBomb2) || (isRainbow2 && isBomb1) -> {
                val bomb = if (isBomb1) c1 else c2
                val targetColor = bomb.type
                _gameState.value = GameState.SpecialAction
                SoundManager.playRainbowBlast()
                triggerScreenShake(16f)
                showComboBadge("RAINBOW BOMBS AWAY! 💣", Color(0xFFFF5252))
                spawnBlastEffect(BlastEffectType.RainbowWave, pos2.row, pos2.col, Color(0xFFFF5252))

                for (r in 0 until height) {
                    for (c in 0 until width) {
                        if (board[r][c].candy?.type == targetColor) {
                            board[r][c] = board[r][c].copy(candy = board[r][c].candy?.copy(specialType = SpecialType.Bomb))
                        }
                    }
                }
                board[pos1.row][pos1.col] = board[pos1.row][pos1.col].copy(candy = null)
                board[pos2.row][pos2.col] = board[pos2.row][pos2.col].copy(candy = null)
                _board.value = board.map { it.toList() }
                delay(280)

                detonateAllBombs(board)
                _board.value = board.map { it.toList() }
                delay(320)
                _movesLeft.value = (_movesLeft.value - 1).coerceAtLeast(0)
                applyCascadesAndRefill(board)
                return true
            }

            // Rainbow + Normal Candy: Clears all of that normal candy's color
            isRainbow1 || isRainbow2 -> {
                val normalCandy = if (isRainbow1) c2 else c1
                _gameState.value = GameState.SpecialAction
                SoundManager.playRainbowBlast()
                triggerScreenShake(10f)
                spawnBlastEffect(BlastEffectType.RainbowWave, pos2.row, pos2.col, getColorForCandy(normalCandy.type))

                val wipePositions = mutableSetOf<GridPosition>()
                for (r in 0 until height) {
                    for (c in 0 until width) {
                        if (board[r][c].candy?.type == normalCandy.type) {
                            wipePositions.add(GridPosition(r, c))
                        }
                    }
                }
                wipePositions.add(pos1)
                wipePositions.add(pos2)

                val allTargets = expandChainReactions(board, wipePositions, alreadyDetonated = setOf(pos1, pos2))
                _clearingPositions.value = allTargets
                _board.value = board.map { it.toList() }

                for (p in allTargets) {
                    val col = board[p.row][p.col].candy?.let { getColorForCandy(it.type) } ?: getColorForCandy(normalCandy.type)
                    spawnParticles(p.row, p.col, col, 8)
                }
                delay(220) // Play removal animation!

                for (p in allTargets) {
                    board[p.row][p.col].candy?.let { checkObjectiveOnCandyCleared(it.type) }
                    damageCell(board, p, isDirectMatch = true)
                }
                _clearingPositions.value = emptySet()

                val pts = (allTargets.size - 2).coerceAtLeast(0) * 120 + 500
                _score.value += pts
                spawnFloatingScore(pos2.row, pos2.col, "+$pts 🌈", Color(0xFFFF4081))
                _board.value = board.map { it.toList() }

                delay(120)
                _movesLeft.value = (_movesLeft.value - 1).coerceAtLeast(0)
                applyCascadesAndRefill(board)
                return true
            }

            // Rocket + Bomb: Mega 3-row & 3-column blast!
            (isRocket1 && isBomb2) || (isRocket2 && isBomb1) -> {
                _gameState.value = GameState.SpecialAction
                SoundManager.playRocketBlast()
                SoundManager.playBombExplosion()
                triggerScreenShake(16f)
                showComboBadge("MEGA CROSS BLAST! 🚀💣", Color(0xFFFF9100))

                val center = pos2
                spawnBlastEffect(BlastEffectType.MegaCrossBeam, center.row, center.col, Color(0xFFFF9100))

                val seed = mutableSetOf(pos1, pos2)
                for (dr in -1..1) {
                    val r = center.row + dr
                    if (r in 0 until height) {
                        for (c in 0 until width) seed.add(GridPosition(r, c))
                    }
                }
                for (dc in -1..1) {
                    val c = center.col + dc
                    if (c in 0 until width) {
                        for (r in 0 until height) seed.add(GridPosition(r, c))
                    }
                }

                val targets = expandChainReactions(board, seed, alreadyDetonated = setOf(pos1, pos2))
                executeSpecialBlastClear(board, targets, Color(0xFFFF9100), 3000, center, "+3000 🚀💣")
                _movesLeft.value = (_movesLeft.value - 1).coerceAtLeast(0)
                applyCascadesAndRefill(board)
                return true
            }

            // Rocket + Rocket: Clears row AND column with animated cross beam
            isRocket1 && isRocket2 -> {
                _gameState.value = GameState.SpecialAction
                SoundManager.playRocketBlast()
                triggerScreenShake(12f)
                showComboBadge("CROSS BEAM! 🚀", Color(0xFF00E5FF))

                val center = pos2
                spawnBlastEffect(BlastEffectType.CrossBeam, center.row, center.col, Color(0xFF00E5FF))

                val seed = mutableSetOf(pos1, pos2)
                for (c in 0 until width) seed.add(GridPosition(center.row, c))
                for (r in 0 until height) seed.add(GridPosition(r, center.col))

                val targets = expandChainReactions(board, seed, alreadyDetonated = setOf(pos1, pos2))
                executeSpecialBlastClear(board, targets, Color(0xFF00E5FF), 1800, center, "+1800 ⚡")
                _movesLeft.value = (_movesLeft.value - 1).coerceAtLeast(0)
                applyCascadesAndRefill(board)
                return true
            }

            // Bomb + Bomb: 5x5 massive boom explosion!
            isBomb1 && isBomb2 -> {
                _gameState.value = GameState.SpecialAction
                SoundManager.playBombExplosion()
                triggerScreenShake(18f)
                showComboBadge("MASSIVE BOOM! 💣💣", Color(0xFFFF1744))

                val center = pos2
                spawnBlastEffect(BlastEffectType.MegaBoom, center.row, center.col, Color(0xFFFF3D00))

                val seed = mutableSetOf(pos1, pos2)
                for (r in (center.row - 2)..(center.row + 2)) {
                    for (c in (center.col - 2)..(center.col + 2)) {
                        if (r in 0 until height && c in 0 until width) {
                            seed.add(GridPosition(r, c))
                        }
                    }
                }

                val targets = expandChainReactions(board, seed, alreadyDetonated = setOf(pos1, pos2))
                executeSpecialBlastClear(board, targets, Color(0xFFFF3D00), 2500, center, "+2500 💥")
                _movesLeft.value = (_movesLeft.value - 1).coerceAtLeast(0)
                applyCascadesAndRefill(board)
                return true
            }

            // Single Rocket swapped with normal candy: Detonates strictly along its stripe direction!
            isRocket1 || isRocket2 -> {
                _gameState.value = GameState.SpecialAction
                SoundManager.playRocketBlast()
                triggerScreenShake(10f)
                val rocket = if (isRocket1) c1 else c2
                // After visual swap, c1 sits at pos2 and c2 sits at pos1
                val targetPos = if (isRocket1) pos2 else pos1
                val beamColor = getColorForCandy(rocket.type).takeIf { it != Color.Transparent } ?: Color(0xFF00E5FF)

                val seed = computeRocketTargets(rocket.specialType, targetPos, height, width).toMutableSet()
                seed.add(targetPos)

                val effectType = if (rocket.specialType == SpecialType.RocketRow) {
                    BlastEffectType.RowBeam
                } else {
                    BlastEffectType.ColBeam
                }
                spawnBlastEffect(effectType, targetPos.row, targetPos.col, beamColor)

                val targets = expandChainReactions(board, seed, alreadyDetonated = setOf(targetPos))
                executeSpecialBlastClear(board, targets, beamColor, 1000, targetPos, "+1000 ⚡")
                _movesLeft.value = (_movesLeft.value - 1).coerceAtLeast(0)
                applyCascadesAndRefill(board)
                return true
            }

            // Single Bomb swapped with normal candy: Detonates 3x3 explosive boom!
            isBomb1 || isBomb2 -> {
                _gameState.value = GameState.SpecialAction
                SoundManager.playBombExplosion()
                triggerScreenShake(13f)
                val bomb = if (isBomb1) c1 else c2
                val bombPos = if (isBomb1) pos2 else pos1
                val boomColor = getColorForCandy(bomb.type).takeIf { it != Color.Transparent } ?: Color(0xFFFF6D00)

                spawnBlastEffect(BlastEffectType.BombBoom, bombPos.row, bombPos.col, boomColor)

                val seed = mutableSetOf<GridPosition>()
                for (dr in -1..1) {
                    for (dc in -1..1) {
                        val nr = bombPos.row + dr
                        val nc = bombPos.col + dc
                        if (nr in 0 until height && nc in 0 until width) {
                            seed.add(GridPosition(nr, nc))
                        }
                    }
                }

                val targets = expandChainReactions(board, seed, alreadyDetonated = setOf(bombPos))
                executeSpecialBlastClear(board, targets, boomColor, 1200, bombPos, "+1200 💥")
                _movesLeft.value = (_movesLeft.value - 1).coerceAtLeast(0)
                applyCascadesAndRefill(board)
                return true
            }
        }
        return false
    }

    private suspend fun executeSpecialBlastClear(
        board: List<MutableList<Cell>>,
        targets: Set<GridPosition>,
        particleColor: Color,
        bonusPoints: Int,
        scorePos: GridPosition,
        scoreLabel: String
    ) {
        _clearingPositions.value = targets
        _board.value = board.map { it.toList() }

        for (pos in targets) {
            val c = board[pos.row][pos.col].candy
            val color = c?.let { getColorForCandy(it.type) } ?: particleColor
            spawnParticles(pos.row, pos.col, color, 8)
            if (c != null) checkObjectiveOnCandyCleared(c.type)
        }

        delay(240)

        for (pos in targets) {
            damageCell(board, pos, isDirectMatch = true)
        }
        for (pos in targets) {
            damageAdjacentObstacles(board, pos)
        }

        _clearingPositions.value = emptySet()
        _score.value += bonusPoints
        spawnFloatingScore(scorePos.row, scorePos.col, scoreLabel, particleColor)
        _board.value = board.map { it.toList() }
        delay(80)
    }

    private fun expandChainReactions(
        board: List<MutableList<Cell>>,
        initialTargets: Set<GridPosition>,
        alreadyDetonated: Set<GridPosition> = emptySet()
    ): Set<GridPosition> {
        val result = initialTargets.toMutableSet()
        val queue = ArrayDeque(initialTargets)
        val visited = alreadyDetonated.toMutableSet()

        while (queue.isNotEmpty()) {
            val pos = queue.removeFirst()
            if (!visited.add(pos)) continue
            val candy = board[pos.row][pos.col].candy ?: continue
            val candyColor = getColorForCandy(candy.type).takeIf { it != Color.Transparent } ?: Color(0xFFFFD54F)
            when (candy.specialType) {
                SpecialType.RocketRow -> {
                    SoundManager.playRocketBlast()
                    spawnBlastEffect(BlastEffectType.RowBeam, pos.row, pos.col, candyColor)
                    for (p in computeRocketTargets(SpecialType.RocketRow, pos, height, width)) {
                        result.add(p)
                        if (!visited.contains(p)) queue.add(p)
                    }
                }
                SpecialType.RocketCol -> {
                    SoundManager.playRocketBlast()
                    spawnBlastEffect(BlastEffectType.ColBeam, pos.row, pos.col, candyColor)
                    for (p in computeRocketTargets(SpecialType.RocketCol, pos, height, width)) {
                        result.add(p)
                        if (!visited.contains(p)) queue.add(p)
                    }
                }
                SpecialType.Bomb -> {
                    SoundManager.playBombExplosion()
                    spawnBlastEffect(BlastEffectType.BombBoom, pos.row, pos.col, candyColor)
                    for (dr in -1..1) {
                        for (dc in -1..1) {
                            val nr = pos.row + dr
                            val nc = pos.col + dc
                            if (nr in 0 until height && nc in 0 until width) {
                                val p = GridPosition(nr, nc)
                                result.add(p)
                                if (!visited.contains(p)) queue.add(p)
                            }
                        }
                    }
                }
                else -> {}
            }
        }
        return result
    }

    private fun detonateAllRockets(board: List<MutableList<Cell>>) {
        SoundManager.playRocketBlast()
        val rockets = mutableListOf<Triple<Int, Int, Candy>>()
        for (r in 0 until height) {
            for (c in 0 until width) {
                val candy = board[r][c].candy
                val s = candy?.specialType
                if (s == SpecialType.RocketRow || s == SpecialType.RocketCol) {
                    rockets.add(Triple(r, c, candy))
                }
            }
        }
        for ((r, c, candy) in rockets) {
            val beamColor = getColorForCandy(candy.type).takeIf { it != Color.Transparent } ?: Color(0xFF00E5FF)
            val effectType = if (candy.specialType == SpecialType.RocketRow) BlastEffectType.RowBeam else BlastEffectType.ColBeam
            spawnBlastEffect(effectType, r, c, beamColor)
            for (p in computeRocketTargets(candy.specialType, GridPosition(r, c), height, width)) {
                board[p.row][p.col].candy?.let { checkObjectiveOnCandyCleared(it.type) }
                spawnParticles(p.row, p.col, beamColor, 5)
                damageCell(board, p, isDirectMatch = true)
            }
        }
    }

    private fun detonateAllBombs(board: List<MutableList<Cell>>) {
        SoundManager.playBombExplosion()
        val bombs = mutableListOf<Triple<Int, Int, Candy>>()
        for (r in 0 until height) {
            for (c in 0 until width) {
                val candy = board[r][c].candy
                if (candy?.specialType == SpecialType.Bomb) {
                    bombs.add(Triple(r, c, candy))
                }
            }
        }
        for ((r, c, candy) in bombs) {
            val boomColor = getColorForCandy(candy.type).takeIf { it != Color.Transparent } ?: Color(0xFFFF5252)
            spawnBlastEffect(BlastEffectType.BombBoom, r, c, boomColor)
            for (dr in -1..1) {
                for (dc in -1..1) {
                    val nr = r + dr
                    val nc = c + dc
                    if (nr in 0 until height && nc in 0 until width) {
                        board[nr][nc].candy?.let { checkObjectiveOnCandyCleared(it.type) }
                        spawnParticles(nr, nc, boomColor, 6)
                        damageCell(board, GridPosition(nr, nc), isDirectMatch = true)
                    }
                }
            }
        }
    }

    private suspend fun processMatches(
        board: List<MutableList<Cell>>,
        matchGroups: List<MatchGroup>,
        pivotPos: GridPosition,
        cascadeDepth: Int = 0
    ) {
        comboCount++
        _gameState.value = GameState.Matching

        SoundManager.playMatch(comboCount)
        if (comboCount >= 2) {
            SoundManager.playComboFanfare(comboCount)
            val comboText = when (comboCount) {
                2 -> "SWEET! ✨"
                3 -> "DELICIOUS! 🍬"
                4 -> "SUGAR RUSH! 🍭"
                5 -> "DIVINE! 🌟"
                else -> "UNSTOPPABLE! 🔥"
            }
            val comboColor = when (comboCount) {
                2 -> Color(0xFFFF4081)
                3 -> Color(0xFFFF9100)
                4 -> Color(0xFFE040FB)
                5 -> Color(0xFF00E5FF)
                else -> Color(0xFFFFD700)
            }
            showComboBadge(comboText, comboColor)
            triggerScreenShake(comboCount * 2.5f)
        }

        // Determine special candies to create based on match groups
        val specialsToCreate = mutableListOf<Pair<GridPosition, Candy>>()
        val positionsToClear = mutableSetOf<GridPosition>()

        for (group in matchGroups) {
            positionsToClear.addAll(group.positions)
            val candyType = group.candyType
            val size = group.positions.size

            // Preferred position is pivotPos if in group, else first position
            val targetPos = if (group.positions.contains(pivotPos)) pivotPos else group.positions.first()

            when {
                size >= 5 && group.isHorizontal && !group.isCross -> {
                    // 5-in-a-row horizontal -> Rainbow Color Bomb!
                    specialsToCreate.add(targetPos to Candy(++candyIdCounter, CandyType.RainbowBomb, SpecialType.Rainbow))
                }
                size >= 5 && group.isVertical && !group.isCross -> {
                    // 5-in-a-col vertical -> Rainbow Color Bomb!
                    specialsToCreate.add(targetPos to Candy(++candyIdCounter, CandyType.RainbowBomb, SpecialType.Rainbow))
                }
                group.isCross || (size >= 5) -> {
                    // L or T shape -> Wrapped Bomb!
                    specialsToCreate.add(targetPos to Candy(++candyIdCounter, candyType, SpecialType.Bomb))
                }
                size == 4 -> {
                    // 4-in-a-row -> Rocket!
                    val specialType = if (group.isHorizontal) SpecialType.RocketRow else SpecialType.RocketCol
                    specialsToCreate.add(targetPos to Candy(++candyIdCounter, candyType, specialType))
                }
            }
        }

        // Trigger existing special candies being cleared in this match with animated beams/booms!
        val expandedPositions = expandChainReactions(board, positionsToClear)
        positionsToClear.addAll(expandedPositions)

        // Apply score
        val matchScore = positionsToClear.size * 20 * comboCount
        _score.value += matchScore
        spawnFloatingScore(pivotPos.row, pivotPos.col, "+$matchScore", Color(0xFFFFD54F))

        // Phase 1: Trigger removal animation on all matched candies!
        _clearingPositions.value = positionsToClear.toSet()
        _board.value = board.map { it.toList() }

        for (pos in positionsToClear) {
            val c = board[pos.row][pos.col].candy
            if (c != null) {
                spawnParticles(pos.row, pos.col, getColorForCandy(c.type), 10)
                checkObjectiveOnCandyCleared(c.type)
            }
        }
        delay(220) // Play smooth pop/burst removal animation

        // Phase 2: Clear matched candies from cells
        for (pos in positionsToClear) {
            damageCell(board, pos, isDirectMatch = true)
        }

        // Check adjacent damage for obstacles (Ice & Chocolate)
        for (pos in positionsToClear) {
            damageAdjacentObstacles(board, pos)
        }

        // Place newly forged Special Candies!
        for ((pos, specialCandy) in specialsToCreate) {
            board[pos.row][pos.col] = board[pos.row][pos.col].copy(candy = specialCandy)
            spawnParticles(pos.row, pos.col, Color.White, 16)
        }

        _clearingPositions.value = emptySet()
        _board.value = board.map { it.toList() }
        delay(60)

        // Phase 3: Cascade and refill sequence
        applyCascadesAndRefill(board, cascadeDepth)
    }

    private suspend fun applyCascadesAndRefill(board: List<MutableList<Cell>>, cascadeDepth: Int = 0) {
        lastStateChangeTimestamp = System.currentTimeMillis()
        if (cascadeDepth > 20) {
            // Safety circuit breaker against infinite cascades
            checkGameOutcome()
            if (_gameState.value == GameState.Idle) {
                ensureValidMovesExist(board)
                resetHintTimer()
            }
            return
        }

        try {
            // 1. Drop candies (Gravity)
            _gameState.value = GameState.Falling
            applyGravity(board)
            _board.value = board.map { it.toList() }
            delay(150)

            // 2. Refill empty cells
            refillBoard(board)
            _board.value = board.map { it.toList() }
            delay(180)

            // 3. Check cascading matches
            val nextMatches = findMatchGroups(board)
            if (nextMatches.isNotEmpty()) {
                processMatches(board, nextMatches, pivotPos = nextMatches.first().positions.first(), cascadeDepth = cascadeDepth + 1)
            } else {
                // Cascade finished! Record settled move momentum & tactical telemetry, then check outcome
                reportSettledMoveToIntelligence(
                    settledBoard = board.map { it.toList() },
                    cascadeDepth = max(comboCount, cascadeDepth + 1)
                )
                checkGameOutcome()
                if (_gameState.value == GameState.Idle) {
                    ensureValidMovesExist(board)
                    resetHintTimer()
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("GameEngine", "Error during cascades", e)
            com.example.monitoring.SentryCrashReporter.captureException(
                throwable = e,
                subsystem = "game_engine_cascade",
                extras = mapOf("level_id" to _currentLevel.value.id, "cascade_depth" to cascadeDepth)
            )
            checkGameOutcome()
        } finally {
            lastStateChangeTimestamp = System.currentTimeMillis()
        }
    }

    private fun currentObjectiveUnits(): Int {
        return when (_currentLevel.value.objective) {
            is LevelObjective.TargetScore -> _score.value
            is LevelObjective.ClearAllJelly -> _objectiveProgress.value
            is LevelObjective.CollectCandy -> _objectiveProgress.value
        }
    }

    private fun totalObjectiveUnits(): Int {
        return when (val obj = _currentLevel.value.objective) {
            is LevelObjective.TargetScore -> obj.score.coerceAtLeast(1)
            is LevelObjective.ClearAllJelly -> obj.total.coerceAtLeast(1)
            is LevelObjective.CollectCandy -> obj.count.coerceAtLeast(1)
        }
    }

    private fun reportSettledMoveToIntelligence(
        settledBoard: List<List<Cell>>,
        cascadeDepth: Int
    ) {
        val currentUnits = currentObjectiveUnits()
        val totalUnits = totalObjectiveUnits()
        val delta = (currentUnits - preMoveObjectiveUnits).coerceAtLeast(0)
        preMoveObjectiveUnits = currentUnits
        val remaining = (totalUnits - currentUnits).coerceAtLeast(0)
        com.example.intelligence.SmartGameIntelligenceEngine.recordSettledMove(
            board = settledBoard,
            level = _currentLevel.value,
            cascadeDepth = cascadeDepth,
            objectiveDelta = delta,
            remainingObjective = remaining,
            movesLeft = _movesLeft.value,
            totalLevelObjective = totalUnits,
            maxMoves = _currentLevel.value.maxMoves
        )
    }

    private fun checkObjectiveOnCandyCleared(type: CandyType) {
        val obj = _currentLevel.value.objective
        if (obj is LevelObjective.CollectCandy && obj.candyType == type) {
            _objectiveProgress.value += 1
        }
    }

    private fun damageCell(board: List<MutableList<Cell>>, pos: GridPosition, isDirectMatch: Boolean) {
        val currentCell = board[pos.row][pos.col]
        var newJelly = currentCell.jellyCount
        if (newJelly > 0 && isDirectMatch) {
            newJelly -= 1
            val obj = _currentLevel.value.objective
            if (obj is LevelObjective.ClearAllJelly) {
                _objectiveProgress.value += 1
            }
        }

        var newObstacle = currentCell.obstacle
        if ((newObstacle == ObstacleType.Chocolate || newObstacle == ObstacleType.Ice) && isDirectMatch) {
            newObstacle = ObstacleType.None
        }

        board[pos.row][pos.col] = currentCell.copy(
            candy = null,
            jellyCount = newJelly,
            obstacle = newObstacle
        )
    }

    private fun damageAdjacentObstacles(board: List<MutableList<Cell>>, pos: GridPosition) {
        val neighbors = listOf(
            GridPosition(pos.row - 1, pos.col),
            GridPosition(pos.row + 1, pos.col),
            GridPosition(pos.row, pos.col - 1),
            GridPosition(pos.row, pos.col + 1)
        )
        for (n in neighbors) {
            if (n.row in 0 until height && n.col in 0 until width) {
                val cell = board[n.row][n.col]
                if (cell.obstacle == ObstacleType.Ice) {
                    board[n.row][n.col] = cell.copy(obstacle = ObstacleType.None)
                    spawnParticles(n.row, n.col, Color(0xFFB3E5FC), 12)
                } else if (cell.obstacle == ObstacleType.Chocolate) {
                    board[n.row][n.col] = cell.copy(obstacle = ObstacleType.None)
                    spawnParticles(n.row, n.col, Color(0xFF5D4037), 12)
                }
            }
        }
    }

    private fun applyGravity(board: List<MutableList<Cell>>) {
        for (c in 0 until width) {
            var emptyRow = height - 1
            for (r in height - 1 downTo 0) {
                if (board[r][c].obstacle != ObstacleType.Chocolate && board[r][c].obstacle != ObstacleType.Ice) {
                    if (board[r][c].candy != null) {
                        if (emptyRow != r) {
                            board[emptyRow][c] = board[emptyRow][c].copy(candy = board[r][c].candy)
                            board[r][c] = board[r][c].copy(candy = null)
                        }
                        emptyRow--
                    }
                } else {
                    emptyRow = r - 1
                }
            }
        }
    }

    private fun refillBoard(board: List<MutableList<Cell>>) {
        val level = _currentLevel.value
        val rainbowChance = if (activeTightDropBias >= 0.30f) 1 else 2
        for (c in 0 until width) {
            for (r in 0 until height) {
                if (board[r][c].obstacle != ObstacleType.Chocolate && board[r][c].obstacle != ObstacleType.Ice && board[r][c].candy == null) {
                    val spawnedCandy = if (Random.nextInt(100) < rainbowChance) {
                        Candy(
                            id = ++candyIdCounter,
                            type = CandyType.RainbowBomb,
                            specialType = SpecialType.Rainbow
                        )
                    } else {
                        val balancedType = com.example.intelligence.DynamicColorDistributionBalancer.selectRefillCandyType(
                            board = board,
                            row = r,
                            col = c,
                            level = level,
                            easyMatchDeltaPercent = activeFairEasyDeltaPercent,
                            tightDropBias = activeTightDropBias
                        )
                        Candy(
                            id = ++candyIdCounter,
                            type = balancedType,
                            specialType = SpecialType.None
                        )
                    }
                    board[r][c] = board[r][c].copy(candy = spawnedCandy)
                }
            }
        }
    }

    fun evaluateGameOutcome() {
        checkGameOutcome()
    }

    private fun checkGameOutcome() {
        val level = _currentLevel.value
        val isObjectiveComplete = when (val obj = level.objective) {
            is LevelObjective.TargetScore -> _score.value >= obj.score
            is LevelObjective.ClearAllJelly -> _objectiveProgress.value >= obj.total
            is LevelObjective.CollectCandy -> _objectiveProgress.value >= obj.count
        }

        if (isObjectiveComplete) {
            _gameState.value = GameState.LevelComplete
            SoundManager.playLevelWin()
            showComboBadge("LEVEL COMPLETE! 🏆", Color(0xFFFFD700))
        } else if (_movesLeft.value <= 0) {
            _gameState.value = GameState.GameOver
            SoundManager.playLevelFail()
        } else {
            _gameState.value = GameState.Idle
        }
    }

    private fun ensureValidMovesExist(board: List<MutableList<Cell>>, attemptCount: Int = 0) {
        if (!hasAnyValidMove(board)) {
            if (attemptCount >= 3) {
                // Guarantee a move by creating an adjacent match opportunity
                forceInjectValidMove(board)
                _board.value = board.map { it.toList() }
                _gameState.value = GameState.Idle
                return
            }
            // Auto reshuffle if deadlock!
            showComboBadge("RESHUFFLING... 🔄", Color(0xFF00E5FF))
            applyShuffle(attemptCount + 1)
        }
    }

    private fun forceInjectValidMove(board: List<MutableList<Cell>>) {
        val type = CandyType.Strawberry
        if (width >= 4 && height >= 2) {
            board[0][0] = board[0][0].copy(candy = Candy(++candyIdCounter, type, SpecialType.None))
            board[0][1] = board[0][1].copy(candy = Candy(++candyIdCounter, type, SpecialType.None))
            board[0][2] = board[0][2].copy(candy = Candy(++candyIdCounter, CandyType.Lemon, SpecialType.None))
            board[0][3] = board[0][3].copy(candy = Candy(++candyIdCounter, type, SpecialType.None))
        }
    }

    private fun hasAnyValidMove(board: List<List<Cell>>): Boolean {
        for (r in 0 until height) {
            for (c in 0 until width) {
                // Check right swap
                if (c < width - 1) {
                    if (simulatedSwapProducesMatch(board, GridPosition(r, c), GridPosition(r, c + 1))) return true
                }
                // Check down swap
                if (r < height - 1) {
                    if (simulatedSwapProducesMatch(board, GridPosition(r, c), GridPosition(r + 1, c))) return true
                }
            }
        }
        return false
    }

    private fun simulatedSwapProducesMatch(board: List<List<Cell>>, p1: GridPosition, p2: GridPosition): Boolean {
        val c1 = board[p1.row][p1.col].candy ?: return false
        val c2 = board[p2.row][p2.col].candy ?: return false

        if (c1.specialType == SpecialType.Rainbow || c2.specialType == SpecialType.Rainbow) return true
        if (c1.specialType != SpecialType.None || c2.specialType != SpecialType.None) return true

        val copy = board.map { it.toMutableList() }
        copy[p1.row][p1.col] = copy[p1.row][p1.col].copy(candy = c2)
        copy[p2.row][p2.col] = copy[p2.row][p2.col].copy(candy = c1)

        return findMatchGroups(copy).isNotEmpty()
    }

    internal fun findBestMove(
        board: List<List<Cell>>,
        level: LevelConfig = _currentLevel.value,
        preferSpecial: Boolean = false
    ): Pair<GridPosition, GridPosition>? {
        return com.example.intelligence.SmartMoveHintAnalyzer
            .findBestTacticalMove(board, level, preferSpecial)
            ?.let { it.from to it.to }
    }

    private fun resetHintTimer() {
        hintJob?.cancel()
        _hintCandies.value = emptyList()
        val currentBoard = _board.value
        val isClutch = _movesLeft.value in 1..3
        val preferSpecial = isClutch || _currentLevel.value.id == 2
        val smartMove = findBestMove(currentBoard, _currentLevel.value, preferSpecial = preferSpecial)
        _suggestedMove.value = smartMove

        hintJob = engineScope.launch {
            // Adaptive hint timing driven by StuckPlayerDetector + CascadeComboMomentumEngine (1.5s..4.0s)
            val delayMs = com.example.intelligence.SmartGameIntelligenceEngine.computeAdaptiveHintDelayMs(_movesLeft.value)
            delay(delayMs)
            if (!isActive || _gameState.value != GameState.Idle) return@launch

            val best = findBestMove(_board.value, _currentLevel.value, preferSpecial = true)
            if (best != null) {
                _suggestedMove.value = best
                _hintCandies.value = listOf(best.first, best.second)
            }
        }
    }

    private fun triggerScreenShake(intensity: Float) {
        engineScope.launch {
            _shakeIntensity.value = intensity
            delay(200)
            _shakeIntensity.value = 0f
        }
    }

    private fun showComboBadge(text: String, color: Color) {
        val badge = ComboBadge(System.currentTimeMillis(), text, color)
        _comboBadges.value = listOf(badge)
        engineScope.launch {
            delay(1200)
            _comboBadges.value = _comboBadges.value.filter { it.id != badge.id }
        }
    }

    private fun spawnFloatingScore(row: Int, col: Int, text: String, color: Color) {
        val item = FloatingScore(System.currentTimeMillis(), text, row, col, color)
        _floatingScores.value = _floatingScores.value + item
        engineScope.launch {
            delay(750)
            _floatingScores.value = _floatingScores.value.filter { it.id != item.id }
        }
    }

    private fun spawnBlastEffect(type: BlastEffectType, row: Int, col: Int, color: Color) {
        val effect = BlastEffect(
            id = ++effectIdCounter,
            type = type,
            row = row,
            col = col,
            color = color
        )
        _blastEffects.value = (_blastEffects.value + effect).takeLast(14)
        engineScope.launch {
            delay(480)
            _blastEffects.value = _blastEffects.value.filter { it.id != effect.id }
        }
    }

    private fun spawnParticles(row: Int, col: Int, color: Color, count: Int) {
        val scaledCount = com.example.util.DeviceCapability.scaleParticleCount(count)
        if (scaledCount <= 0) return

        val newParticles = List(scaledCount) {
            val angle = Random.nextFloat() * 2 * Math.PI.toFloat()
            val speed = Random.nextFloat() * 0.08f + 0.02f
            Particle(
                id = Random.nextLong(),
                x = (col + 0.5f) / width,
                y = (row + 0.5f) / height,
                vx = kotlin.math.cos(angle) * speed,
                vy = kotlin.math.sin(angle) * speed,
                color = color,
                size = Random.nextFloat() * 6f + 4f
            )
        }
        val cap = com.example.util.DeviceCapability.maxTotalParticles()
        _particles.value = (_particles.value + newParticles).takeLast(cap)
        engineScope.launch {
            delay(400)
            _particles.value = emptyList()
        }
    }

    companion object {
        /**
         * Returns the exact board cells cleared by a directional striped candy:
         * - [SpecialType.RocketRow]: clears the horizontal row (left <-> right)
         * - [SpecialType.RocketCol]: clears the vertical column (up <-> down)
         */
        fun computeRocketTargets(
            specialType: SpecialType,
            origin: GridPosition,
            boardRows: Int,
            boardCols: Int
        ): List<GridPosition> {
            return when (specialType) {
                SpecialType.RocketRow -> (0 until boardCols).map { c -> GridPosition(origin.row, c) }
                SpecialType.RocketCol -> (0 until boardRows).map { r -> GridPosition(r, origin.col) }
                else -> emptyList()
            }
        }
    }

    private fun getColorForCandy(type: CandyType): Color {
        return when (type) {
            CandyType.Strawberry -> Color(0xFFFF1744)
            CandyType.Lemon -> Color(0xFFFFEA00)
            CandyType.Blueberry -> Color(0xFF2979FF)
            CandyType.Grape -> Color(0xFFE040FB)
            CandyType.Orange -> Color(0xFFFF9100)
            CandyType.Mint -> Color(0xFF00E676)
            CandyType.RainbowBomb -> Color(0xFFFF4081)
            CandyType.Empty -> Color.Transparent
        }
    }

    data class MatchGroup(
        val positions: Set<GridPosition>,
        val candyType: CandyType,
        val isHorizontal: Boolean,
        val isVertical: Boolean,
        val isCross: Boolean
    )

    internal fun findMatchGroups(board: List<List<Cell>>): List<MatchGroup> {
        val groups = mutableListOf<MatchGroup>()
        val horizontalMatches = mutableListOf<Pair<CandyType, Set<GridPosition>>>()
        val verticalMatches = mutableListOf<Pair<CandyType, Set<GridPosition>>>()

        // Horizontal matches
        for (r in 0 until height) {
            var count = 1
            for (c in 1 until width) {
                val curr = board[r][c].candy
                val prev = board[r][c - 1].candy
                if (curr != null && prev != null && curr.type == prev.type && curr.type != CandyType.RainbowBomb && curr.type != CandyType.Empty) {
                    count++
                } else {
                    if (count >= 3) {
                        val type = board[r][c - 1].candy?.type
                        if (type != null && type != CandyType.RainbowBomb && type != CandyType.Empty) {
                            val set = (0 until count).map { GridPosition(r, c - 1 - it) }.toSet()
                            horizontalMatches.add(type to set)
                        }
                    }
                    count = 1
                }
            }
            if (count >= 3) {
                val type = board[r][width - 1].candy?.type
                if (type != null && type != CandyType.RainbowBomb && type != CandyType.Empty) {
                    val set = (0 until count).map { GridPosition(r, width - 1 - it) }.toSet()
                    horizontalMatches.add(type to set)
                }
            }
        }

        // Vertical matches
        for (c in 0 until width) {
            var count = 1
            for (r in 1 until height) {
                val curr = board[r][c].candy
                val prev = board[r - 1][c].candy
                if (curr != null && prev != null && curr.type == prev.type && curr.type != CandyType.RainbowBomb && curr.type != CandyType.Empty) {
                    count++
                } else {
                    if (count >= 3) {
                        val type = board[r - 1][c].candy?.type
                        if (type != null && type != CandyType.RainbowBomb && type != CandyType.Empty) {
                            val set = (0 until count).map { GridPosition(r - 1 - it, c) }.toSet()
                            verticalMatches.add(type to set)
                        }
                    }
                    count = 1
                }
            }
            if (count >= 3) {
                val type = board[height - 1][c].candy?.type
                if (type != null && type != CandyType.RainbowBomb && type != CandyType.Empty) {
                    val set = (0 until count).map { GridPosition(height - 1 - it, c) }.toSet()
                    verticalMatches.add(type to set)
                }
            }
        }

        // Merge T/L intersections
        val usedHoriz = mutableSetOf<Int>()
        val usedVert = mutableSetOf<Int>()

        horizontalMatches.forEachIndexed { hIdx, (hType, hSet) ->
            verticalMatches.forEachIndexed { vIdx, (vType, vSet) ->
                if (hType == vType) {
                    val intersection = hSet.intersect(vSet)
                    if (intersection.isNotEmpty()) {
                        groups.add(
                            MatchGroup(
                                positions = hSet + vSet,
                                candyType = hType,
                                isHorizontal = true,
                                isVertical = true,
                                isCross = true
                            )
                        )
                        usedHoriz.add(hIdx)
                        usedVert.add(vIdx)
                    }
                }
            }
        }

        horizontalMatches.forEachIndexed { idx, (type, set) ->
            if (!usedHoriz.contains(idx)) {
                groups.add(MatchGroup(set, type, isHorizontal = true, isVertical = false, isCross = false))
            }
        }

        verticalMatches.forEachIndexed { idx, (type, set) ->
            if (!usedVert.contains(idx)) {
                groups.add(MatchGroup(set, type, isHorizontal = false, isVertical = true, isCross = false))
            }
        }

        return groups
    }
}
