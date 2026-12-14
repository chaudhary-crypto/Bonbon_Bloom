package com.example

import com.example.auth.AdminAuthManager
import com.example.data.LevelProgress
import com.example.data.LoginHistoryRecord
import com.example.data.PurchaseRecord
import com.example.data.UserDao
import com.example.data.UserProfile
import com.example.data.UserRepository
import com.example.game.CandyType
import com.example.game.GameViewModel
import com.example.game.LevelObjective
import com.example.game.LifeRegenCalculator
import com.example.security.AntiCheatManager
import com.example.ui.screens.describeSimplifiedTarget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Pure JVM regression test suite verifying:
 * 1. Atomic 1-life deduction (losing 1 game NEVER drains all 5 lives, even on rapid repeated callbacks)
 * 2. 30-minute heart recharge arithmetic + remainder preservation + persistence
 * 3. Database & Login History preservation across sign-in, logout, and returning logins
 * 4. HMAC-SHA256 anti-cheat integrity & strict owner-only admin security
 * 5. Simplified color level targets (Red, Green, Yellow, Blue, Purple, Orange, Jelly, Points)
 */
class DatabaseLivesAndSecurityRegressionTest {

    private lateinit var fakeDao: InMemoryUserDao
    private lateinit var repository: UserRepository

    @Before
    fun setUp() {
        fakeDao = InMemoryUserDao()
        repository = UserRepository(fakeDao)
    }

    @Test
    fun losingOneGameDeductsStrictlyOneLifeEvenOnRepeatedCallbacks(): Unit = runBlocking {
        repository.saveProfile(
            UserProfile(lives = 5, maxLives = 5, lastLifeUpdate = System.currentTimeMillis()),
            syncCloud = false
        )
        val gameVm = GameViewModel(repository)
        gameVm.startLevel(1)

        // Rapidly invoke finalizeLossAndDeductLife 5 times on the SAME failed attempt
        repeat(5) {
            gameVm.finalizeLossAndDeductLife(context = null) { _, _ -> }
        }
        kotlinx.coroutines.delay(200L)

        val afterProfile = fakeDao.getUserProfileSnapshot()!!
        assertEquals(
            "Losing 1 game MUST deduct strictly 1 heart (5 -> 4), never all 5",
            4,
            afterProfile.lives
        )
    }

    @Test
    fun thirtyMinuteLifeRechargeAddsOneLifeAndPreservesCarryOver(): Unit = runBlocking {
        val now = System.currentTimeMillis()
        val fortyFiveMinAgo = now - (45L * 60_000L) // 1 full 30-min interval + 15m carry-over
        val initial = UserProfile(
            username = "Mia",
            email = "mia@example.com",
            authUid = "uid_mia",
            isLoggedIn = true,
            lives = 3,
            maxLives = 5,
            lastLifeUpdate = fortyFiveMinAgo
        )
        repository.saveProfile(initial, syncCloud = false)

        val synced = repository.syncLifeRegeneration()
        assertEquals("30 minutes elapsed must add +1 heart (3 -> 4)", 4, synced.lives)
        // Remainder of 15 minutes must be preserved so next heart takes ~15 min, NOT reset to 30 min
        val expectedNextAnchor = fortyFiveMinAgo + LifeRegenCalculator.LIFE_REGEN_INTERVAL_MS
        assertTrue(
            "lastLifeUpdate should advance by exactly 30m (preserving 15m carry-over)",
            kotlin.math.abs(synced.lastLifeUpdate - expectedNextAnchor) < 2_000L
        )
    }

    @Test
    fun loginAndLogoutPreserveProgressAndRecordLoginHistory(): Unit = runBlocking {
        // 1. Guest completes Level 1 before signing in -> offline progress MUST carry over!
        repository.saveProfile(UserProfile(coins = 15, lives = 5), syncCloud = false)
        repository.completeLevel(levelId = 1, stars = 3, score = 4500, coinReward = 50)

        // 2. User logs in with Google -> Guest progress preserved & LOGIN history recorded
        repository.loginWithGoogle(
            email = "alice@example.com",
            displayName = "Alice",
            photoUrl = null,
            authUid = "uid_alice"
        )
        val loggedIn = fakeDao.getUserProfileSnapshot()!!
        assertTrue(loggedIn.isLoggedIn)
        assertEquals("alice@example.com", loggedIn.email)
        assertEquals("Guest level unlock must not be wiped on login", 2, loggedIn.highestUnlockedLevel)
        assertTrue("Guest coins must not be wiped on login", loggedIn.coins >= 65)

        // 3. Complete level 2 while logged in
        repository.completeLevel(levelId = 2, stars = 2, score = 6200, coinReward = 60)
        assertEquals(2, fakeDao.getAllLevelProgressSnapshot().size)

        // 4. Logout records LOGOUT entry in durable login_history table
        repository.logout()
        val afterLogout = fakeDao.getUserProfileSnapshot()!!
        assertFalse(afterLogout.isLoggedIn)

        val history = fakeDao.getAllLoginHistorySnapshot()
        assertTrue("Login history must persist LOGIN and LOGOUT records", history.size >= 2)
        assertTrue(history.any { it.eventType == "LOGIN" && it.email == "alice@example.com" })
        assertTrue(history.any { it.eventType == "LOGOUT" && it.email == "alice@example.com" })
    }

