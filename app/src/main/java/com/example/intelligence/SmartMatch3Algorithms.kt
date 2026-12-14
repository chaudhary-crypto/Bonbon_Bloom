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
 * Ranked tactical move recommendation produced by [SmartMoveHintAnalyzer].
 */
data class RankedMoveHint(
    val from: GridPosition,
    val to: GridPosition,
    val score: Int,
    val tacticalReason: String,
    val createsSpecial: Boolean = false,
    val clearsObjective: Boolean = false,
    val maxRunLength: Int = 3
)

enum class MomentumState {
    HOT_STREAK,
    STEADY_FLOW,
    STALLING,
    CRITICAL_STALL
}

data class MomentumTelemetry(
    val state: MomentumState = MomentumState.STEADY_FLOW,
    val movesEvaluated: Int = 0,
    val lastCascadeDepth: Int = 0,
    val peakCascadeDepth: Int = 0,
    val averageCascadeDepth: Float = 0f,
    val moveEfficiencyRatio: Float = 1f,
    val consecutiveZeroProgressMoves: Int = 0
)

data class RefillBalanceSnapshot(
    val colorCounts: Map<CandyType, Int> = emptyMap(),
    val balanceScore: Float = 1f, // 0..1 where 1 = perfectly balanced
    val starvedTargetColor: CandyType? = null,
    val activeFairDeltaPercent: Float = 0f
)

/**
 * Algorithm 1: SmartMoveHintAnalyzer
 *
 * Objective-aware tactical move evaluator with 1-step lookahead & gravity leverage:
 * - Ranks Special+Special combos (Rainbow+Rainbow > Rainbow+Special > Rocket+Bomb > Bomb+Bomb > Rocket+Rocket).
 * - Ranks Match-5 (Rainbow Bomb) > T/L Cross (Wrapped Bomb) > Match-4 (Striped Rocket) > Match-3.
 * - Heavily rewards moves that directly clear Jelly cells, collect target colors, or crack Ice/Chocolate.
 * - Applies lower-board gravity leverage bonus (lower clears shift more columns and trigger deeper cascades).
 * - Estimates 1-step cascade synergy when matching tiles clear beneath matching neighbors.
 */
object SmartMoveHintAnalyzer {

    private val STANDARD_TYPES = listOf(
        CandyType.Strawberry,
        CandyType.Lemon,
        CandyType.Blueberry,
        CandyType.Grape,
        CandyType.Orange,
        CandyType.Mint
    )

