package com.example.monitoring

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.example.auth.AdminAuthManager
import com.example.util.DeviceCapability
import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryEvent
import io.sentry.SentryLevel
import io.sentry.SentryOptions
import io.sentry.android.core.SentryAndroid
import io.sentry.protocol.User
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Production crash, ANR, NDK, and non-fatal error reporting facade backed by Sentry Android SDK.
 *
 * Design guarantees:
 * - Reads DSN exclusively from `BuildConfig.SENTRY_DSN` (configured via AI Studio Secrets / `.env`).
 * - Never crashes or logs noisy failures when `SENTRY_DSN` is unset or still a placeholder.
 * - Captures uncaught Java/Kotlin exceptions, ANRs (5s UI freezes), NDK native crashes, and
 *   crash-free session health across all Android form factors (phones, tablets, foldables, ChromeOS).
 * - Privacy-first: `isSendDefaultPii = false` and `beforeSend` scrubs emails, auth tokens,
 *   purchase tokens, passwords, and IP addresses before transmission.
 */
object SentryCrashReporter {

    private const val TAG = "SentryCrashReporter"
    private const val PLACEHOLDER_TOKEN = "SENTRY_DSN_PLACEHOLDER"

    // Matches standard Sentry ingest DSNs: https://<key>@<host>/<numeric-project-id>
    private val SENTRY_DSN_REGEX = Regex(
        pattern = "^https?://[A-Za-z0-9]+(?::[A-Za-z0-9]+)?@[A-Za-z0-9.-]+(?::\\d+)?/(?:.+/)?\\d+/?$"
    )

    private val SENSITIVE_KEY_FRAGMENTS = listOf(
        "token",
        "secret",
        "password",
        "passwd",
        "auth",
        "cookie",
        "apikey",
        "api_key",
        "email",
        "phone",
        "credit",
        "card",
        "ssn"
    )

    private val initialized = AtomicBoolean(false)

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _statusSummary = MutableStateFlow("Not initialized")
    val statusSummary: StateFlow<String> = _statusSummary.asStateFlow()

    /**
     * Pure validation helper (JVM-testable) ensuring only a real Sentry ingest DSN enables reporting.
     */
    fun isValidDsn(rawDsn: String?): Boolean {
        val candidate = rawDsn?.trim().orEmpty()
        if (candidate.isEmpty()) return false
        if (candidate.contains(PLACEHOLDER_TOKEN, ignoreCase = true)) return false
        if (candidate.contains("YOUR_SENTRY", ignoreCase = true)) return false
        return SENTRY_DSN_REGEX.matches(candidate)
    }

    /**
     * Initializes Sentry Android SDK cleanly once per process.
     * Returns true if Sentry is active with a valid DSN, false if running in safe no-op mode.
     */
    fun initialize(context: Context, dsnOverride: String? = null): Boolean {
        val rawDsn = (dsnOverride ?: runCatching { BuildConfig.SENTRY_DSN }.getOrDefault("")).trim()
        if (!isValidDsn(rawDsn)) {
            _isActive.value = false
            _statusSummary.value = "Waiting for SENTRY_DSN in AI Studio Secrets"
            Log.i(TAG, "Sentry DSN not configured yet — crash reporting in safe standby mode.")
            return false
        }

        if (!initialized.compareAndSet(false, true)) {
            return _isActive.value
        }

        return try {
            val appContext = context.applicationContext
            val environmentName = if (BuildConfig.DEBUG) "debug" else "production"
            val releaseName = "${BuildConfig.APPLICATION_ID}@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"

            SentryAndroid.init(appContext) { options ->
                options.dsn = rawDsn
                options.release = releaseName
                options.dist = BuildConfig.VERSION_CODE.toString()
                options.environment = environmentName

                // Privacy & compliance
                options.isSendDefaultPii = false

                // Full crash, ANR, and NDK diagnostics across all Android devices
                options.isAttachStacktrace = true
                options.isAttachThreads = true
                options.isAnrEnabled = true
                options.anrTimeoutIntervalMillis = 5_000L
                options.isEnableNdk = true
                options.isEnableScopeSync = true
                options.isEnableAutoSessionTracking = true

                // Rich non-PII lifecycle breadcrumbs leading up to any crash
                options.maxBreadcrumbs = 100
                options.isEnableActivityLifecycleBreadcrumbs = true
                options.isEnableAppLifecycleBreadcrumbs = true
                options.isEnableSystemEventBreadcrumbs = true
                options.isEnableAppComponentBreadcrumbs = true
                options.isEnableUserInteractionBreadcrumbs = true
                options.isEnableNetworkEventBreadcrumbs = true

                // Scrub any sensitive tokens / PII before events leave the device
                options.beforeSend = SentryOptions.BeforeSendCallback { event, _ ->
                    scrubSensitiveEvent(event)
                }
            }

            attachDeviceTags(appContext)
            _isActive.value = true
            _statusSummary.value = "Active ($environmentName • v${BuildConfig.VERSION_NAME})"
            Log.i(TAG, "Sentry initialized successfully: release=$releaseName env=$environmentName")
            true
        } catch (t: Throwable) {
            initialized.set(false)
            _isActive.value = false
            _statusSummary.value = "Init failed: ${t.message ?: t.javaClass.simpleName}"
            Log.e(TAG, "Failed to initialize Sentry: ${t.message}", t)
            false
        }
    }

