package com.example.intelligence

import com.example.game.Candy
import com.example.game.CandyType
import com.example.game.Cell
import com.example.game.GridPosition
import com.example.game.LevelConfig
import com.example.game.LevelObjective
import com.example.game.ObstacleType
import com.example.game.SpecialType
import kotlin.math.abs
import kotlin.random.Random

/**
 * BoardQualityValidator, PredictiveBoardEngine, BoardPatternDiversity & LevelRecoveryEngine
 *
 * Pre-display board validation and predictive candidate evaluation:
 * - Validates grid integrity, legal moves, possible matches, objective feasibility,
 *   zero accidental starting matches, and deadlock detection.
 * - Evaluates deterministic seeded candidates to match FairDifficultyAdjustment easy-match targets
 *   and avoid repetitive board patterns.
 * - Can prepare a genuine legal match-4 swap (NOT an auto-match) when mid-level quit recovery is armed.
 * - Strictly caps regeneration attempts and guarantees a safe non-deadlock fallback.
 * - Never mutates an already-displayed board without an explicit gameplay transition.
 */
object BoardQualityValidator {

    private val STANDARD_TYPES = listOf(
        CandyType.Strawberry,
        CandyType.Lemon,
        CandyType.Blueberry,
        CandyType.Grape,
        CandyType.Orange,
        CandyType.Mint
    )

    const val DEFAULT_MAX_ATTEMPTS = 28
    const val CANDIDATE_POOL_SIZE = 14

    data class GeneratedBoardPackage(
        val board: List<List<Cell>>,
        val validation: BoardValidationResult
    )

    /**
     * Read-only validation of any board state against its LevelConfig.
     */
    fun validateBoard(
        board: List<List<Cell>>,
        config: LevelConfig,
        boardSeed: Long = 0L,
        attemptsUsed: Int = 1,
        usedSafeFallback: Boolean = false
    ): BoardValidationResult {
        val issues = mutableListOf<String>()
        if (board.isEmpty() || board[0].isEmpty()) {
            return BoardValidationResult(
                isValid = false,
                legalMoveCount = 0,
                possibleMatchCount = 0,
                hasMatch4Opportunity = false,
                match4Move = null,
                hasAccidentalStartingMatches = false,
                isObjectiveFeasible = false,
                isDeadlock = true,
                boardSeed = boardSeed,
                attemptsUsed = attemptsUsed,
                usedSafeFallback = usedSafeFallback,
                issues = listOf("Empty board grid")
            )
        }

        val rows = board.size
        val cols = board[0].size
        val rectangular = board.all { it.size == cols }
        if (!rectangular) {
            issues.add("Non-rectangular grid dimensions")
        }

        val hasStartingMatches = hasAnyStartingMatch(board)
        if (hasStartingMatches) {
            issues.add("Accidental starting match detected")
        }

        val legalMoves = findAllLegalMoves(board)
        val legalMoveCount = legalMoves.size
        val isDeadlock = legalMoveCount == 0
        if (isDeadlock) {
            issues.add("Deadlock: zero legal moves")
        }

        val match4Move = legalMoves.firstOrNull { it.maxRunLength >= 4 }?.let { it.from to it.to }
        val objectiveFeasible = checkObjectiveFeasibility(board, config)
        if (!objectiveFeasible) {
            issues.add("Level objective is not feasible on current board")
        }

        val hash = BoardPatternDiversity.computePatternHash(board)
        val isValid = rectangular && !hasStartingMatches && !isDeadlock && objectiveFeasible

        return BoardValidationResult(
            isValid = isValid,
            legalMoveCount = legalMoveCount,
            possibleMatchCount = legalMoves.count { it.maxRunLength >= 3 || it.isSpecialSwap },
            hasMatch4Opportunity = match4Move != null,
            match4Move = match4Move,
            hasAccidentalStartingMatches = hasStartingMatches,
            isObjectiveFeasible = objectiveFeasible,
            isDeadlock = isDeadlock,
            boardSeed = boardSeed,
            attemptsUsed = attemptsUsed,
            usedSafeFallback = usedSafeFallback,
            patternHash = hash,
            issues = issues
        )
    }