    fun rankAllMoves(
        board: List<List<Cell>>,
        level: LevelConfig,
        preferSpecial: Boolean = false
    ): List<RankedMoveHint> {
        if (board.isEmpty() || board[0].isEmpty()) return emptyList()
        val rows = board.size
        val cols = board[0].size
        val targetCandy = (level.objective as? LevelObjective.CollectCandy)?.candyType
        val isJellyGoal = level.objective is LevelObjective.ClearAllJelly
        val ranked = mutableListOf<RankedMoveHint>()

        fun evaluatePair(p1: GridPosition, p2: GridPosition) {
            val cell1 = board[p1.row][p1.col]
            val cell2 = board[p2.row][p2.col]
            if (cell1.obstacle != ObstacleType.None || cell2.obstacle != ObstacleType.None) return
            val c1 = cell1.candy ?: return
            val c2 = cell2.candy ?: return
            if (c1.type == CandyType.Empty || c2.type == CandyType.Empty) return

            val specialHint = evaluateSpecialSwap(board, p1, p2, c1, c2, targetCandy, isJellyGoal, preferSpecial)
            if (specialHint != null) {
                ranked.add(specialHint)
                return
            }

            if (c1.type == c2.type) return

            val match1 = evaluateMatchAt(board, p1.row, p1.col, c2.type, ignorePos = p2, replacedAtIgnore = c1.type)
            val match2 = evaluateMatchAt(board, p2.row, p2.col, c1.type, ignorePos = p1, replacedAtIgnore = c2.type)
            if (match1.matchedPositions.isEmpty() && match2.matchedPositions.isEmpty()) return

            val allMatched = mutableSetOf<GridPosition>()
            allMatched.addAll(match1.matchedPositions)
            allMatched.addAll(match2.matchedPositions)

            val maxRun = maxOf(match1.maxLinearRun, match2.maxLinearRun)
            val isCross = match1.isCross || match2.isCross
            var score = allMatched.size * 30
            var createsSpecial = false
            var reason = "Match-${maxRun.coerceAtLeast(3)}"

            when {
                maxRun >= 5 && !isCross -> {
                    score += 460
                    createsSpecial = true
                    reason = "Match-5 Rainbow Bomb"
                }
                isCross -> {
                    score += 380
                    createsSpecial = true
                    reason = "T/L Wrapped Bomb"
                }
                maxRun == 4 -> {
                    score += 290
                    createsSpecial = true
                    reason = "Match-4 Striped Rocket"
                }
            }

            // Double-match swap (both swapped candies form matches simultaneously!)
            if (match1.matchedPositions.isNotEmpty() && match2.matchedPositions.isNotEmpty()) {
                score += 110
                if (!createsSpecial) reason = "Double Match Combo"
            }

            var clearsObjective = false
            if (targetCandy != null) {
                val targetHits = (if (match1.matchedPositions.isNotEmpty() && c2.type == targetCandy) match1.matchedPositions.size else 0) +
                    (if (match2.matchedPositions.isNotEmpty() && c1.type == targetCandy) match2.matchedPositions.size else 0)
                if (targetHits > 0) {
                    score += targetHits * 55 + 90
                    clearsObjective = true
                    if (!createsSpecial) reason = "Collect Target Color"
                }
            }

            if (isJellyGoal) {
                val jellyHits = allMatched.count { pos -> board[pos.row][pos.col].jellyCount > 0 }
                if (jellyHits > 0) {
                    score += jellyHits * 145
                    clearsObjective = true
                    if (!createsSpecial) reason = "Clears $jellyHits Jelly"
                }
            }

            // Adjacent obstacle breaking (Ice / Chocolate)
            val adjacentObstacles = countAdjacentObstacles(board, allMatched)
            if (adjacentObstacles > 0) {
                score += adjacentObstacles * 95
                if (!createsSpecial && !clearsObjective) reason = "Breaks Obstacles"
            }

            // Gravity leverage: lower rows cause larger column shifts & stronger cascades
            val avgRow = allMatched.map { it.row }.average()
            score += (avgRow * 9.0).toInt()

            // 1-step cascade potential: check if tiles directly above matched cells pair up
            val cascadeBonus = estimateCascadeSynergy(board, allMatched)
            score += cascadeBonus

            ranked.add(
                RankedMoveHint(
                    from = p1,
                    to = p2,
                    score = score,
                    tacticalReason = reason,
                    createsSpecial = createsSpecial,
                    clearsObjective = clearsObjective,
                    maxRunLength = maxRun.coerceAtLeast(3)
                )
            )
        }

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (c + 1 < cols) evaluatePair(GridPosition(r, c), GridPosition(r, c + 1))
                if (r + 1 < rows) evaluatePair(GridPosition(r, c), GridPosition(r + 1, c))
            }
        }

        return ranked.sortedByDescending { it.score }
    }

    fun findBestTacticalMove(
        board: List<List<Cell>>,
        level: LevelConfig,
        preferSpecial: Boolean = false
    ): RankedMoveHint? = rankAllMoves(board, level, preferSpecial).firstOrNull()

    private fun evaluateSpecialSwap(
        board: List<List<Cell>>,
        p1: GridPosition,
        p2: GridPosition,
        c1: Candy,
        c2: Candy,
        targetCandy: CandyType?,
        isJellyGoal: Boolean,
        preferSpecial: Boolean
    ): RankedMoveHint? {
        val isR1 = c1.specialType == SpecialType.Rainbow || c1.type == CandyType.RainbowBomb
        val isR2 = c2.specialType == SpecialType.Rainbow || c2.type == CandyType.RainbowBomb
        val isRocket1 = c1.specialType == SpecialType.RocketRow || c1.specialType == SpecialType.RocketCol
        val isRocket2 = c2.specialType == SpecialType.RocketRow || c2.specialType == SpecialType.RocketCol
        val isBomb1 = c1.specialType == SpecialType.Bomb
        val isBomb2 = c2.specialType == SpecialType.Bomb

        if (!isR1 && !isR2 && !isRocket1 && !isRocket2 && !isBomb1 && !isBomb2) return null

        val boost = if (preferSpecial) 220 else 0
        return when {
            isR1 && isR2 -> RankedMoveHint(p1, p2, 1200 + boost, "Super Rainbow Wipeout", true, true, 5)
            (isR1 && (isRocket2 || isBomb2)) || (isR2 && (isRocket1 || isBomb1)) ->
                RankedMoveHint(p1, p2, 920 + boost, "Rainbow + Special Mega Combo", true, true, 5)
            (isRocket1 && isBomb2) || (isRocket2 && isBomb1) ->
                RankedMoveHint(p1, p2, 760 + boost, "3x3 Mega Cross Blast", true, true, 5)
            isBomb1 && isBomb2 -> RankedMoveHint(p1, p2, 660 + boost, "5x5 Twin Bomb Blast", true, true, 4)
            isRocket1 && isRocket2 -> RankedMoveHint(p1, p2, 560 + boost, "Row + Col Cross Beam", true, true, 4)
            isR1 || isR2 -> {
                val other = if (isR1) c2 else c1
                val colorCount = board.sumOf { row -> row.count { it.candy?.type == other.type } }
                val targetBonus = if (targetCandy != null && other.type == targetCandy) 240 else 0
                RankedMoveHint(
                    p1, p2,
                    score = 420 + colorCount * 22 + targetBonus + boost,
                    tacticalReason = if (targetBonus > 0) "Rainbow Clear Target Color" else "Rainbow Color Sweep ($colorCount)",
                    createsSpecial = true,
                    clearsObjective = targetBonus > 0 || isJellyGoal,
                    maxRunLength = 5
                )
            }
            else -> {
                // Single Rocket or Bomb: score by how many jellies/obstacles/target candies sit in its blast zone
                val specialCandy = if (isRocket1 || isBomb1) c1 else c2
                val origin = if (isRocket1 || isBomb1) p2 else p1
                val blastCells = computeSingleSpecialFootprint(specialCandy.specialType, origin, board.size, board[0].size)
                val jellyHits = if (isJellyGoal) blastCells.count { board[it.row][it.col].jellyCount > 0 } else 0
                val targetHits = if (targetCandy != null) blastCells.count { board[it.row][it.col].candy?.type == targetCandy } else 0
                val obstacleHits = blastCells.count { board[it.row][it.col].obstacle != ObstacleType.None }
                val score = 260 + boost + jellyHits * 110 + targetHits * 45 + obstacleHits * 75
                RankedMoveHint(
                    p1, p2,
                    score = score,
                    tacticalReason = if (jellyHits > 0) "Special Clears $jellyHits Jelly" else "Special Candy Blast",
                    createsSpecial = true,
                    clearsObjective = jellyHits > 0 || targetHits > 0,
                    maxRunLength = 4
                )
            }
        }
    }

    private fun computeSingleSpecialFootprint(
        specialType: SpecialType,
        origin: GridPosition,
        rows: Int,
        cols: Int
    ): List<GridPosition> {
        return when (specialType) {
            SpecialType.RocketRow -> (0 until cols).map { c -> GridPosition(origin.row, c) }
            SpecialType.RocketCol -> (0 until rows).map { r -> GridPosition(r, origin.col) }
            SpecialType.Bomb -> buildList {
                for (dr in -1..1) {
                    for (dc in -1..1) {
                        val nr = origin.row + dr
                        val nc = origin.col + dc
                        if (nr in 0 until rows && nc in 0 until cols) add(GridPosition(nr, nc))
                    }
                }
            }
            else -> emptyList()
        }
    }

    private data class MatchScanResult(
        val matchedPositions: Set<GridPosition>,
        val maxLinearRun: Int,
        val isCross: Boolean
    )

    private fun evaluateMatchAt(
        board: List<List<Cell>>,
        row: Int,
        col: Int,
        placedType: CandyType,
        ignorePos: GridPosition,
        replacedAtIgnore: CandyType
    ): MatchScanResult {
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

        val horiz = mutableListOf(GridPosition(row, col))
        var c = col - 1
        while (c >= 0 && typeAt(row, c) == placedType) {
            horiz.add(GridPosition(row, c))
            c--
        }
        c = col + 1
        while (c < cols && typeAt(row, c) == placedType) {
            horiz.add(GridPosition(row, c))
            c++
        }

        val vert = mutableListOf(GridPosition(row, col))
        var r = row - 1
        while (r >= 0 && typeAt(r, col) == placedType) {
            vert.add(GridPosition(r, col))
            r--
        }
        r = row + 1
        while (r < rows && typeAt(r, col) == placedType) {
            vert.add(GridPosition(r, col))
            r++
        }

        val hValid = horiz.size >= 3
        val vValid = vert.size >= 3
        if (!hValid && !vValid) return MatchScanResult(emptySet(), 0, false)

        val merged = mutableSetOf<GridPosition>()
        if (hValid) merged.addAll(horiz)
        if (vValid) merged.addAll(vert)

        return MatchScanResult(
            matchedPositions = merged,
            maxLinearRun = maxOf(if (hValid) horiz.size else 0, if (vValid) vert.size else 0),
            isCross = hValid && vValid
        )
    }

    private fun countAdjacentObstacles(board: List<List<Cell>>, matched: Set<GridPosition>): Int {
        val rows = board.size
        val cols = board[0].size
        val hitObstacles = mutableSetOf<GridPosition>()
        val dirs = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
        for (pos in matched) {
            for ((dr, dc) in dirs) {
                val nr = pos.row + dr
                val nc = pos.col + dc
                if (nr in 0 until rows && nc in 0 until cols) {
                    val obs = board[nr][nc].obstacle
                    if (obs == ObstacleType.Ice || obs == ObstacleType.Chocolate) {
                        hitObstacles.add(GridPosition(nr, nc))
                    }
                }
            }
        }
        return hitObstacles.size
    }

    private fun estimateCascadeSynergy(board: List<List<Cell>>, matched: Set<GridPosition>): Int {
        val cols = board[0].size
        var synergy = 0
        val columnsTouched = matched.groupBy { it.col }
        for ((col, positions) in columnsTouched) {
            val topClearedRow = positions.minOf { it.row }
            if (topClearedRow > 0) {
                val droppingType = board[topClearedRow - 1][col].candy?.type ?: continue
                val landingRow = positions.maxOf { it.row }
                if (col - 1 >= 0 && board[landingRow][col - 1].candy?.type == droppingType) synergy += 18
                if (col + 1 < cols && board[landingRow][col + 1].candy?.type == droppingType) synergy += 18
            }
        }
        return synergy.coerceAtMost(90)
    }

    fun standardCandyTypes(): List<CandyType> = STANDARD_TYPES
}

