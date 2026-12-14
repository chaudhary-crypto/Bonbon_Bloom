package com.example.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.data.LeaderboardEntry
import com.example.data.LeaderboardRepository
import com.example.data.UserProfile
import com.example.ui.screens.LeaderboardUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class TopPlayersDialogTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun sanitizeDisplayName_stripsEmailDomainAndDefaultsSafely() {
        assertEquals("alice", LeaderboardRepository.sanitizeDisplayName("alice@example.com", null))
        assertEquals("CandyKing", LeaderboardRepository.sanitizeDisplayName("Guest", "CandyKing"))
        assertEquals("Sweet Player", LeaderboardRepository.sanitizeDisplayName("   ", "Guest"))
    }

    @Test
    fun unauthenticatedState_rendersGoogleSignInCta() {
        composeTestRule.setContent {
            TopPlayersDialog(
                state = LeaderboardUiState.Unauthenticated,
                profile = UserProfile(username = "Guest", highestUnlockedLevel = 8),
                localBestScore = 15_400L,
                onDismiss = {},
                onRefresh = {},
                onSyncScore = {},
                onLoginWithGoogle = { _, _, _, _ -> }
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("top_players_unauthenticated").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_players_google_sign_in_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Your local best: 15,400 pts • Lv. 8").assertIsDisplayed()
    }

    @Test
    fun successState_rendersRankedPodiumListAndCurrentUserRank() {
        val entries = listOf(
            LeaderboardEntry(id = "u1", userId = "u1", displayName = "SugarQueen", highestScore = 98_500L, highestLevel = 45),
            LeaderboardEntry(id = "u2", userId = "u2", displayName = "SweetHero", highestScore = 64_200L, highestLevel = 30),
            LeaderboardEntry(id = "u3", userId = "u3", displayName = "Minty", highestScore = 41_000L, highestLevel = 19)
        )

        composeTestRule.setContent {
            TopPlayersDialog(
                state = LeaderboardUiState.Success(
                    entries = entries,
                    currentUserId = "u2",
                    currentUserRank = 2,
                    localBestScore = 64_200L
                ),
                profile = UserProfile(username = "SweetHero", highestUnlockedLevel = 30, isLoggedIn = true),
                localBestScore = 64_200L,
                onDismiss = {},
                onRefresh = {},
                onSyncScore = {},
                onLoginWithGoogle = { _, _, _, _ -> }
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("top_players_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_players_podium").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_players_list").performScrollToNode(hasTestTag("leaderboard_row_1"))
        composeTestRule.onNodeWithTag("leaderboard_row_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_players_list").performScrollToNode(hasTestTag("leaderboard_row_2"))
        composeTestRule.onNodeWithTag("leaderboard_row_2").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_players_footer").assertIsDisplayed()
        composeTestRule.onNodeWithText("Your Global Rank: #2").assertIsDisplayed()
        composeTestRule.onNodeWithText("YOU").assertIsDisplayed()
    }

    @Test
    fun errorState_retryInvokesRefreshCallback() {
        var refreshed = false
        composeTestRule.setContent {
            TopPlayersDialog(
                state = LeaderboardUiState.Error("Temporary network issue"),
                profile = UserProfile(),
                localBestScore = 0L,
                onDismiss = {},
                onRefresh = { refreshed = true },
                onSyncScore = {},
                onLoginWithGoogle = { _, _, _, _ -> }
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("top_players_error").assertIsDisplayed()
        composeTestRule.onNodeWithTag("top_players_retry_button").performClick()
        assertTrue(refreshed)
    }
}