    private fun attachDeviceTags(context: Context) {
        try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            val totalRamMb = if (am != null) {
                am.getMemoryInfo(memInfo)
                (memInfo.totalMem / (1024L * 1024L)).toInt()
            } else {
                -1
            }
            val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
            val deviceTier = when {
                DeviceCapability.isDesktopEnvironment -> "desktop_chromeos"
                DeviceCapability.isLowRamDevice -> "low_ram"
                totalRamMb >= 6_144 -> "high_ram"
                totalRamMb >= 3_072 -> "mid_ram"
                totalRamMb > 0 -> "entry_ram"
                else -> "standard"
            }

            Sentry.configureScope { scope ->
                scope.setTag("device.manufacturer", Build.MANUFACTURER ?: "unknown")
                scope.setTag("device.model", Build.MODEL ?: "unknown")
                scope.setTag("device.api_level", Build.VERSION.SDK_INT.toString())
                scope.setTag("device.abi", primaryAbi)
                scope.setTag("device.tier", deviceTier)
                scope.setTag("device.low_ram", DeviceCapability.isLowRamDevice.toString())
                scope.setTag("device.desktop_mode", DeviceCapability.isDesktopEnvironment.toString())
                if (totalRamMb > 0) {
                    scope.setExtra("device.total_ram_mb", totalRamMb.toString())
                }
            }
        } catch (_: Throwable) {
            // Never allow telemetry enrichment to interfere with startup
        }
    }

    /**
     * Strips PII and sensitive credentials from outgoing Sentry events before upload.
     */
    fun scrubSensitiveEvent(event: SentryEvent): SentryEvent {
        // Never transmit raw email or IP address
        event.user?.let { user ->
            user.email = null
            user.ipAddress = null
            user.username = null
        }

        val extras = event.extras
        if (extras != null && extras.isNotEmpty()) {
            val keysToRedact = extras.keys.filter { isSensitiveKey(it) }
            keysToRedact.forEach { key ->
                event.setExtra(key, "[REDACTED]")
            }
        }

        val tags = event.tags
        if (tags != null && tags.isNotEmpty()) {
            val sensitiveTags = tags.keys.filter { isSensitiveKey(it) }
            sensitiveTags.forEach { key ->
                event.setTag(key, "[REDACTED]")
            }
        }

        return event
    }

    internal fun isSensitiveKey(key: String): Boolean {
        val lower = key.lowercase()
        return SENSITIVE_KEY_FRAGMENTS.any { fragment -> lower.contains(fragment) }
    }

    /**
     * Records a handled/non-fatal exception with subsystem tag and safe extras.
     */
    fun captureException(
        throwable: Throwable,
        subsystem: String = "app",
        extras: Map<String, Any?> = emptyMap()
    ) {
        if (!_isActive.value) return
        try {
            Sentry.withScope { scope ->
                scope.setTag("subsystem", subsystem)
                extras.forEach { (k, v) ->
                    if (!isSensitiveKey(k) && v != null) {
                        scope.setExtra(k, v.toString())
                    }
                }
                Sentry.captureException(throwable)
            }
        } catch (_: Throwable) {
        }
    }

    /**
     * Captures a fatal uncaught exception from the global crash handler and flushes Sentry's
     * transport queue briefly before delegating to the OS default handler.
     */
    fun captureFatalException(threadName: String, throwable: Throwable) {
        if (!_isActive.value) return
        try {
            Sentry.withScope { scope ->
                scope.level = SentryLevel.FATAL
                scope.setTag("crash.thread", threadName)
                scope.setTag("crash.handler", "global_uncaught")
                Sentry.captureException(throwable)
            }
            Sentry.flush(2_000L)
        } catch (_: Throwable) {
        }
    }

    /**
     * Adds a lightweight navigation, gameplay, or lifecycle breadcrumb so every crash report
     * shows the exact sequence of events leading up to the failure.
     */
    fun addBreadcrumb(
        category: String,
        message: String,
        level: SentryLevel = SentryLevel.INFO,
        data: Map<String, String> = emptyMap()
    ) {
        if (!_isActive.value) return
        try {
            val crumb = Breadcrumb().apply {
                this.category = category
                this.message = message
                this.level = level
                data.forEach { (k, v) ->
                    if (!isSensitiveKey(k)) {
                        setData(k, v)
                    }
                }
            }
            Sentry.addBreadcrumb(crumb)
        } catch (_: Throwable) {
        }
    }

    /**
     * Sets non-PII anonymized player context (opaque ID hash/UID + progression tier, never email).
     */
    fun setUserContext(authUid: String?, isLoggedIn: Boolean, highestUnlockedLevel: Int) {
        if (!_isActive.value) return
        try {
            val safeId = when {
                !authUid.isNullOrBlank() -> "uid_${authUid.take(12)}"
                isLoggedIn -> "signed_in_player"
                else -> "guest_player"
            }
            val sentryUser = User().apply {
                id = safeId
            }
            Sentry.setUser(sentryUser)
            Sentry.configureScope { scope ->
                scope.setTag("player.auth_mode", if (isLoggedIn) "signed_in" else "guest")
                scope.setTag("player.highest_level", highestUnlockedLevel.toString())
            }
        } catch (_: Throwable) {
        }
    }

    fun setGameplayContext(levelId: Int, difficultyMode: String? = null) {
        if (!_isActive.value) return
        try {
            Sentry.configureScope { scope ->
                scope.setTag("game.level_id", levelId.toString())
                if (!difficultyMode.isNullOrBlank()) {
                    scope.setTag("game.difficulty_mode", difficultyMode)
                }
            }
        } catch (_: Throwable) {
        }
    }

    /**
     * Developer/Owner-only diagnostic verification: sends a harmless test error event to Sentry.
     */
    fun sendTestError(userEmail: String? = null): String {
        val authorized = BuildConfig.DEBUG || AdminAuthManager.isOwnerOrAdmin(userEmail)
        if (!authorized) return "Unauthorized"
        if (!_isActive.value) {
            return "Sentry standby: add your SENTRY_DSN in AI Studio Secrets and rebuild."
        }
        return try {
            val eventId = Sentry.captureException(
                IllegalStateException("Bonbon Bloom Sentry Test Event (v${BuildConfig.VERSION_NAME} / ${Build.MODEL})")
            )
            Sentry.flush(2_000L)
            "Sent Sentry test event: $eventId"
        } catch (t: Throwable) {
            "Failed to send test event: ${t.message}"
        }
    }

    /**
     * Developer/Owner-only diagnostic verification: triggers an intentional uncaught crash to
     * confirm end-to-end crash alerting on a physical device.
     */
    fun triggerTestCrash(userEmail: String? = null) {
        val authorized = BuildConfig.DEBUG || AdminAuthManager.isOwnerOrAdmin(userEmail)
        if (!authorized) return
        addBreadcrumb("diagnostics", "Developer triggered intentional Sentry test crash", SentryLevel.WARNING)
        throw RuntimeException("Bonbon Bloom Intentional Sentry Crash Verification (v${BuildConfig.VERSION_NAME})")
    }

    internal fun resetForTesting() {
        initialized.set(false)
        _isActive.value = false
        _statusSummary.value = "Not initialized"
    }
}
