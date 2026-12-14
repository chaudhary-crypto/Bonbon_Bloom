package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import android.app.Activity
import android.os.Build
import com.example.MainActivity
import com.example.R
import com.example.ads.AdManager
import com.example.ads.BannerAdView
import com.example.audio.SoundManager
import com.example.game.Candy
import com.example.game.CandyType
import com.example.game.SpecialType
import com.example.ui.components.AccountProfileDialog
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.example.ui.components.AdminConsoleDialog
import com.example.ui.components.CandyView
import com.example.ui.components.LoginDialog
import com.example.ui.components.LuckyWheelDialog
import com.example.ui.components.PiggyBankDialog
import com.example.ui.components.SecurityStatusDialog
import com.example.ui.components.SettingsDialog
import com.example.ui.components.TopPlayersDialog
import com.example.ui.components.VipAndShopDialog
import com.example.ui.components.formatLeaderboardScore

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onAdventureClicked: () -> Unit,
    onQuickPlayClicked: (Int) -> Unit
) {
    val profile by viewModel.userProfile.collectAsState()
    val recentLoginHistory by viewModel.recentLoginHistory.collectAsState()
    val leaderboardState by viewModel.leaderboardState.collectAsState()
    val maxHighScore by viewModel.maxHighScore.collectAsState()
    val engagementState by com.example.game.PlayerEngagementManager.state.collectAsState()
    val ageState by com.example.compliance.AgeAssuranceManager.state.collectAsState()
    val smartState by com.example.intelligence.SmartGameIntelligenceEngine.uiState.collectAsState()
    var showDailyRewardDialog by remember { mutableStateOf(false) }
    var showLuckyWheelDialog by remember { mutableStateOf(false) }
    var showPiggyBankDialog by remember { mutableStateOf(false) }
    var showTopPlayersDialog by remember { mutableStateOf(false) }
    var showVipShopDialog by remember { mutableStateOf(false) }
    var showLoginDialog by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showAdminConsoleDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showNotificationRationaleDialog by remember { mutableStateOf(false) }
    var showOutOfLivesDialog by remember { mutableStateOf(false) }
    var shopInitialTab by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val activity = remember(context) {
        var cur: android.content.Context? = context
        while (cur is android.content.ContextWrapper) {
            if (cur is Activity) break
            cur = cur.baseContext
        }
        cur as? Activity
    }

    LaunchedEffect(Unit) {
        viewModel.syncLifeRegeneration(context)
    }

    LaunchedEffect(profile.highestUnlockedLevel) {
        if (profile.highestUnlockedLevel > 1 && !profile.hasAskedNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            showNotificationRationaleDialog = true
        }
    }

    LaunchedEffect(profile.musicEnabled) {
        if (profile.musicEnabled) {
            SoundManager.startMusic()
        } else {
            SoundManager.stopMusic()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "home_bounce")
    val logoBounce by infiniteTransition.animateFloat(
        initialValue = -8f,
        targetValue = 8f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bounce"
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF4FC3F7),
                        Color(0xFF9C6ADE),
                        Color(0xFFE040FB),
                        Color(0xFFFF6E9C)
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Full-bleed animated 3D backdrop (soaring dragon, 3D candy cottage, slithering snake, windmill & fireflies)
        com.example.ui.components.Animated3DHomeBackdrop(
            modifier = Modifier.fillMaxSize()
        )

        val isWideScreen = maxWidth >= 720.dp
        val isCompactHeight = maxHeight < 680.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Bar: Account Login/Profile & Anti-Cheat Shield & Sound/Music
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Account & Guest Profile Pill (tapping opens Profile Settings for both Guests & Signed-In players)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF1F1235).copy(alpha = 0.88f),
                    modifier = Modifier
                        .testTag("home_profile_button")
                        .clickable {
                            SoundManager.playButtonClick()
                            showAccountDialog = true
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = profile.avatarEmoji.ifBlank { "🍬" },
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        val flag = if (profile.countryCode.isNotBlank()) {
                            "${com.example.data.CountryCatalog.flagForCode(profile.countryCode)} "
                        } else {
                            ""
                        }
                        Text(
                            text = "$flag${profile.username.ifBlank { "Player" }}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!profile.isLoggedIn) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFFFD54F),
                                modifier = Modifier.clickable {
                                    SoundManager.playButtonClick()
                                    showLoginDialog = true
                                }
                            ) {
                                Text(
                                    text = "SIGN IN",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF3E2723),
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Admin Crown Badge (Visible ONLY to verified Owner/Administrator)
                    if (profile.isAdmin && com.example.auth.AdminAuthManager.isOwnerOrAdmin(profile.email)) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFFFFD700),
                            modifier = Modifier.clickable {
                                SoundManager.playButtonClick()
                                showAdminConsoleDialog = true
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("👑", fontSize = 13.sp)
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "ADMIN",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF3E2723)
                                )
                            }
                        }
                    }

                    // Sound, Music & Settings Toggles (48dp M3 touch targets)
                    IconButton(
                        onClick = { viewModel.toggleSound() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (profile.soundEnabled) Color(0xFF00E676) else Color.White.copy(alpha = 0.3f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (profile.soundEnabled) "🔊" else "🔇", fontSize = 14.sp)
                        }
                    }
                    IconButton(
                        onClick = { viewModel.toggleMusic() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (profile.musicEnabled) Color(0xFFFF4081) else Color.White.copy(alpha = 0.3f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (profile.musicEnabled) "🎵" else "🔕", fontSize = 14.sp)
                        }
                    }
                    IconButton(
                        onClick = {
                            SoundManager.playButtonClick()
                            showSettingsDialog = true
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("⚙️", fontSize = 14.sp)
                        }
                    }
                }
            }

            // Secondary Header: Lives, Coins, Diamonds
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Currency Pills (Lives with live 30:00 timer, Coins, Diamonds)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.example.ui.components.LiveLivesPill(
                        lives = profile.lives,
                        maxLives = profile.maxLives,
                        lastLifeUpdateMs = profile.lastLifeUpdate,
                        hasInfiniteLives = profile.hasInfiniteLives,
                        onLifeRegenBoundaryCrossed = { viewModel.syncLifeRegeneration(context) },
                        onClick = { showOutOfLivesDialog = true }
                    )

                    // Coins Pill
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.clickable {
                            SoundManager.playButtonClick()
                            shopInitialTab = 3
                            showVipShopDialog = true
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("🟡", fontSize = 15.sp)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${profile.coins}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFF57F17)
                            )
                        }
                    }

                    // Diamonds Pill
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF004D40),
                        modifier = Modifier.clickable {
                            SoundManager.playButtonClick()
                            shopInitialTab = 1
                            showVipShopDialog = true
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("💎", fontSize = 15.sp)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${profile.diamonds}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF18FFFF)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("+", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }

                // VIP Pass Button
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFFFFD54F),
                    modifier = Modifier.clickable {
                        SoundManager.playButtonClick()
                        shopInitialTab = 0
                        showVipShopDialog = true
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("👑", fontSize = 14.sp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (profile.isVipActive) "VIP ACTIVE" else "GET VIP",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF3E2723)
                        )
                    }
                }
            }

            // Prominent Home Live Heart Recharge Timer Card (auto-hidden when 5/5 full or VIP Infinite)
            com.example.ui.components.HomeLifeRechargeCard(
                profile = profile,
                activity = activity,
                onSyncLifeRegeneration = { viewModel.syncLifeRegeneration(context) },
                onWatchAdForOneLife = {
                    viewModel.addSingleLifeFromAd(context)
                    android.widget.Toast.makeText(
                        context,
                        "❤️ +1 Heart added! Ready to play!",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                },
                onOpenOutOfLivesDialog = { showOutOfLivesDialog = true },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )

            // Smart Engine V2.0 Returning Player Comeback Offer (24h / 3d / 7d, one claim per return event)
            com.example.ui.components.SmartComebackOfferCard(
                offer = smartState.activeComebackOffer,
                onClaim = {
                    viewModel.claimSmartComebackReward { title ->
                        SoundManager.playLevelWin()
                        android.widget.Toast.makeText(
                            context,
                            "🎁 Claimed: $title!",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onDismiss = {
                    com.example.intelligence.SmartGameIntelligenceEngine.dismissComebackBanner()
                },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )

            val heroShowcase: @Composable (Modifier) -> Unit = { heroMod ->
                Column(
                    modifier = heroMod,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Candy Wonderland Hero Banner Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 460.dp)
                            .height(if (isWideScreen) 150.dp else 115.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .border(2.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(22.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_candy_banner),
                            contentDescription = "Candy Kingdom Wonderland",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(modifier = Modifier.size(50.dp)) {
                                CandyView(candy = Candy(1, CandyType.Strawberry, SpecialType.RocketRow))
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Box(modifier = Modifier.size(64.dp)) {
                                CandyView(candy = Candy(2, CandyType.RainbowBomb, SpecialType.Rainbow))
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Box(modifier = Modifier.size(50.dp)) {
                                CandyView(candy = Candy(3, CandyType.Lemon, SpecialType.Bomb))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Bonbon Bloom Title
                    Text(
                        text = "BONBON BLOOM",
                        fontSize = if (isWideScreen) 44.sp else 40.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        letterSpacing = 2.sp,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFD54F),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(
                            text = "  SWEET PUZZLE  ",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF5D4037)
                        )
                    }
                }
            }

            val actionDeck: @Composable (Modifier) -> Unit = { deckMod ->
                Column(
                    modifier = deckMod,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                if (ageState.isSafeMinorMode) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF004D40).copy(alpha = 0.92f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF80CBC4)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_safe_minor_badge")
                            .clickable {
                                SoundManager.playButtonClick()
                                showSettingsDialog = true
                            }
                    ) {
                        Text(
                            text = "🛡️ Family-Safe Mode Active • Purchases, Wheel & Social Protected",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE0F2F1),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                // Returning-Player Comeback Gift Card
                if (engagementState.hasComebackGiftAvailable) {
                    Surface(
                        onClick = {
                            SoundManager.playLevelWin()
                            viewModel.claimComebackGift()
                            android.widget.Toast.makeText(context, "🎁 Welcome Back! +15 Coins & +1 Hammer added!", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF00695C),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFFFD54F)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_comeback_gift_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("🎁 WELCOME BACK GIFT!", fontSize = 13.sp, fontWeight = FontWeight.Black, color = Color(0xFFFFD54F))
                                Text("Tap to claim +15 🟡 & +1 🔨 Hammer!", fontSize = 11.sp, color = Color.White)
                            }
                            Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFFFD54F)) {
                                Text("CLAIM", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color(0xFF3E2723), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                            }
                        }
                    }
                } else if (engagementState.hasPendingStreakChest) {
                    Surface(
                        onClick = {
                            SoundManager.playLevelWin()
                            viewModel.claimWinStreakChest()
                            android.widget.Toast.makeText(context, "🔥 Win-Streak Chest Claimed: +25 Coins & +1 Hammer!", android.widget.Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF6A1B9A),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFFFD54F)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_streak_chest_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("🔥 ${engagementState.winStreak}-WIN STREAK CHEST READY!", fontSize = 13.sp, fontWeight = FontWeight.Black, color = Color(0xFFFFD54F))
                                Text("Claim +25 🟡 & +1 🔨 Hammer reward!", fontSize = 11.sp, color = Color.White)
                            }
                            Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFFFD54F)) {
                                Text("OPEN", fontSize = 11.sp, fontWeight = FontWeight.Black, color = Color(0xFF3E2723), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                            }
                        }
                    }
                }

                // Skill Rank Badge, Dynamic Multiplier & Optional Hard Mode 2x Toggle
                com.example.ui.components.SkillRankAndHardModeBar(
                    skillRank = engagementState.skillRank,
                    winStreak = engagementState.winStreak,
                    coinMultiplier = engagementState.currentCoinMultiplier,
                    hardModeEnabled = engagementState.hardModeEnabled,
                    onToggleHardMode = {
                        val enabled = viewModel.toggleHardMode()
                        val msg = if (enabled) {
                            "🔥 Hard Mode ON! Tougher boards for 2× Coin Rewards!"
                        } else {
                            "🍬 Standard Adaptive Mode restored!"
                        }
                        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                    }
                )

                // Quick Play Current Level Button
                Button(
                    onClick = {
                        SoundManager.playButtonClick()
                        val liveSnap = com.example.game.LifeRegenCalculator.compute(
                            currentLives = profile.lives,
                            maxLives = profile.maxLives,
                            lastLifeUpdateMs = profile.lastLifeUpdate,
                            hasInfiniteLives = profile.hasInfiniteLives
                        )
                        if (liveSnap.effectiveLives > 0 || liveSnap.hasInfiniteLives) {
                            onQuickPlayClicked(profile.highestUnlockedLevel)
                        } else {
                            showOutOfLivesDialog = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp),
                    shape = RoundedCornerShape(30.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp)
                ) {
                    val badgeSuffix = when {
                        engagementState.hardModeEnabled -> "  🔥2×"
                        engagementState.winStreak >= 2 -> "  🔥${engagementState.winStreak}"
                        else -> ""
                    }
                    Text(
                        text = "PLAY LEVEL ${profile.highestUnlockedLevel}$badgeSuffix ▶",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }

                // Adventure Map Button (1-1000 Levels)
                Button(
                    onClick = {
                        SoundManager.playButtonClick()
                        onAdventureClicked()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9100)),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                ) {
                    Text(
                        text = "🗺️ SAGA WORLD MAP (1–1,000 LEVELS)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                // Grid of 2 Glassmorphic Feature Cards: Lucky Wheel & Piggy Bank
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Lucky Wheel Card
                    Surface(
                        onClick = {
                            SoundManager.playButtonClick()
                            showLuckyWheelDialog = true
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(if (ageState.disableRandomizedWheel) "🎁" else "🎡", fontSize = 26.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (ageState.disableRandomizedWheel) "Daily Bonus" else "Lucky Wheel",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (profile.freeLuckySpinsCount > 0) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.2f),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                Text(
                                    text = when {
                                        ageState.disableRandomizedWheel -> "SAFE GIFT"
                                        profile.freeLuckySpinsCount > 0 -> "SPIN FREE"
                                        else -> "WATCH AD"
                                    },
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (profile.freeLuckySpinsCount > 0) Color(0xFF3E2723) else Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    // Piggy Bank Card
                    Surface(
                        onClick = {
                            SoundManager.playButtonClick()
                            showPiggyBankDialog = true
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("🐷", fontSize = 26.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Piggy Bank", fontSize = 13.sp, fontWeight = FontWeight.Black, color = Color.White)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFFF80AB),
                                modifier = Modifier.padding(top = 2.dp)
                            ) {
                                Text(
                                    text = "${profile.piggyBankCoins} 🟡",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF26123D),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Global Leaderboard: Top Players Card
                Surface(
                    onClick = {
                        SoundManager.playButtonClick()
                        showTopPlayersDialog = true
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White.copy(alpha = 0.16f),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFFFFD54F).copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lobby_top_players_card")
                ) {
                    val topSubtitle = when (val lb = leaderboardState) {
                        is LeaderboardUiState.Success -> {
                            val leader = lb.entries.firstOrNull()
                            when {
                                lb.currentUserRank != null && leader != null ->
                                    "🥇 ${leader.displayName} (${formatLeaderboardScore(leader.highestScore)}) • You #${lb.currentUserRank}"
                                leader != null ->
                                    "🥇 ${leader.displayName} • ${formatLeaderboardScore(leader.highestScore)} pts"
                                else -> "Be the first player to post a high score!"
                            }
                        }
                        is LeaderboardUiState.Loading -> "Loading global high scores..."
                        is LeaderboardUiState.Error -> "Tap to view & retry rankings"
                        is LeaderboardUiState.Unauthenticated -> {
                            if (maxHighScore > 0) {
                                "Your best: ${formatLeaderboardScore(maxHighScore.toLong())} pts • Sign in to rank"
                            } else {
                                "Global High Scores • Sign in with Google"
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("🏆", fontSize = 24.sp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "TOP PLAYERS",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFFFFD54F)
                                )
                                Text(
                                    text = topSubtitle,
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.92f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFFD54F)
                        ) {
                            Text(
                                text = "RANKS",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF3E2723),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Royal VIP Pass & Diamond Store Card
                Surface(
                    onClick = {
                        SoundManager.playButtonClick()
                        shopInitialTab = 0
                        showVipShopDialog = true
                    },
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 2.dp,
                            brush = Brush.horizontalGradient(
                                listOf(Color(0xFFFFD54F), Color(0xFFFF4081), Color(0xFF00E5FF))
                            ),
                            shape = RoundedCornerShape(22.dp)
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF4A148C), Color(0xFF6A1B9A), Color(0xFF311B92))
                                )
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Text("👑", fontSize = 24.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (profile.isVipActive) "ROYAL VIP ACTIVE 👑" else "ROYAL VIP HUB & STORE",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFFFD54F)
                                    )
                                    Text(
                                        text = if (profile.isVipActive) "♾️ Unlimited Lives & 2X Coins" else "Infinite Lives, 💎 Diamonds & Boosters",
                                        fontSize = 10.sp,
                                        color = Color.White.copy(alpha = 0.85f),
                                        maxLines = 1
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFFFD54F)
                            ) {
                                Text(
                                    text = if (profile.isVipActive) "PERKS" else "JOIN",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF311B92),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Watch Ad for Free Coins
                Button(
                    onClick = {
                        SoundManager.playButtonClick()
                        val act = activity ?: run {
                            var cur: android.content.Context? = context
                            while (cur is android.content.ContextWrapper) {
                                if (cur is Activity) return@run cur
                                cur = cur.baseContext
                            }
                            cur as? Activity
                        }
                        if (act != null) {
                            val adUnavailableMsg = context.getString(R.string.bonbon_ad_unavailable)
                            AdManager.showRewarded(
                                activity = act,
                                onRewardEarned = {
                                    viewModel.addCoins(5)
                                    SoundManager.playLevelWin()
                                },
                                onUnavailable = {
                                    android.widget.Toast.makeText(context, adUnavailableMsg, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            )
                        } else {
                            android.widget.Toast.makeText(context, "Cannot display ad: Activity not found", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },

                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF673AB7).copy(alpha = 0.85f))
                ) {
                    Text(
                        text = "📺 FREE COINS: WATCH AD (+5 🟡)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                }
            }

            if (isWideScreen) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    heroShowcase(
                        Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 8.dp)
                    )
                    actionDeck(
                        Modifier
                            .weight(1f)
                            .widthIn(max = 460.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 8.dp)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = if (isCompactHeight) Arrangement.Top else Arrangement.SpaceEvenly
                ) {
                    heroShowcase(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                    )
                    Spacer(modifier = Modifier.height(if (isCompactHeight) 14.dp else 10.dp))
                    actionDeck(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp)
                    )
                }
            }

            // Google AdMob Banner Ad
            BannerAdView(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 728.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        // Lucky Spin Wheel Dialog
        if (showLuckyWheelDialog) {
            LuckyWheelDialog(
                profile = profile,
                activity = activity,
                onDismiss = { showLuckyWheelDialog = false },
                onClaimReward = { prizeIdx, callback ->
                    viewModel.claimLuckyWheelReward(prizeIdx, callback)
                },
                onGrantFreeSpin = {
                    viewModel.grantFreeLuckySpin()
                }
            )
        }

        // Piggy Bank Dialog
        if (showPiggyBankDialog) {
            PiggyBankDialog(
                profile = profile,
                onDismiss = { showPiggyBankDialog = false },
                onSmash = { callback ->
                    viewModel.smashPiggyBank(callback)
                }
            )
        }

        // Daily Reward Dialog
        if (showDailyRewardDialog) {
            DailyRewardDialog(
                profile = profile,
                activity = activity,
                onDismiss = { showDailyRewardDialog = false },
                onClaim = { baseCoins, adBonusCoins ->
                    viewModel.claimDailyReward(baseCoins = baseCoins, extraAdCoins = adBonusCoins)
                    showDailyRewardDialog = false
                }
            )
        }

        // Royal VIP & Diamond Shop Dialog
        if (showVipShopDialog) {
            VipAndShopDialog(
                profile = profile,
                activity = activity,
                initialTab = shopInitialTab,
                onDismiss = { showVipShopDialog = false },
                onSubscribeVip = { days -> viewModel.subscribeVip(days) },
                onClaimVipDailyDiamonds = { viewModel.claimVipDailyDiamonds() },
                onBuyDiamondsPack = { dia, coins -> viewModel.buyDiamondsPack(dia, coins) },
                onBuyCoinsWithDiamonds = { coins, dia -> viewModel.buyCoinsWithDiamonds(coins, dia) },
                onBuyHighValueBooster = { booster, count, dia -> viewModel.buyHighValueBooster(booster, count, dia) },
                onActivateInfiniteLives = { hours, dia -> viewModel.activateInfiniteLives(hours, dia) },
                onBuyBoosterWithCoins = { booster, cost -> viewModel.buyBooster(booster, cost) },
                onGrantFreeReward = { booster -> viewModel.grantBoosterReward(booster, 1) },
                onAddFreeCoins = { amount -> viewModel.addCoins(amount) },
                onRefillLivesFree = { viewModel.refillLivesFree(context) },
                onRecordPurchase = { method, email -> viewModel.recordPurchase(method, email) }
            )
        }

        // Dedicated 5-Lives 30-Minute Timer & Out-of-Lives Popup
        if (showOutOfLivesDialog) {
            com.example.ui.components.OutOfLivesDialog(
                profile = profile,
                activity = activity,
                isSafeMinorMode = ageState.blockRealMoneyPurchases,
                onDismiss = { showOutOfLivesDialog = false },
                onWatchAdForOneLife = {
                    viewModel.addSingleLifeFromAd(context)
                    android.widget.Toast.makeText(context, "❤️ +1 Free Heart added!", android.widget.Toast.LENGTH_SHORT).show()
                },
                onRefillAllWithCoins = {
                    viewModel.refillLives(context)
                    android.widget.Toast.makeText(context, "❤️ All 5/5 Hearts Refilled!", android.widget.Toast.LENGTH_SHORT).show()
                },
                onOpenVipShop = {
                    shopInitialTab = 0
                    showVipShopDialog = true
                },
                onSyncLifeRegeneration = { viewModel.syncLifeRegeneration(context) }
            )
        }

        // Clean Login Dialog (Google Sign-In & Local Guest Mode)
        if (showLoginDialog) {
            LoginDialog(
                currentEmail = profile.email,
                onDismiss = { showLoginDialog = false },
                onLoginWithGoogle = { email, name, photoUrl, authUid ->
                    viewModel.loginWithGoogle(email, name, photoUrl, authUid)
                },
                onContinueAsGuest = {
                    showLoginDialog = false
                }
            )
        }

        // Player Account & Profile Settings Dialog (Guest & Signed-In)
        if (showAccountDialog) {
            AccountProfileDialog(
                profile = profile,
                loginHistory = recentLoginHistory,
                onDismiss = { showAccountDialog = false },
                onOpenLoginDialog = {
                    showAccountDialog = false
                    showLoginDialog = true
                },
                onOpenSecurityDialog = {
                    showAccountDialog = false
                    showSecurityDialog = true
                },
                onUpdateProfile = { newName, newCountry, newAvatar ->
                    viewModel.updatePlayerProfile(newName, newCountry, newAvatar)
                },
                onLogout = {
                    viewModel.logout(context)
                },
                onDeleteAccount = {
                    viewModel.deleteAccount { success, errorMsg ->
                        if (!success) {
                            android.widget.Toast.makeText(context, errorMsg ?: "Account deletion failed.", android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }
            )
        }

        // Anti-Cheat & Fair Play Security Guard Dialog
        if (showSecurityDialog) {
            SecurityStatusDialog(
                profile = profile,
                onDismiss = { showSecurityDialog = false },
                onClearSecurityAlert = {
                    viewModel.clearSecurityAlert()
                }
            )
        }

        // Settings, Audio, Privacy & Compliance Dialog
        if (showSettingsDialog) {
            SettingsDialog(
                profile = profile,
                activity = activity,
                onDismiss = { showSettingsDialog = false },
                onToggleSound = { viewModel.toggleSound() },
                onToggleMusic = { viewModel.toggleMusic() },
                onToggleHaptics = { viewModel.toggleHaptics(it) },
                onLanguageSelected = { viewModel.setLanguage(it) },
                onReplayGameplayTrail = {
                    com.example.game.PlayerEngagementManager.resetTutorialForReplay()
                    showSettingsDialog = false
                    onQuickPlayClicked(1)
                },
                onDeleteMyData = {
                    viewModel.deleteAccount { success, errorMsg ->
                        if (!success) {
                            android.widget.Toast.makeText(context, errorMsg ?: "Account deletion failed.", android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onSecretAdminUnlocked = if (com.example.BuildConfig.DEBUG) ({ viewModel.loginAsAdmin() }) else null,
                onSandboxAddCoins = if (com.example.BuildConfig.DEBUG) ({ viewModel.addCoins(5000) }) else null,
                onSandboxAddDiamonds = if (com.example.BuildConfig.DEBUG) ({ viewModel.addDiamonds(200) }) else null,
                onSandboxRefillLives = if (com.example.BuildConfig.DEBUG) ({ viewModel.refillLivesFree() }) else null,
                onSandboxGrantInfiniteLives = if (com.example.BuildConfig.DEBUG) ({ viewModel.grantInfiniteLives(2) }) else null,
                onSandboxGrantBoosters = if (com.example.BuildConfig.DEBUG) ({ viewModel.grantAllBoosters(5) }) else null,
                onSandboxUnlockAllLevels = if (com.example.BuildConfig.DEBUG) ({ viewModel.unlockLevels(1000) }) else null,
                onSandboxRemoveAds = if (com.example.BuildConfig.DEBUG) ({ viewModel.grantSandboxRemoveAds() }) else null,
                onSandboxGrantVip = if (com.example.BuildConfig.DEBUG) ({ viewModel.subscribeVip(7) }) else null
            )
        }

        // Educational Notification Permission Request Dialog (Android 13+ deferred after level 1)
        if (showNotificationRationaleDialog) {
            AlertDialog(
                onDismissRequest = {
                    showNotificationRationaleDialog = false
                    viewModel.markNotificationPermissionAsked()
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🌸 Stay in Full Bloom!", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF673AB7))
                    }
                },
                text = {
                    Text(
                        "Great job completing your first level! Enable notifications so we can alert you when your 5 hearts are fully refilled and your daily lucky spin is ready.",
                        fontSize = 13.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showNotificationRationaleDialog = false
                            viewModel.markNotificationPermissionAsked()
                            (activity as? MainActivity)?.requestPermissionLauncher?.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853))
                    ) {
                        Text("Turn On", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            showNotificationRationaleDialog = false
                            viewModel.markNotificationPermissionAsked()
                        }
                    ) {
                        Text("Not Now", color = Color.Gray)
                    }
                }
            )
        }

        // Top Players Global Leaderboard Dialog
        if (showTopPlayersDialog) {
            TopPlayersDialog(
                state = leaderboardState,
                profile = profile,
                localBestScore = maxHighScore.toLong(),
                onDismiss = { showTopPlayersDialog = false },
                onRefresh = { viewModel.refreshLeaderboard() },
                onSyncScore = { viewModel.syncPersonalBestToLeaderboard() },
                onLoginWithGoogle = { email, name, photoUrl, authUid ->
                    viewModel.loginWithGoogle(email, name, photoUrl, authUid)
                }
            )
        }

        // Master Administrator Console Dialog
        if (showAdminConsoleDialog) {
            AdminConsoleDialog(
                profile = profile,
                onDismiss = { showAdminConsoleDialog = false },
                onSetLevel = { lvl -> viewModel.unlockLevels(lvl) },
                onAddCoins = { amt -> viewModel.addCoins(amt) },
                onAddDiamonds = { amt -> viewModel.addDiamonds(amt) },
                onGrantAllBoosters = { count -> viewModel.grantAllBoosters(count) },
                onToggleInfiniteLives = { viewModel.grantInfiniteLives(24) },
                onClearSecurityAlert = { viewModel.clearSecurityAlert() },
                onSyncCloud = { /* automatically synced via repository */ },
                onOpenSmartDebugPanel = {
                    showAdminConsoleDialog = false
                    com.example.intelligence.SmartGameIntelligenceEngine.setDebugPanelVisible(
                        visible = true,
                        userEmail = profile.email
                    )
                },
                onLogoutAdmin = {
                    viewModel.logout(context)
                    showAdminConsoleDialog = false
                }
            )
        }
    }
}

@Composable
fun DailyRewardDialog(
    profile: com.example.data.UserProfile,
    activity: Activity?,
    onDismiss: () -> Unit,
    onClaim: (baseCoins: Int, adBonusCoins: Int) -> Unit
) {
    val today = remember { System.currentTimeMillis() / (24 * 60 * 60 * 1000L) }
    val alreadyClaimedToday = profile.lastDailyClaimDay >= today

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp).padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("DAILY REWARDS", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFD81B60))
                Text("Log in every day for sweet gifts!", fontSize = 14.sp, color = Color.Gray)

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    val dailyAmounts = listOf(3, 5, 10)
                    dailyAmounts.forEachIndexed { day, amount ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFFFF3E0),
                            modifier = Modifier.size(76.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text("Day ${day + 1}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                                Text(if (day == 2) "⭐" else "🟡", fontSize = 20.sp)
                                Text("+$amount", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF57F17))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Standard Claim (1x per UTC day)
                Button(
                    onClick = {
                        SoundManager.playLevelWin()
                        onClaim(5, 0)
                    },
                    enabled = !alreadyClaimedToday,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF00E676),
                        disabledContainerColor = Color(0xFFBDBDBD)
                    )
                ) {
                    Text(
                        text = if (alreadyClaimedToday) "CLAIMED TODAY ✓" else "CLAIM TODAY (+5 🟡)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Double / Bonus with Video Ad
                val adContext = LocalContext.current
                val adUnavailableMsg = adContext.getString(R.string.bonbon_ad_unavailable)
                Button(
                    onClick = {
                        SoundManager.playButtonClick()
                        val act = activity ?: com.example.auth.GoogleAuthManager.findActivity(adContext)
                        if (act != null) {
                            AdManager.showRewarded(
                                activity = act,
                                onRewardEarned = {
                                    SoundManager.playLevelWin()
                                    if (alreadyClaimedToday) {
                                        onClaim(0, 5)
                                    } else {
                                        onClaim(5, 5)
                                    }
                                },
                                onUnavailable = {
                                    android.widget.Toast.makeText(adContext, adUnavailableMsg, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            )
                        } else {
                            android.widget.Toast.makeText(adContext, adUnavailableMsg, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9100))
                ) {
                    Text(
                        text = if (alreadyClaimedToday) "📺 BONUS WITH AD! (+5 🟡)" else "📺 2X GIFT WITH AD! (+10 🟡)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}
