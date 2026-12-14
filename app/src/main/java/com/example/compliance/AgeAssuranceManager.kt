package com.example.compliance

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.google.android.play.agesignals.AgeSignalsAccessRequest
import com.google.android.play.agesignals.AgeSignalsAccessResult
import com.google.android.play.agesignals.AgeSignalsException
import com.google.android.play.agesignals.AgeSignalsManager
import com.google.android.play.agesignals.AgeSignalsManagerFactory
import com.google.android.play.agesignals.AgeSignalsRequest
import com.google.android.play.agesignals.AgeSignalsResult
import com.google.android.play.agesignals.model.AgeRangeSource
import com.google.android.play.agesignals.model.AgeSignalsErrorCode
import com.google.android.play.agesignals.model.AgeSignalsStatus
import com.google.android.play.agesignals.model.SignificantChangeStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Date

enum class AgeAccessStatus {
    UNKNOWN,
    SHARED,
    NOT_SHARED,
    VERIFICATION_REQUIRED,
    UNAVAILABLE
}

data class AgeAssuranceState(
    val hasChecked: Boolean = false,
    val accessStatus: AgeAccessStatus = AgeAccessStatus.UNKNOWN,
    val ageLower: Int? = null,
    val ageUpper: Int? = null,
    val ageRangeSourceCode: Int? = null,
    val ageRangeSourceLabel: String = "Unverified / Standard",
    val significantChangeStatusCode: Int? = null,
    val significantChangeStatusLabel: String = "None",
    val significantChangeApprovalDate: Date? = null,
    val isSafeMinorMode: Boolean = false,
    val requiresPlayStoreVerification: Boolean = false,
    val hasPendingParentalApproval: Boolean = false,
    val statusHeadline: String = "Standard Mode",
    val statusDetail: String = "No regional age restrictions reported by Google Play.",
    val lastErrorCode: Int? = null
) {
    /** Real-money Google Play Billing checkout & VIP subscriptions disabled in Safe Minor Mode. */
    val blockRealMoneyPurchases: Boolean
        get() = isSafeMinorMode

    /** Randomized spin wheel replaced with deterministic daily coin bonus (Brazil Digital ECA & minor safety). */
    val disableRandomizedWheel: Boolean
        get() = isSafeMinorMode

    /** Public global leaderboard profile publishing disabled in Safe Minor Mode. */
    val restrictPublicSocial: Boolean
        get() = isSafeMinorMode
}

/**
 * Integrates Google Play Age Signals API (`com.google.android.play:age-signals:0.0.4`)
 * using the official two-step architecture:
 *   1. `requestAgeSignalsAccess(AgeSignalsAccessRequest)` -> `SHARED` | `NOT_SHARED` | `VERIFICATION_REQUIRED`
 *   2. `checkAgeSignals(AgeSignalsRequest)` when `SHARED` -> evaluates `ageLower`, `ageUpper`,
 *      `ageRangeSource` (TIER_A..TIER_D), and `significantChangeStatus` (APPROVED/PENDING/DECLINED).
 *
 * Regional Compliance Coverage:
 * - U.S. state age-assurance laws (Texas SB 2420, Utah, Louisiana, etc.)
 * - Brazil Digital ECA (including disabling randomized reward wheels / loot-box style mechanics for minors)
 *
 * STRICT PRIVACY FIREWALL:
 * Data obtained from Play Age Signals API MUST NEVER be sent to Firebase Analytics, AdMob targeting,
 * marketing, profiling, or third-party SDKs. It is kept strictly in memory to configure Safe Minor Mode.
 */
object AgeAssuranceManager {
    private const val TAG = "AgeAssuranceManager"

    private val _state = MutableStateFlow(AgeAssuranceState())
    val state: StateFlow<AgeAssuranceState> = _state.asStateFlow()

    @Volatile
    private var launchCheckTriggered = false

    fun checkOnLaunch(activity: Activity) {
        if (launchCheckTriggered) return
        launchCheckTriggered = true
        checkAgeAssurance(activity)
    }

