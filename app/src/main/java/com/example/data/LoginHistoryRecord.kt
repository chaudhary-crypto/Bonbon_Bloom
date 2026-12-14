package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Durable local audit record of player login, session restore, sync recovery, and logout events.
 * Mirrored to append-only Firestore /users/{uid}/login_history/{sessionId} when signed in.
 */
@Entity(
    tableName = "login_history",
    indices = [
        Index(value = ["accountKey"]),
        Index(value = ["authUid"]),
        Index(value = ["timestamp"])
    ]
)
data class LoginHistoryRecord(
    @PrimaryKey val sessionId: String,
    val accountKey: String,
    val authUid: String? = null,
    val email: String? = null,
    val displayName: String = "Player",
    val provider: String = "GOOGLE",
    val eventType: String = "LOGIN", // "LOGIN", "SESSION_RESTORE", "LOGOUT", "SYNC_RECOVERY"
    val timestamp: Long = System.currentTimeMillis(),
    val restoredLevel: Int = 1,
    val restoredCoins: Int = 0,
    val restoredLevelsCount: Int = 0,
    val syncStatus: String = "CLOUD_SYNCED" // "CLOUD_SYNCED", "LOCAL_RESTORED", "LOCAL_BACKUP", "SYNC_PENDING"
)
