package com.example.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ConsentManager coordinates Google User Messaging Platform (UMP) SDK for EEA, UK,
 * and global privacy compliance:
 * 1. Requests consent information updates.
 * 2. Loads and displays the required consent form if needed.
 * 3. Evaluates ConsentInformation.canRequestAds() for EEA/UK jurisdictions.
 * 4. Initializes MobileAds with proper test device IDs when in test mode, then preloads ads.
 * 5. Exposes isMobileAdsSdkReady so BannerAdView & AdManager never race cold-start initialization.
 * 6. Exposes privacy options form for settings re-consent.
 */
object ConsentManager {
    private const val TAG = "ConsentManager"

    private var consentInformation: ConsentInformation? = null
    private val isMobileAdsInitialized = AtomicBoolean(false)
    private val isConsentGatheringInProgress = AtomicBoolean(false)

    private val _canRequestAdsState = MutableStateFlow(false)
    val canRequestAdsState: StateFlow<Boolean> = _canRequestAdsState.asStateFlow()

    private val _isMobileAdsSdkReady = MutableStateFlow(false)
    val isMobileAdsSdkReady: StateFlow<Boolean> = _isMobileAdsSdkReady.asStateFlow()

    private val _lastConsentStatus = MutableStateFlow("Pending UMP check")
    val lastConsentStatus: StateFlow<String> = _lastConsentStatus.asStateFlow()

    /**
     * Indicates whether ads can be requested based on UMP consent evaluation.
     * Guaranteed to return false before UMP consent has been gathered.
     */
    val canRequestAds: Boolean
        get() {
            val info = consentInformation ?: return false
            if (info.privacyOptionsRequirementStatus == ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED) {
                return info.canRequestAds()
            }
            return info.canRequestAds()
        }

    /**
     * Whether the user must be presented with Privacy Options (e.g. EEA/UK re-consent in Settings).
     */
    val isPrivacyOptionsRequired: Boolean
        get() = consentInformation?.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    /**
     * Requests UMP consent information update and displays form if required.
     * Guaranteed to trigger onConsentCompleted with the boolean indicating whether ads are allowed.
     */
    fun requestConsent(activity: Activity, onConsentCompleted: (canRequest: Boolean) -> Unit = {}) {
        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false) // General audience app (not child-directed)
            .build()

        consentInformation = UserMessagingPlatform.getConsentInformation(activity)

        // Initialize immediately if consent is already valid or not required
        if (canRequestAds) {
            _canRequestAdsState.value = true
            _lastConsentStatus.value = "Consent valid"
            initializeMobileAds(activity)
        }

        if (isConsentGatheringInProgress.compareAndSet(false, true)) {
            consentInformation?.requestConsentInfoUpdate(
                activity,
                params,
                {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                        isConsentGatheringInProgress.set(false)
                        if (formError != null) {
                            Log.w(TAG, "Consent form error [${formError.errorCode}]: ${formError.message}")
                            _lastConsentStatus.value = "UMP form notice (${formError.errorCode})"
                        }

                        val canRequest = canRequestAds
                        _canRequestAdsState.value = canRequest
                        if (canRequest) {
                            _lastConsentStatus.value = "UMP ready (canRequestAds=true)"
                            initializeMobileAds(activity)
                        } else if (formError == null) {
                            _lastConsentStatus.value = "UMP evaluated (canRequestAds=false)"
                        }
                        Log.i(TAG, "UMP consent evaluation complete. canRequestAds=$canRequest")
                        onConsentCompleted(canRequest)
                    }
                },
                { requestConsentError ->
                    isConsentGatheringInProgress.set(false)
                    Log.w(TAG, "Consent update failed [${requestConsentError.errorCode}]: ${requestConsentError.message}")
                    val canRequest = canRequestAds
                    _canRequestAdsState.value = canRequest
                    _lastConsentStatus.value = "UMP error ${requestConsentError.errorCode} (canRequest=$canRequest)"
                    if (canRequest) {
                        initializeMobileAds(activity)
                    }
                    onConsentCompleted(canRequest)
                }
            )
        } else {
            val canRequest = canRequestAds
            _canRequestAdsState.value = canRequest
            onConsentCompleted(canRequest)
        }
    }

    /**
     * Applies AdMob RequestConfiguration including test device IDs when test ads mode is active.
     */
    fun applyRequestConfiguration(enableTestDevices: Boolean) {
        try {
            val builder = MobileAds.getRequestConfiguration().toBuilder()
                .setTagForChildDirectedTreatment(RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE)
            if (enableTestDevices) {
                val testDevices = buildList {
                    add(AdRequest.DEVICE_ID_EMULATOR)
                    addAll(AdManager.getRegisteredTestDeviceIds())
                }.distinct()
                builder.setTestDeviceIds(testDevices)
            } else {
                builder.setTestDeviceIds(emptyList())
            }
            MobileAds.setRequestConfiguration(builder.build())
        } catch (e: Throwable) {
            Log.w(TAG, "Unable to update MobileAds RequestConfiguration: ${e.message}")
        }
    }

    /**
     * Initializes Google Mobile Ads SDK ensuring idempotency and invoking [onReady] once ready.
     */
    fun initializeMobileAds(context: Context, onReady: (() -> Unit)? = null) {
        val appCtx = context.applicationContext
        if (_isMobileAdsSdkReady.value) {
            onReady?.invoke()
            return
        }
        if (isMobileAdsInitialized.compareAndSet(false, true)) {
            val initAction = Runnable {
                try {
                    val useTestDevices = AdManager.supportsTestAdsMode || AdManager.isTestAdsMode.value
                    applyRequestConfiguration(enableTestDevices = useTestDevices)

                    MobileAds.initialize(appCtx) { initStatus ->
                        _isMobileAdsSdkReady.value = true
                        Log.i(TAG, "Google Mobile Ads SDK successfully initialized (testDevices=$useTestDevices): $initStatus")
                        AdManager.preloadAds(appCtx)
                        onReady?.invoke()
                    }
                } catch (e: Throwable) {
                    isMobileAdsInitialized.set(false)
                    _isMobileAdsSdkReady.value = false
                    Log.w(TAG, "MobileAds initialization encountered an error: ${e.message}")
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                initAction.run()
            } else {
                Handler(Looper.getMainLooper()).post(initAction)
            }
        } else {
            // Initialization already in flight; schedule callback once ready or preload if already done
            if (_isMobileAdsSdkReady.value) {
                AdManager.preloadAds(appCtx)
                onReady?.invoke()
            } else if (onReady != null) {
                Handler(Looper.getMainLooper()).postDelayed({
                    if (_isMobileAdsSdkReady.value) {
                        onReady.invoke()
                    }
                }, 400L)
            }
        }
    }

    /**
     * Presents privacy options form allowing players to update or revoke their consent.
     */
    fun showPrivacyOptionsForm(activity: Activity, onDismiss: () -> Unit = {}) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
            if (formError != null) {
                Log.w(TAG, "Privacy options form error: ${formError.message}")
            }
            val canRequest = canRequestAds
            _canRequestAdsState.value = canRequest
            if (canRequest) {
                initializeMobileAds(activity)
            }
            onDismiss()
        }
    }
}
