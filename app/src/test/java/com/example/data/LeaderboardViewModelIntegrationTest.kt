package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.base.FirestoreEmulatorTestBase
import com.example.ui.screens.HomeViewModel
import com.example.ui.screens.LeaderboardUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

class LeaderboardViewModelIntegrationTest : FirestoreEmulatorTestBase() {

    private lateinit var db: AppDatabase
    private lateinit var userRepository: UserRepository
    private lateinit var leaderboardRepository: LeaderboardRepository

    @Before
    fun setUpLocalDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        userRepository = UserRepository(db.userDao())
        leaderboardRepository = LeaderboardRepository(firestore, auth)
        runBlocking {
            userRepository.saveProfile(UserProfile(username = "CandyTester"), syncCloud = false)
        }
    }

    @After
    fun tearDownLocalDb() {
        db.close()
    }

    @Test
    fun homeViewModel_transitionsAuthGateAndUpdatesPlayerRankLive(): Unit = runBlocking {
        auth.signOut()
        val viewModel = HomeViewModel(
            repository = userRepository,
            leaderboardRepository = leaderboardRepository,
            firebaseAuth = auth
        )

        // Initially unauthenticated -> zero Firestore listeners attached
        assertEquals(LeaderboardUiState.Unauthenticated, viewModel.leaderboardState.value)

        // Sign in Alice & submit her score
        val suffix = UUID.randomUUID().toString().take(8)
        val aliceUid = signInTestUser("vm_alice_$suffix@test.com")
        assertTrue(leaderboardRepository.submitBestScore("Alice_$suffix", 32_400L, 14).isSuccess)

        val aliceRankedState = withTimeout(5000L) {
            viewModel.leaderboardState.first { state ->
                state is LeaderboardUiState.Success && state.entries.any { it.userId == aliceUid }
            }
        } as LeaderboardUiState.Success

        assertTrue(aliceRankedState.currentUserId == aliceUid)
        assertTrue((aliceRankedState.currentUserRank ?: 0) >= 1)

        // Sign in Bob with a higher score and verify leaderboard reorders automatically
        val bobUid = signInTestUser("vm_bob_$suffix@test.com")
        assertTrue(leaderboardRepository.submitBestScore("Bob_$suffix", 88_900L, 40).isSuccess)

        val bobRankedState = withTimeout(5000L) {
            viewModel.leaderboardState.first { state ->
                state is LeaderboardUiState.Success &&
                    state.entries.any { it.userId == bobUid && it.highestScore == 88_900L } &&
                    state.entries.any { it.userId == aliceUid && it.highestScore == 32_400L }
            }
        } as LeaderboardUiState.Success

        val pair = bobRankedState.entries.filter { it.userId == bobUid || it.userId == aliceUid }
        assertEquals(listOf(bobUid, aliceUid), pair.map { it.userId })

        // Signing out cleanly tears down listeners back to Unauthenticated
        auth.signOut()
        val signedOutState = withTimeout(5000L) {
            viewModel.leaderboardState.first { it is LeaderboardUiState.Unauthenticated }
        }
        assertEquals(LeaderboardUiState.Unauthenticated, signedOutState)
    }
}
