package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig
import com.example.auth.AdminAuthManager
import com.example.security.AntiCheatManager
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * AccountStorage provides strict account-level local caching, HMAC-SHA256 integrity verification,
 * and full per-account level_progress backup/restore so logging out, switching accounts,
 * or playing offline NEVER wipes a player's old levels, stars, high scores, or 30-minute life timer.
 */
object AccountStorage {
    private const val PREFS_NAME = "bonbon_bloom_account_profiles"
    private const val PROFILE_KEY_PREFIX = "acc_"
    private const val PROGRESS_KEY_PREFIX = "prog_"
    private const val UID_ALIAS_PREFIX = "uid_alias_"
    private const val HMAC_FIELD = "_hmac"

    private var prefs: SharedPreferences? = null

    private val memoryCache = ConcurrentHashMap<String, UserProfile>()
    private val levelProgressCache = ConcurrentHashMap<String, List<LevelProgress>>()
    private val uidToAccountKey = ConcurrentHashMap<String, String>()

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    internal fun clearForTesting() {
        memoryCache.clear()
        levelProgressCache.clear()
        uidToAccountKey.clear()
        prefs?.edit()?.clear()?.apply()
        prefs = null
    }

    fun normalizeKey(emailOrId: String?): String {
        return emailOrId?.trim()?.lowercase()?.takeIf { it.isNotBlank() } ?: "guest"
    }

    private fun resolveAccountKey(email: String?, authUid: String? = null): String {
        val cleanEmail = email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        if (cleanEmail != null) {
            if (!authUid.isNullOrBlank()) {
                uidToAccountKey[authUid] = cleanEmail
                prefs?.edit()?.putString("$UID_ALIAS_PREFIX$authUid", cleanEmail)?.apply()
            }
            return cleanEmail
        }
        if (!authUid.isNullOrBlank()) {
            val mapped = uidToAccountKey[authUid] ?: prefs?.getString("$UID_ALIAS_PREFIX$authUid", null)
            if (!mapped.isNullOrBlank()) return mapped
            return "uid_${authUid.trim()}"
        }
        return "guest"
    }

    private fun allowAdminForEmail(email: String?): Boolean {
        if (email.isNullOrBlank()) return false
        return if (BuildConfig.DEBUG) {
            AdminAuthManager.isOwnerOrAdmin(email)
        } else {
            AdminAuthManager.isVerifiedFirebaseOwnerSession() && AdminAuthManager.isStrictOwnerEmail(email)
        }
    }

    private fun computeProfileJsonHmac(json: JSONObject): String {
        val canonical = buildString {
            append(json.optString("email", "")).append("|")
            append(json.optString("authUid", "")).append("|")
            append(json.optInt("coins", 0)).append("|")
            append(json.optInt("diamonds", 0)).append("|")
            append(json.optInt("lives", 5)).append("|")
            append(json.optInt("maxLives", 5)).append("|")
            append(json.optLong("lastLifeUpdate", 0L)).append("|")
            append(json.optInt("highestUnlockedLevel", 1)).append("|")
            append(json.optInt("piggyBankCoins", 0)).append("|")
            append(json.optInt("hammerCount", 1)).append("|")
            append(json.optInt("shuffleCount", 0)).append("|")
            append(json.optInt("colorBlastCount", 0)).append("|")
            append(json.optInt("extraMovesCount", 0)).append("|")
            append(json.optInt("magicWandCount", 0)).append("|")
            append(json.optInt("cosmicBlastCount", 0)).append("|")
            append(json.optBoolean("isVipSubscribed", false)).append("|")
            append(json.optLong("vipExpiryTimestamp", 0L)).append("|")
            append(json.optBoolean("hasRemovedAds", false)).append("|")
            append(json.optBoolean("isAdmin", false)).append("|")
            append(json.optInt("totalPurchasesCount", 0))
        }
        return AntiCheatManager.computeHmac(canonical, domain = "account_storage_v1")
    }

