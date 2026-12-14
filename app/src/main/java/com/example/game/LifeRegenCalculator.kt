package com.example.game

/**
 * Pure, deterministic 5-Lives / 30-Minute Recharge calculator.
 *
 * Rules:
 * - Maximum lives cap is 5.
 * - One life regenerates every 30 minutes (1,800,000 ms) whenever lives < maxLives.
 * - Lives are never lost on level start or win; only on level loss or mid-game quit after >= 1 move.
 */
object LifeRegenCalculator {
    const val MAX_LIVES = 5
    const val LIFE_REGEN_INTERVAL_MS = 30L * 60L * 1000L

    data class LifeRegenSnapshot(
        val effectiveLives: Int,
        val maxLives: Int,
        val livesRecovered: Int,
        val updatedLastLifeUpdateMs: Long,
        val msUntilNextLife: Long,
        val msUntilFullLives: Long,
        val currentHeartProgress: Float,
        val isFull: Boolean,
        val hasInfiniteLives: Boolean
    )

    fun compute(
        currentLives: Int,
        maxLives: Int = MAX_LIVES,
        lastLifeUpdateMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        hasInfiniteLives: Boolean = false
    ): LifeRegenSnapshot {
        val safeMax = maxLives.coerceAtLeast(1)
        val clampedLives = currentLives.coerceIn(0, safeMax)

        if (hasInfiniteLives || clampedLives >= safeMax) {
            return LifeRegenSnapshot(
                effectiveLives = if (hasInfiniteLives) safeMax else clampedLives,
                maxLives = safeMax,
                livesRecovered = 0,
                updatedLastLifeUpdateMs = if (clampedLives >= safeMax) nowMs else lastLifeUpdateMs,
                msUntilNextLife = 0L,
                msUntilFullLives = 0L,
                currentHeartProgress = 1f,
                isFull = true,
                hasInfiniteLives = hasInfiniteLives
            )
        }

        val safeLastUpdate = if (lastLifeUpdateMs <= 0L || lastLifeUpdateMs > nowMs) nowMs else lastLifeUpdateMs
        val elapsedMs = (nowMs - safeLastUpdate).coerceAtLeast(0L)
        val recovered = (elapsedMs / LIFE_REGEN_INTERVAL_MS).toInt().coerceAtLeast(0)
        val newLives = (clampedLives + recovered).coerceAtMost(safeMax)

        if (newLives >= safeMax) {
            return LifeRegenSnapshot(
                effectiveLives = safeMax,
                maxLives = safeMax,
                livesRecovered = safeMax - clampedLives,
                updatedLastLifeUpdateMs = nowMs,
                msUntilNextLife = 0L,
                msUntilFullLives = 0L,
                currentHeartProgress = 1f,
                isFull = true,
                hasInfiniteLives = false
            )
        }

        val updatedTimestamp = safeLastUpdate + recovered * LIFE_REGEN_INTERVAL_MS
        val elapsedIntoCurrentHeart = (nowMs - updatedTimestamp).coerceIn(0L, LIFE_REGEN_INTERVAL_MS)
        val msUntilNext = (LIFE_REGEN_INTERVAL_MS - elapsedIntoCurrentHeart).coerceIn(1L, LIFE_REGEN_INTERVAL_MS)
        val missingAfterNext = (safeMax - newLives - 1).coerceAtLeast(0)
        val msUntilFull = msUntilNext + missingAfterNext * LIFE_REGEN_INTERVAL_MS
        val progress = (elapsedIntoCurrentHeart.toFloat() / LIFE_REGEN_INTERVAL_MS.toFloat()).coerceIn(0f, 1f)

        return LifeRegenSnapshot(
            effectiveLives = newLives,
            maxLives = safeMax,
            livesRecovered = recovered,
            updatedLastLifeUpdateMs = updatedTimestamp,
            msUntilNextLife = msUntilNext,
            msUntilFullLives = msUntilFull,
            currentHeartProgress = progress,
            isFull = false,
            hasInfiniteLives = false
        )
    }

    /** Formats remaining milliseconds into MM:SS (e.g. "29:59", "04:05"). */
    fun formatMmSs(remainingMs: Long): String {
        val totalSeconds = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "%02d:%02d".format(minutes, seconds)
    }

    /** Formats total time until 5/5 full lives into compact human-readable form (e.g. "1h 24m", "24m 10s"). */
    fun formatFullDuration(remainingMs: Long): String {
        val totalSeconds = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            hours > 0L -> "${hours}h ${minutes}m"
            minutes > 0L -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }
}