/**
 * Algorithm 2: DynamicColorDistributionBalancer
 *
 * Fair, bounded candy refill spawner used ONLY for newly generated candies during gravity refill
 * (never mutates displayed tiles, never guarantees wins, always keeps all 6 colors active):
 * - Prevents unfair target-color starvation on CollectCandy levels (< 10% share on board).
 * - Dampens overcrowded colors (> 30% share) to maintain healthy board entropy.
 * - Aligns spawn weights within bounded fairness limits with FairDifficultyAdjustment
 *   (+15% easy-match synergy relief on fail streaks / short sessions, -10% diversity on 3+ win streaks).
 */
object DynamicColorDistributionBalancer {

    private val STANDARD_TYPES = SmartMoveHintAnalyzer.standardCandyTypes()

    fun analyzeBoardDistribution(
        board: List<List<Cell>>,
        level: LevelConfig,
        easyMatchDeltaPercent: Float = 0f
    ): RefillBalanceSnapshot {
        val counts = STANDARD_TYPES.associateWith { 0 }.toMutableMap()
        var totalPlayable = 0
        for (row in board) {
            for (cell in row) {
                val type = cell.candy?.type
                if (type != null && type in counts) {
                    counts[type] = (counts[type] ?: 0) + 1
                    totalPlayable++
                }
            }
        }
        if (totalPlayable == 0) {
            return RefillBalanceSnapshot(counts, 1f, null, easyMatchDeltaPercent)
        }
        val expected = totalPlayable.toFloat() / STANDARD_TYPES.size.toFloat()
        val avgDeviation = counts.values.map { abs(it - expected) / expected.coerceAtLeast(1f) }.average().toFloat()
        val balanceScore = (1f - avgDeviation * 0.65f).coerceIn(0f, 1f)

        val targetType = (level.objective as? LevelObjective.CollectCandy)?.candyType
        val starvedTarget = if (targetType != null) {
            val share = (counts[targetType] ?: 0).toFloat() / totalPlayable.toFloat()
            if (share < 0.11f) targetType else null
        } else {
            null
        }
        return RefillBalanceSnapshot(
            colorCounts = counts,
            balanceScore = balanceScore,
            starvedTargetColor = starvedTarget,
            activeFairDeltaPercent = easyMatchDeltaPercent
        )
    }

