package com.example.data

import com.example.game.LifeRegenCalculator

/**
 * Result of reconciling a player's wallet and progression across Cloud, local AccountStorage,
 * and active Room state.
 *
 * Design invariants:
 * 1. Consumable wallet fields (coins, diamonds, piggyBankCoins, all 6 boosters, freeLuckySpinsCount,
 *    and lives/lastLifeUpdate) strictly follow Last-Write-Wins for the SAME account — NEVER `maxOf`.
 *    Spending coins/boosters down to 0 is faithfully preserved across logout, relogin, and cloud sync.
 * 2. Untouched Guest starter balances (e.g., 15 coins / 1 diamond / 1 hammer created after logout)
 *    are NEVER merged into an existing returning account.
 * 3. Progression fields (highestUnlockedLevel) remain monotonic (`maxOf`) so completed levels are
 *    never regressed.
 */
data class ReconciledWalletResult(
    val profile: UserProfile,
    val needsCloudPush: Boolean,
    val walletSource: String
)

object WalletReconciliationPolicy {

    /**
     * Reconciles an authoritative Firestore snapshot with any local snapshot belonging to the
     * SAME account (never another user and never a post-logout Guest starter wallet).
     */
    fun reconcileCloudWithLocal(
        cloudProfile: UserProfile,
        cloudUpdatedAtMs: Long,
        sameAccountLocal: UserProfile?,
        activeGuest: UserProfile?,
        nowMs: Long = System.currentTimeMillis()
    ): ReconciledWalletResult {
        val localWalletTimestamp = sameAccountLocal?.lastCloudSyncTime ?: 0L
        val useLocalWallet = sameAccountLocal != null && localWalletTimestamp > cloudUpdatedAtMs

        val walletOwner = if (useLocalWallet) sameAccountLocal!! else cloudProfile
        val walletSource = if (useLocalWallet) "LOCAL_NEWER_EXACT" else "CLOUD_EXACT"

        // Reconcile 30-minute life regen cleanly on the winning wallet snapshot
        val lifeSnap = LifeRegenCalculator.compute(
            currentLives = walletOwner.lives,
            maxLives = walletOwner.maxLives,
            lastLifeUpdateMs = if (walletOwner.lastLifeUpdate > 0L) walletOwner.lastLifeUpdate else nowMs,
            nowMs = nowMs,
            hasInfiniteLives = cloudProfile.hasInfiniteLives || (sameAccountLocal?.hasInfiniteLives == true)
        )

        val guestLevelBonus = if (activeGuest != null && !activeGuest.isLoggedIn && activeGuest.highestUnlockedLevel > 1) {
            activeGuest.highestUnlockedLevel
        } else {
            1
        }
        val monotonicHighestLevel = maxOf(
            cloudProfile.highestUnlockedLevel,
            sameAccountLocal?.highestUnlockedLevel ?: 1,
            guestLevelBonus
        ).coerceIn(1, 1000)

        val resolvedTimestamp = maxOf(cloudUpdatedAtMs, localWalletTimestamp)

        val merged = cloudProfile.copy(
            id = 1,
            username = if (useLocalWallet) {
                sameAccountLocal!!.username.ifBlank { cloudProfile.username }
            } else {
                cloudProfile.username
            },
            isLoggedIn = true,
            // Exact consumable wallet from the winning authoritative snapshot — NEVER maxOf!
            coins = walletOwner.coins.coerceAtLeast(0),
            diamonds = walletOwner.diamonds.coerceAtLeast(0),
            piggyBankCoins = walletOwner.piggyBankCoins.coerceIn(0, cloudProfile.piggyBankCapacity),
            hammerCount = walletOwner.hammerCount.coerceAtLeast(0),
            shuffleCount = walletOwner.shuffleCount.coerceAtLeast(0),
            colorBlastCount = walletOwner.colorBlastCount.coerceAtLeast(0),
            extraMovesCount = walletOwner.extraMovesCount.coerceAtLeast(0),
            magicWandCount = walletOwner.magicWandCount.coerceAtLeast(0),
            cosmicBlastCount = walletOwner.cosmicBlastCount.coerceAtLeast(0),
            freeLuckySpinsCount = walletOwner.freeLuckySpinsCount.coerceIn(0, 50),
            lives = lifeSnap.effectiveLives,
            maxLives = cloudProfile.maxLives.coerceIn(1, 10),
            lastLifeUpdate = lifeSnap.updatedLastLifeUpdateMs,
            // Monotonic progression & claim timestamps
            highestUnlockedLevel = monotonicHighestLevel,
            infiniteLivesExpiryTimestamp = maxOf(
                cloudProfile.infiniteLivesExpiryTimestamp,
                sameAccountLocal?.infiniteLivesExpiryTimestamp ?: 0L
            ),
            lastVipDailyClaim = maxOf(
                cloudProfile.lastVipDailyClaim,
                sameAccountLocal?.lastVipDailyClaim ?: 0L
            ),
            lastDailyClaimDay = maxOf(
                cloudProfile.lastDailyClaimDay,
                sameAccountLocal?.lastDailyClaimDay ?: 0L
            ),
            lastLuckyWheelSpinDate = maxOf(
                cloudProfile.lastLuckyWheelSpinDate,
                sameAccountLocal?.lastLuckyWheelSpinDate ?: 0L
            ),
            lastCloudSyncTime = if (resolvedTimestamp > 0L) resolvedTimestamp else nowMs
        )

        val needsPush = useLocalWallet || monotonicHighestLevel > cloudProfile.highestUnlockedLevel
        return ReconciledWalletResult(
            profile = merged,
            needsCloudPush = needsPush,
            walletSource = walletSource
        )
    }

