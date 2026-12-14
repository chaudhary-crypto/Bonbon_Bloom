package com.example.data

import com.example.audio.SoundManager
import com.example.auth.AdminAuthManager
import com.example.auth.CloudSyncManager
import com.example.game.BoosterType
import com.example.game.LifeRegenCalculator
import com.example.payment.PlayBillingManager
import com.example.security.AntiCheatManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class UserRepository(private val userDao: UserDao) {
    companion object {
        // Shared across HomeViewModel & GameViewModel repository instances to eliminate concurrent Room races
        private val profileMutationMutex = Mutex()
        private val authSyncMutex = Mutex()
    }

    val userProfile: Flow<UserProfile> = userDao.getUserProfile().map { raw ->
        val profile = raw ?: UserProfile()
        val isTampered = !AntiCheatManager.verifySignature(profile)
        val checked = if (isTampered) {
            profile.copy(isCheatingDetected = true, cheatAttemptsCount = profile.cheatAttemptsCount + 1)
        } else {
            profile
        }
        checkLifeRegeneration(checked)
    }

    val allLevelProgress: Flow<List<LevelProgress>> = userDao.getAllLevelProgress()

    val maxHighScore: Flow<Int> = userDao.observeMaxHighScore()

    val recentLoginHistory: Flow<List<LoginHistoryRecord>> = userDao.observeRecentLoginHistory(20)

    private fun checkLifeRegeneration(profile: UserProfile, nowMs: Long = System.currentTimeMillis()): UserProfile {
        val snapshot = LifeRegenCalculator.compute(
            currentLives = profile.lives,
            maxLives = profile.maxLives,
            lastLifeUpdateMs = profile.lastLifeUpdate,
            nowMs = nowMs,
            hasInfiniteLives = profile.hasInfiniteLives
        )
        return if (snapshot.livesRecovered > 0 || (snapshot.isFull && profile.lives > profile.maxLives)) {
            profile.copy(
                lives = snapshot.effectiveLives,
                lastLifeUpdate = snapshot.updatedLastLifeUpdateMs
            )
        } else {
            profile
        }
    }

    /**
     * Reads current profile snapshot with any pending 30-minute regenerated hearts applied.
     * Must be called inside [profileMutationMutex].
     */
    private suspend fun readCurrentWithRegenLocked(): UserProfile {
        val raw = userDao.getUserProfileSnapshot() ?: UserProfile()
        return checkLifeRegeneration(raw)
    }

    /**
     * Persists any 30-minute regenerated hearts into Room + AccountStorage (+ Cloud if logged in)
     * so background timers, app restarts, and UI stay 100% synchronized.
     */
    suspend fun syncLifeRegeneration(): UserProfile = profileMutationMutex.withLock {
        val raw = userDao.getUserProfileSnapshot() ?: UserProfile()
        val updated = checkLifeRegeneration(raw)
        if (updated.lives != raw.lives || updated.lastLifeUpdate != raw.lastLifeUpdate) {
            saveProfileLocked(updated, syncCloud = updated.isLoggedIn)
        }
        updated
    }

    /**
     * Central profile persistence: always signs the profile with HMAC-SHA256 before Room save
     * so legitimate mutations never drift from the cryptographic signature.
     */
    suspend fun saveProfile(profile: UserProfile, syncCloud: Boolean = true) = profileMutationMutex.withLock {
        saveProfileLocked(profile, syncCloud)
    }

    /**
     * Internal entry point used by CloudSyncManager while [authSyncMutex] is already held.
     */
    internal suspend fun saveProfileInternal(
        profile: UserProfile,
        syncCloud: Boolean = false,
        stampLocalMutationTime: Boolean = false
    ) = profileMutationMutex.withLock {
        saveProfileLocked(profile, syncCloud, stampLocalMutationTime)
    }

    private suspend fun saveProfileLocked(
        profile: UserProfile,
        syncCloud: Boolean,
        stampLocalMutationTime: Boolean = true
    ) {
        val stamped = if (stampLocalMutationTime && profile.isLoggedIn) {
            profile.copy(lastCloudSyncTime = maxOf(profile.lastCloudSyncTime, System.currentTimeMillis()))
        } else {
            profile
        }
        val signed = AntiCheatManager.signProfile(stamped)
        userDao.saveUserProfile(signed)
        if (signed.isLoggedIn && (!signed.email.isNullOrBlank() || !signed.authUid.isNullOrBlank())) {
            AccountStorage.saveAccountProfile(signed)
        }
        if (syncCloud) {
            try {
                CloudSyncManager.syncToCloud(signed)
            } catch (_: Exception) {
            }
        }
    }

    suspend fun addCoins(amount: Int) = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val updated = current.copy(coins = (current.coins + amount).coerceAtLeast(0))
        saveProfileLocked(updated, syncCloud = true)
    }

    suspend fun addDiamonds(amount: Int) = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val updated = current.copy(diamonds = (current.diamonds + amount).coerceAtLeast(0))
        saveProfileLocked(updated, syncCloud = true)
    }

    suspend fun deductLife(): Boolean {
        return deductLifeAndGetProfile() != null
    }

    /**
     * Atomically deducts strictly 1 life ONLY after applying any 30-minute regenerated hearts first.
     * - Starts a fresh 30-minute recharge anchor when dropping from full (5/5 -> 4/5) or if anchor was unset.
     * - Preserves the existing active recharge anchor when dropping from 4 -> 3, 3 -> 2, etc.
     * - Persists to Room, signed AccountStorage, and Cloud so the 30:00 countdown never resets.
     */
    suspend fun deductLifeAndGetProfile(): UserProfile? = profileMutationMutex.withLock {
        val now = System.currentTimeMillis()
        val current = readCurrentWithRegenLocked()
        if (current.hasInfiniteLives) return@withLock current
        if (current.lives <= 0) return@withLock null
        val wasFull = current.lives >= current.maxLives
        val safeAnchor = if (wasFull || current.lastLifeUpdate <= 0L || current.lastLifeUpdate > now) {
            now
        } else {
            current.lastLifeUpdate
        }
        val updated = current.copy(
            lives = (current.lives - 1).coerceAtLeast(0),
            lastLifeUpdate = safeAnchor
        )
        saveProfileLocked(updated, syncCloud = updated.isLoggedIn)
        updated
    }

    /**
     * Grants +1 free heart (e.g., from Watch Ad in the Out-of-Lives popup), capped at maxLives (5).
     * Preserves the active 30-minute countdown timer if still below 5/5.
     */
    suspend fun addSingleLifeFree(): UserProfile = profileMutationMutex.withLock {
        val now = System.currentTimeMillis()
        val current = readCurrentWithRegenLocked()
        val newLives = (current.lives + 1).coerceAtMost(current.maxLives)
        val updated = current.copy(
            lives = newLives,
            lastLifeUpdate = if (newLives >= current.maxLives) now else current.lastLifeUpdate.takeIf { it > 0L } ?: now
        )
        saveProfileLocked(updated, syncCloud = updated.isLoggedIn)
        updated
    }

    suspend fun refillLives(coinCost: Int = 100): Boolean = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        if (current.coins < coinCost) return@withLock false
        val updated = current.copy(
            coins = current.coins - coinCost,
            lives = current.maxLives,
            lastLifeUpdate = System.currentTimeMillis()
        )
        saveProfileLocked(updated, syncCloud = true)
        true
    }

    suspend fun refillLivesFree(): UserProfile = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val updated = current.copy(
            lives = current.maxLives,
            lastLifeUpdate = System.currentTimeMillis()
        )
        saveProfileLocked(updated, syncCloud = updated.isLoggedIn)
        updated
    }

    suspend fun grantBoosterReward(booster: BoosterType, count: Int = 1) = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val updated = when (booster) {
            BoosterType.Hammer -> current.copy(hammerCount = current.hammerCount + count)
            BoosterType.Shuffle -> current.copy(shuffleCount = current.shuffleCount + count)
            BoosterType.ColorBlast -> current.copy(colorBlastCount = current.colorBlastCount + count)
            BoosterType.ExtraMoves -> current.copy(extraMovesCount = current.extraMovesCount + count)
            BoosterType.MagicWand -> current.copy(magicWandCount = current.magicWandCount + count)
            BoosterType.CosmicBlast -> current.copy(cosmicBlastCount = current.cosmicBlastCount + count)
            else -> current
        }
        saveProfileLocked(updated, syncCloud = true)
    }

    suspend fun completeLevel(levelId: Int, stars: Int, score: Int, coinReward: Int) {
        val progress = profileMutationMutex.withLock {
            val current = readCurrentWithRegenLocked()
            val nextLevel = (levelId + 1).coerceAtMost(1000)
            val highest = maxOf(current.highestUnlockedLevel, nextLevel)

            val finalReward = if (current.isVipActive) coinReward * 2 else coinReward
            val newPiggy = (current.piggyBankCoins + 2).coerceAtMost(current.piggyBankCapacity)

            val updated = current.copy(
                coins = current.coins + finalReward,
                piggyBankCoins = newPiggy,
                highestUnlockedLevel = highest
            )
            saveProfileLocked(updated, syncCloud = true)

            val existingProgress = userDao.getLevelProgress(levelId)
            val bestStars = maxOf(existingProgress?.stars ?: 0, stars).coerceIn(0, 3)
            val bestScore = maxOf(existingProgress?.highScore ?: 0, score).coerceAtLeast(0)
            val savedProgress = LevelProgress(
                levelId = levelId,
                stars = bestStars,
                highScore = bestScore,
                completed = true
            )
            userDao.saveLevelProgress(savedProgress)
            if (updated.isLoggedIn && (!updated.email.isNullOrBlank() || !updated.authUid.isNullOrBlank())) {
                AccountStorage.saveAccountLevelProgress(updated.email, updated.authUid, listOf(savedProgress))
            }
            savedProgress
        }
        try {
            CloudSyncManager.syncLevelProgressToCloud(progress)
        } catch (_: Exception) {
        }
        syncBestScoreToLeaderboard()
    }

    suspend fun useBooster(booster: BoosterType): Boolean = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val updated = when (booster) {
            BoosterType.Hammer -> {
                if (current.hammerCount <= 0) return@withLock false
                current.copy(hammerCount = current.hammerCount - 1)
            }
            BoosterType.Shuffle -> {
                if (current.shuffleCount <= 0) return@withLock false
                current.copy(shuffleCount = current.shuffleCount - 1)
            }
            BoosterType.ColorBlast -> {
                if (current.colorBlastCount <= 0) return@withLock false
                current.copy(colorBlastCount = current.colorBlastCount - 1)
            }
            BoosterType.ExtraMoves -> {
                if (current.extraMovesCount <= 0) return@withLock false
                current.copy(extraMovesCount = current.extraMovesCount - 1)
            }
            BoosterType.MagicWand -> {
                if (current.magicWandCount <= 0) return@withLock false
                current.copy(magicWandCount = current.magicWandCount - 1)
            }
            BoosterType.CosmicBlast -> {
                if (current.cosmicBlastCount <= 0) return@withLock false
                current.copy(cosmicBlastCount = current.cosmicBlastCount - 1)
            }
            else -> return@withLock true
        }
        saveProfileLocked(updated, syncCloud = updated.isLoggedIn)
        true
    }

    suspend fun buyBooster(booster: BoosterType, cost: Int): Boolean = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        if (current.coins < cost) return@withLock false
        val updated = when (booster) {
            BoosterType.Hammer -> current.copy(coins = current.coins - cost, hammerCount = current.hammerCount + 3)
            BoosterType.Shuffle -> current.copy(coins = current.coins - cost, shuffleCount = current.shuffleCount + 3)
            BoosterType.ColorBlast -> current.copy(coins = current.coins - cost, colorBlastCount = current.colorBlastCount + 2)
            BoosterType.ExtraMoves -> current.copy(coins = current.coins - cost, extraMovesCount = current.extraMovesCount + 3)
            else -> return@withLock false
        }
        saveProfileLocked(updated, syncCloud = true)
        true
    }

    suspend fun buyDiamondsPack(diamonds: Int, bonusCoins: Int = 0) = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val updated = current.copy(
            diamonds = current.diamonds + diamonds,
            coins = current.coins + bonusCoins
        )
        saveProfileLocked(updated, syncCloud = true)
    }

    suspend fun buyCoinsWithDiamonds(coinsAmount: Int, diamondCost: Int): Boolean = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        if (current.diamonds < diamondCost) return@withLock false
        val updated = current.copy(
            diamonds = current.diamonds - diamondCost,
            coins = current.coins + coinsAmount
        )
        saveProfileLocked(updated, syncCloud = true)
        true
    }

    suspend fun buyHighValueBoosterWithDiamonds(booster: BoosterType, count: Int, diamondCost: Int): Boolean =
        profileMutationMutex.withLock {
            val current = readCurrentWithRegenLocked()
            if (current.diamonds < diamondCost) return@withLock false
            val updated = when (booster) {
                BoosterType.MagicWand -> current.copy(
                    diamonds = current.diamonds - diamondCost,
                    magicWandCount = current.magicWandCount + count
                )
                BoosterType.CosmicBlast -> current.copy(
                    diamonds = current.diamonds - diamondCost,
                    cosmicBlastCount = current.cosmicBlastCount + count
                )
                BoosterType.Hammer -> current.copy(
                    diamonds = current.diamonds - diamondCost,
                    hammerCount = current.hammerCount + count
                )
                BoosterType.ColorBlast -> current.copy(
                    diamonds = current.diamonds - diamondCost,
                    colorBlastCount = current.colorBlastCount + count
                )
                else -> current.copy(diamonds = current.diamonds - diamondCost)
            }
            saveProfileLocked(updated, syncCloud = true)
            true
        }

    suspend fun activateInfiniteLivesWithDiamonds(hours: Int = 2, diamondCost: Int = 15): Boolean =
        profileMutationMutex.withLock {
            val current = readCurrentWithRegenLocked()
            if (current.diamonds < diamondCost) return@withLock false
            val now = System.currentTimeMillis()
            val durationMs = hours * 3600 * 1000L
            val newExpiry = maxOf(current.infiniteLivesExpiryTimestamp, now) + durationMs
            val updated = current.copy(
                diamonds = current.diamonds - diamondCost,
                lives = current.maxLives,
                lastLifeUpdate = now,
                infiniteLivesExpiryTimestamp = newExpiry
            )
            saveProfileLocked(updated, syncCloud = true)
            true
        }

    suspend fun subscribeVip(days: Int = 7): Boolean = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val now = System.currentTimeMillis()
        val durationMs = days * 24 * 3600 * 1000L
        val newExpiry = maxOf(current.vipExpiryTimestamp, now) + durationMs
        val updated = current.copy(
            isVipSubscribed = true,
            vipExpiryTimestamp = newExpiry,
            diamonds = current.diamonds + 50,
            magicWandCount = current.magicWandCount + 2,
            cosmicBlastCount = current.cosmicBlastCount + 2,
            lives = current.maxLives,
            lastLifeUpdate = now
        )
        saveProfileLocked(updated, syncCloud = true)
        true
    }

    suspend fun applyVerifiedPlayPurchase(
        purchaseToken: String,
        orderId: String,
        productId: String,
        isSubscription: Boolean,
        verificationSource: String,
        vipExpiryOverrideMs: Long? = null
    ): Boolean = profileMutationMutex.withLock {
        if (purchaseToken.isBlank()) return@withLock false
        val existing = userDao.getPurchaseByToken(purchaseToken)
        if (existing != null && existing.entitledApplied) {
            return@withLock false
        }

        val current = readCurrentWithRegenLocked()
        val now = System.currentTimeMillis()
        val updated: UserProfile = when (productId) {
            PlayBillingManager.PRODUCT_VIP_WEEKLY -> {
                val fallbackExpiry = maxOf(current.vipExpiryTimestamp, now) + (7L * 24 * 3600 * 1000L)
                current.copy(
                    isVipSubscribed = true,
                    vipExpiryTimestamp = maxOf(vipExpiryOverrideMs ?: fallbackExpiry, fallbackExpiry),
                    diamonds = current.diamonds + 50,
                    magicWandCount = current.magicWandCount + 2,
                    cosmicBlastCount = current.cosmicBlastCount + 2,
                    lives = current.maxLives,
                    lastLifeUpdate = now,
                    lastPaymentMethod = "GOOGLE_PLAY",
                    totalPurchasesCount = current.totalPurchasesCount + 1
                )
            }
            PlayBillingManager.PRODUCT_VIP_MONTHLY -> {
                val fallbackExpiry = maxOf(current.vipExpiryTimestamp, now) + (30L * 24 * 3600 * 1000L)
                current.copy(
                    isVipSubscribed = true,
                    vipExpiryTimestamp = maxOf(vipExpiryOverrideMs ?: fallbackExpiry, fallbackExpiry),
                    diamonds = current.diamonds + 50,
                    magicWandCount = current.magicWandCount + 2,
                    cosmicBlastCount = current.cosmicBlastCount + 2,
                    lives = current.maxLives,
                    lastLifeUpdate = now,
                    lastPaymentMethod = "GOOGLE_PLAY",
                    totalPurchasesCount = current.totalPurchasesCount + 1
                )
            }
            PlayBillingManager.PRODUCT_REMOVE_ADS -> current.copy(
                hasRemovedAds = true,
                lastPaymentMethod = "GOOGLE_PLAY",
                totalPurchasesCount = current.totalPurchasesCount + 1
            )
            PlayBillingManager.PRODUCT_COINS_500 -> current.copy(
                coins = current.coins + 500,
                lastPaymentMethod = "GOOGLE_PLAY",
                totalPurchasesCount = current.totalPurchasesCount + 1
            )
            PlayBillingManager.PRODUCT_COINS_1500 -> current.copy(
                coins = current.coins + 1500,
                lastPaymentMethod = "GOOGLE_PLAY",
                totalPurchasesCount = current.totalPurchasesCount + 1
            )
            PlayBillingManager.PRODUCT_COINS_5000 -> current.copy(
                coins = current.coins + 5000,
                lastPaymentMethod = "GOOGLE_PLAY",
                totalPurchasesCount = current.totalPurchasesCount + 1
            )
            PlayBillingManager.PRODUCT_GEMS_50 -> current.copy(
                diamonds = current.diamonds + 50,
                lastPaymentMethod = "GOOGLE_PLAY",
                totalPurchasesCount = current.totalPurchasesCount + 1
            )
            PlayBillingManager.PRODUCT_GEMS_150 -> current.copy(
                diamonds = current.diamonds + 150,
                coins = current.coins + 1000,
                lastPaymentMethod = "GOOGLE_PLAY",
                totalPurchasesCount = current.totalPurchasesCount + 1
            )
            PlayBillingManager.PRODUCT_GEMS_200 -> current.copy(
                diamonds = current.diamonds + 200,
                lastPaymentMethod = "GOOGLE_PLAY",
                totalPurchasesCount = current.totalPurchasesCount + 1
            )
            PlayBillingManager.PRODUCT_GEMS_500 -> current.copy(
                diamonds = current.diamonds + 500,
                coins = current.coins + 5000,
                lastPaymentMethod = "GOOGLE_PLAY",
                totalPurchasesCount = current.totalPurchasesCount + 1
            )
            PlayBillingManager.PRODUCT_GEMS_600 -> current.copy(
                diamonds = current.diamonds + 600,
                lastPaymentMethod = "GOOGLE_PLAY",
                totalPurchasesCount = current.totalPurchasesCount + 1
            )
            PlayBillingManager.PRODUCT_GEMS_1500 -> current.copy(
                diamonds = current.diamonds + 1500,
                coins = current.coins + 20000,
                lastPaymentMethod = "GOOGLE_PLAY",
                totalPurchasesCount = current.totalPurchasesCount + 1
            )
            PlayBillingManager.PRODUCT_STARTER_PACK -> current.copy(
                coins = current.coins + 200,
                diamonds = current.diamonds + 20,
                hammerCount = current.hammerCount + 3,
                shuffleCount = current.shuffleCount + 3,
                colorBlastCount = current.colorBlastCount + 3,
                extraMovesCount = current.extraMovesCount + 3,
                lastPaymentMethod = "GOOGLE_PLAY",
                totalPurchasesCount = current.totalPurchasesCount + 1
            )
            else -> return@withLock false
        }

        userDao.upsertPurchaseRecord(
            PurchaseRecord(
                id = existing?.id ?: 0,
                purchaseToken = purchaseToken,
                orderId = orderId,
                productId = productId,
                isSubscription = isSubscription,
                status = if (verificationSource == "CLOUD_FUNCTION") "VERIFIED_SERVER" else "VERIFIED_LOCAL",
                entitledApplied = true,
                verificationSource = verificationSource,
                timestamp = existing?.timestamp ?: now,
                updatedAt = now
            )
        )
        saveProfileLocked(updated, syncCloud = true)
        true
    }

    suspend fun recordPendingPurchase(purchaseToken: String, orderId: String, productId: String, isSubscription: Boolean) {
        if (purchaseToken.isBlank()) return
        val existing = userDao.getPurchaseByToken(purchaseToken)
        if (existing?.entitledApplied == true) return
        val now = System.currentTimeMillis()
        userDao.upsertPurchaseRecord(
            PurchaseRecord(
                id = existing?.id ?: 0,
                purchaseToken = purchaseToken,
                orderId = orderId,
                productId = productId,
                isSubscription = isSubscription,
                status = "PENDING",
                entitledApplied = false,
                verificationSource = "PLAY_BILLING",
                timestamp = existing?.timestamp ?: now,
                updatedAt = now
            )
        )
    }

    suspend fun reconcilePlayEntitlements(
        hasActiveVipSub: Boolean,
        vipSubProductId: String?,
        hasActiveRemoveAds: Boolean
    ) = profileMutationMutex.withLock {
        val current = userDao.getUserProfileSnapshot() ?: return@withLock
        val isVerifiedAdmin = current.isAdmin &&
            AdminAuthManager.isStrictOwnerEmail(current.email) &&
            (com.example.BuildConfig.DEBUG || AdminAuthManager.isVerifiedFirebaseOwnerSession())
        if (isVerifiedAdmin) return@withLock

        val now = System.currentTimeMillis()
        val desiredVip = hasActiveVipSub
        val desiredVipExpiry = if (hasActiveVipSub) {
            val defaultSpan = if (vipSubProductId == PlayBillingManager.PRODUCT_VIP_WEEKLY) {
                7L * 24 * 3600 * 1000L
            } else {
                30L * 24 * 3600 * 1000L
            }
            maxOf(current.vipExpiryTimestamp, now + defaultSpan)
        } else {
            if (current.isVipSubscribed && current.vipExpiryTimestamp > now) 0L else current.vipExpiryTimestamp
        }
        val desiredRemoveAds = hasActiveRemoveAds

        if (current.isVipSubscribed != desiredVip ||
            current.hasRemovedAds != desiredRemoveAds ||
            current.vipExpiryTimestamp != desiredVipExpiry
        ) {
            saveProfileLocked(
                current.copy(
                    isVipSubscribed = desiredVip,
                    vipExpiryTimestamp = desiredVipExpiry,
                    hasRemovedAds = desiredRemoveAds
                ),
                syncCloud = false
            )
        }
    }

    suspend fun isTokenAlreadyEntitled(token: String): Boolean {
        return userDao.getPurchaseByToken(token)?.entitledApplied == true
    }

    suspend fun deductDiamonds(amount: Int): Boolean = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        if (current.diamonds < amount) return@withLock false
        val updated = current.copy(diamonds = current.diamonds - amount)
        saveProfileLocked(updated, syncCloud = true)
        true
    }

    suspend fun claimVipDailyDiamonds(): Int = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        if (!current.isVipActive) return@withLock 0
        val today = System.currentTimeMillis() / (24 * 60 * 60 * 1000L)
        if (current.lastVipDailyClaim >= today) return@withLock 0
        val reward = 25
        val updated = current.copy(
            diamonds = current.diamonds + reward,
            lastVipDailyClaim = today
        )
        saveProfileLocked(updated, syncCloud = true)
        reward
    }

    suspend fun skipLevelWithDiamonds(levelId: Int, cost: Int = 30): Boolean {
        val skippedProgress = profileMutationMutex.withLock {
            val current = readCurrentWithRegenLocked()
            if (current.diamonds < cost) return false
            val nextLevel = (levelId + 1).coerceAtMost(1000)
            val highest = maxOf(current.highestUnlockedLevel, nextLevel)
            val updated = current.copy(
                diamonds = current.diamonds - cost,
                highestUnlockedLevel = highest
            )
            saveProfileLocked(updated, syncCloud = true)
            val existing = userDao.getLevelProgress(levelId)
            val progress = LevelProgress(
                levelId = levelId,
                stars = maxOf(existing?.stars ?: 0, 3),
                highScore = maxOf(existing?.highScore ?: 0, 50000),
                completed = true
            )
            userDao.saveLevelProgress(progress)
            if (updated.isLoggedIn && (!updated.email.isNullOrBlank() || !updated.authUid.isNullOrBlank())) {
                AccountStorage.saveAccountLevelProgress(updated.email, updated.authUid, listOf(progress))
            }
            progress
        }
        try {
            CloudSyncManager.syncLevelProgressToCloud(skippedProgress)
        } catch (_: Exception) {
        }
        syncBestScoreToLeaderboard()
        return true
    }

    // --- Piggy Bank & Lucky Spin Wheel Operations ---

    suspend fun smashPiggyBank(): Int = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val collected = current.piggyBankCoins
        if (collected <= 0) return@withLock 0
        val updated = current.copy(
            coins = current.coins + collected,
            piggyBankCoins = 0
        )
        saveProfileLocked(updated, syncCloud = true)
        collected
    }

    suspend fun claimDailyReward(baseCoins: Int = 5, extraAdCoins: Int = 0): Boolean = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val today = System.currentTimeMillis() / (24 * 60 * 60 * 1000L)
        if (current.lastDailyClaimDay >= today && extraAdCoins <= 0) return@withLock false
        val totalGrant = (if (current.lastDailyClaimDay < today) baseCoins else 0) + extraAdCoins.coerceAtLeast(0)
        if (totalGrant <= 0) return@withLock false
        val updated = current.copy(
            coins = current.coins + totalGrant,
            lastDailyClaimDay = maxOf(current.lastDailyClaimDay, today)
        )
        saveProfileLocked(updated, syncCloud = true)
        true
    }

    suspend fun claimLuckyWheelReward(rewardIndex: Int): Pair<String, Int> = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val updated = when (rewardIndex % 8) {
            0 -> current.copy(coins = current.coins + 3)
            1 -> current.copy(diamonds = current.diamonds + 1)
            2 -> current.copy(hammerCount = current.hammerCount + 1)
            3 -> current.copy(extraMovesCount = current.extraMovesCount + 1)
            4 -> current.copy(coins = current.coins + 8)
            5 -> current.copy(colorBlastCount = current.colorBlastCount + 1)
            6 -> {
                val currentExpiry = maxOf(current.infiniteLivesExpiryTimestamp, System.currentTimeMillis())
                current.copy(infiniteLivesExpiryTimestamp = currentExpiry + 15L * 60 * 1000L)
            }
            else -> current.copy(shuffleCount = current.shuffleCount + 1)
        }.let {
            it.copy(
                lastLuckyWheelSpinDate = System.currentTimeMillis(),
                freeLuckySpinsCount = maxOf(0, it.freeLuckySpinsCount - 1)
            )
        }
        saveProfileLocked(updated, syncCloud = true)

        when (rewardIndex % 8) {
            0 -> "3 Coins" to 3
            1 -> "1 Diamond" to 1
            2 -> "1 Lollipop Hammer" to 1
            3 -> "+1 Extra Move" to 1
            4 -> "8 Coins" to 8
            5 -> "1 Color Blast" to 1
            6 -> "15m Infinite Lives" to 15
            else -> "1 Shuffle" to 1
        }
    }

    suspend fun grantFreeLuckySpin() = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val updated = current.copy(freeLuckySpinsCount = current.freeLuckySpinsCount + 1)
        saveProfileLocked(updated, syncCloud = true)
    }

    suspend fun toggleSound() = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val newSound = !current.soundEnabled
        SoundManager.soundEnabled = newSound
        saveProfileLocked(current.copy(soundEnabled = newSound), syncCloud = current.isLoggedIn)
    }

    suspend fun toggleMusic() = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val newMusic = !current.musicEnabled
        SoundManager.musicEnabled = newMusic
        saveProfileLocked(current.copy(musicEnabled = newMusic), syncCloud = current.isLoggedIn)
    }

    suspend fun toggleHaptics(enabled: Boolean) = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        com.example.audio.HapticManager.hapticsEnabled = enabled
        saveProfileLocked(current.copy(hapticsEnabled = enabled), syncCloud = current.isLoggedIn)
    }

    suspend fun setLanguage(languageCode: String) = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        saveProfileLocked(current.copy(languageCode = languageCode), syncCloud = current.isLoggedIn)
    }

    suspend fun setHasRemovedAds(removed: Boolean) = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        saveProfileLocked(current.copy(hasRemovedAds = removed), syncCloud = false)
    }

    suspend fun markNotificationPermissionAsked() = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        saveProfileLocked(current.copy(hasAskedNotificationPermission = true), syncCloud = false)
    }

    suspend fun updatePlayerProfile(
        username: String,
        countryCode: String,
        avatarEmoji: String
    ) {
        val shouldSyncLb = profileMutationMutex.withLock {
            val current = readCurrentWithRegenLocked()
            val cleanName = username.trim()
                .replace("\n", " ")
                .replace("\r", " ")
                .take(24)
                .ifBlank { current.username.ifBlank { "Player" } }
            val cleanCountry = CountryCatalog.normalizeCode(countryCode)
            val cleanAvatar = avatarEmoji.trim().take(8).ifBlank { current.avatarEmoji.ifBlank { "🍬" } }

            val updated = current.copy(
                username = cleanName,
                countryCode = cleanCountry,
                avatarEmoji = cleanAvatar
            )
            saveProfileLocked(updated, syncCloud = current.isLoggedIn)
            current.isLoggedIn
        }
        if (shouldSyncLb) {
            syncBestScoreToLeaderboard()
        }
    }

    // --- Authentication, Zero-Loss Account Switching & Durable Login History ---

    private suspend fun backupCurrentAccountToStorage(current: UserProfile) {
        if (!current.isLoggedIn) return
        if (current.email.isNullOrBlank() && current.authUid.isNullOrBlank()) return
        AccountStorage.saveAccountProfile(current)
        val currentProgress = userDao.getAllLevelProgressSnapshot()
        if (currentProgress.isNotEmpty()) {
            AccountStorage.saveAccountLevelProgress(current.email, current.authUid, currentProgress)
        }
    }

    private suspend fun restoreLevelProgressForAccount(
        email: String?,
        authUid: String?,
        mergeExistingRoomGuestProgress: Boolean
    ): List<LevelProgress> {
        val cached = AccountStorage.loadAccountLevelProgress(email, authUid)
        val mergedById = LinkedHashMap<Int, LevelProgress>()
        for (item in cached) {
            mergedById[item.levelId] = item
        }
        if (mergeExistingRoomGuestProgress) {
            for (local in userDao.getAllLevelProgressSnapshot()) {
                val prev = mergedById[local.levelId]
                mergedById[local.levelId] = if (prev == null) local else LevelProgress(
                    levelId = local.levelId,
                    stars = maxOf(prev.stars, local.stars).coerceIn(0, 3),
                    highScore = maxOf(prev.highScore, local.highScore).coerceAtLeast(0),
                    completed = prev.completed || local.completed
                )
            }
        } else {
            userDao.clearAllLevelProgress()
        }

        val finalList = mergedById.values.sortedBy { it.levelId }
        if (finalList.isNotEmpty()) {
            userDao.saveLevelProgressBatch(finalList)
            AccountStorage.saveAccountLevelProgress(email, authUid, finalList)
        }
        return finalList
    }

    private suspend fun recordLoginAudit(
        profile: UserProfile,
        eventType: String,
        levelsCount: Int,
        syncStatus: String,
        syncToCloud: Boolean
    ) {
        val accountKey = AccountStorage.normalizeKey(profile.email ?: profile.authUid ?: "guest")
        val record = LoginHistoryRecord(
            sessionId = "sess_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}",
            accountKey = accountKey,
            authUid = profile.authUid,
            email = profile.email,
            displayName = profile.username.ifBlank { "Player" },
            provider = profile.authProvider.ifBlank { "GOOGLE" },
            eventType = eventType,
            timestamp = System.currentTimeMillis(),
            restoredLevel = profile.highestUnlockedLevel,
            restoredCoins = profile.coins,
            restoredLevelsCount = levelsCount,
            syncStatus = syncStatus
        )
        runCatching { userDao.insertLoginHistory(record) }
        if (syncToCloud && profile.isLoggedIn) {
            runCatching { CloudSyncManager.recordLoginHistoryToCloud(record) }
        }
    }

    private fun isSameAccount(profile: UserProfile, email: String?, authUid: String?): Boolean {
        if (!profile.isLoggedIn) return false
        val uidMatch = !authUid.isNullOrBlank() && !profile.authUid.isNullOrBlank() && profile.authUid == authUid
        val emailMatch = !email.isNullOrBlank() && !profile.email.isNullOrBlank() &&
            profile.email.equals(email, ignoreCase = true)
        return uidMatch || emailMatch
    }

    suspend fun loginWithGoogle(
        email: String,
        displayName: String,
        photoUrl: String? = null,
        authUid: String? = null
    ) = authSyncMutex.withLock {
        val current = userDao.getUserProfileSnapshot() ?: UserProfile()
        val switchingFromDifferentAccount = current.isLoggedIn && !isSameAccount(current, email, authUid)

        // Always back up outgoing account's profile AND per-level stars before switching!
        if (switchingFromDifferentAccount) {
            backupCurrentAccountToStorage(current)
            userDao.clearAllLevelProgress()
        }

        val name = displayName.ifBlank { email.substringBefore("@") }

        // 1. Fetch authoritative cloud state & per-level progress FIRST before writing anything back
        val restoredFromCloud = try {
            CloudSyncManager.fetchFromCloud(this, userDao = userDao, isFreshLogin = true)
        } catch (_: Exception) {
            false
        }

        if (restoredFromCloud) {
            val cloudRestored = userDao.getUserProfileSnapshot() ?: UserProfile()
            val canCarryCurrent = !switchingFromDifferentAccount
            val resolvedCountry = cloudRestored.countryCode.ifBlank {
                if (canCarryCurrent) current.countryCode.ifBlank { CountryCatalog.defaultCountryCode() }
                else CountryCatalog.defaultCountryCode()
            }
            val resolvedAvatar = cloudRestored.avatarEmoji.ifBlank {
                if (canCarryCurrent) current.avatarEmoji.ifBlank { "🍬" } else "🍬"
            }
            val highestFromProgress = userDao.getAllLevelProgressSnapshot()
                .filter { it.completed }
                .maxOfOrNull { it.levelId + 1 }
                ?.coerceAtMost(1000) ?: 1
            val finalized = cloudRestored.copy(
                username = if (cloudRestored.username.isBlank() || cloudRestored.username == "Player") name else cloudRestored.username,
                email = email,
                authProvider = "GOOGLE",
                authUid = authUid ?: cloudRestored.authUid,
                avatarUrl = photoUrl ?: cloudRestored.avatarUrl,
                countryCode = resolvedCountry,
                avatarEmoji = resolvedAvatar,
                isLoggedIn = true,
                highestUnlockedLevel = maxOf(
                    cloudRestored.highestUnlockedLevel,
                    if (canCarryCurrent) current.highestUnlockedLevel else 1,
                    highestFromProgress
                )
            )
            val needsSync = finalized.highestUnlockedLevel > cloudRestored.highestUnlockedLevel ||
                finalized.countryCode != cloudRestored.countryCode
            AccountStorage.saveAccountProfile(finalized)
            saveProfileInternal(finalized, syncCloud = needsSync)
            val allProgress = userDao.getAllLevelProgressSnapshot()
            AccountStorage.saveAccountLevelProgress(email, finalized.authUid, allProgress)
            recordLoginAudit(
                profile = finalized,
                eventType = "LOGIN",
                levelsCount = allProgress.size,
                syncStatus = "CLOUD_SYNCED",
                syncToCloud = true
            )
            syncBestScoreToLeaderboard()
            return@withLock
        }

        // 2. Offline or brand-new cloud account fallback: restore signed AccountStorage + exact wallet without resetting or merging Guest starter defaults!
        val savedLocal = AccountStorage.peekSavedAccountProfile(email, authUid)
        val canMergeRoom = !switchingFromDifferentAccount
        val restoredLevels = restoreLevelProgressForAccount(
            email = email,
            authUid = authUid ?: savedLocal?.authUid,
            mergeExistingRoomGuestProgress = canMergeRoom
        )
        val highestFromLevels = restoredLevels
            .filter { it.completed }
            .maxOfOrNull { it.levelId + 1 }
            ?.coerceAtMost(1000) ?: 1

        val reconciled = WalletReconciliationPolicy.reconcileLocalFallback(
            email = email,
            displayName = name,
            photoUrl = photoUrl,
            authUid = authUid,
            savedAccount = savedLocal,
            currentRoom = current,
            isSameAccountInRoom = isSameAccount(current, email, authUid),
            switchingFromDifferentAccount = switchingFromDifferentAccount,
            highestFromLevels = highestFromLevels
        )

        val isVerifiedOwner = AdminAuthManager.isStrictOwnerEmail(email) &&
            (com.example.BuildConfig.DEBUG || AdminAuthManager.isVerifiedFirebaseOwnerSession())
        val merged = if (isVerifiedOwner) {
            AdminAuthManager.buildAdminProfile(reconciled).copy(
                username = reconciled.username,
                email = email,
                authUid = authUid ?: reconciled.authUid,
                avatarUrl = photoUrl ?: reconciled.avatarUrl,
                authProvider = "GOOGLE",
                isLoggedIn = true,
                isAdmin = true
            )
        } else {
            reconciled
        }

        AccountStorage.saveAccountProfile(merged)
        saveProfileInternal(merged, syncCloud = true, stampLocalMutationTime = false)
        for (prog in restoredLevels) {
            try {
                CloudSyncManager.syncLevelProgressToCloud(prog)
            } catch (_: Exception) {
            }
        }
        recordLoginAudit(
            profile = merged,
            eventType = "LOGIN",
            levelsCount = restoredLevels.size,
            syncStatus = if (CloudSyncManager.lastSyncError == null) "LOCAL_RESTORED" else "SYNC_PENDING",
            syncToCloud = true
        )
        syncBestScoreToLeaderboard()
    }

    /**
     * Reconciles Room + AccountStorage with an active Firebase Auth session on app launch/resume.
     * Serialized via [authSyncMutex] so it NEVER races with [loginWithGoogle] and NEVER wipes
     * existing guest/local progress with a fresh empty Level-1 profile when offline or on new accounts.
     */
    suspend fun reconcileActiveFirebaseSession(firebaseUser: com.google.firebase.auth.FirebaseUser) =
        authSyncMutex.withLock {
            val current = userDao.getUserProfileSnapshot() ?: UserProfile()
            val email = firebaseUser.email?.takeIf { it.isNotBlank() }
            val uid = firebaseUser.uid
            val name = firebaseUser.displayName?.takeIf { it.isNotBlank() }
                ?: email?.substringBefore("@")
                ?: current.username.ifBlank { "Player" }

            val switchingFromDifferentAccount = current.isLoggedIn && !isSameAccount(current, email, uid)
            if (switchingFromDifferentAccount) {
                backupCurrentAccountToStorage(current)
                userDao.clearAllLevelProgress()
            }

            val uidMismatch = !current.isLoggedIn || switchingFromDifferentAccount || current.authUid != uid
            val restored = try {
                CloudSyncManager.fetchFromCloud(this, userDao = userDao, isFreshLogin = uidMismatch)
            } catch (_: Exception) {
                false
            }

            if (restored) {
                val active = userDao.getUserProfileSnapshot() ?: current
                val levels = userDao.getAllLevelProgressSnapshot()
                if (uidMismatch) {
                    recordLoginAudit(
                        profile = active,
                        eventType = "SESSION_RESTORE",
                        levelsCount = levels.size,
                        syncStatus = "CLOUD_SYNCED",
                        syncToCloud = true
                    )
                }
                syncBestScoreToLeaderboard()
                return@withLock
            }

            // Cloud doc missing or network unavailable: preserve exact local/cached wallet & progress safely!
            if (uidMismatch && !email.isNullOrBlank()) {
                val cached = AccountStorage.peekSavedAccountProfile(email, uid)
                val restoredLevels = restoreLevelProgressForAccount(
                    email = email,
                    authUid = uid,
                    mergeExistingRoomGuestProgress = !switchingFromDifferentAccount
                )
                val highestFromLevels = restoredLevels
                    .filter { it.completed }
                    .maxOfOrNull { it.levelId + 1 }
                    ?.coerceAtMost(1000) ?: 1

                val safeMerged = WalletReconciliationPolicy.reconcileLocalFallback(
                    email = email,
                    displayName = name,
                    photoUrl = firebaseUser.photoUrl?.toString(),
                    authUid = uid,
                    savedAccount = cached,
                    currentRoom = current,
                    isSameAccountInRoom = isSameAccount(current, email, uid),
                    switchingFromDifferentAccount = switchingFromDifferentAccount,
                    highestFromLevels = highestFromLevels
                )

                AccountStorage.saveAccountProfile(safeMerged)
                saveProfileInternal(safeMerged, syncCloud = true, stampLocalMutationTime = false)
                recordLoginAudit(
                    profile = safeMerged,
                    eventType = "SESSION_RESTORE",
                    levelsCount = restoredLevels.size,
                    syncStatus = "LOCAL_RESTORED",
                    syncToCloud = true
                )
            }
            syncBestScoreToLeaderboard()
        }

    suspend fun loginAsAdmin() = authSyncMutex.withLock {
        val current = userDao.getUserProfileSnapshot() ?: UserProfile()
        backupCurrentAccountToStorage(current)
        val adminProfile = AdminAuthManager.buildAdminProfile(UserProfile())
        AccountStorage.saveAccountProfile(adminProfile)
        saveProfileInternal(adminProfile, syncCloud = false)
    }

    suspend fun logout(context: android.content.Context? = null) = authSyncMutex.withLock {
        val current = userDao.getUserProfileSnapshot() ?: UserProfile()
        val levelSnapshot = userDao.getAllLevelProgressSnapshot()
        if (current.isLoggedIn && (!current.email.isNullOrBlank() || !current.authUid.isNullOrBlank())) {
            val stamped = current.copy(
                lastCloudSyncTime = maxOf(current.lastCloudSyncTime, System.currentTimeMillis())
            )
            // Back up BOTH exact wallet profile AND every single completed level star/highScore before clearing active session!
            AccountStorage.saveAccountProfile(stamped)
            AccountStorage.saveAccountLevelProgress(stamped.email, stamped.authUid, levelSnapshot)
            runCatching { CloudSyncManager.syncToCloud(stamped) }
            recordLoginAudit(
                profile = stamped,
                eventType = "LOGOUT",
                levelsCount = levelSnapshot.size,
                syncStatus = if (CloudSyncManager.lastSyncError == null) "CLOUD_AND_LOCAL_BACKUP" else "LOCAL_BACKUP",
                syncToCloud = false
            )
        }
        com.example.auth.GoogleAuthManager.signOut(context)
        userDao.clearAllLevelProgress()
        val guest = AccountStorage.createGuestProfile().copy(lastCloudSyncTime = 0L)
        saveProfileInternal(guest, syncCloud = false, stampLocalMutationTime = false)
    }

    suspend fun deleteAccount(): Result<Unit> = authSyncMutex.withLock {
        val current = userDao.getUserProfileSnapshot() ?: UserProfile()
        if (current.isLoggedIn && !current.email.isNullOrBlank()) {
            val cloudResult = CloudSyncManager.deleteFromCloud()
            if (cloudResult.isFailure) {
                val error = cloudResult.exceptionOrNull() ?: Exception("Cloud deletion failed. Please check network.")
                return@withLock Result.failure(error)
            }
        }
        val accountKey = AccountStorage.normalizeKey(current.email ?: current.authUid)
        AccountStorage.deleteAccount(current.email, current.authUid)
        userDao.clearAllLevelProgress()
        userDao.clearAllPurchaseRecords()
        userDao.clearLoginHistoryForAccount(accountKey)
        val fresh = AccountStorage.createGuestProfile()
        saveProfileInternal(fresh, syncCloud = false)
        Result.success(Unit)
    }

    suspend fun recordPurchase(method: String, paypalEmail: String? = null) = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val updated = current.copy(
            lastPaymentMethod = method,
            paypalEmail = paypalEmail ?: current.paypalEmail,
            totalPurchasesCount = current.totalPurchasesCount + 1
        )
        saveProfileLocked(updated, syncCloud = true)
    }

    suspend fun clearSecurityAlert() = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val updated = current.copy(
            isCheatingDetected = false,
            lastSecurityScanTime = System.currentTimeMillis()
        )
        saveProfileLocked(updated, syncCloud = true)
    }

    // --- Developer & QA Sandbox Helpers ---

    suspend fun unlockLevels(upToLevel: Int) = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val target = upToLevel.coerceIn(1, 1000)
        val updated = current.copy(highestUnlockedLevel = target)
        saveProfileLocked(updated, syncCloud = true)
    }

    suspend fun grantAllBoosters(count: Int = 5) = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val updated = current.copy(
            hammerCount = current.hammerCount + count,
            shuffleCount = current.shuffleCount + count,
            colorBlastCount = current.colorBlastCount + count,
            extraMovesCount = current.extraMovesCount + count,
            magicWandCount = current.magicWandCount + count,
            cosmicBlastCount = current.cosmicBlastCount + count
        )
        saveProfileLocked(updated, syncCloud = true)
    }

    suspend fun grantInfiniteLives(hours: Int = 2) = profileMutationMutex.withLock {
        val current = readCurrentWithRegenLocked()
        val now = System.currentTimeMillis()
        val currentExpiry = maxOf(current.infiniteLivesExpiryTimestamp, now)
        val updated = current.copy(
            infiniteLivesExpiryTimestamp = currentExpiry + (hours * 3600 * 1000L),
            lives = current.maxLives,
            lastLifeUpdate = now
        )
        saveProfileLocked(updated, syncCloud = true)
    }

    suspend fun syncBestScoreToLeaderboard() {
        try {
            val current = userDao.getUserProfileSnapshot() ?: UserProfile()
            val bestScore = userDao.getMaxHighScore().toLong().coerceAtLeast(0L)
            val resolvedCountry = current.countryCode.ifBlank { CountryCatalog.defaultCountryCode() }
            val repo = LeaderboardRepository(CloudSyncManager.getFirestore())
            repo.submitBestScore(
                displayName = current.username,
                score = bestScore,
                highestLevel = current.highestUnlockedLevel,
                countryCode = resolvedCountry
            )
        } catch (_: Throwable) {
            // Safe no-op in unauthenticated Guest mode or unit-test environments without FirebaseApp
        }
    }
}