    fun selectRefillCandyType(
        board: List<List<Cell>>,
        row: Int,
        col: Int,
        level: LevelConfig,
        easyMatchDeltaPercent: Float,
        tightDropBias: Float,
        rng: Random = Random.Default
    ): CandyType {
        val snapshot = analyzeBoardDistribution(board, level, easyMatchDeltaPercent)
        val total = snapshot.colorCounts.values.sum().coerceAtLeast(1)
        val rows = board.size
        val cols = if (rows > 0) board[0].size else 0

        val neighbors = buildSet {
            if (row + 1 < rows) board[row + 1][col].candy?.type?.let { add(it) }
            if (row - 1 >= 0) board[row - 1][col].candy?.type?.let { add(it) }
            if (col - 1 >= 0) board[row][col - 1].candy?.type?.let { add(it) }
            if (col + 1 < cols) board[row][col + 1].candy?.type?.let { add(it) }
        }

        val clampedDelta = easyMatchDeltaPercent.coerceIn(-0.10f, 0.15f)
        val clampedTight = tightDropBias.coerceIn(0f, 0.45f)
        val targetCandy = (level.objective as? LevelObjective.CollectCandy)?.candyType

        val weights = DoubleArray(STANDARD_TYPES.size) { idx ->
            val type = STANDARD_TYPES[idx]
            var w = 1.0
            val share = (snapshot.colorCounts[type] ?: 0).toDouble() / total.toDouble()

            // Entropy guard: gently uplift underrepresented colors & dampen overcrowded ones
            if (share < 0.08) w *= 1.35
            else if (share > 0.28) w *= 0.72

            // Anti-starvation protection for CollectCandy objective
            if (targetCandy == type) {
                if (snapshot.starvedTargetColor == type) {
                    w *= 1.45
                } else if (clampedDelta > 0f) {
                    w *= (1.0 + clampedDelta * 1.4)
                }
            }

            // Bounded FairDifficultyAdjustment synergy vs challenge
            if (type in neighbors) {
                if (clampedDelta > 0f) {
                    // Mild bounded neighbor synergy during fail-streak / short-session relief
                    w *= (1.0 + clampedDelta * 2.0) // max +30% relative weight on neighbor color
                } else if (clampedDelta < 0f) {
                    // Mild bounded diversity on 3+ win streaks
                    w *= (1.0 + clampedDelta * 1.5).coerceAtLeast(0.75)
                }
                if (clampedTight > 0f) {
                    w *= (1.0 - clampedTight * 0.65).coerceAtLeast(0.45)
                }
            }

            w.coerceAtLeast(0.15)
        }

        val totalWeight = weights.sum()
        var roll = rng.nextDouble() * totalWeight
        for (i in STANDARD_TYPES.indices) {
            roll -= weights[i]
            if (roll <= 0.0) return STANDARD_TYPES[i]
        }
        return STANDARD_TYPES.last()
    }
}

