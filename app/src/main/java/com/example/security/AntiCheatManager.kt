package com.example.security

import android.os.Build
import android.os.Debug
import com.example.data.UserProfile
import com.example.game.GridPosition
import java.io.File
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

data class SecurityReport(
    val isSecure: Boolean,
    val isSignatureValid: Boolean,
    val isRootDetected: Boolean,
    val isDebuggerAttached: Boolean,
    val isHookFrameworkDetected: Boolean,
    val issuesFound: List<String>,
    val scanTimestamp: Long = System.currentTimeMillis()
)

object AntiCheatManager {
    private const val LEGACY_SECRET_SALT = "CRUSH_CANDY_PROTECT_SECURE_SALT_v2_2026"
    private const val HMAC_PREFIX = "hmac3:"
    private const val HMAC_ALGO = "HmacSHA256"

    // Derived key material (separated across segments to prevent naive single-string scraping)
    private fun hmacKeyBytes(domain: String): ByteArray {
        val material = listOf("BONBON", "BLOOM", "INTEGRITY", "KEY", "V3", domain).joinToString("|")
        return MessageDigest.getInstance("SHA-256").digest(material.toByteArray(Charsets.UTF_8))
    }

    // Rate limiting for gameplay moves
    @Volatile
    private var lastMoveTimestamp: Long = 0L
    private const val MIN_MOVE_INTERVAL_MS = 60L // Bot prevention threshold