    fun saveAccountProfile(profile: UserProfile) {
        val key = resolveAccountKey(profile.email, profile.authUid)
        val allowAdmin = profile.isAdmin && allowAdminForEmail(profile.email)
        val sanitized = AntiCheatManager.signProfile(profile.copy(isAdmin = allowAdmin))
        memoryCache[key] = sanitized

        prefs?.let { p ->
            try {
                val json = JSONObject().apply {
                    put("username", sanitized.username)
                    put("email", sanitized.email ?: "")
                    put("authProvider", sanitized.authProvider)
                    put("authUid", sanitized.authUid ?: "")
                    put("avatarUrl", sanitized.avatarUrl ?: "")
                    put("coins", sanitized.coins)
                    put("diamonds", sanitized.diamonds)
                    put("lives", sanitized.lives)
                    put("maxLives", sanitized.maxLives)
                    put("lastLifeUpdate", sanitized.lastLifeUpdate)
                    put("highestUnlockedLevel", sanitized.highestUnlockedLevel)
                    put("piggyBankCoins", sanitized.piggyBankCoins)
                    put("hammerCount", sanitized.hammerCount)
                    put("shuffleCount", sanitized.shuffleCount)
                    put("colorBlastCount", sanitized.colorBlastCount)
                    put("extraMovesCount", sanitized.extraMovesCount)
                    put("magicWandCount", sanitized.magicWandCount)
                    put("cosmicBlastCount", sanitized.cosmicBlastCount)
                    put("isVipSubscribed", sanitized.isVipSubscribed)
                    put("vipExpiryTimestamp", sanitized.vipExpiryTimestamp)
                    put("infiniteLivesExpiryTimestamp", sanitized.infiniteLivesExpiryTimestamp)
                    put("lastVipDailyClaim", sanitized.lastVipDailyClaim)
                    put("lastDailyClaimDay", sanitized.lastDailyClaimDay)
                    put("freeLuckySpinsCount", sanitized.freeLuckySpinsCount)
                    put("lastLuckyWheelSpinDate", sanitized.lastLuckyWheelSpinDate)
                    put("lastPaymentMethod", sanitized.lastPaymentMethod)
                    put("totalPurchasesCount", sanitized.totalPurchasesCount)
                    put("lastCloudSyncTime", sanitized.lastCloudSyncTime)
                    put("soundEnabled", sanitized.soundEnabled)
                    put("musicEnabled", sanitized.musicEnabled)
                    put("hapticsEnabled", sanitized.hapticsEnabled)
                    put("languageCode", sanitized.languageCode)
                    put("hasAskedNotificationPermission", sanitized.hasAskedNotificationPermission)
                    put("hasRemovedAds", sanitized.hasRemovedAds)
                    put("isAdmin", allowAdmin)
                    put("countryCode", sanitized.countryCode)
                    put("avatarEmoji", sanitized.avatarEmoji)
                }
                json.put(HMAC_FIELD, computeProfileJsonHmac(json))
                p.edit().putString("$PROFILE_KEY_PREFIX$key", json.toString()).apply()
            } catch (e: Exception) {
                android.util.Log.e("AccountStorage", "Failed to persist account profile for $key", e)
            }
        }
    }

    /**
     * Persists a full HMAC-signed snapshot of per-level stars & high scores for an account
     * so logout, account switching, or offline login NEVER loses completed levels.
     */
    fun saveAccountLevelProgress(email: String?, authUid: String?, progressList: List<LevelProgress>) {
        val key = resolveAccountKey(email, authUid)
        val mergedById = LinkedHashMap<Int, LevelProgress>()
        for (existing in loadAccountLevelProgress(email, authUid)) {
            mergedById[existing.levelId] = existing
        }
        for (item in progressList) {
            if (item.levelId !in 1..1000) continue
            val prev = mergedById[item.levelId]
            mergedById[item.levelId] = if (prev == null) {
                item
            } else {
                LevelProgress(
                    levelId = item.levelId,
                    stars = maxOf(prev.stars, item.stars).coerceIn(0, 3),
                    highScore = maxOf(prev.highScore, item.highScore).coerceAtLeast(0),
                    completed = prev.completed || item.completed
                )
            }
        }
        val normalized = mergedById.values.sortedBy { it.levelId }
        levelProgressCache[key] = normalized

        prefs?.let { p ->
            try {
                val arr = JSONArray()
                val canonical = StringBuilder()
                for (item in normalized) {
                    val obj = JSONObject().apply {
                        put("l", item.levelId)
                        put("s", item.stars)
                        put("h", item.highScore)
                        put("c", item.completed)
                    }
                    arr.put(obj)
                    canonical.append(item.levelId).append(':')
                        .append(item.stars).append(':')
                        .append(item.highScore).append(':')
                        .append(item.completed).append(';')
                }
                val wrapper = JSONObject().apply {
                    put("items", arr)
                    put(HMAC_FIELD, AntiCheatManager.computeHmac(canonical.toString(), domain = "level_progress_v1"))
                }
                p.edit().putString("$PROGRESS_KEY_PREFIX$key", wrapper.toString()).apply()
            } catch (e: Exception) {
                android.util.Log.e("AccountStorage", "Failed to persist level progress for $key", e)
            }
        }
    }