/**
 * Algorithm 3: SmartShuffleOptimizer
 *
 * Tactical reshuffle engine for both player Shuffle boosters and auto-deadlock recovery:
 * - Strictly preserves the exact multiset of existing movable candies & special candies (100% fair).
 * - Evaluates up to [candidateCount] deterministic permutations to select a zero-starting-match board
 *   with healthy legal move richness AND the strongest objective-aligned top move.
 */
object SmartShuffleOptimizer {

    data class SmartShuffleResult(
        val board: List<List<Cell>>,
        val validation: BoardValidationResult,
        val topMoveScore: Int
    )

    fun optimizeShuffle(
        board: List<List<Cell>>,
        level: LevelConfig,
        seed: Long = System.nanoTime(),
        candidateCount: Int = 16,
        nextCandyId: () -> Int
    ): SmartShuffleResult {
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

        var bestBoard: List<List<Cell>>? = null
        var bestValidation: BoardValidationResult? = null
        var bestTopScore = Int.MIN_VALUE
        var bestCombinedScore = Double.NEGATIVE_INFINITY

        val safeCandidates = candidateCount.coerceIn(4, 32)
        for (attempt in 1..safeCandidates) {
            val attemptSeed = seed + attempt * 10_429L
            val shuffled = movableCandies.shuffled(Random(attemptSeed))
            val mutable = board.map { it.toMutableList() }
            movablePositions.forEachIndexed { idx, pos ->
                mutable[pos.row][pos.col] = mutable[pos.row][pos.col].copy(candy = shuffled[idx])
            }
            val candidate = mutable.map { it.toList() }
            val validation = BoardQualityValidator.validateBoard(
                board = candidate,
                config = level,
                boardSeed = attemptSeed,
                attemptsUsed = attempt
            )
            if (!validation.isValid) continue

            val topMove = SmartMoveHintAnalyzer.findBestTacticalMove(candidate, level)
            val topScore = topMove?.score ?: 0
            val combined = (validation.legalMoveCount.coerceAtMost(14) * 18.0) +
                (topScore * 0.45) +
                (if (validation.hasMatch4Opportunity) 80.0 else 0.0)

            if (combined > bestCombinedScore) {
                bestCombinedScore = combined
                bestBoard = candidate
                bestValidation = validation
                bestTopScore = topScore
            }
        }

        if (bestBoard != null && bestValidation != null) {
            return SmartShuffleResult(bestBoard, bestValidation, bestTopScore)
        }

        // Safe fallback via BoardQualityValidator
        val fallback = BoardQualityValidator.safeShuffleBoard(board, level, seed, nextCandyId)
        val topScore = SmartMoveHintAnalyzer.findBestTacticalMove(fallback.board, level)?.score ?: 0
        return SmartShuffleResult(fallback.board, fallback.validation, topScore)
    }
}

