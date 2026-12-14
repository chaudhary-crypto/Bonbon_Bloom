package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Public non-PII leaderboard entry stored under /leaderboard/{userId}.
 * Email addresses and private economy/entitlement balances are never stored here.
 */
@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val countryCode: String = "",
    val highestScore: Long = 0L,
    val highestLevel: Int = 1,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
