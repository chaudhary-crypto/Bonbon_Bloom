package com.example.auth

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.AccountStorage
import com.example.data.LevelProgress
import com.example.data.LoginHistoryRecord
import com.example.data.UserDao
import com.example.data.UserProfile
import com.example.data.UserRepository
import com.example.game.LifeRegenCalculator
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * CloudSyncManager handles two-way Firestore cloud synchronization for player profiles,
 * per-level progress, 30-minute heart recharge timestamps, and append-only login history:
 * - Resolves the single named Firestore database ID from R.string.firestore_database_id.
 * - Preserves newer same-account local/cached progress without ever clobbering it with stale cloud docs.
 * - Isolates distinct accounts cleanly when switching between players.
 * - Keeps protected entitlements (isVipSubscribed, vipExpiryTimestamp, hasRemovedAds, isAdmin) server-only on updates.
 */
object CloudSyncManager {
    private const val TAG = "CloudSyncManager"
    private const val FUNCTIONS_BASE_URL = "https://us-central1-gen-lang-client-0152472229.cloudfunctions.net"
    const val FIRESTORE_DATABASE_ID = "ai-studio-android-candycus-ab354175-b4a1-417f-a1ac-88c83a67355a"

    enum class OperationType {
        CREATE,
        UPDATE,
        DELETE,
        GET,
        LIST,
        WRITE
    }

    sealed class ServerVerifyResult {
        data class Verified(val vipExpiryMillis: Long? = null) : ServerVerifyResult()
        data class Rejected(val reason: String) : ServerVerifyResult()
        data class Unavailable(val reason: String) : ServerVerifyResult()
    }

    @Volatile
    private var configuredDatabaseId: String = FIRESTORE_DATABASE_ID

    @Volatile
    var lastSyncError: String? = null
        private set

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    fun initialize(context: Context) {
        val resolved = context.applicationContext.getString(R.string.firestore_database_id).trim()
        require(resolved.isNotEmpty()) { "R.string.firestore_database_id must not be blank." }
        configuredDatabaseId = resolved
    }

    fun getFirestore(): FirebaseFirestore {
        return FirebaseFirestore.getInstance(configuredDatabaseId)
    }

    fun handleFirestoreError(error: Throwable, operationType: OperationType, path: String) {
        val uid = try {
            FirebaseAuth.getInstance().currentUser?.uid ?: "unauthenticated"
        } catch (_: Throwable) {
            "unauthenticated"
        }
        val provider = try {
            FirebaseAuth.getInstance().currentUser?.providerData?.firstOrNull()?.providerId ?: "none"
        } catch (_: Throwable) {
            "none"
        }
        val code = (error as? FirebaseFirestoreException)?.code?.name ?: error::class.java.simpleName
        lastSyncError = "$code on $path"
        val errJson = JSONObject().apply {
            put("error", error.message ?: "Unknown Firestore error")
            put("code", code)
            put("operationType", operationType.name.lowercase())
            put("path", path)
            put("databaseId", configuredDatabaseId)
            put("authUid", uid)
            put("providerId", provider)
        }
        Log.e(TAG, "Firestore Operation Failed: $errJson", error)
    }