/**
 * Algorithm 4: CascadeComboMomentumEngine
 *
 * Tracks per-level real-time cascade depth, objective progress per move, and player flow momentum.
 */
class CascadeComboMomentumEngine {
    private var movesEvaluated: Int = 0
    private var totalCascadeDepth: Int = 0
    private var lastCascadeDepth: Int = 0
    private var peakCascadeDepth: Int = 0
    private var consecutiveZeroProgressMoves: Int = 0
    private var latestEfficiencyRatio: Float = 1f

    fun resetForLevel() {
        movesEvaluated = 0
        totalCascadeDepth = 0
        lastCascadeDepth = 0
        peakCascadeDepth = 0
        consecutiveZeroProgressMoves = 0
        latestEfficiencyRatio = 1f
    }

    fun recordSettledMove(
        cascadeDepth: Int,
        objectiveDelta: Int,
        remainingObjective: Int,
        movesLeft: Int,
        totalLevelObjective: Int,
        maxMoves: Int
    ): MomentumTelemetry {
        movesEvaluated++
        val safeDepth = cascadeDepth.coerceAtLeast(1)
        lastCascadeDepth = safeDepth
        totalCascadeDepth += safeDepth
        if (safeDepth > peakCascadeDepth) peakCascadeDepth = safeDepth

        if (objectiveDelta <= 0) {
            consecutiveZeroProgressMoves++
        } else {
            consecutiveZeroProgressMoves = 0
        }

        val completedFraction = if (totalLevelObjective > 0) {
            ((totalLevelObjective - remainingObjective).toFloat() / totalLevelObjective.toFloat()).coerceIn(0f, 1f)
        } else {
            1f
        }
        val movesSpentFraction = if (maxMoves > 0) {
            ((maxMoves - movesLeft).toFloat() / maxMoves.toFloat()).coerceIn(0.05f, 1f)
        } else {
            1f
        }
        latestEfficiencyRatio = (completedFraction / movesSpentFraction).coerceIn(0f, 3f)
        return snapshot()
    }