    /**
     * PredictiveBoardEngine V2.5 entry point:
     * Generates and validates a deterministic seeded board before display using a 14-candidate pool,
     * multi-factor tactical/entropy fitness scoring, bounded pre-display pair sculpting for relief modes,
     * and genuine legal match-4 recovery when mid-level quit recovery is armed.
     */
    fun generateValidatedBoard(
        config: LevelConfig,
        rows: Int = 10,
        cols: Int = 8,
        baseSeed: Long = System.nanoTime(),
        easyMatchDeltaPercent: Float = 0f,
        preferMatch4Opportunity: Boolean = false,
        recentPatternHashes: Set<Int> = emptySet(),
        maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
        nextCandyId: () -> Int
    ): GeneratedBoardPackage {
        val safeMaxAttempts = maxAttempts.coerceIn(1, 50)
        var bestPackage: GeneratedBoardPackage? = null
        var bestFitness = Double.NEGATIVE_INFINITY
        var attempts = 0

        // Target legal move richness baseline (~10 legal moves on an 8x10 board)
        // +15% relief => ~14 legal moves; -10% challenge => ~7.5 legal moves (strictly bounded).
        val clampedDelta = easyMatchDeltaPercent.coerceIn(-0.15f, 0.20f)
        val targetLegalMoves = (10.0 * (1.0 + clampedDelta * 2.8)).coerceIn(5.0, 22.0)

        while (attempts < safeMaxAttempts) {
            attempts++
            val candidateSeed = baseSeed + (attempts * 31_337L)
            val rng = Random(candidateSeed)
            var candidate = buildRawMatchFreeBoard(config, rows, cols, rng, nextCandyId)

            if (clampedDelta > 0.01f) {
                candidate = applyBoundedEasyMatchSculpting(candidate, config, clampedDelta, rng, nextCandyId)
            }

            if (preferMatch4Opportunity) {
                candidate = prepareLegalMatch4Opportunity(candidate, nextCandyId)
            }

            val validation = validateBoard(
                board = candidate,
                config = config,
                boardSeed = candidateSeed,
                attemptsUsed = attempts
            )

            if (validation.isValid) {
                val moveFitness = -abs(validation.legalMoveCount - targetLegalMoves) * 3.4
                val rankedMoves = SmartMoveHintAnalyzer.rankAllMoves(candidate, config)
                val objectiveMoveCount = rankedMoves.count { it.clearsObjective }
                val specialMoveCount = rankedMoves.count { it.createsSpecial }
                val objectiveWeight = if (clampedDelta >= 0f) 5.5 else 2.0
                val tacticalFitness = (objectiveMoveCount.coerceAtMost(4) * objectiveWeight) +
                    (specialMoveCount.coerceAtMost(2) * if (clampedDelta >= 0f) 4.0 else 1.5)
                val balanceSnapshot = DynamicColorDistributionBalancer.analyzeBoardDistribution(
                    board = candidate,
                    level = config,
                    easyMatchDeltaPercent = clampedDelta
                )
                val entropyFitness = balanceSnapshot.balanceScore * 14.0 -
                    (if (balanceSnapshot.starvedTargetColor != null) 12.0 else 0.0)
                val diversityBonus = if (validation.patternHash !in recentPatternHashes) 12.0 else -15.0
                val match4Bonus = if (preferMatch4Opportunity && validation.hasMatch4Opportunity) 28.0 else 0.0
                val fitness = moveFitness + tacticalFitness + entropyFitness + diversityBonus + match4Bonus

                if (fitness > bestFitness) {
                    bestFitness = fitness
                    bestPackage = GeneratedBoardPackage(candidate, validation)
                }

                val satisfiedMatch4 = !preferMatch4Opportunity || validation.hasMatch4Opportunity
                val closeEnough = abs(validation.legalMoveCount - targetLegalMoves) <= 2.0
                if (attempts >= CANDIDATE_POOL_SIZE && satisfiedMatch4 && closeEnough) {
                    return bestPackage!!
                }
            }
        }

        if (bestPackage != null) {
            return bestPackage
        }

        // Guaranteed safe fallback: deterministically craft a valid legal swap without starting matches
        val fallbackSeed = baseSeed xor 0x5A5A5A5AL
        val fallbackBase = buildRawMatchFreeBoard(config, rows, cols, Random(fallbackSeed), nextCandyId)
        val safeBoard = guaranteeAtLeastOneLegalMove(fallbackBase, preferMatch4Opportunity, nextCandyId)
        val fallbackValidation = validateBoard(
            board = safeBoard,
            config = config,
            boardSeed = fallbackSeed,
            attemptsUsed = attempts,
            usedSafeFallback = true
        )
        return GeneratedBoardPackage(safeBoard, fallbackValidation)
    }

