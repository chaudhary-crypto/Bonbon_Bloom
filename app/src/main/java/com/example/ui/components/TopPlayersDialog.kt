package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.audio.SoundManager
import com.example.auth.GoogleAuthManager
import com.example.data.LeaderboardEntry
import com.example.data.UserProfile
import com.example.ui.screens.LeaderboardUiState
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

@Composable
fun TopPlayersDialog(
    state: LeaderboardUiState,
    profile: UserProfile,
    localBestScore: Long,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSyncScore: () -> Unit,
    onLoginWithGoogle: (email: String, displayName: String, photoUrl: String?, authUid: String?) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val ageState by com.example.compliance.AgeAssuranceManager.state.collectAsState()

    var isSigningIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state) {
        if (state !is LeaderboardUiState.Unauthenticated) {
            isSigningIn = false
            signInError = null
        }
    }

    LaunchedEffect(state is LeaderboardUiState.Success, ageState.restrictPublicSocial) {
        if (state is LeaderboardUiState.Success && !ageState.restrictPublicSocial) {
            onSyncScore()
        }
    }

    fun triggerGoogleSignIn() {
        SoundManager.playButtonClick()
        signInError = null
        isSigningIn = true
        coroutineScope.launch {
            val startedAt = System.currentTimeMillis()
            val targetAct = GoogleAuthManager.findActivity(context)
            if (targetAct == null) {
                isSigningIn = false
                signInError = "Unable to open Google Sign-In because the active window is unavailable."
                return@launch
            }

            val result = GoogleAuthManager.signInWithGoogle(targetAct)
            val elapsedMs = System.currentTimeMillis() - startedAt
            isSigningIn = false
            if (result.isSuccess) {
                val firebaseUser = result.getOrNull()
                val googleEmail = firebaseUser?.email
                if (firebaseUser == null || googleEmail.isNullOrBlank()) {
                    signInError = "Google account did not return an email address. Please choose another Google account."
                    return@launch
                }
                val displayName = firebaseUser.displayName?.takeIf { it.isNotBlank() }
                    ?: googleEmail.substringBefore("@")
                onLoginWithGoogle(
                    googleEmail,
                    displayName,
                    firebaseUser.photoUrl?.toString(),
                    firebaseUser.uid
                )
                SoundManager.playLevelWin()
            } else {
                val info = GoogleAuthManager.formatAuthErrorInfo(
                    error = result.exceptionOrNull(),
                    fromBrowserFlow = false,
                    elapsedMs = elapsedMs
                )
                signInError = "${info.userMessage} (${info.technicalCode})"
            }
        }
    }

    fun triggerGoogleWebSignIn() {
        SoundManager.playButtonClick()
        signInError = null
        isSigningIn = true
        coroutineScope.launch {
            val startedAt = System.currentTimeMillis()
            val targetAct = GoogleAuthManager.findActivity(context)
            if (targetAct == null) {
                isSigningIn = false
                signInError = "Unable to open Google Browser Sign-In because the active window is unavailable."
                return@launch
            }

            val result = GoogleAuthManager.signInWithGoogleWebFallback(targetAct)
            val elapsedMs = System.currentTimeMillis() - startedAt
            isSigningIn = false
            if (result.isSuccess) {
                val firebaseUser = result.getOrNull()
                val googleEmail = firebaseUser?.email
                if (firebaseUser == null || googleEmail.isNullOrBlank()) {
                    signInError = "Google account did not return an email address. Please choose another Google account."
                    return@launch
                }
                val displayName = firebaseUser.displayName?.takeIf { it.isNotBlank() }
                    ?: googleEmail.substringBefore("@")
                onLoginWithGoogle(
                    googleEmail,
                    displayName,
                    firebaseUser.photoUrl?.toString(),
                    firebaseUser.uid
                )
                SoundManager.playLevelWin()
            } else {
                val info = GoogleAuthManager.formatAuthErrorInfo(
                    error = result.exceptionOrNull(),
                    fromBrowserFlow = true,
                    elapsedMs = elapsedMs
                )
                signInError = "${info.userMessage} (${info.technicalCode})"
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center
        ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1A0D30)),
            border = BorderStroke(1.5.dp, Color(0xFFFFD54F).copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 580.dp)
                .heightIn(min = 340.dp, max = 680.dp)
                .testTag("top_players_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF2B1252),
                                Color(0xFF1A0D30)
                            )
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFFFD54F),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.EmojiEvents,
                                    contentDescription = stringResource(R.string.top_players_title),
                                    tint = Color(0xFF4A2500),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.top_players_title),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                            Text(
                                text = stringResource(R.string.top_players_subtitle),
                                fontSize = 12.sp,
                                color = Color(0xFFFFE082)
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state !is LeaderboardUiState.Unauthenticated) {
                            IconButton(
                                onClick = {
                                    SoundManager.playButtonClick()
                                    onRefresh()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(48.dp)
                                    .testTag("top_players_refresh_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.top_players_refresh),
                                    tint = Color(0xFFFFD54F)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                SoundManager.playButtonClick()
                                onDismiss()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("top_players_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close",
                                tint = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (ageState.restrictPublicSocial) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF004D40).copy(alpha = 0.88f),
                        border = BorderStroke(1.5.dp, Color(0xFF80CBC4)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                            .testTag("top_players_safe_minor_panel")
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("🛡️🏆", fontSize = 38.sp)
                            Text(
                                text = "Family-Safe Personal Best",
                                color = Color(0xFFFFD54F),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Public global leaderboards and public profile publishing are turned off in Family-Safe Mode to protect minor privacy.",
                                color = Color(0xFFE0F2F1),
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                textAlign = TextAlign.Center
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1A0D30),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("YOUR PERSONAL RECORD", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF80CBC4))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${formatLeaderboardScore(localBestScore)} pts • Level ${profile.highestUnlockedLevel}",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFFFFD54F)
                                    )
                                }
                            }
                        }
                    }
                    return@Column
                }

                when (state) {
                    is LeaderboardUiState.Unauthenticated -> {
                        UnauthenticatedLeaderboardContent(
                            profile = profile,
                            localBestScore = localBestScore,
                            highestUnlockedLevel = profile.highestUnlockedLevel,
                            isSigningIn = isSigningIn,
                            signInError = signInError,
                            onGoogleSignIn = { triggerGoogleSignIn() },
                            onGoogleBrowserSignIn = { triggerGoogleWebSignIn() }
                        )
                    }

                    is LeaderboardUiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .height(260.dp)
                                .testTag("top_players_loading"),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    color = Color(0xFFFFD54F),
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Fetching global rankings...",
                                    color = Color(0xFFE1BEE7),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    is LeaderboardUiState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp)
                                .testTag("top_players_error"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF4A1822),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = state.message,
                                    color = Color(0xFFFF8A80),
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                            Button(
                                onClick = {
                                    SoundManager.playButtonClick()
                                    onRefresh()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD54F)),
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("top_players_retry_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.top_players_retry),
                                    color = Color(0xFF3E2723),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }

                    is LeaderboardUiState.Success -> {
                        if (state.entries.isEmpty()) {
                            EmptyLeaderboardContent(
                                localBestScore = state.localBestScore,
                                onSyncScore = onSyncScore
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .testTag("top_players_list"),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 8.dp)
                            ) {
                                item(key = "podium") {
                                    TopThreePodium(entries = state.entries.take(3))
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                                itemsIndexed(
                                    items = state.entries,
                                    key = { _, entry -> entry.userId.ifBlank { entry.id } }
                                ) { index, entry ->
                                    LeaderboardRowItem(
                                        rank = index + 1,
                                        entry = entry,
                                        isCurrentUser = entry.userId == state.currentUserId
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            CurrentPlayerRankFooter(
                                profile = profile,
                                currentUserRank = state.currentUserRank,
                                bestScore = maxOf(
                                    state.localBestScore,
                                    state.entries.firstOrNull { it.userId == state.currentUserId }?.highestScore ?: 0L
                                ),
                                onSyncScore = onSyncScore
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun UnauthenticatedLeaderboardContent(
    profile: UserProfile,
    localBestScore: Long,
    highestUnlockedLevel: Int,
    isSigningIn: Boolean,
    signInError: String?,
    onGoogleSignIn: () -> Unit,
    onGoogleBrowserSignIn: () -> Unit = {}
) {
    val guestCountryLabel = com.example.data.CountryCatalog.labelForCode(profile.countryCode)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .testTag("top_players_unauthenticated"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF32175D),
            border = BorderStroke(1.dp, Color(0xFFFFD54F).copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("🏆", fontSize = 34.sp)
                Text(
                    text = "Global Candy Champions",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.top_players_sign_in_prompt),
                    color = Color(0xFFE1BEE7),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF1D0E38)
                ) {
                    Text(
                        text = "${profile.username} • $guestCountryLabel • ${formatLeaderboardScore(localBestScore)} pts",
                        color = Color(0xFFFFD54F),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        signInError?.let { msg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF4A1822),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = msg,
                    color = Color(0xFFFF8A80),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        if (isSigningIn) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.height(52.dp)
            ) {
                CircularProgressIndicator(
                    color = Color(0xFFFFD54F),
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text("Connecting with Google...", color = Color.White, fontSize = 14.sp)
            }
        } else {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("top_players_google_sign_in_button")
                    .clickable(onClick = onGoogleSignIn)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text("🌐", fontSize = 20.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.top_players_sign_in_cta),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1F1F1F)
                    )
                }
            }
            androidx.compose.material3.OutlinedButton(
                onClick = onGoogleBrowserSignIn,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFFD54F)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("top_players_google_browser_sign_in_button")
            ) {
                Text(
                    text = "🌐 Sign in via Google Browser",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun EmptyLeaderboardContent(
    localBestScore: Long,
    onSyncScore: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp)
            .testTag("top_players_empty"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("👑", fontSize = 42.sp)
        Text(
            text = stringResource(R.string.top_players_empty_title),
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.top_players_empty_subtitle),
            color = Color(0xFFE1BEE7),
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
        if (localBestScore > 0L) {
            Button(
                onClick = {
                    SoundManager.playButtonClick()
                    onSyncScore()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD54F)),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    text = "Publish Best Score (${formatLeaderboardScore(localBestScore)})",
                    color = Color(0xFF3E2723),
                    fontWeight = FontWeight.Black
                )
            }
        }
    }
}

@Composable
private fun TopThreePodium(entries: List<LeaderboardEntry>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("top_players_podium"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        val podiumOrder = buildList {
            if (entries.size >= 2) add(2 to entries[1])
            if (entries.isNotEmpty()) add(1 to entries[0])
            if (entries.size >= 3) add(3 to entries[2])
        }
        podiumOrder.forEach { (rank, entry) ->
            val accentColor = when (rank) {
                1 -> Color(0xFFFFD54F)
                2 -> Color(0xFFE0E0E0)
                else -> Color(0xFFFFAB91)
            }
            val medal = when (rank) {
                1 -> "🥇"
                2 -> "🥈"
                else -> "🥉"
            }
            val cardColor = when (rank) {
                1 -> Color(0xFF45207A)
                else -> Color(0xFF2D1553)
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardColor,
                border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.7f)),
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = if (rank == 1) 12.dp else 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(medal, fontSize = if (rank == 1) 24.sp else 20.sp)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = entry.displayName.ifBlank { "Player" },
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = com.example.data.CountryCatalog.shortLabelForCode(entry.countryCode),
                        color = Color(0xFFE1BEE7),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Text(
                        text = "${formatLeaderboardScore(entry.highestScore)} pts",
                        color = accentColor,
                        fontSize = if (rank == 1) 13.sp else 11.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                    Text(
                        text = "Lv. ${entry.highestLevel}",
                        color = Color(0xFFB39DDB),
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRowItem(
    rank: Int,
    entry: LeaderboardEntry,
    isCurrentUser: Boolean
) {
    val avatarPalette = remember(rank) {
        when (rank % 5) {
            0 -> Color(0xFFFF4081)
            1 -> Color(0xFFFFAB00)
            2 -> Color(0xFF00E5FF)
            3 -> Color(0xFF00E676)
            else -> Color(0xFFAA00FF)
        }
    }
    val initial = entry.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "C"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isCurrentUser) Color(0xFF3E1C72) else Color(0xFF251145),
        border = if (isCurrentUser) {
            BorderStroke(1.5.dp, Color(0xFF00E5FF))
        } else {
            BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("leaderboard_row_$rank")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.width(34.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when (rank) {
                        1 -> "🥇"
                        2 -> "🥈"
                        3 -> "🥉"
                        else -> "#$rank"
                    },
                    fontSize = if (rank <= 3) 18.sp else 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (rank <= 3) Color.White else Color(0xFFD1C4E9)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(avatarPalette.copy(alpha = 0.28f))
                    .border(1.dp, avatarPalette, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial,
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.displayName.ifBlank { "Sweet Player" },
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isCurrentUser) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(0xFF00E5FF)
                        ) {
                            Text(
                                text = "YOU",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF002533),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "${com.example.data.CountryCatalog.labelForCode(entry.countryCode)} • Stage ${entry.highestLevel}",
                    color = Color(0xFFB39DDB),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatLeaderboardScore(entry.highestScore),
                    color = if (rank == 1) Color(0xFFFFD54F) else Color(0xFF80D8FF),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = "PTS",
                    color = Color(0xFF9575CD),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun CurrentPlayerRankFooter(
    profile: UserProfile,
    currentUserRank: Int?,
    bestScore: Long,
    onSyncScore: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF2E155C),
        border = BorderStroke(1.dp, Color(0xFFFFD54F).copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("top_players_footer")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (currentUserRank != null) {
                        "Your Global Rank: #$currentUserRank"
                    } else {
                        "Your Personal Best"
                    },
                    color = Color(0xFFFFD54F),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                val countryShort = com.example.data.CountryCatalog.shortLabelForCode(profile.countryCode)
                Text(
                    text = "${profile.username} • $countryShort • ${formatLeaderboardScore(bestScore)} pts",
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFFD54F),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable {
                        SoundManager.playButtonClick()
                        onSyncScore()
                    }
                    .testTag("top_players_sync_button")
            ) {
                Text(
                    text = "SYNC",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF3E2723),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

internal fun formatLeaderboardScore(score: Long): String {
    return NumberFormat.getNumberInstance(Locale.US).format(score.coerceAtLeast(0L))
}
