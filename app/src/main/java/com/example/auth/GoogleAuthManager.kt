package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.MainActivity
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest

data class AuthErrorInfo(
    val userMessage: String,
    val technicalCode: String,
    val technicalDetail: String,
    val isUserCancellation: Boolean,
    val suggestBrowserFallback: Boolean,
    val likelySha1Mismatch: Boolean
)

object GoogleAuthManager {
    private const val TAG = "GoogleAuthManager"
    private const val AUTH_LOG_TAG = "Auth"

    private val _authResumeSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val authResumeSignal: SharedFlow<Unit> = _authResumeSignal.asSharedFlow()

    @Volatile
    var isBrowserAuthPending: Boolean = false
        private set

    fun notifyActivityResumed() {
        if (isBrowserAuthPending) {
            isBrowserAuthPending = false
            _authResumeSignal.tryEmit(Unit)
        }
    }

    fun findActivity(context: Context): Activity? {
        if (context is Activity) return context
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return MainActivity.currentActivity
    }

    /**
     * Reads the live SHA-1 fingerprint of the currently installed APK/AAB signing certificate
     * directly from Android's PackageManager so testers and Play Store builds can verify
     * their active certificate (Upload Key vs Google Play App Signing Key) without guesswork.
     */
    @Suppress("DEPRECATION")
    fun getAppSigningSha1(context: Context): String? {
        return try {
            val pm = context.packageManager
            val pkg = context.packageName
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo
                if (signingInfo == null) {
                    null
                } else if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
            } else {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
                info.signatures
            }
            val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return null
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { byte -> "%02X".format(byte) }
        } catch (e: Throwable) {
            Log.w(TAG, "Could not inspect signing SHA-1: ${e.message}")
            null
        }
    }

    /**
     * Multi-tier Google Sign-In flow built for maximum device, Play Store & emulator compatibility:
     * Tier 1: Official Jetpack Credential Manager GetSignInWithGoogleOption (single option per request
     *         for Android API 36 bottom-sheet responsiveness).
     * Tier 2: GetGoogleIdOption (broad account discovery) if Tier 1 encounters non-cancellation issues.
     * Tier 3: Firebase OAuthProvider Chrome Custom Tab fallback when Play Services One-Tap is unavailable
     *         or misconfigured on the device.
     */
    suspend fun signInWithGoogle(context: Context): Result<FirebaseUser> {
        val activity = findActivity(context) ?: MainActivity.currentActivity
        if (activity == null) {
            Log.e(TAG, "No valid Activity found for Google Sign-In")
            return Result.failure(IllegalStateException("No Activity available for Google Sign-In."))
        }

        val webClientId = activity.getString(R.string.default_web_client_id).trim()
        if (webClientId.isEmpty()) {
            return Result.failure(IllegalStateException("Google Sign-In Web Client ID is not configured."))
        }

        val credentialManager = CredentialManager.create(activity)

        // Tier 1: Official GetSignInWithGoogleOption (strictly ONE option per GetCredentialRequest)
        val tier1Option = GetSignInWithGoogleOption.Builder(webClientId).build()
        val tier1Request = GetCredentialRequest.Builder()
            .addCredentialOption(tier1Option)
            .build()

        val tier1Result = executeCredentialRequest(activity, credentialManager, tier1Request)
        if (tier1Result.isSuccess) return tier1Result

        val tier1Error = tier1Result.exceptionOrNull()
        if (tier1Error is GetCredentialCancellationException) {
            // Preserve cancellation semantics per Credential Manager contract (never silently loop)
            return tier1Result
        }

        // Tier 2: Separate single-option GetGoogleIdOption request for broader Play Services discovery
        Log.w(TAG, "Tier 1 CredentialManager failed (${tier1Error?.javaClass?.simpleName}); trying GetGoogleIdOption")
        val tier2Option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .build()
        val tier2Request = GetCredentialRequest.Builder()
            .addCredentialOption(tier2Option)
            .build()

        val tier2Result = executeCredentialRequest(activity, credentialManager, tier2Request)
        if (tier2Result.isSuccess) return tier2Result

        val tier2Error = tier2Result.exceptionOrNull()
        if (tier2Error is GetCredentialCancellationException) {
            return tier2Result
        }

        // Tier 3: Fall back to Firebase Web OAuth via Chrome Custom Tab when Play Services CredentialManager fails
        if (shouldTriggerOAuthFallback(tier2Error) || shouldTriggerOAuthFallback(tier1Error)) {
            Log.w(TAG, "Tier 2 CredentialManager failed (${tier2Error?.javaClass?.simpleName}); launching Google Web OAuth fallback")
            return signInWithGoogleWebFallback(activity)
        }

        return signInWithGoogleWebFallback(activity)
    }

    /**
     * Recovers a pending Chrome Custom Tab Google OAuth sign-in if Android paused or recreated the Activity
     * while the browser flow was in progress.
     */
    suspend fun recoverPendingWebAuth(): FirebaseUser? {
        return try {
            val auth = FirebaseAuth.getInstance()
            val pending = auth.pendingAuthResult?.await()
            pending?.user ?: auth.currentUser
        } catch (e: Throwable) {
            Log.w(TAG, "Pending Web OAuth recovery check failed: ${e.message}")
            runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
        }
    }

    /**
     * Browser-based Google OAuth flow via Firebase Auth `startActivityForSignInWithProvider`.
     * Works across emulators, OEM ROMs, Chromebooks, and devices where Play Services One-Tap is unavailable.
     */
    suspend fun signInWithGoogleWebFallback(context: Context): Result<FirebaseUser> {
        val activity = findActivity(context) ?: MainActivity.currentActivity
            ?: return Result.failure(IllegalStateException("No active window available for Google browser login."))

        return try {
            val auth = FirebaseAuth.getInstance()
            val pending = runCatching { auth.pendingAuthResult?.await() }.getOrNull()
            if (pending?.user != null) {
                isBrowserAuthPending = false
                Log.i(TAG, "Recovered pending Google Web OAuth user: uid=${pending.user?.uid}")
                return Result.success(pending.user!!)
            }

            val provider = OAuthProvider.newBuilder("google.com")
                .addCustomParameter("prompt", "select_account")
                .setScopes(listOf("email", "profile"))
                .build()

            isBrowserAuthPending = true
            val authResult = auth.startActivityForSignInWithProvider(activity, provider).await()
            isBrowserAuthPending = false
            val user = authResult.user
                ?: return Result.failure(IllegalStateException("Google browser sign-in completed without a user profile."))
            Log.i(TAG, "Google Web OAuth Sign-In successful: uid=${user.uid}")
            Result.success(user)
        } catch (e: Throwable) {
            isBrowserAuthPending = false
            Log.e(TAG, "Google Web OAuth fallback failed (${e.javaClass.simpleName}): ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Silent returning-user sign-in attempt using GetGoogleIdOption with authorized accounts filter.
     * Never throws; returns Result.failure quietly when no previously authorized session exists.
     */
    suspend fun attemptAutoSignIn(context: Context): Result<FirebaseUser> {
        val activity = findActivity(context) ?: return Result.failure(IllegalStateException("No active window"))
        val webClientId = activity.getString(R.string.default_web_client_id).trim()
        if (webClientId.isEmpty()) {
            return Result.failure(IllegalStateException("Missing Web Client ID"))
        }

        val credentialManager = CredentialManager.create(activity)
        val autoSelectOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(autoSelectOption)
            .build()

        return executeCredentialRequest(activity, credentialManager, request)
    }

    internal fun shouldTriggerOAuthFallback(error: Throwable?): Boolean {
        if (error == null) return false
        if (error is GetCredentialCancellationException) return false
        if (error is NoCredentialException ||
            error is GetCredentialProviderConfigurationException ||
            error is GetCredentialUnsupportedException ||
            error is GetCredentialUnknownException ||
            error is GetCredentialException
        ) {
            return true
        }
        val raw = error.message.orEmpty()
        return raw.contains("10:") ||
            raw.contains("16:") ||
            raw.contains("28444") ||
            raw.contains("12500") ||
            raw.contains("12501") ||
            raw.contains("DEVELOPER_ERROR", ignoreCase = true) ||
            raw.contains("developer console", ignoreCase = true) ||
            raw.contains("whitelisted", ignoreCase = true) ||
            raw.contains("no credentials available", ignoreCase = true) ||
            raw.contains("provider configuration", ignoreCase = true) ||
            raw.contains("unsupported", ignoreCase = true) ||
            raw.contains("failed to connect", ignoreCase = true) ||
            raw.contains("Cannot find a matching credential", ignoreCase = true)
    }

    private suspend fun executeCredentialRequest(
        activity: Activity,
        credentialManager: CredentialManager,
        request: GetCredentialRequest
    ): Result<FirebaseUser> {
        return try {
            val auth = FirebaseAuth.getInstance()
            val result = credentialManager.getCredential(
                request = request,
                context = activity
            )

            val credential = result.credential
            val idToken: String? = when {
                credential is GoogleIdTokenCredential -> credential.idToken
                credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL -> {
                    GoogleIdTokenCredential.createFrom(credential.data).idToken
                }
                else -> {
                    Log.w(TAG, "Unexpected credential type: ${credential.type}")
                    null
                }
            }

            if (idToken.isNullOrEmpty()) {
                return Result.failure(IllegalArgumentException("Unable to extract Google ID token."))
            }

            val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
            val authResult = auth.signInWithCredential(firebaseCredential).await()
            val user = authResult.user
                ?: return Result.failure(IllegalStateException("Firebase user was null after Google authentication."))

            Log.i(TAG, "Google Sign-In successful: uid=${user.uid}")
            Result.success(user)
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_LOG_TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            Result.failure(e)
        } catch (e: NoCredentialException) {
            Log.w(AUTH_LOG_TAG, "No Google accounts available on device: ${e.message}")
            Result.failure(e)
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.e(AUTH_LOG_TAG, "Credential provider configuration mismatch (Play Services / SHA-1): ${e.message}", e)
            Result.failure(e)
        } catch (e: GetCredentialUnsupportedException) {
            Log.w(AUTH_LOG_TAG, "CredentialManager unsupported on this device: ${e.message}")
            Result.failure(e)
        } catch (e: GetCredentialException) {
            Log.e(AUTH_LOG_TAG, "CredentialManager error (${e.type}): ${e.message}", e)
            Result.failure(e)
        } catch (e: Throwable) {
            Log.e(AUTH_LOG_TAG, "Google Sign-In error (${e.javaClass.simpleName}): ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun signOut(context: Context? = null) {
        withContext(NonCancellable) {
            isBrowserAuthPending = false
            if (context != null) {
                try {
                    CredentialManager.create(context.applicationContext)
                        .clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Throwable) {
                    Log.w(TAG, "CredentialManager clearCredentialState skipped: ${e.message}")
                }
            }
            try {
                FirebaseAuth.getInstance().signOut()
            } catch (e: Throwable) {
                Log.w(TAG, "Firebase sign-out error: ${e.message}")
            }
        }
    }

    /**
     * Context-aware diagnostic formatter so the UI never shows misleading circular prompts
     * (such as telling the user to "try Google Browser" when the browser flow itself failed),
     * and clearly surfaces SHA-1 / Play App Signing mismatches with actionable error codes.
     */
    fun formatAuthErrorInfo(
        error: Throwable?,
        fromBrowserFlow: Boolean = false,
        elapsedMs: Long = 1000L
    ): AuthErrorInfo {
        val raw = error?.message.orEmpty()
        val firebaseCode = (error as? FirebaseAuthException)?.errorCode.orEmpty()
        val rawUpper = "$firebaseCode $raw".uppercase()

        val isShaOrAppAuthMismatch =
            firebaseCode.equals("ERROR_APP_NOT_AUTHORIZED", ignoreCase = true) ||
                firebaseCode.equals("ERROR_INVALID_APP_CREDENTIAL", ignoreCase = true) ||
                firebaseCode.equals("ERROR_INVALID_CERT_HASH", ignoreCase = true) ||
                rawUpper.contains("INVALID_CERT_HASH") ||
                rawUpper.contains("PACKAGE CERTIFICATE HASH") ||
                rawUpper.contains("NOT AUTHORIZED TO USE FIREBASE") ||
                rawUpper.contains("INVALID_APP_ID") ||
                rawUpper.contains("DEVELOPER_ERROR") ||
                rawUpper.contains("SHA-1") ||
                rawUpper.contains("28444") ||
                rawUpper.contains("[16]") ||
                rawUpper.contains("10:") ||
                rawUpper.contains("16:")

        val isNetworkError =
            error is FirebaseNetworkException ||
                rawUpper.contains("NETWORK") ||
                rawUpper.contains("TIMEOUT") ||
                rawUpper.contains("UNABLE TO RESOLVE HOST")

        val isBrowserUnavailable =
            rawUpper.contains("NO BROWSER") ||
                rawUpper.contains("CUSTOM TABS") ||
                rawUpper.contains("ACTIVITYNOTFOUND") ||
                rawUpper.contains("MISSING_ACTIVITY")

        val isWebCancelled =
            firebaseCode.equals("ERROR_WEB_CONTEXT_CANCELED", ignoreCase = true) ||
                rawUpper.contains("WEB_CONTEXT_CANCELED") ||
                (fromBrowserFlow && (rawUpper.contains("CANCELED") || rawUpper.contains("CANCELLED")))

        return when {
            isShaOrAppAuthMismatch -> AuthErrorInfo(
                userMessage = if (fromBrowserFlow) {
                    "This build's signing key is not registered in Firebase yet (common on Google Play App Signing builds). Tap Technical Details below to copy this app's SHA-1 and add it in Firebase Console."
                } else {
                    "Google Play Services rejected this build's signing key. Try 'Sign in via Google Browser', or tap Technical Details below to verify this app's SHA-1 in Firebase Console."
                },
                technicalCode = firebaseCode.ifBlank { "SIGNING_SHA1_MISMATCH" },
                technicalDetail = raw.ifBlank { "Package signing certificate does not match Firebase OAuth client." },
                isUserCancellation = false,
                suggestBrowserFallback = !fromBrowserFlow,
                likelySha1Mismatch = true
            )

            error is GetCredentialCancellationException -> {
                val instantRejection = elapsedMs in 0..650L
                AuthErrorInfo(
                    userMessage = if (instantRejection) {
                        "Google Sign-In closed immediately — this usually means the Play App Signing SHA-1 is missing from Firebase Console or Play Services needs an update. Try 'Sign in via Google Browser' or check Technical Details below."
                    } else {
                        "Sign-in cancelled. Tap Continue with Google whenever you're ready, or use 'Sign in via Google Browser'."
                    },
                    technicalCode = if (instantRejection) "CREDENTIAL_SHEET_REJECTED" else "CREDENTIAL_CANCELLED",
                    technicalDetail = raw.ifBlank { "CredentialManager returned GetCredentialCancellationException (${elapsedMs}ms)." },
                    isUserCancellation = !instantRejection,
                    suggestBrowserFallback = true,
                    likelySha1Mismatch = instantRejection
                )
            }

            isWebCancelled -> AuthErrorInfo(
                userMessage = "Browser sign-in was closed before finishing. Tap 'Sign in via Google Browser' to try again, or continue as Guest.",
                technicalCode = firebaseCode.ifBlank { "WEB_AUTH_CANCELLED" },
                technicalDetail = raw.ifBlank { "Browser OAuth flow cancelled by user or interrupted." },
                isUserCancellation = true,
                suggestBrowserFallback = false,
                likelySha1Mismatch = false
            )

            isBrowserUnavailable -> AuthErrorInfo(
                userMessage = "No compatible browser (such as Chrome) was found to open Google Sign-In. Enable Chrome and try again.",
                technicalCode = "NO_BROWSER_AVAILABLE",
                technicalDetail = raw.ifBlank { "No Custom Tabs / HTTPS browser activity available." },
                isUserCancellation = false,
                suggestBrowserFallback = false,
                likelySha1Mismatch = false
            )

            isNetworkError -> AuthErrorInfo(
                userMessage = "Network error during Google Sign-In. Please check your internet connection and tap Retry.",
                technicalCode = firebaseCode.ifBlank { "NETWORK_ERROR" },
                technicalDetail = raw.ifBlank { "Network unreachable during Firebase Auth." },
                isUserCancellation = false,
                suggestBrowserFallback = false,
                likelySha1Mismatch = false
            )

            error is NoCredentialException -> AuthErrorInfo(
                userMessage = "No Google account was found in One-Tap. Use 'Sign in via Google Browser' below to sign in with any Google account.",
                technicalCode = "NO_CREDENTIAL",
                technicalDetail = raw.ifBlank { "NoCredentialException" },
                isUserCancellation = false,
                suggestBrowserFallback = true,
                likelySha1Mismatch = false
            )

            error is GetCredentialUnsupportedException -> AuthErrorInfo(
                userMessage = "One-Tap sign-in isn't supported on this device. Please use 'Sign in via Google Browser' below.",
                technicalCode = "CREDENTIAL_UNSUPPORTED",
                technicalDetail = raw.ifBlank { "GetCredentialUnsupportedException" },
                isUserCancellation = false,
                suggestBrowserFallback = true,
                likelySha1Mismatch = false
            )

            error is GetCredentialProviderConfigurationException -> AuthErrorInfo(
                userMessage = "Google Play Services One-Tap is unavailable on this build. Use 'Sign in via Google Browser' below or check Technical Details.",
                technicalCode = "PROVIDER_CONFIG_ERROR",
                technicalDetail = raw.ifBlank { "GetCredentialProviderConfigurationException" },
                isUserCancellation = false,
                suggestBrowserFallback = true,
                likelySha1Mismatch = true
            )

            fromBrowserFlow -> AuthErrorInfo(
                userMessage = "Google Browser Sign-In could not finish (${firebaseCode.ifBlank { "AUTH_ERROR" }}). Check your connection, ensure Chrome is enabled, or open Technical Details to verify this build's SHA-1.",
                technicalCode = firebaseCode.ifBlank { error?.javaClass?.simpleName ?: "BROWSER_AUTH_ERROR" },
                technicalDetail = raw.ifBlank { "Unknown browser OAuth failure." },
                isUserCancellation = false,
                suggestBrowserFallback = false,
                likelySha1Mismatch = true
            )

            else -> AuthErrorInfo(
                userMessage = "Could not complete Google Sign-In. Tap Retry or use 'Sign in via Google Browser' below.",
                technicalCode = firebaseCode.ifBlank { error?.javaClass?.simpleName ?: "AUTH_ERROR" },
                technicalDetail = raw.ifBlank { "Unknown Google Sign-In failure." },
                isUserCancellation = false,
                suggestBrowserFallback = true,
                likelySha1Mismatch = false
            )
        }
    }

    fun formatAuthErrorMessage(error: Throwable?): String {
        return formatAuthErrorInfo(error, fromBrowserFlow = false, elapsedMs = 1000L).userMessage
    }
}