    /**
     * Bounded pre-display board sculpting (strictly before display, max 2 safe L-step nudges):
     * Gently creates 1-2 additional fair legal match-3 swaps (preferring target color on CollectCandy)
     * while strictly guaranteeing zero accidental starting matches.
     */
    private fun applyBoundedEasyMatchSculpting(
        board: List<List<Cell>>,
        config: LevelConfig,
        easyDelta: Float,
        rng: Random,
        nextCandyId: () -> Int
    ): List<List<Cell>> {
        val rows = board.size
        val cols = if (rows > 0) board[0].size else 0
        if (rows < 4 || cols < 4) return board

        val maxNudges = if (easyDelta >= 0.12f) 2 else 1
        var current = board
        var applied = 0
        val preferredColor = (config.objective as? LevelObjective.CollectCandy)?.candyType

        for (attempt in 0 until 12) {
            if (applied >= maxNudges) break
            val r = rng.nextInt(1, rows - 1)
            val c = rng.nextInt(0, cols - 2)
            val swapRow = if (r + 1 < rows) r + 1 else r - 1

            val cells = listOf(
                GridPosition(r, c),
                GridPosition(r, c + 1),
                GridPosition(r, c + 2),
                GridPosition(swapRow, c + 2)
            )
            if (cells.any { current[it.row][it.col].obstacle != ObstacleType.None || current[it.row][it.col].candy == null }) {
                continue
            }

            val color = if (preferredColor != null && applied == 0) {
                preferredColor
            } else {
                STANDARD_TYPES[rng.nextInt(STANDARD_TYPES.size)]
            }
            val alt = STANDARD_TYPES.first { it != color }

            val mutable = current.map { it.toMutableList() }
            mutable[r][c] = mutable[r][c].copy(candy = Candy(nextCandyId(), color))
            mutable[r][c + 1] = mutable[r][c + 1].copy(candy = Candy(nextCandyId(), color))
            mutable[r][c + 2] = mutable[r][c + 2].copy(candy = Candy(nextCandyId(), alt))
            mutable[swapRow][c + 2] = mutable[swapRow][c + 2].copy(candy = Candy(nextCandyId(), color))

            val candidate = mutable.map { it.toList() }
            if (!hasAnyStartingMatch(candidate)) {
                current = candidate
                applied++
            }
        }
        return current
    }

    /**
     * Safely shuffles an existing board (on explicit deadlock/shuffle gameplay transitions)
     * without changing obstacles or jelly states, guaranteeing >= 1 legal move and 0 starting matches.
     */
    fun safeShuffleBoard(
        board: List<List<Cell>>,
        config: LevelConfig,
        seed: Long = System.nanoTime(),
        nextCandyId: () -> Int
    ): GeneratedBoardPackage {
        val movablePositions = mutableListOf<GridPosition>()
        val movableCandies = mutableListOf<Candy>()
        for (r in board.indices) {
            for (c in board[r].indices) {
                val cell = board[r][c]
                if (cell.obstacle == ObstacleType.None && cell.candy != null) {
                    movablePositions.add(GridPosition(r, c))
                    movableCandies.add(cell.candy)
                }
            }
        }

        for (attempt in 1..20) {
            val attemptSeed = seed + attempt * 7_919L
            val shuffled = movableCandies.shuffled(Random(attemptSeed))
            val mutable = board.map { it.toMutableList() }
            movablePositions.forEachIndexed { idx, pos ->
                mutable[pos.row][pos.col] = mutable[pos.row][pos.col].copy(candy = shuffled[idx])
            }
            val candidate = mutable.map { it.toList() }
            val validation = validateBoard(candidate, config, boardSeed = attemptSeed, attemptsUsed = attempt)
            if (validation.isValid) {
                return GeneratedBoardPackage(candidate, validation)
            }
        }

        val repaired = guaranteeAtLeastOneLegalMove(board, preferMatch4 = false, nextCandyId = nextCandyId)
        val validation = validateBoard(repaired, config, boardSeed = seed, attemptsUsed = 21, usedSafeFallback = true)
        return GeneratedBoardPackage(repaired, validation)
    }

