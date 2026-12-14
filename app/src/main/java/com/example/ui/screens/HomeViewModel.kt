package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.GameApplication
import com.example.R
import com.example.auth.CloudSyncManager
import com.example.data.LeaderboardEntry
import com.example.data.LeaderboardRepository
import com.example.data.UserProfile
import com.example.data.UserRepository
import com.example.game.BoosterType
import com.example.payment.PlayBillingManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface LeaderboardUiState {
    data object Unauthenticated : LeaderboardUiState
    data object Loading : LeaderboardUiState
    data class Success(
        val entries: List<LeaderboardEntry>,
        val currentUserId: String,
        val currentUserRank: Int?,
        val localBestScore: Long
    ) : LeaderboardUiState
    data class Error(val message: String) : LeaderboardUiState
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repository: UserRepository,
    private val leaderboardRepository: LeaderboardRepository? = null,
    private val firebaseAuth: FirebaseAuth? = null
) : ViewModel() {
    val userProfile = repository.userProfile.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserProfile()
    )

    init {
        firebaseAuth?.let { auth ->
            viewModelScope.launch {
                runCatching {
                    val recovered = com.example.auth.GoogleAuthManager.recoverPendingWebAuth()
                    if (recovered != null) {
                        repository.reconcileActiveFirebaseSession(recovered)
                    }
                }
                launch {
                    com.example.auth.GoogleAuthManager.authResumeSignal.collectLatest {
                        runCatching {
                            val recovered = com.example.auth.GoogleAuthManager.recoverPendingWebAuth()
                            if (recovered != null) {
                                repository.reconcileActiveFirebaseSession(recovered)
                            }
                        }
                    }
                }
                auth.authStateFlow()
                    .filterNotNull()
                    .distinctUntilChangedBy { it.uid }
                    .collectLatest { activeUser ->
                        runCatching { repository.reconcileActiveFirebaseSession(activeUser) }
                    }
            }
        }
    }

    val allLevelProgress = repository.allLevelProgress
    val recentLoginHistory: StateFlow<List<com.example.data.LoginHistoryRecord>> =
        repository.recentLoginHistory.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList()
        )
    val maxHighScore: StateFlow<Int> = repository.maxHighScore.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        0
    )
    val billingState = PlayBillingManager.billingState
    val productOffers = PlayBillingManager.productOffers

    private val leaderboardRefreshTrigger = MutableStateFlow(0)

    val leaderboardState: StateFlow<LeaderboardUiState> = run {
        val repo = leaderboardRepository
        val auth = firebaseAuth
        if (repo == null || auth == null) {
            MutableStateFlow<LeaderboardUiState>(LeaderboardUiState.Unauthenticated)
        } else {
            combine(
                auth.authStateFlow(),
                leaderboardRefreshTrigger
            ) { user, _ -> user }
                .flatMapLatest { user ->
                    if (user == null) {
                        flowOf<LeaderboardUiState>(LeaderboardUiState.Unauthenticated)
                    } else {
                        combine(
                            repo.observeTopPlayers(LeaderboardRepository.DEFAULT_LEADERBOARD_LIMIT),
                            maxHighScore
                        ) { entries, localBest ->
                            val rankIndex = entries.indexOfFirst { it.userId == user.uid }
                            val rank = if (rankIndex >= 0) rankIndex + 1 else null
                            LeaderboardUiState.Success(
                                entries = entries,
                                currentUserId = user.uid,
                                currentUserRank = rank,
                                localBestScore = localBest.toLong()
                            ) as LeaderboardUiState
                        }.catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) {
                                throw error
                            }
                            val rootError = firestoreError ?: error
                            CloudSyncManager.handleFirestoreError(
                                rootError,
                                CloudSyncManager.OperationType.LIST,
                                LeaderboardRepository.COLLECTION_LEADERBOARD
                            )
                            Log.w(TAG, "Error observing global leaderboard", rootError)
                            emit(
                                LeaderboardUiState.Error(
                                    rootError.localizedMessage ?: "Unable to load global leaderboard right now."
                                )
                            )
                        }
                    }
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5000),
                    initialValue = if (auth.currentUser == null) {
                        LeaderboardUiState.Unauthenticated
                    } else {
                        LeaderboardUiState.Loading
                    }
                )
        }
    }

    fun refreshLeaderboard() {
        leaderboardRefreshTrigger.value += 1
        syncPersonalBestToLeaderboard()
    }

    fun syncPersonalBestToLeaderboard() {
        if (com.example.compliance.AgeAssuranceManager.state.value.restrictPublicSocial) return
        viewModelScope.launch {
            repository.syncBestScoreToLeaderboard()
        }
    }

    fun claimComebackGift() {
        if (com.example.game.PlayerEngagementManager.claimComebackGift()) {
            viewModelScope.launch {
                repository.addCoins(15)
                repository.grantBoosterReward(BoosterType.Hammer, 1)
            }
        }
    }

    fun claimSmartComebackReward(onClaimed: (String) -> Unit = {}) {
        val (offer, result) = com.example.intelligence.SmartGameIntelligenceEngine.claimComebackReward()
        if (offer != null && result?.granted == true) {
            viewModelScope.launch {
                if (offer.tier.bonusCoins > 0) {
                    repository.addCoins(offer.tier.bonusCoins)
                }
                offer.tier.rewardBooster?.let { booster ->
                    repository.grantBoosterReward(booster, 1)
                }
                onClaimed(offer.tier.title)
            }
        }
    }

    fun claimWinStreakChest() {
        if (com.example.game.PlayerEngagementManager.claimStreakChest()) {
            viewModelScope.launch {
                repository.addCoins(25)
                repository.grantBoosterReward(BoosterType.Hammer, 1)
            }
        }
    }

    fun toggleSound() {
        viewModelScope.launch {
            repository.toggleSound()
        }
    }

    fun toggleMusic() {
        viewModelScope.launch {
            repository.toggleMusic()
        }
    }

    fun toggleHaptics(enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleHaptics(enabled)
        }
    }

    fun setLanguage(languageCode: String) {
        viewModelScope.launch {
            repository.setLanguage(languageCode)
        }
    }

    fun markNotificationPermissionAsked() {
        viewModelScope.launch {
            repository.markNotificationPermissionAsked()
        }
    }

    fun updatePlayerProfile(username: String, countryCode: String, avatarEmoji: String) {
        viewModelScope.launch {
            repository.updatePlayerProfile(username, countryCode, avatarEmoji)
        }
    }

    fun refillLives(context: android.content.Context? = null) {
        viewModelScope.launch {
            val ok = repository.refillLives(100)
            if (ok && context != null) {
                com.example.notifications.NotificationScheduler.cancelFullLivesNotification(context)
            }
        }
    }

    fun refillLivesFree(context: android.content.Context? = null) {
        viewModelScope.launch {
            val updated = repository.refillLivesFree()
            context?.let { com.example.notifications.NotificationScheduler.syncFullLivesNotification(it, updated) }
        }
    }

    fun addSingleLifeFromAd(context: android.content.Context? = null) {
        viewModelScope.launch {
            val updated = repository.addSingleLifeFree()
            context?.let { com.example.notifications.NotificationScheduler.syncFullLivesNotification(it, updated) }
        }
    }

    fun syncLifeRegeneration(context: android.content.Context? = null) {
        viewModelScope.launch {
            val updated = repository.syncLifeRegeneration()
            context?.let { com.example.notifications.NotificationScheduler.syncFullLivesNotification(it, updated) }
        }
    }

    fun toggleHardMode(): Boolean {
        return com.example.game.PlayerEngagementManager.toggleHardMode()
    }

    fun grantBoosterReward(booster: BoosterType, count: Int = 1) {
        viewModelScope.launch {
            repository.grantBoosterReward(booster, count)
        }
    }

    fun buyBooster(booster: BoosterType, cost: Int) {
        viewModelScope.launch {
            repository.buyBooster(booster, cost)
        }
    }

    fun addCoins(amount: Int) {
        viewModelScope.launch {
            repository.addCoins(amount)
        }
    }

    fun claimDailyReward(baseCoins: Int = 5, extraAdCoins: Int = 0) {
        viewModelScope.launch {
            repository.claimDailyReward(baseCoins, extraAdCoins)
        }
    }

    fun addDiamonds(amount: Int) {
        viewModelScope.launch {
            repository.addDiamonds(amount)
        }
    }

    fun buyDiamondsPack(diamonds: Int, bonusCoins: Int = 0) {
        viewModelScope.launch {
            repository.buyDiamondsPack(diamonds, bonusCoins)
        }
    }

    fun buyCoinsWithDiamonds(coinsAmount: Int, diamondCost: Int) {
        viewModelScope.launch {
            repository.buyCoinsWithDiamonds(coinsAmount, diamondCost)
        }
    }

    fun buyHighValueBooster(booster: BoosterType, count: Int, diamondCost: Int) {
        viewModelScope.launch {
            repository.buyHighValueBoosterWithDiamonds(booster, count, diamondCost)
        }
    }

    fun activateInfiniteLives(hours: Int = 2, diamondCost: Int = 15) {
        viewModelScope.launch {
            repository.activateInfiniteLivesWithDiamonds(hours, diamondCost)
        }
    }

    fun subscribeVip(days: Int = 7) {
        viewModelScope.launch {
            repository.subscribeVip(days)
        }
    }

    fun claimVipDailyDiamonds() {
        viewModelScope.launch {
            repository.claimVipDailyDiamonds()
        }
    }

    fun skipLevelWithDiamonds(levelId: Int, cost: Int = 30) {
        viewModelScope.launch {
            repository.skipLevelWithDiamonds(levelId, cost)
        }
    }

    fun skipLevel(levelId: Int) {
        skipLevelWithDiamonds(levelId)
    }

    // --- Play Billing Actions ---
    fun launchBillingPurchase(activity: Activity, productId: String, isSubscription: Boolean) {
        PlayBillingManager.launchPurchaseFlow(activity, productId, isSubscription)
    }

    fun retryBillingConnection() {
        PlayBillingManager.reconnectAndPreload()
    }

    fun dismissBillingState() {
        PlayBillingManager.dismissBillingState()
    }

    // --- Piggy Bank & Lucky Wheel Actions ---
    fun smashPiggyBank(onSuccess: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val amount = repository.smashPiggyBank()
            onSuccess(amount)
        }
    }

    fun claimLuckyWheelReward(rewardIndex: Int, onResult: (Pair<String, Int>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.claimLuckyWheelReward(rewardIndex)
            onResult(res)
        }
    }

    fun grantFreeLuckySpin() {
        viewModelScope.launch {
            repository.grantFreeLuckySpin()
        }
    }

    // --- Authentication Actions (Google Sign-In exclusively for cloud profiles) ---
    fun loginWithGoogle(email: String, displayName: String, photoUrl: String? = null, authUid: String? = null) {
        viewModelScope.launch {
            repository.loginWithGoogle(email, displayName, photoUrl, authUid)
        }
    }

    fun loginAsAdmin() {
        viewModelScope.launch {
            repository.loginAsAdmin()
        }
    }

    fun logout(context: Context? = null) {
        viewModelScope.launch {
            repository.logout(context)
        }
    }

    fun deleteAccount(onResult: ((success: Boolean, errorMsg: String?) -> Unit)? = null) {
        viewModelScope.launch {
            val result = repository.deleteAccount()
            if (result.isSuccess) {
                onResult?.invoke(true, null)
            } else {
                val error = result.exceptionOrNull()?.message ?: "Failed to delete cloud account data."
                onResult?.invoke(false, error)
            }
        }
    }

    // --- Payment Audit ---
    fun recordPurchase(method: String, paypalEmail: String? = null) {
        viewModelScope.launch {
            repository.recordPurchase(method, paypalEmail)
        }
    }

    // --- Anti-Cheat & Security ---
    fun clearSecurityAlert() {
        viewModelScope.launch {
            repository.clearSecurityAlert()
        }
    }

    // --- Developer & QA Sandbox Controls (Invoked only when BuildConfig.DEBUG) ---
    fun unlockLevels(upToLevel: Int) {
        viewModelScope.launch {
            repository.unlockLevels(upToLevel)
        }
    }

    fun grantAllBoosters(count: Int = 5) {
        viewModelScope.launch {
            repository.grantAllBoosters(count)
        }
    }

    fun grantInfiniteLives(hours: Int = 2) {
        viewModelScope.launch {
            repository.grantInfiniteLives(hours)
        }
    }

    fun grantSandboxRemoveAds() {
        viewModelScope.launch {
            repository.setHasRemovedAds(true)
        }
    }

    companion object {
        private const val TAG = "HomeViewModel"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as GameApplication)
                val dbId = app.getString(R.string.firestore_database_id)
                val auth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
                val firestore = runCatching { FirebaseFirestore.getInstance(dbId) }.getOrNull()
                val lbRepo = if (firestore != null && auth != null) {
                    LeaderboardRepository(firestore, auth)
                } else {
                    null
                }
                HomeViewModel(
                    repository = UserRepository(app.database.userDao()),
                    leaderboardRepository = lbRepo,
                    firebaseAuth = auth
                )
            }
        }
    }
}