    @Test
    fun antiCheatHmacAndAdminGuardsBlockTamperingAndGenericAdmin() {
        val progressed = UserProfile(
            username = "Player",
            coins = 900,
            diamonds = 25,
            highestUnlockedLevel = 15,
            lives = 4
        )
        val signed = AntiCheatManager.signProfile(progressed)
        assertTrue("HMAC-SHA256 signed profile must use hmac3 prefix", signed.securitySignature.startsWith("hmac3:"))
        assertTrue(AntiCheatManager.verifySignature(signed))

        // Tampering with coins or lives must fail verification
        assertFalse(AntiCheatManager.verifySignature(signed.copy(coins = 999999)))
        assertFalse(AntiCheatManager.verifySignature(signed.copy(lives = 10)))

        // Stripping signature to empty string on a progressed profile MUST fail verification
        assertFalse(
            "Empty signature bypass must be rejected on progressed accounts",
            AntiCheatManager.verifySignature(signed.copy(securitySignature = ""))
        )

        // Untouched fresh starter profile still passes initial empty-sig check
        assertTrue(AntiCheatManager.verifySignature(UserProfile()))

        // Generic "admin" must be rejected; strict owner email must match ONLY owner
        assertFalse(AdminAuthManager.isAdminIdentifier("admin"))
        assertFalse(AdminAuthManager.isStrictOwnerEmail("admin"))
        assertFalse(AdminAuthManager.isStrictOwnerEmail("hacker@example.com"))
        assertTrue(AdminAuthManager.isStrictOwnerEmail(AdminAuthManager.OWNER_EMAIL))
    }

    @Test
    fun simplifiedLevelColorTargetsProducePlainNamesRemainingCountsAndDoneState() {
        val redGoal = LevelObjective.CollectCandy(CandyType.Strawberry, 20)
        val redInProgress = describeSimplifiedTarget(redGoal, objectiveProgress = 8, score = 500)
        assertEquals("Red", redInProgress.colorLabel)
        assertEquals(12, redInProgress.remaining)
        assertFalse(redInProgress.completed)

        val greenGoal = LevelObjective.CollectCandy(CandyType.Mint, 15)
        val greenDone = describeSimplifiedTarget(greenGoal, objectiveProgress = 18, score = 1200)
        assertEquals("Green", greenDone.colorLabel)
        assertEquals(0, greenDone.remaining)
        assertTrue(greenDone.completed)

        val jellyGoal = LevelObjective.ClearAllJelly(12)
        val jellyLeft = describeSimplifiedTarget(jellyGoal, objectiveProgress = 5, score = 400)
        assertEquals("Jelly", jellyLeft.colorLabel)
        assertEquals(7, jellyLeft.remaining)
        assertFalse(jellyLeft.completed)
    }

    @Test
    fun googleAuthErrorDiagnosticsAvoidCircularBrowserPromptsAndDetectSha1Mismatch() {
        // Browser OAuth failure must NEVER instruct user to "try 'Sign in via Google Browser'"
        val browserUnknown = com.example.auth.GoogleAuthManager.formatAuthErrorInfo(
            error = IllegalStateException("Generic browser OAuth error"),
            fromBrowserFlow = true,
            elapsedMs = 1200L
        )
        assertFalse(browserUnknown.suggestBrowserFallback)
        assertFalse(browserUnknown.userMessage.contains("try 'Sign in via Google Browser'", ignoreCase = true))

        // SHA-1 / APP_NOT_AUTHORIZED error must surface signing key mismatch guidance
        val shaError = com.example.auth.GoogleAuthManager.formatAuthErrorInfo(
            error = IllegalStateException("This app is not authorized to use Firebase Authentication. Please verify package name and SHA-1."),
            fromBrowserFlow = true,
            elapsedMs = 900L
        )
        assertTrue(shaError.likelySha1Mismatch)
        assertTrue(shaError.userMessage.contains("SHA-1", ignoreCase = true))

        // Instant Credential Manager cancellation (<650ms) flags likely Play App Signing SHA-1 rejection
        val instantCancel = com.example.auth.GoogleAuthManager.formatAuthErrorInfo(
            error = androidx.credentials.exceptions.GetCredentialCancellationException("Cancelled by provider"),
            fromBrowserFlow = false,
            elapsedMs = 150L
        )
        assertTrue(instantCancel.likelySha1Mismatch)
        assertEquals("CREDENTIAL_SHEET_REJECTED", instantCancel.technicalCode)
        assertFalse(instantCancel.isUserCancellation)

        // Normal user dismissal (>1s) stays clean user cancellation
        val manualCancel = com.example.auth.GoogleAuthManager.formatAuthErrorInfo(
            error = androidx.credentials.exceptions.GetCredentialCancellationException("User closed sheet"),
            fromBrowserFlow = false,
            elapsedMs = 3200L
        )
        assertTrue(manualCancel.isUserCancellation)
        assertEquals("CREDENTIAL_CANCELLED", manualCancel.technicalCode)
    }