    /**
     * Prepares a genuine legal match-4 swap on a fresh (pre-display) board by arranging a
     * standard non-matching T/L-free pattern such as [X, X, Y, X] with an adjacent X above/below Y,
     * verifying zero accidental starting matches before accepting the placement.
     */
    internal fun prepareLegalMatch4Opportunity(
        board: List<List<Cell>>,
        nextCandyId: () -> Int
    ): List<List<Cell>> {
        val rows = board.size
        val cols = if (rows > 0) board[0].size else 0
        if (rows < 4 || cols < 4) return board

        // Check if board already contains a genuine legal match-4 swap
        if (findAllLegalMoves(board).any { it.maxRunLength >= 4 }) {
            return board
        }

        val centerRows = (2 until rows - 2).toList() + (0 until rows).toList()
        val centerCols = (1 until cols - 3).toList() + (0 until cols - 3).toList()

        for (r in centerRows.distinct()) {
            val swapRow = if (r + 1 < rows) r + 1 else r - 1
            if (swapRow !in 0 until rows) continue
            for (c in centerCols.distinct()) {
                val positions = listOf(
                    GridPosition(r, c),
                    GridPosition(r, c + 1),
                    GridPosition(r, c + 2),
                    GridPosition(r, c + 3),
                    GridPosition(swapRow, c + 2)
                )
                val allFree = positions.all { p ->
                    board[p.row][p.col].obstacle == ObstacleType.None &&
                        board[p.row][p.col].candy != null
                }
                if (!allFree) continue

                for (targetColor in STANDARD_TYPES) {
                    val altColor = STANDARD_TYPES.first { it != targetColor }
                    val mutable = board.map { it.toMutableList() }
                    mutable[r][c] = mutable[r][c].copy(candy = Candy(nextCandyId(), targetColor))
                    mutable[r][c + 1] = mutable[r][c + 1].copy(candy = Candy(nextCandyId(), targetColor))
                    mutable[r][c + 2] = mutable[r][c + 2].copy(candy = Candy(nextCandyId(), altColor))
                    mutable[r][c + 3] = mutable[r][c + 3].copy(candy = Candy(nextCandyId(), targetColor))
                    mutable[swapRow][c + 2] = mutable[swapRow][c + 2].copy(candy = Candy(nextCandyId(), targetColor))

                    val candidate = mutable.map { it.toList() }
                    if (!hasAnyStartingMatch(candidate) && findAllLegalMoves(candidate).any { it.maxRunLength >= 4 }) {
                        return candidate
                    }
                }
            }
        }
        return board
    }

    private fun guaranteeAtLeastOneLegalMove(
        board: List<List<Cell>>,
        preferMatch4: Boolean,
        nextCandyId: () -> Int
    ): List<List<Cell>> {
        if (preferMatch4) {
            val withMatch4 = prepareLegalMatch4Opportunity(board, nextCandyId)
            if (!hasAnyStartingMatch(withMatch4) && findAllLegalMoves(withMatch4).isNotEmpty()) {
                return withMatch4
            }
        }

        val rows = board.size
        val cols = if (rows > 0) board[0].size else 0
        for (r in 0 until rows) {
            val adjRow = if (r + 1 < rows) r + 1 else r - 1
            if (adjRow !in 0 until rows) continue
            for (c in 0 until cols - 2) {
                val p1 = GridPosition(r, c)
                val p2 = GridPosition(r, c + 1)
                val p3 = GridPosition(r, c + 2)
                val pSwap = GridPosition(adjRow, c + 2)
                val cells = listOf(p1, p2, p3, pSwap)
                if (cells.any { board[it.row][it.col].obstacle != ObstacleType.None }) continue

                for (color in STANDARD_TYPES) {
                    val alt = STANDARD_TYPES.first { it != color }
                    val mutable = board.map { it.toMutableList() }
                    mutable[p1.row][p1.col] = mutable[p1.row][p1.col].copy(candy = Candy(nextCandyId(), color))
                    mutable[p2.row][p2.col] = mutable[p2.row][p2.col].copy(candy = Candy(nextCandyId(), color))
                    mutable[p3.row][p3.col] = mutable[p3.row][p3.col].copy(candy = Candy(nextCandyId(), alt))
                    mutable[pSwap.row][pSwap.col] = mutable[pSwap.row][pSwap.col].copy(candy = Candy(nextCandyId(), color))
                    val candidate = mutable.map { it.toList() }
                    if (!hasAnyStartingMatch(candidate) && findAllLegalMoves(candidate).isNotEmpty()) {
                        return candidate
                    }
                }
            }
        }
        return board
    }

