package com.example.auth

import com.example.BuildConfig
import com.example.data.UserProfile
import com.example.security.AntiCheatManager
import com.google.firebase.auth.FirebaseAuth

/**
 * AdminAuthManager enforces strict authorization for developer/owner tools:
 * - In release builds, administrative privileges are strictly gated to a verified Firebase Google
 *   Sign-In session matching OWNER_EMAIL (emailVerified == true).
 * - Generic identifiers such as "admin" are NEVER accepted.
 * - Plaintext credentials and offline password hashes are NEVER stored anywhere
 *   in application source or APK binaries.
 */
object AdminAuthManager {
    const val ADMIN_USERNAME = "omtesh"
    const val ADMIN_EMAIL = "omtesh@bonbonbloom.game"
    const val OWNER_EMAIL = "bhatiaomtesh02@gmail.com"

    /**
     * Strict owner email check used for release/cloud authorization decisions.
     */
    fun isStrictOwnerEmail(email: String?): Boolean {
        if (email.isNullOrBlank()) return false
        return email.trim().lowercase() == OWNER_EMAIL
    }

    fun isAdminIdentifier(input: String): Boolean {
        val clean = input.trim().lowercase()
        if (clean == "admin") return false
        return if (BuildConfig.DEBUG) {
            clean == OWNER_EMAIL || clean == ADMIN_USERNAME || clean == ADMIN_EMAIL
        } else {
            clean == OWNER_EMAIL
        }
    }

    fun isOwnerOrAdmin(identifier: String?): Boolean {
        if (identifier.isNullOrBlank()) return false
        val clean = identifier.trim().lowercase()
        if (clean == "admin") return false
        return if (BuildConfig.DEBUG) {
            clean == OWNER_EMAIL || clean == ADMIN_USERNAME || clean == ADMIN_EMAIL
        } else {
            clean == OWNER_EMAIL && isVerifiedFirebaseOwnerSession()
        }
    }

    /**
     * Checks whether the current active Firebase Auth session belongs to the verified owner.
     */
    fun isVerifiedFirebaseOwnerSession(): Boolean {
        val user = try {
            FirebaseAuth.getInstance().currentUser
        } catch (_: Throwable) {
            null
        } ?: return false
        val email = user.email?.trim()?.lowercase() ?: return false
        return email == OWNER_EMAIL && user.isEmailVerified
    }

    fun buildAdminProfile(base: UserProfile): UserProfile {
        val admin = base.copy(
            isAdmin = true,
            username = "Omtesh (Admin)",
            email = OWNER_EMAIL,
            authProvider = "GOOGLE",
            isLoggedIn = true,
            isVipSubscribed = true,
            vipExpiryTimestamp = Long.MAX_VALUE,
            infiniteLivesExpiryTimestamp = Long.MAX_VALUE,
            highestUnlockedLevel = 1000,
            coins = 99999,
            diamonds = 9999,
            lives = 5,
            maxLives = 5,
            hammerCount = 99,
            shuffleCount = 99,
            colorBlastCount = 99,
            extraMovesCount = 99,
            magicWandCount = 99,
            cosmicBlastCount = 99,
            hasRemovedAds = true,
            isCheatingDetected = false
        )
        return AntiCheatManager.signProfile(admin)
    }
}