    fun snapshot(): MomentumTelemetry {
        val avgDepth = if (movesEvaluated > 0) totalCascadeDepth.toFloat() / movesEvaluated.toFloat() else 0f
        val state = when {
            consecutiveZeroProgressMoves >= 4 || (movesEvaluated >= 4 && latestEfficiencyRatio < 0.40f) ->
                MomentumState.CRITICAL_STALL
            consecutiveZeroProgressMoves >= 2 || (movesEvaluated >= 3 && latestEfficiencyRatio < 0.72f) ->
                MomentumState.STALLING
            lastCascadeDepth >= 3 || latestEfficiencyRatio >= 1.25f ->
                MomentumState.HOT_STREAK
            else -> MomentumState.STEADY_FLOW
        }
        return MomentumTelemetry(
            state = state,
            movesEvaluated = movesEvaluated,
            lastCascadeDepth = lastCascadeDepth,
            peakCascadeDepth = peakCascadeDepth,
            averageCascadeDepth = avgDepth,
            moveEfficiencyRatio = latestEfficiencyRatio,
            consecutiveZeroProgressMoves = consecutiveZeroProgressMoves
        )
    }
}

/**
 * Algorithm 5: StuckPlayerDetector
 *
 * Monitors consecutive invalid swaps and stalled zero-progress moves to accelerate
 * objective-aligned tactical move hints cleanly without modifying the board.
 */
class StuckPlayerDetector {
    private var consecutiveInvalidSwaps: Int = 0
    private var totalInvalidSwapsInLevel: Int = 0

    fun resetForLevel() {
        consecutiveInvalidSwaps = 0
        totalInvalidSwapsInLevel = 0
    }

    fun recordSwapAttempt(validMatch: Boolean) {
        if (validMatch) {
            consecutiveInvalidSwaps = 0
        } else {
            consecutiveInvalidSwaps++
            totalInvalidSwapsInLevel++
        }
    }

    fun consecutiveInvalidCount(): Int = consecutiveInvalidSwaps
    fun totalInvalidCount(): Int = totalInvalidSwapsInLevel

    fun computeAdaptiveHintDelayMs(movesLeft: Int, momentumState: MomentumState): Long {
        return when {
            movesLeft in 1..3 -> 1_500L
            consecutiveInvalidSwaps >= 2 || momentumState == MomentumState.CRITICAL_STALL -> 2_100L
            consecutiveInvalidSwaps == 1 || momentumState == MomentumState.STALLING -> 2_800L
            else -> 4_000L
        }
    }
}