    private fun buildRawMatchFreeBoard(
        config: LevelConfig,
        rows: Int,
        cols: Int,
        rng: Random,
        nextCandyId: () -> Int
    ): List<List<Cell>> {
        val jellySet = config.initialJellyPositions.toSet()
        val iceSet = config.initialIcePositions.toSet()
        val chocSet = config.initialChocolatePositions.toSet()

        val grid = Array(rows) { r ->
            Array(cols) { c ->
                val pos = GridPosition(r, c)
                Cell(
                    position = pos,
                    candy = null,
                    obstacle = when {
                        pos in chocSet -> ObstacleType.Chocolate
                        pos in iceSet -> ObstacleType.Ice
                        else -> ObstacleType.None
                    },
                    jellyCount = if (pos in jellySet) 1 else 0
                )
            }
        }

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (grid[r][c].obstacle == ObstacleType.Chocolate) continue
                val excluded = mutableSetOf<CandyType>()
                if (c >= 2) {
                    val l1 = grid[r][c - 1].candy?.type
                    val l2 = grid[r][c - 2].candy?.type
                    if (l1 != null && l1 == l2) excluded.add(l1)
                }
                if (r >= 2) {
                    val u1 = grid[r - 1][c].candy?.type
                    val u2 = grid[r - 2][c].candy?.type
                    if (u1 != null && u1 == u2) excluded.add(u1)
                }
                val available = STANDARD_TYPES.filterNot { it in excluded }
                val chosen = if (available.isNotEmpty()) {
                    available[rng.nextInt(available.size)]
                } else {
                    STANDARD_TYPES[rng.nextInt(STANDARD_TYPES.size)]
                }
                grid[r][c] = grid[r][c].copy(
                    candy = Candy(id = nextCandyId(), type = chosen, specialType = SpecialType.None)
                )
            }
        }
        return grid.map { it.toList() }
    }

    private fun checkObjectiveFeasibility(board: List<List<Cell>>, config: LevelConfig): Boolean {
        val playableCells = board.sumOf { row ->
            row.count { it.obstacle != ObstacleType.Chocolate && it.candy != null }
        }
        if (playableCells < 9) return false

        return when (config.objective) {
            is LevelObjective.TargetScore -> true
            is LevelObjective.ClearAllJelly -> {
                val jellyCells = board.sumOf { row -> row.count { it.jellyCount > 0 } }
                jellyCells > 0 || config.initialJellyPositions.isEmpty()
            }
            is LevelObjective.CollectCandy -> playableCells >= 9
        }
    }

    internal data class LegalMoveEvaluation(
        val from: GridPosition,
        val to: GridPosition,
        val maxRunLength: Int,
        val isSpecialSwap: Boolean
    )

    internal fun findAllLegalMoves(board: List<List<Cell>>): List<LegalMoveEvaluation> {
        val rows = board.size
        val cols = if (rows > 0) board[0].size else 0
        val moves = mutableListOf<LegalMoveEvaluation>()

        fun evaluatePair(p1: GridPosition, p2: GridPosition) {
            val cell1 = board[p1.row][p1.col]
            val cell2 = board[p2.row][p2.col]
            if (cell1.obstacle != ObstacleType.None || cell2.obstacle != ObstacleType.None) return
            val c1 = cell1.candy ?: return
            val c2 = cell2.candy ?: return
            if (c1.type == CandyType.Empty || c2.type == CandyType.Empty) return

            val isSpecial = c1.specialType != SpecialType.None ||
                c2.specialType != SpecialType.None ||
                c1.type == CandyType.RainbowBomb ||
                c2.type == CandyType.RainbowBomb
            if (isSpecial) {
                moves.add(LegalMoveEvaluation(p1, p2, maxRunLength = 4, isSpecialSwap = true))
                return
            }

            if (c1.type == c2.type) return

            val maxRun = maxOf(
                longestRunIfPlaced(board, p1.row, p1.col, c2.type, ignorePos = p2, replacedAtIgnore = c1.type),
                longestRunIfPlaced(board, p2.row, p2.col, c1.type, ignorePos = p1, replacedAtIgnore = c2.type)
            )
            if (maxRun >= 3) {
                moves.add(LegalMoveEvaluation(p1, p2, maxRunLength = maxRun, isSpecialSwap = false))
            }
        }

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (c + 1 < cols) evaluatePair(GridPosition(r, c), GridPosition(r, c + 1))
                if (r + 1 < rows) evaluatePair(GridPosition(r, c), GridPosition(r + 1, c))
            }
        }
        return moves
    }

    private fun longestRunIfPlaced(
        board: List<List<Cell>>,
        row: Int,
        col: Int,
        placedType: CandyType,
        ignorePos: GridPosition,
        replacedAtIgnore: CandyType
    ): Int {
        val rows = board.size
        val cols = board[0].size

        fun typeAt(r: Int, c: Int): CandyType? {
            if (r !in 0 until rows || c !in 0 until cols) return null
            if (r == row && c == col) return placedType
            if (r == ignorePos.row && c == ignorePos.col) return replacedAtIgnore
            val cell = board[r][c]
            if (cell.obstacle == ObstacleType.Chocolate) return null
            return cell.candy?.type
        }

        var horiz = 1
        var c = col - 1
        while (c >= 0 && typeAt(row, c) == placedType) {
            horiz++
            c--
        }
        c = col + 1
        while (c < cols && typeAt(row, c) == placedType) {
            horiz++
            c++
        }

        var vert = 1
        var r = row - 1
        while (r >= 0 && typeAt(r, col) == placedType) {
            vert++
            r--
        }
        r = row + 1
        while (r < rows && typeAt(r, col) == placedType) {
            vert++
            r++
        }

        return maxOf(horiz, vert)
    }

    internal fun hasAnyStartingMatch(board: List<List<Cell>>): Boolean {
        val rows = board.size
        val cols = if (rows > 0) board[0].size else 0

        for (r in 0 until rows) {
            var run = 1
            for (c in 1 until cols) {
                val curr = board[r][c].candy?.type
                val prev = board[r][c - 1].candy?.type
                if (curr != null && prev != null && curr == prev && curr != CandyType.RainbowBomb && curr != CandyType.Empty) {
                    run++
                    if (run >= 3) return true
                } else {
                    run = 1
                }
            }
        }

        for (c in 0 until cols) {
            var run = 1
            for (r in 1 until rows) {
                val curr = board[r][c].candy?.type
                val prev = board[r - 1][c].candy?.type
                if (curr != null && prev != null && curr == prev && curr != CandyType.RainbowBomb && curr != CandyType.Empty) {
                    run++
                    if (run >= 3) return true
                } else {
                    run = 1
                }
            }
        }
        return false
    }
}

/**
 * BoardPatternDiversity: computes a compact structural hash of candy types to detect
 * and avoid repetitive board layouts across consecutive attempts.
 */
object BoardPatternDiversity {
    fun computePatternHash(board: List<List<Cell>>): Int {
        var h = 17
        for (row in board) {
            for (cell in row) {
                val ordinal = cell.candy?.type?.ordinal ?: -1
                h = 31 * h + ordinal
            }
        }
        return h
    }
}

/**
 * LevelRecoveryEngine: safely preserves/recovers interrupted level identifiers and
 * guarantees clean resume or fair restart semantics without mutating displayed boards.
 */
object LevelRecoveryEngine {
    @Volatile
    var lastInterruptedLevelId: Int? = null
        private set

    fun markLevelActive(levelId: Int) {
        lastInterruptedLevelId = levelId
    }

    fun markLevelFinished() {
        lastInterruptedLevelId = null
    }
}
