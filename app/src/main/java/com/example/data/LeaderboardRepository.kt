package com.example.data

import android.content.Context
import com.example.R
import com.example.auth.CloudSyncManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Manages global leaderboard reads and owner-scoped monotonic score updates
 * backed by the named Firestore database configured in R.string.firestore_database_id.
 */
class LeaderboardRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        auth = FirebaseAuth.getInstance()
    )

    /**
     * Real-time stream of top ranked players ordered by highestScore descending, then highestLevel descending.
     * Callers MUST only collect this flow when FirebaseAuth.currentUser != null.
     */
    fun observeTopPlayers(limit: Int = DEFAULT_LEADERBOARD_LIMIT): Flow<List<LeaderboardEntry>> {
        val safeLimit = limit.coerceIn(1, MAX_LEADERBOARD_LIMIT).toLong()
        return db.collection(COLLECTION_LEADERBOARD)
            .orderBy("highestScore", Query.Direction.DESCENDING)
            .orderBy("highestLevel", Query.Direction.DESCENDING)
            .limit(safeLimit)
            .snapshots()
            .map { querySnapshot ->
                querySnapshot.toObjects(
                    LeaderboardEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
    }

    /**
     * Submits the authenticated user's monotonic best score, country code, and highest level to /leaderboard/{uid}.
     */
    suspend fun submitBestScore(
        displayName: String,
        score: Long,
        highestLevel: Int,
        countryCode: String = ""
    ): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Google Sign-In required to publish leaderboard scores."))

        val path = "$COLLECTION_LEADERBOARD/${user.uid}"
        val docRef = db.collection(COLLECTION_LEADERBOARD).document(user.uid)

        return try {
            val safeName = sanitizeDisplayName(displayName, user.displayName)
            val safeCountry = CountryCatalog.normalizeCode(countryCode)
            val clampedScore = score.coerceIn(0L, MAX_ALLOWED_SCORE)
            val clampedLevel = highestLevel.coerceIn(1, MAX_LEVEL)

            val existingSnap = docRef.get().await()
            val existingScore = existingSnap.getLong("highestScore") ?: 0L
            val existingLevel = (existingSnap.getLong("highestLevel") ?: 1L).toInt()
            val existingName = existingSnap.getString("displayName")
            val existingCountry = CountryCatalog.normalizeCode(existingSnap.getString("countryCode"))

            val finalScore = maxOf(clampedScore, existingScore)
            val finalLevel = maxOf(clampedLevel, existingLevel)
            val finalCountry = safeCountry.ifBlank { existingCountry }

            // Skip unnecessary network writes if score, level, name, and country are already identical
            if (existingSnap.exists() &&
                existingScore == finalScore &&
                existingLevel == finalLevel &&
                existingName == safeName &&
                existingCountry == finalCountry
            ) {
                return Result.success(Unit)
            }

            val payload = mutableMapOf<String, Any>(
                "userId" to user.uid,
                "displayName" to safeName,
                "highestScore" to finalScore,
                "highestLevel" to finalLevel,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (finalCountry.isNotEmpty()) {
                payload["countryCode"] = finalCountry
            }
            docRef.set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CloudSyncManager.handleFirestoreError(e, CloudSyncManager.OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMyEntry(): Result<Unit> {
        val user = auth.currentUser ?: return Result.success(Unit)
        val path = "$COLLECTION_LEADERBOARD/${user.uid}"
        return try {
            db.collection(COLLECTION_LEADERBOARD).document(user.uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CloudSyncManager.handleFirestoreError(e, CloudSyncManager.OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_LEADERBOARD = "leaderboard"
        const val DEFAULT_LEADERBOARD_LIMIT = 50
        const val MAX_LEADERBOARD_LIMIT = 100
        const val MAX_ALLOWED_SCORE = 100_000_000L
        const val MAX_LEVEL = 1000

        internal fun sanitizeDisplayName(primary: String?, fallback: String?): String {
            val raw = sequenceOf(primary, fallback)
                .mapNotNull { it?.trim() }
                .firstOrNull { it.isNotEmpty() && !it.equals("Guest", ignoreCase = true) }
                ?: "Sweet Player"
            val noEmailDomain = if (raw.contains("@")) raw.substringBefore("@").trim() else raw
            return noEmailDomain.ifBlank { "Sweet Player" }.take(64)
        }
    }
}