    fun loadAccountLevelProgress(email: String?, authUid: String? = null): List<LevelProgress> {
        val key = resolveAccountKey(email, authUid)
        levelProgressCache[key]?.let { return it }

        val raw = prefs?.getString("$PROGRESS_KEY_PREFIX$key", null) ?: return emptyList()
        return try {
            val wrapper = JSONObject(raw)
            val arr = wrapper.optJSONArray("items") ?: return emptyList()
            val storedMac = wrapper.optString(HMAC_FIELD, "")
            val parsed = mutableListOf<LevelProgress>()
            val canonical = StringBuilder()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val levelId = obj.optInt("l", -1)
                if (levelId !in 1..1000) continue
                val stars = obj.optInt("s", 0).coerceIn(0, 3)
                val highScore = obj.optInt("h", 0).coerceAtLeast(0)
                val completed = obj.optBoolean("c", false)
                parsed.add(LevelProgress(levelId = levelId, stars = stars, highScore = highScore, completed = completed))
                canonical.append(levelId).append(':').append(stars).append(':').append(highScore).append(':').append(completed).append(';')
            }
            if (storedMac.isNotEmpty()) {
                val expectedMac = AntiCheatManager.computeHmac(canonical.toString(), domain = "level_progress_v1")
                if (!AntiCheatManager.constantTimeEquals(expectedMac, storedMac)) {
                    android.util.Log.w("AccountStorage", "Rejected tampered level progress cache for $key")
                    return emptyList()
                }
            }
            levelProgressCache[key] = parsed
            parsed
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun hasSavedAccount(email: String, authUid: String? = null): Boolean {
        val key = resolveAccountKey(email, authUid)
        return memoryCache.containsKey(key) || prefs?.contains("$PROFILE_KEY_PREFIX$key") == true
    }

    /**
     * Reads an existing saved profile if present, without fabricating or writing a blank starter profile.
     */
    fun peekSavedAccountProfile(email: String?, authUid: String? = null): UserProfile? {
        val key = resolveAccountKey(email, authUid)
        if (key == "guest") return null
        memoryCache[key]?.let { return it }
        return loadFromPrefs(key)?.also { memoryCache[key] = it }
    }

    fun loadAccountProfile(
        email: String,
        displayName: String,
        authProvider: String,
        authUid: String? = null
    ): UserProfile {
        val key = resolveAccountKey(email, authUid)
        val isVerifiedOwner = allowAdminForEmail(email)

        if (isVerifiedOwner) {
            val base = memoryCache[key] ?: loadFromPrefs(key) ?: UserProfile()
            val admin = AdminAuthManager.buildAdminProfile(base).copy(
                username = displayName.ifBlank { "Omtesh (Admin)" },
                email = email,
                authUid = authUid ?: base.authUid,
                authProvider = authProvider,
                isLoggedIn = true,
                isAdmin = true
            )
            saveAccountProfile(admin)
            return admin
        }

        memoryCache[key]?.let { cached ->
            return cached.copy(
                username = displayName.ifBlank { cached.username },
                email = email,
                authUid = authUid ?: cached.authUid,
                authProvider = authProvider,
                isLoggedIn = true,
                isAdmin = false
            )
        }

        loadFromPrefs(key)?.let { fromDisk ->
            val sanitized = fromDisk.copy(
                username = displayName.ifBlank { fromDisk.username },
                email = email,
                authUid = authUid ?: fromDisk.authUid,
                authProvider = authProvider,
                isLoggedIn = true,
                isAdmin = false
            )
            memoryCache[key] = sanitized
            return sanitized
        }

        val freshPlayer = UserProfile(
            id = 1,
            username = displayName.ifBlank { email.substringBefore("@") },
            email = email,
            authUid = authUid,
            authProvider = authProvider,
            isLoggedIn = true,
            isAdmin = false,
            coins = 15,
            diamonds = 1,
            lives = 5,
            maxLives = 5,
            lastLifeUpdate = System.currentTimeMillis(),
            highestUnlockedLevel = 1,
            piggyBankCoins = 0,
            hammerCount = 1,
            shuffleCount = 0,
            colorBlastCount = 0,
            extraMovesCount = 0,
            magicWandCount = 0,
            cosmicBlastCount = 0,
            isVipSubscribed = false,
            vipExpiryTimestamp = 0L,
            infiniteLivesExpiryTimestamp = 0L,
            hasRemovedAds = false,
            countryCode = CountryCatalog.defaultCountryCode(),
            avatarEmoji = "🍬"
        )
        saveAccountProfile(freshPlayer)
        return freshPlayer
    }

    fun createGuestProfile(): UserProfile {
        return UserProfile(
            id = 1,
            username = "Player",
            email = null,
            authUid = null,
            authProvider = "GUEST",
            isLoggedIn = false,
            isAdmin = false,
            coins = 15,
            diamonds = 1,
            lives = 5,
            maxLives = 5,
            lastLifeUpdate = System.currentTimeMillis(),
            highestUnlockedLevel = 1,
            piggyBankCoins = 0,
            hammerCount = 1,
            shuffleCount = 0,
            colorBlastCount = 0,
            extraMovesCount = 0,
            magicWandCount = 0,
            cosmicBlastCount = 0,
            isVipSubscribed = false,
            vipExpiryTimestamp = 0L,
            infiniteLivesExpiryTimestamp = 0L,
            hasRemovedAds = false,
            countryCode = CountryCatalog.defaultCountryCode(),
            avatarEmoji = "🍬"
        )
    }

    fun deleteAccount(email: String?, authUid: String? = null) {
        val key = resolveAccountKey(email, authUid)
        memoryCache.remove(key)
        levelProgressCache.remove(key)
        prefs?.edit()
            ?.remove("$PROFILE_KEY_PREFIX$key")
            ?.remove("$PROGRESS_KEY_PREFIX$key")
            ?.apply()
        if (!authUid.isNullOrBlank()) {
            uidToAccountKey.remove(authUid)
            prefs?.edit()?.remove("$UID_ALIAS_PREFIX$authUid")?.apply()
        }
    }

    fun getSavedAccounts(): List<UserProfile> {
        val result = mutableListOf<UserProfile>()
        prefs?.all?.forEach { (k, v) ->
            if (k.startsWith(PROFILE_KEY_PREFIX) && v is String) {
                try {
                    val rawKey = k.removePrefix(PROFILE_KEY_PREFIX)
                    if (rawKey != "guest") {
                        loadFromPrefs(rawKey)?.let { result.add(it) }
                    }
                } catch (_: Exception) {}
            }
        }
        return result.distinctBy { it.email ?: it.username }
    }

    private fun loadFromPrefs(key: String): UserProfile? {
        val raw = prefs?.getString("$PROFILE_KEY_PREFIX$key", null) ?: return null
        return try {
            val json = JSONObject(raw)
            val storedMac = json.optString(HMAC_FIELD, "")
            val isTampered = if (storedMac.isNotEmpty()) {
                val expectedMac = computeProfileJsonHmac(json)
                !AntiCheatManager.constantTimeEquals(expectedMac, storedMac)
            } else {
                false // Allow one-time seamless read of legacy pre-v12.11.29 cache entries
            }

            if (isTampered) {
                android.util.Log.w("AccountStorage", "Tampered local account cache detected for $key — quarantining currency/flags.")
            }

            val savedEmail = json.optString("email", "").takeIf { it.isNotBlank() }
            val savedUid = json.optString("authUid", "").takeIf { it.isNotBlank() }
            val savedAvatar = json.optString("avatarUrl", "").takeIf { it.isNotBlank() }
            val savedMaxLives = json.optInt("maxLives", 5).coerceIn(1, 10)
            val savedLives = json.optInt("lives", savedMaxLives).coerceIn(0, savedMaxLives)
            val savedLastLifeUpdate = json.optLong("lastLifeUpdate", 0L).let {
                if (it > 0L) it else System.currentTimeMillis()
            }

            val loaded = UserProfile(
                id = 1,
                username = json.optString("username", "Player"),
                email = savedEmail,
                authProvider = json.optString("authProvider", "GOOGLE"),
                authUid = savedUid,
                avatarUrl = savedAvatar,
                coins = if (isTampered) 15 else json.optInt("coins", 15).coerceAtLeast(0),
                diamonds = if (isTampered) 1 else json.optInt("diamonds", 1).coerceAtLeast(0),
                lives = savedLives,
                maxLives = savedMaxLives,
                lastLifeUpdate = savedLastLifeUpdate,
                highestUnlockedLevel = json.optInt("highestUnlockedLevel", 1).coerceIn(1, 1000),
                piggyBankCoins = if (isTampered) 0 else json.optInt("piggyBankCoins", 0).coerceIn(0, 1000),
                hammerCount = if (isTampered) 1 else json.optInt("hammerCount", 1).coerceAtLeast(0),
                shuffleCount = if (isTampered) 0 else json.optInt("shuffleCount", 0).coerceAtLeast(0),
                colorBlastCount = if (isTampered) 0 else json.optInt("colorBlastCount", 0).coerceAtLeast(0),
                extraMovesCount = if (isTampered) 0 else json.optInt("extraMovesCount", 0).coerceAtLeast(0),
                magicWandCount = if (isTampered) 0 else json.optInt("magicWandCount", 0).coerceAtLeast(0),
                cosmicBlastCount = if (isTampered) 0 else json.optInt("cosmicBlastCount", 0).coerceAtLeast(0),
                isVipSubscribed = !isTampered && json.optBoolean("isVipSubscribed", false),
                vipExpiryTimestamp = if (isTampered) 0L else json.optLong("vipExpiryTimestamp", 0L),
                infiniteLivesExpiryTimestamp = if (isTampered) 0L else json.optLong("infiniteLivesExpiryTimestamp", 0L),
                lastVipDailyClaim = json.optLong("lastVipDailyClaim", 0L),
                lastDailyClaimDay = json.optLong("lastDailyClaimDay", 0L),
                freeLuckySpinsCount = json.optInt("freeLuckySpinsCount", 1).coerceIn(0, 50),
                lastLuckyWheelSpinDate = json.optLong("lastLuckyWheelSpinDate", 0L),
                lastPaymentMethod = json.optString("lastPaymentMethod", "GOOGLE_PLAY"),
                totalPurchasesCount = json.optInt("totalPurchasesCount", 0).coerceAtLeast(0),
                lastCloudSyncTime = json.optLong("lastCloudSyncTime", 0L),
                soundEnabled = json.optBoolean("soundEnabled", true),
                musicEnabled = json.optBoolean("musicEnabled", false),
                hapticsEnabled = json.optBoolean("hapticsEnabled", true),
                languageCode = json.optString("languageCode", "en"),
                hasAskedNotificationPermission = json.optBoolean("hasAskedNotificationPermission", false),
                hasRemovedAds = !isTampered && json.optBoolean("hasRemovedAds", false),
                isAdmin = !isTampered && json.optBoolean("isAdmin", false) && allowAdminForEmail(savedEmail),
                isCheatingDetected = isTampered,
                countryCode = CountryCatalog.normalizeCode(json.optString("countryCode", "")),
                avatarEmoji = json.optString("avatarEmoji", "🍬").ifBlank { "🍬" },
                isLoggedIn = true
            )
            AntiCheatManager.signProfile(loaded)
        } catch (_: Exception) {
            null
        }
    }
}