    fun refresh(activity: Activity) {
        checkAgeAssurance(activity)
    }

    /**
     * Runs the two-step Play Age Signals flow. Accepts an optional [manager] so unit tests can
     * inject Google's official `FakeAgeSignalsManager`.
     */
    fun checkAgeAssurance(
        activity: Activity,
        manager: AgeSignalsManager? = null,
        onComplete: ((AgeAssuranceState) -> Unit)? = null
    ) {
        try {
            val resolvedManager = manager ?: AgeSignalsManagerFactory.create(activity.applicationContext)
            val accessRequest = AgeSignalsAccessRequest.builder()
                .setActivity(activity)
                .build()

            resolvedManager.requestAgeSignalsAccess(accessRequest)
                .addOnSuccessListener { accessResult: AgeSignalsAccessResult ->
                    when (accessResult.ageSignalsStatus()) {
                        AgeSignalsStatus.SHARED -> {
                            retrieveAgeSignals(resolvedManager, onComplete)
                        }
                        AgeSignalsStatus.VERIFICATION_REQUIRED -> {
                            val updated = AgeAssuranceState(
                                hasChecked = true,
                                accessStatus = AgeAccessStatus.VERIFICATION_REQUIRED,
                                isSafeMinorMode = true,
                                requiresPlayStoreVerification = true,
                                statusHeadline = "Google Play Verification Needed",
                                statusDetail = "Your region requires age verification in Google Play Store. Safe Minor Mode is active until verified."
                            )
                            _state.value = updated
                            onComplete?.invoke(updated)
                        }
                        AgeSignalsStatus.NOT_SHARED -> {
                            val updated = AgeAssuranceState(
                                hasChecked = true,
                                accessStatus = AgeAccessStatus.NOT_SHARED,
                                isSafeMinorMode = false,
                                requiresPlayStoreVerification = false,
                                statusHeadline = "Standard Mode (Age Not Shared)",
                                statusDetail = "Google Play age range sharing is off or not required in your region."
                            )
                            _state.value = updated
                            onComplete?.invoke(updated)
                        }
                        else -> {
                            val updated = AgeAssuranceState(
                                hasChecked = true,
                                accessStatus = AgeAccessStatus.UNKNOWN,
                                isSafeMinorMode = false,
                                statusHeadline = "Standard Mode",
                                statusDetail = "Age signal status not reported by Google Play."
                            )
                            _state.value = updated
                            onComplete?.invoke(updated)
                        }
                    }
                }
                .addOnFailureListener { exception ->
                    handleException(exception, onComplete)
                }
        } catch (t: Throwable) {
            handleException(t, onComplete)
        }
    }

    private fun retrieveAgeSignals(
        manager: AgeSignalsManager,
        onComplete: ((AgeAssuranceState) -> Unit)?
    ) {
        try {
            val request = AgeSignalsRequest.builder().build()
            manager.checkAgeSignals(request)
                .addOnSuccessListener { result: AgeSignalsResult ->
                    val updated = evaluateSignalsResult(result)
                    _state.value = updated
                    onComplete?.invoke(updated)
                }
                .addOnFailureListener { exception ->
                    handleException(exception, onComplete)
                }
        } catch (t: Throwable) {
            handleException(t, onComplete)
        }
    }