    /**
     * Reconciles local Room state with AccountStorage when cloud fetch is unavailable (offline)
     * or when a brand-new account has no Firestore document yet.
     */
    fun reconcileLocalFallback(
        email: String,
        displayName: String,
        photoUrl: String?,
        authUid: String?,
        savedAccount: UserProfile?,
        currentRoom: UserProfile,
        isSameAccountInRoom: Boolean,
        switchingFromDifferentAccount: Boolean,
        highestFromLevels: Int,
        nowMs: Long = System.currentTimeMillis()
    ): UserProfile {
        val preferredGuestName = if (
            currentRoom.username.isNotBlank() &&
            !currentRoom.username.equals("Player", ignoreCase = true)
        ) {
            currentRoom.username
        } else {
            displayName.ifBlank { email.substringBefore("@") }
        }

        // Case 1: Returning account with saved local snapshot
        if (savedAccount != null) {
            // If Room already holds the SAME account and is at least as fresh, use Room's exact wallet;
            // otherwise (including post-logout Guest -> Relogin) use savedAccount's EXACT wallet!
            val useRoomWallet = isSameAccountInRoom &&
                currentRoom.lastCloudSyncTime >= savedAccount.lastCloudSyncTime
            val walletOwner = if (useRoomWallet) currentRoom else savedAccount

            val lifeSnap = LifeRegenCalculator.compute(
                currentLives = walletOwner.lives,
                maxLives = walletOwner.maxLives,
                lastLifeUpdateMs = if (walletOwner.lastLifeUpdate > 0L) walletOwner.lastLifeUpdate else nowMs,
                nowMs = nowMs,
                hasInfiniteLives = walletOwner.hasInfiniteLives
            )

            val guestProgressedLevel = if (!currentRoom.isLoggedIn && !switchingFromDifferentAccount && currentRoom.highestUnlockedLevel > 1) {
                currentRoom.highestUnlockedLevel
            } else {
                1
            }

            return savedAccount.copy(
                id = 1,
                username = savedAccount.username.ifBlank { displayName.ifBlank { email.substringBefore("@") } },
                email = email,
                authUid = authUid ?: savedAccount.authUid,
                avatarUrl = photoUrl ?: savedAccount.avatarUrl,
                authProvider = "GOOGLE",
                isLoggedIn = true,
                countryCode = savedAccount.countryCode.ifBlank { CountryCatalog.defaultCountryCode() },
                highestUnlockedLevel = maxOf(
                    savedAccount.highestUnlockedLevel,
                    if (isSameAccountInRoom) currentRoom.highestUnlockedLevel else guestProgressedLevel,
                    highestFromLevels
                ).coerceIn(1, 1000),
                // Exact remaining wallet — NEVER maxOf with Guest starter coins/boosters!
                coins = walletOwner.coins.coerceAtLeast(0),
                diamonds = walletOwner.diamonds.coerceAtLeast(0),
                piggyBankCoins = walletOwner.piggyBankCoins.coerceIn(0, savedAccount.piggyBankCapacity),
                hammerCount = walletOwner.hammerCount.coerceAtLeast(0),
                shuffleCount = walletOwner.shuffleCount.coerceAtLeast(0),
                colorBlastCount = walletOwner.colorBlastCount.coerceAtLeast(0),
                extraMovesCount = walletOwner.extraMovesCount.coerceAtLeast(0),
                magicWandCount = walletOwner.magicWandCount.coerceAtLeast(0),
                cosmicBlastCount = walletOwner.cosmicBlastCount.coerceAtLeast(0),
                freeLuckySpinsCount = walletOwner.freeLuckySpinsCount.coerceIn(0, 50),
                lives = lifeSnap.effectiveLives,
                maxLives = walletOwner.maxLives.coerceIn(1, 10),
                lastLifeUpdate = lifeSnap.updatedLastLifeUpdateMs,
                lastCloudSyncTime = maxOf(savedAccount.lastCloudSyncTime, if (isSameAccountInRoom) currentRoom.lastCloudSyncTime else 0L)
            )
        }

        // Case 2: Brand-new account signing in from Guest session -> carry over exact Guest wallet & levels
        if (!currentRoom.isLoggedIn && !switchingFromDifferentAccount) {
            return currentRoom.copy(
                id = 1,
                username = preferredGuestName,
                email = email,
                authUid = authUid,
                avatarUrl = photoUrl ?: currentRoom.avatarUrl,
                authProvider = "GOOGLE",
                isLoggedIn = true,
                countryCode = currentRoom.countryCode.ifBlank { CountryCatalog.defaultCountryCode() },
                avatarEmoji = currentRoom.avatarEmoji.ifBlank { "🍬" },
                highestUnlockedLevel = maxOf(currentRoom.highestUnlockedLevel, highestFromLevels).coerceIn(1, 1000),
                lastCloudSyncTime = if (currentRoom.lastCloudSyncTime > 0L) currentRoom.lastCloudSyncTime else nowMs
            )
        }

        // Case 3: Brand-new account switching from a different logged-in account -> fresh starter profile
        return UserProfile(
            id = 1,
            username = displayName.ifBlank { email.substringBefore("@") },
            email = email,
            authUid = authUid,
            avatarUrl = photoUrl,
            authProvider = "GOOGLE",
            isLoggedIn = true,
            isAdmin = false,
            coins = 15,
            diamonds = 1,
            lives = 5,
            maxLives = 5,
            lastLifeUpdate = nowMs,
            highestUnlockedLevel = maxOf(1, highestFromLevels).coerceIn(1, 1000),
            piggyBankCoins = 0,
            hammerCount = 1,
            shuffleCount = 0,
            colorBlastCount = 0,
            extraMovesCount = 0,
            magicWandCount = 0,
            cosmicBlastCount = 0,
            countryCode = CountryCatalog.defaultCountryCode(),
            avatarEmoji = "🍬",
            lastCloudSyncTime = nowMs
        )
    }
}
