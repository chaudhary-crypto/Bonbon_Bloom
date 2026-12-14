package com.example.intelligence

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.TimeUnit

/**
 * PlayerBehaviourMemory
 *
 * Lightweight, offline-first persistence for Smart Match-3 Engine V2.0.
 * Uses a dedicated SharedPreferences store (avoiding risky Room database migrations or duplicate tables)
 * with full pure-JVM in-memory support for deterministic unit tests.
 */
class PlayerBehaviourMemory(
    private val prefs: SharedPreferences? = null,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val lock = Any()

    private var recentWinStreak: Int = 0
    private var recentFailureStreak: Int = 0
    private var totalSessionDurationSec: Long = 0L
    private var sessionCount: Int = 0
    private var installTimestampMs: Long = 0L
    private var lastActiveTimestampMs: Long = 0L
    private var maxObservedClockMs: Long = 0L
    private var currentSessionStartMs: Long = 0L
    private var currentLevelStartMs: Long = 0L
    private var currentLevelAttempts: Int = 0
    private var lastAbsenceHours: Long = 0L
    private var shortSessionBoostUsedThisSession: Boolean = false

    private var reviveOfferedCount: Int = 0
    private var reviveAcceptedCount: Int = 0
    private var reviveDeclineStreak: Int = 0
    private var reviveCooldownLevelsRemaining: Int = 0
    private var midLevelQuitCount: Int = 0
    private var midLevelRecoveryArmed: Boolean = false
    private var unsuccessfulMovesInLevel: Int = 0
    private var recentBoosterUsageCount: Int = 0

    private var interstitialShownCount: Int = 0
    private var winsSinceLastInterstitial: Int = 0
    private var lastInterstitialShownMs: Long = 0L

    private var dailyFreeBoostersDay: Long = -1L
    private var dailyFreeBoostersGranted: Int = 0

    private val adTimestamps24h = mutableListOf<Long>()
    private val claimedRewardEventIds = mutableSetOf<String>()
    private val recentDifficultyHistory = ArrayDeque<String>()
    private val recentBoardPatternHashes = ArrayDeque<Int>()

    // Debug override state (never persisted to production saves)
    @Volatile
    var simulatedChurnRiskOverride: Int? = null
    @Volatile
    var simulatedAbsenceHoursOverride: Long? = null

    init {
        loadFromPrefs()
    }

    private fun loadFromPrefs() = synchronized(lock) {
        val now = clock()
        if (prefs == null) {
            installTimestampMs = now
            maxObservedClockMs = now
            currentSessionStartMs = now
            return@synchronized
        }
        recentWinStreak = prefs.getInt(KEY_WIN_STREAK, 0).coerceAtLeast(0)
        recentFailureStreak = prefs.getInt(KEY_FAIL_STREAK, 0).coerceAtLeast(0)
        totalSessionDurationSec = prefs.getLong(KEY_TOTAL_SESSION_SEC, 0L).coerceAtLeast(0L)
        sessionCount = prefs.getInt(KEY_SESSION_COUNT, 0).coerceAtLeast(0)
        installTimestampMs = prefs.getLong(KEY_INSTALL_TS, 0L).let { if (it <= 0L) now else it }
        lastActiveTimestampMs = prefs.getLong(KEY_LAST_ACTIVE_TS, 0L).coerceAtLeast(0L)
        maxObservedClockMs = maxOf(prefs.getLong(KEY_MAX_CLOCK_TS, 0L), now)
        reviveOfferedCount = prefs.getInt(KEY_REVIVE_OFFERED, 0).coerceAtLeast(0)
        reviveAcceptedCount = prefs.getInt(KEY_REVIVE_ACCEPTED, 0).coerceAtLeast(0)
        reviveDeclineStreak = prefs.getInt(KEY_REVIVE_DECLINE_STREAK, 0).coerceAtLeast(0)
        reviveCooldownLevelsRemaining = prefs.getInt(KEY_REVIVE_COOLDOWN_LEVELS, 0).coerceAtLeast(0)
        midLevelQuitCount = prefs.getInt(KEY_MID_LEVEL_QUIT_COUNT, 0).coerceAtLeast(0)
        midLevelRecoveryArmed = prefs.getBoolean(KEY_MID_LEVEL_RECOVERY_ARMED, false)
        recentBoosterUsageCount = prefs.getInt(KEY_RECENT_BOOSTER_USAGE, 0).coerceAtLeast(0)
        interstitialShownCount = prefs.getInt(KEY_INTERSTITIAL_SHOWN_COUNT, 0).coerceAtLeast(0)
        winsSinceLastInterstitial = prefs.getInt(KEY_WINS_SINCE_INTERSTITIAL, 0).coerceAtLeast(0)
        lastInterstitialShownMs = prefs.getLong(KEY_LAST_INTERSTITIAL_MS, 0L).coerceAtLeast(0L)
        dailyFreeBoostersDay = prefs.getLong(KEY_DAILY_FREE_BOOSTER_DAY, -1L)
        dailyFreeBoostersGranted = prefs.getInt(KEY_DAILY_FREE_BOOSTER_COUNT, 0).coerceAtLeast(0)

        prefs.getStringSet(KEY_CLAIMED_REWARD_EVENTS, emptySet())?.let {
            claimedRewardEventIds.addAll(it)
        }
        prefs.getString(KEY_AD_TIMESTAMPS_24H, "")
            ?.split(",")
            ?.mapNotNull { it.toLongOrNull() }
            ?.filter { now - it in 0L..TimeUnit.HOURS.toMillis(24) }
            ?.let { adTimestamps24h.addAll(it) }

        prefs.getString(KEY_RECENT_BOARD_HASHES, "")
            ?.split(",")
            ?.mapNotNull { it.toIntOrNull() }
            ?.takeLast(MAX_BOARD_HASH_HISTORY)
            ?.forEach { recentBoardPatternHashes.addLast(it) }

        prefs.getString(KEY_DIFFICULTY_HISTORY, "")
            ?.split("|")
            ?.filter { it.isNotBlank() }
            ?.takeLast(MAX_DIFFICULTY_HISTORY)
            ?.forEach { recentDifficultyHistory.addLast(it) }

        currentSessionStartMs = now
        persistLocked()
    }

    private fun persistLocked() {
        val p = prefs ?: return
        p.edit()
            .putInt(KEY_WIN_STREAK, recentWinStreak)
            .putInt(KEY_FAIL_STREAK, recentFailureStreak)
            .putLong(KEY_TOTAL_SESSION_SEC, totalSessionDurationSec)
            .putInt(KEY_SESSION_COUNT, sessionCount)
            .putLong(KEY_INSTALL_TS, installTimestampMs)
            .putLong(KEY_LAST_ACTIVE_TS, lastActiveTimestampMs)
            .putLong(KEY_MAX_CLOCK_TS, maxObservedClockMs)
            .putInt(KEY_REVIVE_OFFERED, reviveOfferedCount)
            .putInt(KEY_REVIVE_ACCEPTED, reviveAcceptedCount)
            .putInt(KEY_REVIVE_DECLINE_STREAK, reviveDeclineStreak)
            .putInt(KEY_REVIVE_COOLDOWN_LEVELS, reviveCooldownLevelsRemaining)
            .putInt(KEY_MID_LEVEL_QUIT_COUNT, midLevelQuitCount)
            .putBoolean(KEY_MID_LEVEL_RECOVERY_ARMED, midLevelRecoveryArmed)
            .putInt(KEY_RECENT_BOOSTER_USAGE, recentBoosterUsageCount)
            .putInt(KEY_INTERSTITIAL_SHOWN_COUNT, interstitialShownCount)
            .putInt(KEY_WINS_SINCE_INTERSTITIAL, winsSinceLastInterstitial)
            .putLong(KEY_LAST_INTERSTITIAL_MS, lastInterstitialShownMs)
            .putLong(KEY_DAILY_FREE_BOOSTER_DAY, dailyFreeBoostersDay)
            .putInt(KEY_DAILY_FREE_BOOSTER_COUNT, dailyFreeBoostersGranted)
            .putStringSet(KEY_CLAIMED_REWARD_EVENTS, claimedRewardEventIds.toSet())
            .putString(KEY_AD_TIMESTAMPS_24H, adTimestamps24h.joinToString(","))
            .putString(KEY_RECENT_BOARD_HASHES, recentBoardPatternHashes.joinToString(","))
            .putString(KEY_DIFFICULTY_HISTORY, recentDifficultyHistory.joinToString("|"))
            .apply()
    }

    fun startSession(nowMs: Long = clock()): Long = synchronized(lock) {
        val safeNow = validateForwardClock(nowMs)
        val previousActive = lastActiveTimestampMs
        val absenceHours = if (previousActive > 0L && safeNow > previousActive) {
            TimeUnit.MILLISECONDS.toHours(safeNow - previousActive)
        } else {
            0L
        }
        lastAbsenceHours = absenceHours
        currentSessionStartMs = safeNow
        sessionCount += 1
        shortSessionBoostUsedThisSession = false
        lastActiveTimestampMs = safeNow
        persistLocked()
        absenceHours
    }

    fun endSession(nowMs: Long = clock()) = synchronized(lock) {
        val safeNow = validateForwardClock(nowMs)
        if (currentSessionStartMs > 0L && safeNow >= currentSessionStartMs) {
            val elapsedSec = ((safeNow - currentSessionStartMs) / 1000L).coerceIn(0L, 14_400L)
            totalSessionDurationSec += elapsedSec
        }
        lastActiveTimestampMs = safeNow
        persistLocked()
    }

    /**
     * Protects comeback/return timers against device clock rollback tampering.
     */
    fun isClockTampered(nowMs: Long = clock()): Boolean = synchronized(lock) {
        nowMs + CLOCK_SKEW_TOLERANCE_MS < maxObservedClockMs
    }

    private fun validateForwardClock(nowMs: Long): Long {
        if (nowMs > maxObservedClockMs) {
            maxObservedClockMs = nowMs
        }
        return maxOf(nowMs, maxObservedClockMs)
    }

    fun recordLevelStart(nowMs: Long = clock()) = synchronized(lock) {
        currentLevelStartMs = validateForwardClock(nowMs)
        currentLevelAttempts += 1
        unsuccessfulMovesInLevel = 0
        lastActiveTimestampMs = currentLevelStartMs
        persistLocked()
    }

    fun recordLevelWin(nowMs: Long = clock()) = synchronized(lock) {
        val safeNow = validateForwardClock(nowMs)
        recentWinStreak += 1
        recentFailureStreak = 0
        winsSinceLastInterstitial += 1
        unsuccessfulMovesInLevel = 0
        if (reviveCooldownLevelsRemaining > 0) {
            reviveCooldownLevelsRemaining = (reviveCooldownLevelsRemaining - 1).coerceAtLeast(0)
        }
        if (midLevelRecoveryArmed) {
            midLevelRecoveryArmed = false
            midLevelQuitCount = 0
        }
        lastActiveTimestampMs = safeNow
        persistLocked()
    }

    fun recordLevelFailure(nowMs: Long = clock()) = synchronized(lock) {
        val safeNow = validateForwardClock(nowMs)
        recentFailureStreak += 1
        recentWinStreak = 0
        if (reviveCooldownLevelsRemaining > 0) {
            reviveCooldownLevelsRemaining = (reviveCooldownLevelsRemaining - 1).coerceAtLeast(0)
        }
        lastActiveTimestampMs = safeNow
        persistLocked()
    }

    fun recordMidLevelQuit(nowMs: Long = clock()): Boolean = synchronized(lock) {
        val safeNow = validateForwardClock(nowMs)
        midLevelQuitCount += 1
        recentWinStreak = 0
        if (midLevelQuitCount >= MID_LEVEL_QUIT_RECOVERY_THRESHOLD) {
            midLevelRecoveryArmed = true
        }
        lastActiveTimestampMs = safeNow
        persistLocked()
        midLevelRecoveryArmed
    }

    fun consumeMidLevelRecovery() = synchronized(lock) {
        midLevelRecoveryArmed = false
        midLevelQuitCount = 0
        persistLocked()
    }

    fun recordUnsuccessfulMove() = synchronized(lock) {
        unsuccessfulMovesInLevel += 1
    }

    fun recordSuccessfulMove() = synchronized(lock) {
        unsuccessfulMovesInLevel = 0
    }

    fun recordBoosterUsed() = synchronized(lock) {
        recentBoosterUsageCount += 1
        persistLocked()
    }

    fun markShortSessionBoostUsed() = synchronized(lock) {
        shortSessionBoostUsedThisSession = true
    }

    fun recordAdWatched(nowMs: Long = clock()) = synchronized(lock) {
        val safeNow = validateForwardClock(nowMs)
        adTimestamps24h.add(safeNow)
        pruneAdTimestampsLocked(safeNow)
        persistLocked()
    }

    fun recordInterstitialShown(nowMs: Long = clock()) = synchronized(lock) {
        val safeNow = validateForwardClock(nowMs)
        interstitialShownCount += 1
        winsSinceLastInterstitial = 0
        lastInterstitialShownMs = safeNow
        adTimestamps24h.add(safeNow)
        pruneAdTimestampsLocked(safeNow)
        persistLocked()
    }

    fun getLastInterstitialShownMs(): Long = synchronized(lock) { lastInterstitialShownMs }

    fun recordReviveOffered() = synchronized(lock) {
        reviveOfferedCount += 1
        persistLocked()
    }

    fun recordReviveAccepted(nowMs: Long = clock()) = synchronized(lock) {
        val safeNow = validateForwardClock(nowMs)
        reviveAcceptedCount += 1
        reviveDeclineStreak = 0
        adTimestamps24h.add(safeNow)
        pruneAdTimestampsLocked(safeNow)
        persistLocked()
    }

    fun recordReviveDeclined(): Int = synchronized(lock) {
        reviveDeclineStreak += 1
        if (reviveDeclineStreak >= REVIVE_DECLINE_COOLDOWN_TRIGGER) {
            reviveCooldownLevelsRemaining = REVIVE_COOLDOWN_LEVELS
            reviveDeclineStreak = 0
        }
        persistLocked()
        reviveCooldownLevelsRemaining
    }

    fun decrementReviveCooldownIfNeeded() = synchronized(lock) {
        if (reviveCooldownLevelsRemaining > 0) {
            reviveCooldownLevelsRemaining = (reviveCooldownLevelsRemaining - 1).coerceAtLeast(0)
            persistLocked()
        }
    }

    fun isRewardEventClaimed(eventId: String): Boolean = synchronized(lock) {
        eventId in claimedRewardEventIds
    }

    /**
     * Atomically marks a reward event ID as claimed; returns false if already claimed.
     */
    fun tryMarkRewardEventClaimed(eventId: String): Boolean = synchronized(lock) {
        if (eventId.isBlank() || eventId in claimedRewardEventIds) return@synchronized false
        claimedRewardEventIds.add(eventId)
        persistLocked()
        true
    }

    fun getDailyFreeBoostersGranted(nowMs: Long = clock()): Int = synchronized(lock) {
        val day = validateForwardClock(nowMs) / TimeUnit.DAYS.toMillis(1)
        if (day != dailyFreeBoostersDay) {
            dailyFreeBoostersDay = day
            dailyFreeBoostersGranted = 0
        }
        dailyFreeBoostersGranted
    }

    fun incrementDailyFreeBoostersGranted(count: Int = 1, nowMs: Long = clock()) = synchronized(lock) {
        val day = validateForwardClock(nowMs) / TimeUnit.DAYS.toMillis(1)
        if (day != dailyFreeBoostersDay) {
            dailyFreeBoostersDay = day
            dailyFreeBoostersGranted = 0
        }
        dailyFreeBoostersGranted += count.coerceAtLeast(0)
        persistLocked()
    }

    fun recordDifficultyAdjustment(mode: DifficultyAdjustmentMode) = synchronized(lock) {
        recentDifficultyHistory.addLast(mode.name)
        while (recentDifficultyHistory.size > MAX_DIFFICULTY_HISTORY) {
            recentDifficultyHistory.removeFirst()
        }
        persistLocked()
    }

    fun getRecentDifficultyHistory(): List<String> = synchronized(lock) {
        recentDifficultyHistory.toList()
    }

    fun recordBoardPatternHash(hash: Int) = synchronized(lock) {
        recentBoardPatternHashes.addLast(hash)
        while (recentBoardPatternHashes.size > MAX_BOARD_HASH_HISTORY) {
            recentBoardPatternHashes.removeFirst()
        }
        persistLocked()
    }

    fun getRecentBoardPatternHashes(): Set<Int> = synchronized(lock) {
        recentBoardPatternHashes.toSet()
    }

    fun getLevelElapsedSec(nowMs: Long = clock()): Long = synchronized(lock) {
        if (currentLevelStartMs <= 0L) 0L else ((nowMs - currentLevelStartMs) / 1000L).coerceAtLeast(0L)
    }

    fun getLastActiveTimestampMs(): Long = synchronized(lock) { lastActiveTimestampMs }

    fun setLastActiveTimestampForTesting(timestampMs: Long) = synchronized(lock) {
        lastActiveTimestampMs = timestampMs
        if (timestampMs > maxObservedClockMs) {
            maxObservedClockMs = timestampMs
        }
    }

    fun resetTestStats(nowMs: Long = clock()) = synchronized(lock) {
        recentWinStreak = 0
        recentFailureStreak = 0
        totalSessionDurationSec = 0L
        sessionCount = 1
        currentSessionStartMs = nowMs
        lastAbsenceHours = 0L
        shortSessionBoostUsedThisSession = false
        reviveOfferedCount = 0
        reviveAcceptedCount = 0
        reviveDeclineStreak = 0
        reviveCooldownLevelsRemaining = 0
        midLevelQuitCount = 0
        midLevelRecoveryArmed = false
        unsuccessfulMovesInLevel = 0
        recentBoosterUsageCount = 0
        interstitialShownCount = 0
        winsSinceLastInterstitial = 0
        lastInterstitialShownMs = 0L
        adTimestamps24h.clear()
        recentDifficultyHistory.clear()
        recentBoardPatternHashes.clear()
        simulatedChurnRiskOverride = null
        simulatedAbsenceHoursOverride = null
        persistLocked()
    }

    fun snapshot(nowMs: Long = clock()): BehaviourMemorySnapshot = synchronized(lock) {
        val safeNow = maxOf(nowMs, currentSessionStartMs)
        pruneAdTimestampsLocked(safeNow)
        val currentSessionSec = if (currentSessionStartMs > 0L) {
            ((safeNow - currentSessionStartMs) / 1000L).coerceIn(0L, 14_400L)
        } else {
            0L
        }
        val avgSec = if (sessionCount <= 1) {
            currentSessionSec
        } else {
            ((totalSessionDurationSec + currentSessionSec) / sessionCount.coerceAtLeast(1))
        }
        val daysInstalled = if (installTimestampMs > 0L && safeNow >= installTimestampMs) {
            TimeUnit.MILLISECONDS.toDays(safeNow - installTimestampMs).toInt().coerceAtLeast(0)
        } else {
            0
        }
        BehaviourMemorySnapshot(
            recentWinStreak = recentWinStreak,
            recentFailureStreak = recentFailureStreak,
            averageSessionDurationSec = avgSec,
            currentSessionDurationSec = currentSessionSec,
            sessionCount = sessionCount,
            daysSinceInstall = daysInstalled,
            adsWatched24h = adTimestamps24h.size,
            reviveOfferedCount = reviveOfferedCount,
            reviveAcceptedCount = reviveAcceptedCount,
            reviveDeclineStreak = reviveDeclineStreak,
            reviveCooldownLevelsRemaining = reviveCooldownLevelsRemaining,
            midLevelQuitCount = midLevelQuitCount,
            midLevelRecoveryArmed = midLevelRecoveryArmed,
            unsuccessfulMovesInLevel = unsuccessfulMovesInLevel,
            interstitialShownCount = interstitialShownCount,
            winsSinceLastInterstitial = winsSinceLastInterstitial,
            lastActiveTimestampMs = lastActiveTimestampMs,
            lastAbsenceHours = simulatedAbsenceHoursOverride ?: lastAbsenceHours,
            shortSessionBoostUsedThisSession = shortSessionBoostUsedThisSession,
            recentBoosterUsageCount = recentBoosterUsageCount,
            dailyFreeBoostersGranted = getDailyFreeBoostersGranted(safeNow)
        )
    }

    private fun pruneAdTimestampsLocked(nowMs: Long) {
        val cutoff = nowMs - TimeUnit.HOURS.toMillis(24)
        adTimestamps24h.removeAll { it < cutoff }
    }

    companion object {
        const val PREFS_NAME = "bonbon_smart_memory_prefs"
        const val REVIVE_DECLINE_COOLDOWN_TRIGGER = 2
        const val REVIVE_COOLDOWN_LEVELS = 3
        const val MID_LEVEL_QUIT_RECOVERY_THRESHOLD = 3
        private const val MAX_DIFFICULTY_HISTORY = 12
        private const val MAX_BOARD_HASH_HISTORY = 8
        private const val CLOCK_SKEW_TOLERANCE_MS = 60_000L

        private const val KEY_WIN_STREAK = "v2_win_streak"
        private const val KEY_FAIL_STREAK = "v2_fail_streak"
        private const val KEY_TOTAL_SESSION_SEC = "v2_total_session_sec"
        private const val KEY_SESSION_COUNT = "v2_session_count"
        private const val KEY_INSTALL_TS = "v2_install_ts"
        private const val KEY_LAST_ACTIVE_TS = "v2_last_active_ts"
        private const val KEY_MAX_CLOCK_TS = "v2_max_clock_ts"
        private const val KEY_REVIVE_OFFERED = "v2_revive_offered"
        private const val KEY_REVIVE_ACCEPTED = "v2_revive_accepted"
        private const val KEY_REVIVE_DECLINE_STREAK = "v2_revive_decline_streak"
        private const val KEY_REVIVE_COOLDOWN_LEVELS = "v2_revive_cooldown_levels"
        private const val KEY_MID_LEVEL_QUIT_COUNT = "v2_mid_level_quit_count"
        private const val KEY_MID_LEVEL_RECOVERY_ARMED = "v2_mid_level_recovery_armed"
        private const val KEY_RECENT_BOOSTER_USAGE = "v2_recent_booster_usage"
        private const val KEY_INTERSTITIAL_SHOWN_COUNT = "v2_interstitial_shown_count"
        private const val KEY_WINS_SINCE_INTERSTITIAL = "v2_wins_since_interstitial"
        private const val KEY_LAST_INTERSTITIAL_MS = "v2_last_interstitial_ms"
        private const val KEY_DAILY_FREE_BOOSTER_DAY = "v2_daily_free_booster_day"
        private const val KEY_DAILY_FREE_BOOSTER_COUNT = "v2_daily_free_booster_count"
        private const val KEY_CLAIMED_REWARD_EVENTS = "v2_claimed_reward_events"
        private const val KEY_AD_TIMESTAMPS_24H = "v2_ad_timestamps_24h"
        private const val KEY_RECENT_BOARD_HASHES = "v2_recent_board_hashes"
        private const val KEY_DIFFICULTY_HISTORY = "v2_difficulty_history"

        fun fromContext(context: Context): PlayerBehaviourMemory {
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return PlayerBehaviourMemory(sp)
        }
    }
}
