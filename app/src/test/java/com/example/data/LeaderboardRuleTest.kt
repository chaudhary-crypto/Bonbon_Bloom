package com.example.data

import com.example.base.FirestoreEmulatorTestBase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.util.UUID

class LeaderboardRuleTest : FirestoreEmulatorTestBase() {

    private lateinit var repository: LeaderboardRepository

    @Before
    fun setUpRepository() {
        repository = LeaderboardRepository(firestore, auth)
    }

    @Test
    fun submitBestScoreAndObserveTopPlayers_ranksDescendingByHighestScore(): Unit = runBlocking {
        val runSuffix = UUID.randomUUID().toString().take(8)
        val aliceUid = signInTestUser("lb_alice_$runSuffix@test.com")
        val aliceName = "Alice_$runSuffix"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            assertTrue(repository.submitBestScore(aliceName, 12_500L, 9).isSuccess)
        }

        val bobUid = signInTestUser("lb_bob_$runSuffix@test.com")
        val bobName = "Bob_$runSuffix"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            assertTrue(repository.submitBestScore(bobName, 42_000L, 22).isSuccess)
        }

        val charlieUid = signInTestUser("lb_charlie_$runSuffix@test.com")
        val charlieName = "Charlie_$runSuffix"
        withTimeout(DEFAULT_TIMEOUT_MS) {
            assertTrue(repository.submitBestScore(charlieName, 19_800L, 14).isSuccess)
        }

        val ranked = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.observeTopPlayers(limit = 50).first { list ->
                val uids = list.map { it.userId }.toSet()
                aliceUid in uids && bobUid in uids && charlieUid in uids
            }
        }

        val filtered = ranked.filter { it.userId in setOf(aliceUid, bobUid, charlieUid) }
        assertEquals(listOf(bobUid, charlieUid, aliceUid), filtered.map { it.userId })
        assertEquals(listOf(42_000L, 19_800L, 12_500L), filtered.map { it.highestScore })
        assertEquals(bobName, filtered[0].displayName)
        assertEquals(22, filtered[0].highestLevel)
    }

    @Test
    fun submitBestScore_keepsHighestScoreMonotonically(): Unit = runBlocking {
        val runSuffix = UUID.randomUUID().toString().take(8)
        val uid = signInTestUser("lb_mono_$runSuffix@test.com")

        withTimeout(DEFAULT_TIMEOUT_MS) {
            assertTrue(repository.submitBestScore("MonoPlayer", 30_000L, 18).isSuccess)
            // Lower score attempt must keep existing 30,000 high score
            assertTrue(repository.submitBestScore("MonoPlayer", 5_000L, 12).isSuccess)
        }

        val afterLower = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.observeTopPlayers(limit = 50).first().first { it.userId == uid }
        }
        assertEquals(30_000L, afterLower.highestScore)
        assertEquals(18, afterLower.highestLevel)

        withTimeout(DEFAULT_TIMEOUT_MS) {
            assertTrue(repository.submitBestScore("MonoPlayer", 55_000L, 27).isSuccess)
        }

        val afterHigher = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.observeTopPlayers(limit = 50).first { entries ->
                entries.any { it.userId == uid && it.highestScore == 55_000L }
            }.first { it.userId == uid }
        }
        assertEquals(55_000L, afterHigher.highestScore)
        assertEquals(27, afterHigher.highestLevel)
    }

    @Test
    fun unauthenticated_observeTopPlayers_failsWithPermissionDenied(): Unit = runBlocking {
        auth.signOut()

        val unauthSubmit = withTimeout(DEFAULT_TIMEOUT_MS) {
            repository.submitBestScore("Ghost", 999L, 1)
        }
        assertTrue(unauthSubmit.isFailure)

        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                repository.observeTopPlayers(limit = 10).first()
            }
            fail("Expected PERMISSION_DENIED when observing leaderboard while signed out")
        } catch (t: Throwable) {
            val fsEx = t.unwrapFirestoreException()
                ?: throw AssertionError("Expected FirebaseFirestoreException, got $t", t)
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx.code)
        }
    }

    @Test
    fun crossUserOverwrite_failsWithPermissionDenied(): Unit = runBlocking {
        val runSuffix = UUID.randomUUID().toString().take(8)
        val aliceUid = signInTestUser("lb_victim_$runSuffix@test.com")
        withTimeout(DEFAULT_TIMEOUT_MS) {
            assertTrue(repository.submitBestScore("Victim", 21_000L, 10).isSuccess)
        }

        // Switch to Bob and try writing directly into Alice's leaderboard doc
        signInTestUser("lb_attacker_$runSuffix@test.com")
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection(LeaderboardRepository.COLLECTION_LEADERBOARD)
                    .document(aliceUid)
                    .set(
                        mapOf(
                            "userId" to aliceUid,
                            "displayName" to "Pwned",
                            "highestScore" to 99_999L,
                            "highestLevel" to 99,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
            }
            fail("Expected PERMISSION_DENIED on cross-user leaderboard write")
        } catch (t: Throwable) {
            val fsEx = t.unwrapFirestoreException()
                ?: throw AssertionError("Expected FirebaseFirestoreException, got $t", t)
            assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx.code)
        }
    }

    private companion object {
        const val DEFAULT_TIMEOUT_MS = 5000L
    }
}