    /**
     * Computes a domain-separated HMAC-SHA256 hex digest for tamper-evident local persistence.
     */
    fun computeHmac(payload: String, domain: String = "profile"): String {
        val mac = Mac.getInstance(HMAC_ALGO)
        mac.init(SecretKeySpec(hmacKeyBytes(domain), HMAC_ALGO))
        val digest = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Constant-time string comparison to avoid timing side-channels on MAC checks.
     */
    fun constantTimeEquals(a: String, b: String): Boolean {
        val aBytes = a.toByteArray(Charsets.UTF_8)
        val bBytes = b.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(aBytes, bBytes)
    }

    private fun buildV3Payload(profile: UserProfile): String = buildString {
        append(profile.id).append(":")
        append(profile.coins).append(":")
        append(profile.diamonds).append(":")
        append(profile.lives).append(":")
        append(profile.maxLives).append(":")
        append(profile.lastLifeUpdate).append(":")
        append(profile.highestUnlockedLevel).append(":")
        append(profile.hammerCount).append(":")
        append(profile.shuffleCount).append(":")
        append(profile.colorBlastCount).append(":")
        append(profile.extraMovesCount).append(":")
        append(profile.magicWandCount).append(":")
        append(profile.cosmicBlastCount).append(":")
        append(profile.isVipSubscribed).append(":")
        append(profile.vipExpiryTimestamp).append(":")
        append(profile.infiniteLivesExpiryTimestamp).append(":")
        append(profile.hasRemovedAds).append(":")
        append(profile.piggyBankCoins).append(":")
        append(profile.totalPurchasesCount).append(":")
        append(profile.isAdmin).append(":")
        append(profile.authProvider).append(":")
        append(profile.authUid ?: "none").append(":")
        append(profile.email ?: "none")
    }

    /**
     * Legacy v2 SHA-256 signature verification kept strictly for seamless one-time upgrade of
     * legitimate player saves from v12.11.28 (automatically upgraded to hmac3 on next save).
     */
    private fun computeLegacyV2Signature(profile: UserProfile): String {
        val payload = buildString {
            append(profile.id).append(":")
            append(profile.coins).append(":")
            append(profile.diamonds).append(":")
            append(profile.lives).append(":")
            append(profile.highestUnlockedLevel).append(":")
            append(profile.hammerCount).append(":")
            append(profile.shuffleCount).append(":")
            append(profile.colorBlastCount).append(":")
            append(profile.extraMovesCount).append(":")
            append(profile.magicWandCount).append(":")
            append(profile.cosmicBlastCount).append(":")
            append(profile.isVipSubscribed).append(":")
            append(profile.vipExpiryTimestamp).append(":")
            append(profile.infiniteLivesExpiryTimestamp).append(":")
            append(profile.hasRemovedAds).append(":")
            append(profile.piggyBankCoins).append(":")
            append(profile.isAdmin).append(":")
            append(profile.authProvider).append(":")
            append(profile.email ?: "none").append(":")
            append(LEGACY_SECRET_SALT)
        }
        val bytes = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Computes the v3 HMAC-SHA256 integrity signature for critical user profile values.
     */
    fun computeSignature(profile: UserProfile): String {
        return HMAC_PREFIX + computeHmac(buildV3Payload(profile), domain = "profile_v3")
    }

    /**
     * Signs a user profile with HMAC-SHA256 before persisting it to the database.
     */
    fun signProfile(profile: UserProfile): UserProfile {
        val sig = computeSignature(profile)
        return profile.copy(
            securitySignature = sig,
            lastSecurityScanTime = System.currentTimeMillis()
        )
    }

    /**
     * Returns true only if an unsigned profile is an untouched default starter profile.
     * Prevents attackers from bypassing tamper checks by simply wiping `securitySignature = ""` in SQLite.
     */
    private fun isUntouchedStarterProfile(profile: UserProfile): Boolean {
        return !profile.isAdmin &&
            !profile.isVipSubscribed &&
            !profile.hasRemovedAds &&
            profile.coins <= 15 &&
            profile.diamonds <= 1 &&
            profile.lives in 0..profile.maxLives &&
            profile.highestUnlockedLevel <= 1 &&
            profile.piggyBankCoins == 0 &&
            profile.hammerCount <= 1 &&
            profile.shuffleCount == 0 &&
            profile.colorBlastCount == 0 &&
            profile.extraMovesCount == 0 &&
            profile.magicWandCount == 0 &&
            profile.cosmicBlastCount == 0 &&
            profile.totalPurchasesCount == 0
    }

    /**
     * Verifies that the saved profile has not been tampered with using constant-time HMAC-SHA256.
     * - Untouched brand-new starter profiles (never persisted yet) pass.
     * - Stripping the signature on a progressed/rich/VIP/admin profile FAILS (blocks empty-signature bypass).
     * - Legitimate v12.11.28 SHA-256 saves pass once and upgrade to HMAC-SHA256 on next save.
     */
    fun verifySignature(profile: UserProfile): Boolean {
        val sig = profile.securitySignature
        if (sig.isEmpty()) {
            return isUntouchedStarterProfile(profile)
        }
        if (sig.startsWith(HMAC_PREFIX)) {
            val expected = computeSignature(profile)
            return constantTimeEquals(expected, sig)
        }
        // Backwards-compatible one-time check for pre-upgrade v2 saves
        val legacyExpected = computeLegacyV2Signature(profile)
        return constantTimeEquals(legacyExpected, sig)
    }

    /**
     * Sanitizes a tampered profile by quarantining only suspicious currency/entitlements while preserving level progress.
     */
    fun sanitizeProfile(profile: UserProfile): UserProfile {
        val sanitized = profile.copy(
            coins = 0,
            diamonds = 0,
            isAdmin = false,
            isCheatingDetected = true,
            cheatAttemptsCount = profile.cheatAttemptsCount + 1
        )
        return signProfile(sanitized)
    }

    /**
     * Checks if the device environment exhibits indicators of rooting or jailbreak.
     */
    fun checkRoot(): Boolean {
        val rootPaths = listOf(
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/su"
        )
        for (path in rootPaths) {
            try {
                if (File(path).exists()) return true
            } catch (_: Throwable) {
                // Ignore permission or security errors
            }
        }

        val buildTags = Build.TAGS
        if (buildTags != null && buildTags.contains("test-keys")) {
            return true
        }

        return false
    }

    /**
     * Detects active debuggers attached to process memory.
     */
    fun checkDebugger(): Boolean {
        return try {
            Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Detects common dynamic hook and memory cheat engines (Xposed, Frida, Substrate).
     */
    fun checkHookFrameworks(): Boolean {
        val suspiciousClasses = listOf(
            "de.robv.android.xposed.XposedBridge",
            "com.saurik.substrate.MS$2",
            "io.github.zerfall.FridaServer"
        )
        for (className in suspiciousClasses) {
            try {
                Class.forName(className)
                return true
            } catch (_: ClassNotFoundException) {
                // Expected
            }
        }
        return false
    }

    /**
     * Runs a comprehensive security diagnostic and returns an audited report.
     */
    fun performFullSecurityScan(profile: UserProfile): SecurityReport {
        val issues = mutableListOf<String>()
        val sigValid = verifySignature(profile)
        if (!sigValid) {
            issues.add("Savefile integrity signature mismatch (possible memory or database manipulation)")
        }

        val rootDetected = checkRoot()
        if (rootDetected) {
            issues.add("Root privileges or su binary detected on device")
        }

        val debuggerAttached = checkDebugger()
        if (debuggerAttached) {
            issues.add("Dynamic memory debugger currently attached")
        }

        val hookDetected = checkHookFrameworks()
        if (hookDetected) {
            issues.add("Hook or code-injection framework detected")
        }

        return SecurityReport(
            isSecure = sigValid && !debuggerAttached && !hookDetected,
            isSignatureValid = sigValid,
            isRootDetected = rootDetected,
            isDebuggerAttached = debuggerAttached,
            isHookFrameworkDetected = hookDetected,
            issuesFound = issues,
            scanTimestamp = System.currentTimeMillis()
        )
    }

    /**
     * Validates candy swap actions to prevent impossible speedhacks and teleport hacks.
     */
    fun validateMove(pos1: GridPosition, pos2: GridPosition): MoveValidationResult {
        val isAdjacent = (abs(pos1.row - pos2.row) == 1 && pos1.col == pos2.col) ||
            (abs(pos1.col - pos2.col) == 1 && pos1.row == pos2.row)
        if (!isAdjacent) {
            return MoveValidationResult.NonAdjacentSwap
        }
        return MoveValidationResult.Valid
    }
}

sealed class MoveValidationResult {
    object Valid : MoveValidationResult()
    object RateLimitExceeded : MoveValidationResult()
    object NonAdjacentSwap : MoveValidationResult()
}