    private class InMemoryUserDao : UserDao {
        private val profileFlow = MutableStateFlow<UserProfile?>(null)
        private val levelsFlow = MutableStateFlow<Map<Int, LevelProgress>>(emptyMap())
        private val purchasesFlow = MutableStateFlow<Map<String, PurchaseRecord>>(emptyMap())
        private val historyFlow = MutableStateFlow<List<LoginHistoryRecord>>(emptyList())

        override fun getUserProfile(): Flow<UserProfile?> = profileFlow
        override suspend fun getUserProfileSnapshot(): UserProfile? = profileFlow.value
        override suspend fun saveUserProfile(profile: UserProfile) { profileFlow.value = profile }
        override suspend fun addCoins(amount: Int) {
            profileFlow.value = profileFlow.value?.let { it.copy(coins = it.coins + amount) }
        }
        override suspend fun addDiamonds(amount: Int) {
            profileFlow.value = profileFlow.value?.let { it.copy(diamonds = it.diamonds + amount) }
        }

        override fun getAllLevelProgress(): Flow<List<LevelProgress>> = levelsFlow.map { it.values.sortedBy { p -> p.levelId } }
        override suspend fun getAllLevelProgressSnapshot(): List<LevelProgress> = levelsFlow.value.values.sortedBy { it.levelId }
        override suspend fun getLevelProgress(levelId: Int): LevelProgress? = levelsFlow.value[levelId]
        override suspend fun getCompletedLevelsByPerformance(): List<LevelProgress> =
            levelsFlow.value.values.filter { it.completed }.sortedWith(compareByDescending<LevelProgress> { it.stars }.thenByDescending { it.highScore })
        override suspend fun saveLevelProgress(progress: LevelProgress) {
            levelsFlow.value = levelsFlow.value + (progress.levelId to progress)
        }
        override suspend fun saveLevelProgressBatch(progressList: List<LevelProgress>) {
            val next = levelsFlow.value.toMutableMap()
            progressList.forEach { next[it.levelId] = it }
            levelsFlow.value = next
        }
        override suspend fun getMaxHighScore(): Int = levelsFlow.value.values.maxOfOrNull { it.highScore } ?: 0
        override fun observeMaxHighScore(): Flow<Int> = levelsFlow.map { m -> m.values.maxOfOrNull { it.highScore } ?: 0 }
        override suspend fun clearAllLevelProgress() { levelsFlow.value = emptyMap() }

        override suspend fun insertLoginHistory(record: LoginHistoryRecord) {
            val filtered = historyFlow.value.filterNot { it.sessionId == record.sessionId }
            historyFlow.value = (listOf(record) + filtered).sortedByDescending { it.timestamp }
        }
        override suspend fun insertLoginHistoryBatch(records: List<LoginHistoryRecord>) {
            val map = historyFlow.value.associateBy { it.sessionId }.toMutableMap()
            records.forEach { map[it.sessionId] = it }
            historyFlow.value = map.values.sortedByDescending { it.timestamp }
        }
        override fun observeRecentLoginHistory(limit: Int): Flow<List<LoginHistoryRecord>> =
            historyFlow.map { it.take(limit) }
        override suspend fun getLoginHistoryForAccount(accountKey: String, limit: Int): List<LoginHistoryRecord> =
            historyFlow.value.filter { it.accountKey == accountKey }.take(limit)
        override suspend fun getAllLoginHistorySnapshot(limit: Int): List<LoginHistoryRecord> =
            historyFlow.value.take(limit)
        override suspend fun clearLoginHistoryForAccount(accountKey: String) {
            historyFlow.value = historyFlow.value.filterNot { it.accountKey == accountKey }
        }
        override suspend fun clearAllLoginHistory() { historyFlow.value = emptyList() }

        override suspend fun upsertPurchaseRecord(record: PurchaseRecord) {
            purchasesFlow.value = purchasesFlow.value + (record.purchaseToken to record)
        }
        override suspend fun getPurchaseByToken(token: String): PurchaseRecord? = purchasesFlow.value[token]
        override suspend fun getPurchasesByStatus(status: String): List<PurchaseRecord> =
            purchasesFlow.value.values.filter { it.status == status }.sortedByDescending { it.timestamp }
        override fun observePurchaseRecords(): Flow<List<PurchaseRecord>> =
            purchasesFlow.map { it.values.sortedByDescending { p -> p.timestamp } }
        override suspend fun clearAllPurchaseRecords() { purchasesFlow.value = emptyMap() }
    }
}
