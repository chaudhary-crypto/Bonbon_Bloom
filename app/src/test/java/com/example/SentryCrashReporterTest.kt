package com.example

import com.example.monitoring.SentryCrashReporter
import io.sentry.SentryEvent
import io.sentry.protocol.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM unit tests verifying Sentry crash monitoring configuration, DSN validation,
 * PII/secret scrubbing in `beforeSend`, and safe standby mode when `SENTRY_DSN` is unset.
 */
class SentryCrashReporterTest {

    @Test
    fun dsnValidation_acceptsRealSentryIngestUrlsAndRejectsPlaceholdersOrMalformedValues() {
        assertTrue(SentryCrashReporter.isValidDsn("https://a1b2c3d4e5f60718293a4b5c6d7e8f90@o123456.ingest.us.sentry.io/450987654321"))
        assertTrue(SentryCrashReporter.isValidDsn("https://publicKey123@sentry.example.com/42"))
        assertTrue(SentryCrashReporter.isValidDsn("https://pubKey:secKey@o99.ingest.de.sentry.io:443/1001"))

        assertFalse(SentryCrashReporter.isValidDsn(null))
        assertFalse(SentryCrashReporter.isValidDsn(""))
        assertFalse(SentryCrashReporter.isValidDsn("   "))
        assertFalse(SentryCrashReporter.isValidDsn("SENTRY_DSN_PLACEHOLDER"))
        assertFalse(SentryCrashReporter.isValidDsn("https://YOUR_SENTRY_KEY@o123.ingest.sentry.io/456"))
        assertFalse(SentryCrashReporter.isValidDsn("https://sentry.io/not-a-dsn"))
        assertFalse(SentryCrashReporter.isValidDsn("not_a_url"))
    }

    @Test
    fun scrubSensitiveEvent_stripsEmailIpUsernameAndSecretTokensWhileKeepingDiagnostics() {
        val event = SentryEvent().apply {
            user = User().apply {
                id = "uid_123456789012"
                email = "player@example.com"
                ipAddress = "192.168.1.42"
                username = "SecretName"
            }
            setExtra("purchaseToken", "gp-live-token-xyz")
            setExtra("auth_header", "Bearer abc123")
            setExtra("level_id", "42")
            setTag("api_key", "super-secret")
            setTag("subsystem", "game_engine_swap")
        }

        val scrubbed = SentryCrashReporter.scrubSensitiveEvent(event)

        assertEquals("uid_123456789012", scrubbed.user?.id)
        assertNull("Email must be scrubbed from Sentry events", scrubbed.user?.email)
        assertNull("IP address must be scrubbed from Sentry events", scrubbed.user?.ipAddress)
        assertNull("Username must be scrubbed from Sentry events", scrubbed.user?.username)
        assertEquals("[REDACTED]", scrubbed.getExtra("purchaseToken"))
        assertEquals("[REDACTED]", scrubbed.getExtra("auth_header"))
        assertEquals("42", scrubbed.getExtra("level_id"))
        assertEquals("[REDACTED]", scrubbed.getTag("api_key"))
        assertEquals("game_engine_swap", scrubbed.getTag("subsystem"))
    }

    @Test
    fun standbyMode_safeNoOpWhenUninitializedAndRejectsUnauthorizedTestCalls() {
        SentryCrashReporter.resetForTesting()
        assertFalse(SentryCrashReporter.isActive.value)

        // Should never throw when called before initialization or without a DSN
        SentryCrashReporter.addBreadcrumb("gameplay", "Started Level 1")
        SentryCrashReporter.setUserContext("uid_abc", isLoggedIn = true, highestUnlockedLevel = 10)
        SentryCrashReporter.setGameplayContext(10, "BALANCED")
        SentryCrashReporter.captureException(IllegalStateException("Non-fatal test"), subsystem = "test")

        // Regular non-owner email in release check (or standby message in debug) must stay safe
        val msg = SentryCrashReporter.sendTestError("bhatiaomtesh02@gmail.com")
        assertTrue(msg.contains("standby", ignoreCase = true) || msg.contains("SENTRY_DSN", ignoreCase = true))
    }
}