    /**
     * Syncs client-mutable profile fields, 30-min life recharge anchor (`lastLifeUpdate`, `maxLives`),
     * and bounded gameplay economy state to Firestore under zero-trust security rules.
     * Protected entitlements (isVipSubscribed, vipExpiryTimestamp, hasRemovedAds, isAdmin) are never written on update.
     */
    suspend fun syncToCloud(profile: UserProfile): Boolean {
        val user = try {
            FirebaseAuth.getInstance().currentUser
        } catch (_: Throwable) {
            null
        } ?: return false
        val path = "users/${user.uid}"

        return try {
            val db = getFirestore()
            val userDocRef = db.collection("users").document(user.uid)
            val docSnapshot = userDocRef.get().await()

            val safeCountry = com.example.data.CountryCatalog.normalizeCode(profile.countryCode)
            val safeAvatar = profile.avatarEmoji.trim().take(8).ifBlank { "🍬" }
            val safeMaxLives = profile.maxLives.coerceIn(1, 10)
            val safeLives = profile.lives.coerceIn(0, safeMaxLives)
            val safeLastLifeUpdate = profile.lastLifeUpdate.coerceAtLeast(0L)

            if (!docSnapshot.exists()) {
                val initCoins = profile.coins.coerceIn(0, 15)
                val initDiamonds = profile.diamonds.coerceIn(0, 1)
                val initHammer = profile.hammerCount.coerceIn(0, 1)
                val initSpins = profile.freeLuckySpinsCount.coerceIn(0, 1)

                val initialData = mapOf(
                    "username" to profile.username.ifBlank { "Player" }.take(64),
                    "email" to (profile.email ?: user.email ?: ""),
                    "authProvider" to profile.authProvider,
                    "avatarUrl" to (profile.avatarUrl ?: user.photoUrl?.toString() ?: ""),
                    "countryCode" to safeCountry,
                    "avatarEmoji" to safeAvatar,
                    "highestUnlockedLevel" to profile.highestUnlockedLevel.coerceIn(1, 1000),
                    "coins" to initCoins,
                    "diamonds" to initDiamonds,
                    "lives" to safeLives,
                    "maxLives" to safeMaxLives,
                    "lastLifeUpdate" to safeLastLifeUpdate,
                    "piggyBankCoins" to 0,
                    "hammerCount" to initHammer,
                    "shuffleCount" to 0,
                    "colorBlastCount" to 0,
                    "extraMovesCount" to 0,
                    "magicWandCount" to 0,
                    "cosmicBlastCount" to 0,
                    "freeLuckySpinsCount" to initSpins,
                    "lastLuckyWheelSpinDate" to profile.lastLuckyWheelSpinDate.coerceAtLeast(0L),
                    "lastVipDailyClaim" to profile.lastVipDailyClaim.coerceAtLeast(0L),
                    "lastDailyClaimDay" to profile.lastDailyClaimDay.coerceAtLeast(0L),
                    "infiniteLivesExpiryTimestamp" to profile.infiniteLivesExpiryTimestamp.coerceAtLeast(0L),
                    "isVipSubscribed" to false,
                    "vipExpiryTimestamp" to 0L,
                    "hasRemovedAds" to false,
                    "isAdmin" to false,
                    "soundEnabled" to profile.soundEnabled,
                    "musicEnabled" to profile.musicEnabled,
                    "hapticsEnabled" to profile.hapticsEnabled,
                    "languageCode" to profile.languageCode.ifBlank { "en" },
                    "lastCloudSyncTime" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userDocRef.set(initialData).await()
                Log.d(TAG, "Created zero-trust player profile in Firestore DB: $configuredDatabaseId")

                val hasExtraGuestProgress = profile.coins > initCoins ||
                    profile.diamonds > initDiamonds ||
                    profile.piggyBankCoins > 0 ||
                    profile.hammerCount > initHammer ||
                    profile.shuffleCount > 0 ||
                    profile.colorBlastCount > 0 ||
                    profile.extraMovesCount > 0
                if (hasExtraGuestProgress) {
                    val carryOverUpdate = mapOf(
                        "coins" to profile.coins.coerceIn(0, initCoins + 500),
                        "diamonds" to profile.diamonds.coerceIn(0, initDiamonds + 50),
                        "piggyBankCoins" to profile.piggyBankCoins.coerceIn(0, 100),
                        "hammerCount" to profile.hammerCount.coerceIn(0, initHammer + 10),
                        "shuffleCount" to profile.shuffleCount.coerceIn(0, 10),
                        "colorBlastCount" to profile.colorBlastCount.coerceIn(0, 10),
                        "extraMovesCount" to profile.extraMovesCount.coerceIn(0, 10),
                        "lastCloudSyncTime" to System.currentTimeMillis(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    runCatching { userDocRef.set(carryOverUpdate, SetOptions.merge()).await() }
                }
            } else {
                val cloudCoins = (docSnapshot.getLong("coins") ?: 15L).toInt()
                val cloudDiamonds = (docSnapshot.getLong("diamonds") ?: 1L).toInt()
                val cloudPiggy = (docSnapshot.getLong("piggyBankCoins") ?: 0L).toInt()
                val cloudHammer = (docSnapshot.getLong("hammerCount") ?: 1L).toInt()
                val cloudShuffle = (docSnapshot.getLong("shuffleCount") ?: 0L).toInt()
                val cloudColorBlast = (docSnapshot.getLong("colorBlastCount") ?: 0L).toInt()
                val cloudExtraMoves = (docSnapshot.getLong("extraMovesCount") ?: 0L).toInt()
                val cloudMagicWand = (docSnapshot.getLong("magicWandCount") ?: 0L).toInt()
                val cloudCosmicBlast = (docSnapshot.getLong("cosmicBlastCount") ?: 0L).toInt()
                val cloudSpins = (docSnapshot.getLong("freeLuckySpinsCount") ?: 1L).toInt()
                val cloudHighestLevel = (docSnapshot.getLong("highestUnlockedLevel") ?: 1L).toInt()
                val missingCreatedAt = docSnapshot.getTimestamp("createdAt") == null

                val boundedCoins = profile.coins.coerceIn(0, cloudCoins + 500)
                val boundedDiamonds = profile.diamonds.coerceIn(0, cloudDiamonds + 50)
                val boundedPiggy = profile.piggyBankCoins.coerceIn(0, minOf(1000, cloudPiggy + 100))

                val safeUpdateData = mutableMapOf<String, Any>(
                    "username" to profile.username.ifBlank { "Player" }.take(64),
                    "email" to (profile.email ?: user.email ?: ""),
                    "authProvider" to profile.authProvider,
                    "avatarUrl" to (profile.avatarUrl ?: user.photoUrl?.toString() ?: ""),
                    "countryCode" to safeCountry,
                    "avatarEmoji" to safeAvatar,
                    "coins" to boundedCoins,
                    "diamonds" to boundedDiamonds,
                    "lives" to safeLives,
                    "maxLives" to safeMaxLives,
                    "lastLifeUpdate" to safeLastLifeUpdate,
                    "piggyBankCoins" to boundedPiggy,
                    "hammerCount" to profile.hammerCount.coerceIn(0, cloudHammer + 10),
                    "shuffleCount" to profile.shuffleCount.coerceIn(0, cloudShuffle + 10),
                    "colorBlastCount" to profile.colorBlastCount.coerceIn(0, cloudColorBlast + 10),
                    "extraMovesCount" to profile.extraMovesCount.coerceIn(0, cloudExtraMoves + 10),
                    "magicWandCount" to profile.magicWandCount.coerceIn(0, cloudMagicWand + 10),
                    "cosmicBlastCount" to profile.cosmicBlastCount.coerceIn(0, cloudCosmicBlast + 10),
                    "freeLuckySpinsCount" to profile.freeLuckySpinsCount.coerceIn(0, cloudSpins + 3),
                    "lastLuckyWheelSpinDate" to profile.lastLuckyWheelSpinDate.coerceAtLeast(0L),
                    "lastVipDailyClaim" to profile.lastVipDailyClaim.coerceAtLeast(0L),
                    "lastDailyClaimDay" to profile.lastDailyClaimDay.coerceAtLeast(0L),
                    "infiniteLivesExpiryTimestamp" to profile.infiniteLivesExpiryTimestamp.coerceAtLeast(0L),
                    "highestUnlockedLevel" to maxOf(cloudHighestLevel, profile.highestUnlockedLevel).coerceIn(1, 1000),
                    "soundEnabled" to profile.soundEnabled,
                    "musicEnabled" to profile.musicEnabled,
                    "hapticsEnabled" to profile.hapticsEnabled,
                    "languageCode" to profile.languageCode.ifBlank { "en" },
                    "lastCloudSyncTime" to maxOf(profile.lastCloudSyncTime, System.currentTimeMillis()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                // Backfill createdAt cleanly on legacy pre-v12 docs that lacked it
                if (missingCreatedAt) {
                    safeUpdateData["createdAt"] = FieldValue.serverTimestamp()
                }

                userDocRef.set(safeUpdateData, SetOptions.merge()).await()
            }
            lastSyncError = null
            true
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            false
        }
    }

    /**
     * Persists individual level completion stars & high score to /users/{uid}/level_progress/{levelId}.
     */
    suspend fun syncLevelProgressToCloud(progress: LevelProgress): Boolean {
        val user = try {
            FirebaseAuth.getInstance().currentUser
        } catch (_: Throwable) {
            null
        } ?: return false
        val path = "users/${user.uid}/level_progress/${progress.levelId}"
        return try {
            val db = getFirestore()
            val docRef = db.collection("users").document(user.uid)
                .collection("level_progress").document(progress.levelId.toString())
            val existing = runCatching { docRef.get().await() }.getOrNull()
            val cloudStars = (existing?.getLong("stars") ?: 0L).toInt()
            val cloudScore = (existing?.getLong("highScore") ?: 0L).toInt()
            val cloudCompleted = existing?.getBoolean("completed") ?: false

            val payload = mapOf(
                "levelId" to progress.levelId,
                "stars" to maxOf(cloudStars, progress.stars).coerceIn(0, 3),
                "highScore" to maxOf(cloudScore, progress.highScore).coerceAtLeast(0),
                "completed" to (cloudCompleted || progress.completed),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload, SetOptions.merge()).await()
            true
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            false
        }
    }

    /**
     * Appends an immutable login/session audit record to /users/{uid}/login_history/{sessionId}.
     */
    suspend fun recordLoginHistoryToCloud(record: LoginHistoryRecord): Boolean {
        val user = try {
            FirebaseAuth.getInstance().currentUser
        } catch (_: Throwable) {
            null
        } ?: return false
        val safeSessionId = record.sessionId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        if (safeSessionId.isBlank()) return false
        val path = "users/${user.uid}/login_history/$safeSessionId"
        return try {
            val db = getFirestore()
            val payload = mapOf(
                "sessionId" to safeSessionId,
                "eventType" to record.eventType.take(32),
                "provider" to record.provider.take(32),
                "displayName" to record.displayName.ifBlank { "Player" }.take(64),
                "restoredLevel" to record.restoredLevel.coerceIn(1, 1000),
                "restoredCoins" to record.restoredCoins.coerceAtLeast(0),
                "restoredLevelsCount" to record.restoredLevelsCount.coerceIn(0, 1000),
                "syncStatus" to record.syncStatus.take(32),
                "clientTimestamp" to record.timestamp.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(user.uid)
                .collection("login_history").document(safeSessionId)
                .set(payload)
                .await()
            true
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            false
        }
    }

    private suspend fun fetchRecentLoginHistoryFromCloud(db: FirebaseFirestore, uid: String, email: String?, userDao: UserDao) {
        val path = "users/$uid/login_history"
        try {
            val snap = db.collection("users").document(uid)
                .collection("login_history")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .get()
                .await()
            val accountKey = AccountStorage.normalizeKey(email ?: uid)
            val records = snap.documents.mapNotNull { doc ->
                val sessionId = doc.getString("sessionId")?.takeIf { it.isNotBlank() } ?: doc.id
                val createdAtMs = doc.getTimestamp(
                    "createdAt",
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )?.toDate()?.time ?: (doc.getLong("clientTimestamp") ?: System.currentTimeMillis())
                LoginHistoryRecord(
                    sessionId = sessionId,
                    accountKey = accountKey,
                    authUid = uid,
                    email = email,
                    displayName = doc.getString("displayName") ?: "Player",
                    provider = doc.getString("provider") ?: "GOOGLE",
                    eventType = doc.getString("eventType") ?: "LOGIN",
                    timestamp = createdAtMs,
                    restoredLevel = (doc.getLong("restoredLevel") ?: 1L).toInt().coerceIn(1, 1000),
                    restoredCoins = (doc.getLong("restoredCoins") ?: 0L).toInt().coerceAtLeast(0),
                    restoredLevelsCount = (doc.getLong("restoredLevelsCount") ?: 0L).toInt().coerceIn(0, 1000),
                    syncStatus = doc.getString("syncStatus") ?: "CLOUD_SYNCED"
                )
            }
            if (records.isNotEmpty()) {
                userDao.insertLoginHistoryBatch(records)
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
        }
    }

    /**
     * Verifies a Google Play purchase token server-side via Firebase Cloud Functions
     * (`verifyGooglePlayPurchase` using androidpublisher v3) with Firebase Auth + App Check tokens.
     */
    suspend fun verifyPurchaseWithServer(
        context: Context,
        productId: String,
        purchaseToken: String,
        orderId: String,
        isSubscription: Boolean
    ): ServerVerifyResult {
        val user = FirebaseAuth.getInstance().currentUser
            ?: return ServerVerifyResult.Unavailable("Player is in offline Guest mode.")

        return withContext(Dispatchers.IO) {
            try {
                val idToken = user.getIdToken(false).await().token
                    ?: return@withContext ServerVerifyResult.Unavailable("Missing auth token.")

                val appCheckToken = try {
                    FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
                } catch (_: Throwable) {
                    null
                }

                val bodyJson = JSONObject().apply {
                    put("productId", productId)
                    put("purchaseToken", purchaseToken)
                    put("orderId", orderId)
                    put("isSubscription", isSubscription)
                    put("packageName", context.packageName)
                }

                val requestBuilder = Request.Builder()
                    .url("$FUNCTIONS_BASE_URL/verifyGooglePlayPurchase")
                    .header("Authorization", "Bearer $idToken")
                    .header("Content-Type", "application/json")
                    .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))

                if (!appCheckToken.isNullOrBlank()) {
                    requestBuilder.header("X-Firebase-AppCheck", appCheckToken)
                }

                httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    val parsed = runCatching { JSONObject(rawBody) }.getOrNull()

                    when {
                        response.isSuccessful -> {
                            val verified = parsed?.optBoolean("verified", false) == true
                            if (verified) {
                                val expiry = parsed?.optLong("vipExpiryTimestamp", 0L)?.takeIf { it > 0L }
                                ServerVerifyResult.Verified(vipExpiryMillis = expiry)
                            } else {
                                val msg = parsed?.optString("error").orEmpty()
                                    .ifBlank { "Google Play could not confirm this purchase." }
                                ServerVerifyResult.Rejected(msg)
                            }
                        }
                        response.code in listOf(400, 401, 403, 409, 422) -> {
                            val msg = parsed?.optString("error").orEmpty()
                                .ifBlank { "Purchase rejected by verification server (${response.code})." }
                            ServerVerifyResult.Rejected(msg)
                        }
                        else -> {
                            Log.w(TAG, "Server verify HTTP ${response.code}: $rawBody")
                            ServerVerifyResult.Unavailable("Verification service HTTP ${response.code}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Server verify request unreachable: ${e.message}")
                ServerVerifyResult.Unavailable(e.message ?: "Network error")
            }
        }
    }

    /**
     * Fetches authoritative server profile state, per-level progress subcollection, and login history
     * from Firestore, merging monotonically with same-account local/cached progress so returning players
     * NEVER lose offline progress, levels, stars, coins, or their active 30-minute heart recharge timer.
     */
    suspend fun fetchFromCloud(
        repository: UserRepository,
        userDao: UserDao? = null,
        isFreshLogin: Boolean = false
    ): Boolean {
        val user = try {
            FirebaseAuth.getInstance().currentUser
        } catch (_: Throwable) {
            null
        } ?: return false
        val path = "users/${user.uid}"

        return try {
            val db = getFirestore()
            val userDocRef = db.collection("users").document(user.uid)
            val doc = userDocRef.get().await()

            val current = userDao?.getUserProfileSnapshot() ?: UserProfile()
            val resolvedEmail = user.email?.takeIf { it.isNotBlank() } ?: current.email
            val resolvedName = user.displayName?.takeIf { it.isNotBlank() }
                ?: resolvedEmail?.substringBefore("@")
                ?: current.username

            // Check if the local Room profile belongs to this exact account or is an unlinked Guest session
            val isSameLoggedInAccount = current.isLoggedIn && (
                (current.authUid != null && current.authUid == user.uid) ||
                    (!current.email.isNullOrBlank() && !resolvedEmail.isNullOrBlank() &&
                        current.email.equals(resolvedEmail, ignoreCase = true))
                )
            val canMergeLocalRoom = !current.isLoggedIn || isSameLoggedInAccount
            val cachedAccount = AccountStorage.peekSavedAccountProfile(resolvedEmail, user.uid)

            if (doc.exists()) {
                val updatedAtMillis = maxOf(
                    doc.getTimestamp(
                        "updatedAt",
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )?.toDate()?.time ?: 0L,
                    doc.getLong("lastCloudSyncTime") ?: 0L
                )

                val cloudUsername = doc.getString("username")?.takeIf { it.isNotBlank() } ?: resolvedName
                val cloudEmail = doc.getString("email")?.takeIf { it.isNotBlank() } ?: resolvedEmail
                val cloudAvatar = doc.getString("avatarUrl")?.takeIf { it.isNotBlank() }
                    ?: user.photoUrl?.toString()
                    ?: current.avatarUrl
                val cloudAuthProvider = doc.getString("authProvider")?.takeIf { it.isNotBlank() } ?: "GOOGLE"

                val cloudCoins = (doc.getLong("coins") ?: 15L).toInt().coerceAtLeast(0)
                val cloudDiamonds = (doc.getLong("diamonds") ?: 1L).toInt().coerceAtLeast(0)
                val cloudMaxLives = (doc.getLong("maxLives") ?: 5L).toInt().coerceIn(1, 10)
                val cloudLivesRaw = (doc.getLong("lives") ?: cloudMaxLives.toLong()).toInt().coerceIn(0, cloudMaxLives)
                val cloudLastLifeUpdate = (doc.getLong("lastLifeUpdate") ?: 0L).coerceAtLeast(0L)
                val cloudPiggy = (doc.getLong("piggyBankCoins") ?: 0L).toInt().coerceIn(0, 1000)
                val cloudHighestLevel = (doc.getLong("highestUnlockedLevel") ?: 1L).toInt().coerceIn(1, 1000)
                val cloudIsVip = doc.getBoolean("isVipSubscribed") ?: false
                val cloudVipExpiry = doc.getLong("vipExpiryTimestamp") ?: 0L
                val cloudInfiniteLives = doc.getLong("infiniteLivesExpiryTimestamp") ?: 0L
                val cloudLastVipClaim = doc.getLong("lastVipDailyClaim") ?: 0L
                val cloudLastDailyDay = doc.getLong("lastDailyClaimDay") ?: 0L
                val cloudFreeSpins = (doc.getLong("freeLuckySpinsCount") ?: 1L).toInt().coerceIn(0, 50)
                val cloudLastWheelDate = doc.getLong("lastLuckyWheelSpinDate") ?: 0L
                val cloudHammer = (doc.getLong("hammerCount") ?: 1L).toInt().coerceAtLeast(0)
                val cloudShuffle = (doc.getLong("shuffleCount") ?: 0L).toInt().coerceAtLeast(0)
                val cloudColorBlast = (doc.getLong("colorBlastCount") ?: 0L).toInt().coerceAtLeast(0)
                val cloudExtraMoves = (doc.getLong("extraMovesCount") ?: 0L).toInt().coerceAtLeast(0)
                val cloudMagicWand = (doc.getLong("magicWandCount") ?: 0L).toInt().coerceAtLeast(0)
                val cloudCosmicBlast = (doc.getLong("cosmicBlastCount") ?: 0L).toInt().coerceAtLeast(0)
                val cloudHasRemovedAds = doc.getBoolean("hasRemovedAds") ?: false
                val cloudIsAdmin = doc.getBoolean("isAdmin") ?: false
                val cloudCountry = com.example.data.CountryCatalog.normalizeCode(doc.getString("countryCode"))
                    .ifBlank { cachedAccount?.countryCode.orEmpty() }
                    .ifBlank { if (isSameLoggedInAccount) current.countryCode else "" }
                val cloudAvatarEmoji = doc.getString("avatarEmoji")?.takeIf { it.isNotBlank() }
                    ?: cachedAccount?.avatarEmoji?.takeIf { it.isNotBlank() }
                    ?: "🍬"

                val verifiedAdmin = cloudIsAdmin && AdminAuthManager.isStrictOwnerEmail(cloudEmail) &&
                    (com.example.BuildConfig.DEBUG || AdminAuthManager.isVerifiedFirebaseOwnerSession())

                // Select ONLY local snapshots that strictly belong to THIS exact account (NEVER a Guest starter wallet!)
                val sameAccountLocal: UserProfile? = when {
                    isSameLoggedInAccount && cachedAccount != null -> {
                        if (current.lastCloudSyncTime >= cachedAccount.lastCloudSyncTime) current else cachedAccount
                    }
                    isSameLoggedInAccount -> current
                    else -> cachedAccount
                }
                val activeGuest: UserProfile? = if (!current.isLoggedIn) current else null

                val cloudProfile = UserProfile(
                    id = 1,
                    username = cloudUsername,
                    email = cloudEmail,
                    authProvider = cloudAuthProvider,
                    authUid = user.uid,
                    avatarUrl = cloudAvatar,
                    countryCode = cloudCountry,
                    avatarEmoji = cloudAvatarEmoji,
                    isLoggedIn = true,
                    coins = cloudCoins,
                    diamonds = cloudDiamonds,
                    lives = cloudLivesRaw,
                    maxLives = cloudMaxLives,
                    lastLifeUpdate = cloudLastLifeUpdate,
                    piggyBankCoins = cloudPiggy,
                    highestUnlockedLevel = cloudHighestLevel,
                    isVipSubscribed = cloudIsVip,
                    vipExpiryTimestamp = cloudVipExpiry,
                    infiniteLivesExpiryTimestamp = cloudInfiniteLives,
                    lastVipDailyClaim = cloudLastVipClaim,
                    lastDailyClaimDay = cloudLastDailyDay,
                    freeLuckySpinsCount = cloudFreeSpins,
                    lastLuckyWheelSpinDate = cloudLastWheelDate,
                    hammerCount = cloudHammer,
                    shuffleCount = cloudShuffle,
                    colorBlastCount = cloudColorBlast,
                    extraMovesCount = cloudExtraMoves,
                    magicWandCount = cloudMagicWand,
                    cosmicBlastCount = cloudCosmicBlast,
                    hasRemovedAds = cloudHasRemovedAds,
                    isAdmin = verifiedAdmin,
                    soundEnabled = doc.getBoolean("soundEnabled") ?: current.soundEnabled,
                    musicEnabled = doc.getBoolean("musicEnabled") ?: current.musicEnabled,
                    hapticsEnabled = doc.getBoolean("hapticsEnabled") ?: current.hapticsEnabled,
                    languageCode = doc.getString("languageCode") ?: current.languageCode,
                    lastCloudSyncTime = updatedAtMillis
                )

                val reconciled = com.example.data.WalletReconciliationPolicy.reconcileCloudWithLocal(
                    cloudProfile = cloudProfile,
                    cloudUpdatedAtMs = updatedAtMillis,
                    sameAccountLocal = sameAccountLocal,
                    activeGuest = activeGuest
                )
                val merged = reconciled.profile

                val finalProfile = if (verifiedAdmin) {
                    AdminAuthManager.buildAdminProfile(merged).copy(
                        username = merged.username,
                        email = merged.email,
                        authUid = user.uid,
                        avatarUrl = cloudAvatar,
                        isLoggedIn = true,
                        isAdmin = true
                    )
                } else {
                    merged
                }

                // Restore full level_progress (Cloud + AccountStorage backup + same-account Room)
                if (userDao != null) {
                    reconcileLevelProgress(
                        db = db,
                        uid = user.uid,
                        email = cloudEmail,
                        userDao = userDao,
                        preserveCurrentRoomProgress = canMergeLocalRoom
                    )
                    fetchRecentLoginHistoryFromCloud(db, user.uid, cloudEmail, userDao)
                }

                AccountStorage.saveAccountProfile(finalProfile)
                repository.saveProfileInternal(
                    profile = finalProfile,
                    syncCloud = reconciled.needsCloudPush,
                    stampLocalMutationTime = false
                )
                lastSyncError = null
                true
            } else {
                false
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            false
        }
    }

    private suspend fun reconcileLevelProgress(
        db: FirebaseFirestore,
        uid: String,
        email: String?,
        userDao: UserDao,
        preserveCurrentRoomProgress: Boolean
    ) {
        val progressPath = "users/$uid/level_progress"
        try {
            val cloudSnap = db.collection("users").document(uid)
                .collection("level_progress").get().await()

            val mergedByLevel = LinkedHashMap<Int, LevelProgress>()

            // 1. Seed from HMAC-verified AccountStorage backup for THIS exact user
            for (cached in AccountStorage.loadAccountLevelProgress(email, uid)) {
                mergedByLevel[cached.levelId] = cached
            }

            // 2. Include Room rows ONLY if Room belongs to this same user or an upgrading Guest
            if (preserveCurrentRoomProgress) {
                for (local in userDao.getAllLevelProgressSnapshot()) {
                    val prev = mergedByLevel[local.levelId]
                    mergedByLevel[local.levelId] = if (prev == null) local else LevelProgress(
                        levelId = local.levelId,
                        stars = maxOf(prev.stars, local.stars).coerceIn(0, 3),
                        highScore = maxOf(prev.highScore, local.highScore).coerceAtLeast(0),
                        completed = prev.completed || local.completed
                    )
                }
            } else {
                userDao.clearAllLevelProgress()
            }

            // 3. Merge authoritative Cloud subcollection rows monotonically
            val cloudByLevel = mutableMapOf<Int, LevelProgress>()
            for (doc in cloudSnap.documents) {
                val lvlId = (doc.getLong("levelId") ?: doc.id.toLongOrNull() ?: continue).toInt()
                if (lvlId !in 1..1000) continue
                val stars = (doc.getLong("stars") ?: 0L).toInt().coerceIn(0, 3)
                val highScore = (doc.getLong("highScore") ?: 0L).toInt().coerceAtLeast(0)
                val completed = doc.getBoolean("completed") ?: false
                val item = LevelProgress(levelId = lvlId, stars = stars, highScore = highScore, completed = completed)
                cloudByLevel[lvlId] = item

                val prev = mergedByLevel[lvlId]
                mergedByLevel[lvlId] = if (prev == null) item else LevelProgress(
                    levelId = lvlId,
                    stars = maxOf(prev.stars, item.stars).coerceIn(0, 3),
                    highScore = maxOf(prev.highScore, item.highScore).coerceAtLeast(0),
                    completed = prev.completed || item.completed
                )
            }

            val allMerged = mergedByLevel.values.sortedBy { it.levelId }
            if (allMerged.isNotEmpty()) {
                userDao.saveLevelProgressBatch(allMerged)
                AccountStorage.saveAccountLevelProgress(email, uid, allMerged)
            }

            // 4. Push any higher local/cached progress back to cloud
            for (item in allMerged) {
                val cloud = cloudByLevel[item.levelId]
                if (cloud == null ||
                    item.stars > cloud.stars ||
                    item.highScore > cloud.highScore ||
                    (item.completed && !cloud.completed)
                ) {
                    syncLevelProgressToCloud(item)
                }
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, progressPath)
        }
    }

    /**
     * Permanently deletes user profile, level_progress, login_history, leaderboard entry,
     * and deletes Firebase Auth user account (Google Play Account Deletion compliant).
     */
    suspend fun deleteFromCloud(): Result<Unit> {
        val user = FirebaseAuth.getInstance().currentUser
            ?: return Result.failure(IllegalStateException("No authenticated cloud account found to delete."))
        val path = "users/${user.uid}"

        return try {
            val db = getFirestore()
            val userDocRef = db.collection("users").document(user.uid)

            val progressDocs = userDocRef.collection("level_progress").get().await()
            if (!progressDocs.isEmpty) {
                val batch = db.batch()
                for (doc in progressDocs.documents) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }

            runCatching {
                val historyDocs = userDocRef.collection("login_history").get().await()
                if (!historyDocs.isEmpty) {
                    val batch = db.batch()
                    for (doc in historyDocs.documents) {
                        batch.delete(doc.reference)
                    }
                    batch.commit().await()
                }
            }

            runCatching {
                db.collection("leaderboard").document(user.uid).delete().await()
            }

            userDocRef.delete().await()
            user.delete().await()

            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