    internal fun evaluateSignalsResult(result: AgeSignalsResult): AgeAssuranceState {
        val ageLower = result.ageLower()
        val ageUpper = result.ageUpper()
        val sourceCode = result.ageRangeSource()
        val sigChangeCode = result.significantChangeStatus()
        val sigApprovalDate = result.significantChangeApprovalDate()

        val isSupervisedTier = sourceCode == AgeRangeSource.TIER_B
        val isUnder18Band = (ageUpper != null && ageUpper < 18) ||
            (ageLower != null && ageLower < 18)
        val hasPendingOrDeclinedApproval = sigChangeCode == SignificantChangeStatus.PENDING ||
            sigChangeCode == SignificantChangeStatus.DECLINED

        val safeMinorMode = isUnder18Band || isSupervisedTier || hasPendingOrDeclinedApproval

        val sourceLabel = when (sourceCode) {
            AgeRangeSource.TIER_A -> "Self-Declared (Tier A)"
            AgeRangeSource.TIER_B -> "Parent / Guardian Supervised (Tier B)"
            AgeRangeSource.TIER_C -> "Assessed (Tier C)"
            AgeRangeSource.TIER_D -> "ID Verified (Tier D)"
            else -> "Play Store Standard"
        }

        val sigLabel = when (sigChangeCode) {
            SignificantChangeStatus.APPROVED -> "Approved"
            SignificantChangeStatus.PENDING -> "Pending Parental Approval"
            SignificantChangeStatus.DECLINED -> "Declined by Parent"
            else -> "None"
        }

        val bandText = when {
            ageLower != null && ageUpper != null -> "Ages $ageLower–$ageUpper"
            ageLower != null -> "Ages $ageLower+"
            else -> "Age range not shared"
        }

        val headline = when {
            hasPendingOrDeclinedApproval -> "Safe Minor Mode (Parental Approval)"
            safeMinorMode -> "Safe Minor Mode Active"
            else -> "Standard Adult Mode ($bandText)"
        }

        val detail = when {
            hasPendingOrDeclinedApproval ->
                "Waiting for parent/guardian approval in Family Link ($bandText). Real-money purchases, randomized wheel, and public leaderboards are safely paused."
            safeMinorMode ->
                "Active for $bandText ($sourceLabel) in compliance with U.S. & Brazil age assurance laws. Real-money purchases, randomized wheel, and public leaderboards are protected."
            else ->
                "Verified via Google Play ($bandText • $sourceLabel). All standard gameplay features enabled."
        }

        return AgeAssuranceState(
            hasChecked = true,
            accessStatus = AgeAccessStatus.SHARED,
            ageLower = ageLower,
            ageUpper = ageUpper,
            ageRangeSourceCode = sourceCode,
            ageRangeSourceLabel = sourceLabel,
            significantChangeStatusCode = sigChangeCode,
            significantChangeStatusLabel = sigLabel,
            significantChangeApprovalDate = sigApprovalDate,
            isSafeMinorMode = safeMinorMode,
            requiresPlayStoreVerification = false,
            hasPendingParentalApproval = hasPendingOrDeclinedApproval,
            statusHeadline = headline,
            statusDetail = detail
        )
    }

    private fun handleException(
        throwable: Throwable,
        onComplete: ((AgeAssuranceState) -> Unit)?
    ) {
        val errorCode = (throwable as? AgeSignalsException)?.errorCode
        val detail = when (errorCode) {
            AgeSignalsErrorCode.APP_NOT_OWNED ->
                "Play Age Signals requires installation via Google Play (or a Play Console license tester account)."
            AgeSignalsErrorCode.NETWORK_ERROR ->
                "Could not reach Google Play right now. Standard offline gameplay continues safely."
            AgeSignalsErrorCode.PLAY_STORE_NOT_FOUND,
            AgeSignalsErrorCode.PLAY_SERVICES_NOT_FOUND ->
                "Google Play Store service unavailable on this device."
            else ->
                "Google Play Age Signals unavailable right now; gameplay continues normally."
        }
        Log.d(TAG, "Play Age Signals fallback (code=$errorCode): ${throwable.message}")
        val fallback = _state.value.copy(
            hasChecked = true,
            accessStatus = AgeAccessStatus.UNAVAILABLE,
            statusHeadline = "Standard Mode (Play Signals Unavailable)",
            statusDetail = detail,
            lastErrorCode = errorCode
        )
        _state.value = fallback
        onComplete?.invoke(fallback)
    }

    /** Opens Google Play Store so users in mandatory-verification regions can verify their age. */
    fun openPlayStoreForVerification(context: Context) {
        try {
            val playIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(playIntent)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to open Google Play Store", t)
        }
    }

    /** Unit-test helper to reset state cleanly between tests. */
    internal fun resetForTesting(state: AgeAssuranceState = AgeAssuranceState()) {
        launchCheckTriggered = false
        _state.value = state
    }
}
