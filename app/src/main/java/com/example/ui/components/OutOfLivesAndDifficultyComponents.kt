package com.example.ui.components

import android.app.Activity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.ads.AdManager
import com.example.audio.SoundManager
import com.example.data.UserProfile
import com.example.game.DynamicDifficultyProfile
import com.example.game.DynamicDifficultyTier
import com.example.game.LifeRegenCalculator
import com.example.game.SkillRank
import kotlinx.coroutines.delay

/**
 * Live 1-second ticking Lives Pill for Home & World Map top bars.
 * Displays:
 * - "♾️ VIP" when infinite lives are active
 * - "5/5 FULL" when full
 * - "3/5 • 24:18" with live 30:00 countdown when recharging
 */
@Composable
fun LiveLivesPill(
    lives: Int,
    maxLives: Int = LifeRegenCalculator.MAX_LIVES,
    lastLifeUpdateMs: Long,
    hasInfiniteLives: Boolean,
    compact: Boolean = false,
    onLifeRegenBoundaryCrossed: () -> Unit = {},
    onClick: () -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastSyncedEffectiveLives by remember(lives, lastLifeUpdateMs) { mutableIntStateOf(lives) }

    LaunchedEffect(lives, maxLives, lastLifeUpdateMs, hasInfiniteLives) {
        nowMs = System.currentTimeMillis()
        if (!hasInfiniteLives && lives < maxLives) {
            while (true) {
                delay(1000L)
                nowMs = System.currentTimeMillis()
                val snap = LifeRegenCalculator.compute(
                    currentLives = lives,
                    maxLives = maxLives,
                    lastLifeUpdateMs = lastLifeUpdateMs,
                    nowMs = nowMs,
                    hasInfiniteLives = false
                )
                if (snap.effectiveLives > lastSyncedEffectiveLives) {
                    lastSyncedEffectiveLives = snap.effectiveLives
                    onLifeRegenBoundaryCrossed()
                }
            }
        }
    }

    val snapshot = remember(lives, maxLives, lastLifeUpdateMs, nowMs, hasInfiniteLives) {
        LifeRegenCalculator.compute(
            currentLives = lives,
            maxLives = maxLives,
            lastLifeUpdateMs = lastLifeUpdateMs,
            nowMs = nowMs,
            hasInfiniteLives = hasInfiniteLives
        )
    }

    val labelText = when {
        snapshot.hasInfiniteLives -> "♾️ VIP"
        snapshot.isFull -> "${snapshot.effectiveLives}/${snapshot.maxLives}"
        else -> "${snapshot.effectiveLives}/${snapshot.maxLives} • ${LifeRegenCalculator.formatMmSs(snapshot.msUntilNextLife)}"
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (!snapshot.hasInfiniteLives && snapshot.effectiveLives == 0) {
            Color(0xFFFFEBEE)
        } else {
            Color.White.copy(alpha = 0.94f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (!snapshot.hasInfiniteLives && snapshot.effectiveLives == 0) {
                Color(0xFFE53935)
            } else {
                Color(0xFFF8BBD0)
            }
        ),
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clickable {
                SoundManager.playButtonClick()
                onClick()
            }
            .testTag("lives_timer_pill")
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 5.dp else 6.dp
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (!snapshot.hasInfiniteLives && snapshot.effectiveLives == 0) "💔" else "❤️",
                fontSize = if (compact) 13.sp else 15.sp
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = labelText,
                fontSize = if (compact) 11.5.sp else 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (!snapshot.hasInfiniteLives && snapshot.effectiveLives == 0) {
                    Color(0xFFC62828)
                } else {
                    Color(0xFFD81B60)
                }
            )
        }
    }
}

/**
 * Prominent live 30:00 Heart Recharge Card displayed directly on HomeScreen
 * whenever the player's 5-life quota is NOT full (and VIP Infinite Lives is inactive).
 * Shows 5-heart visual meter, live MM:SS countdown, 30-min progress bar, Full 5/5 ETA,
 * and one-tap Watch Ad (+1 ❤️) and Refill actions.
 */
@Composable
fun HomeLifeRechargeCard(
    profile: UserProfile,
    activity: Activity?,
    onSyncLifeRegeneration: () -> Unit,
    onWatchAdForOneLife: () -> Unit,
    onOpenOutOfLivesDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastSyncedEffectiveLives by remember(profile.lives, profile.lastLifeUpdate) { mutableIntStateOf(profile.lives) }

    LaunchedEffect(profile.lives, profile.maxLives, profile.lastLifeUpdate, profile.hasInfiniteLives) {
        nowMs = System.currentTimeMillis()
        if (!profile.hasInfiniteLives && profile.lives < profile.maxLives) {
            while (true) {
                delay(1000L)
                nowMs = System.currentTimeMillis()
                val snap = LifeRegenCalculator.compute(
                    currentLives = profile.lives,
                    maxLives = profile.maxLives,
                    lastLifeUpdateMs = profile.lastLifeUpdate,
                    nowMs = nowMs,
                    hasInfiniteLives = false
                )
                if (snap.effectiveLives > lastSyncedEffectiveLives) {
                    lastSyncedEffectiveLives = snap.effectiveLives
                    onSyncLifeRegeneration()
                }
            }
        }
    }

    val snapshot = remember(profile.lives, profile.maxLives, profile.lastLifeUpdate, nowMs, profile.hasInfiniteLives) {
        LifeRegenCalculator.compute(
            currentLives = profile.lives,
            maxLives = profile.maxLives,
            lastLifeUpdateMs = profile.lastLifeUpdate,
            nowMs = nowMs,
            hasInfiniteLives = profile.hasInfiniteLives
        )
    }

    // Only show when quota is not full and not VIP infinite
    if (snapshot.hasInfiniteLives || snapshot.isFull) return

    val context = LocalContext.current
    val adUnavailableMsg = context.getString(R.string.bonbon_ad_unavailable)

    Surface(
        onClick = {
            SoundManager.playButtonClick()
            onOpenOutOfLivesDialog()
        },
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF4A0E2E).copy(alpha = 0.88f),
        border = BorderStroke(
            width = 1.5.dp,
            color = if (snapshot.effectiveLives == 0) Color(0xFFFF5252) else Color(0xFFFF80AB)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_life_recharge_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    repeat(snapshot.maxLives) { idx ->
                        Text(
                            text = if (idx < snapshot.effectiveLives) "❤️" else "🤍",
                            fontSize = 15.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${snapshot.effectiveLives}/${snapshot.maxLives}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFFFFCDD2)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (snapshot.effectiveLives == 0) Color(0xFFD50000) else Color(0xFFC2185B)
                ) {
                    Text(
                        text = "⏱️ Next ❤️ ${LifeRegenCalculator.formatMmSs(snapshot.msUntilNextLife)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFFFFF59D),
                        modifier = Modifier
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                            .testTag("home_life_recharge_countdown")
                    )
                }
            }

            // Smooth 30-minute recharge progress bar
            androidx.compose.material3.LinearProgressIndicator(
                progress = { snapshot.currentHeartProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = Color(0xFFFF4081),
                trackColor = Color.White.copy(alpha = 0.20f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Full 5/5 in ${LifeRegenCalculator.formatFullDuration(snapshot.msUntilFullLives)} • 🔔 Alert on",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFF8BBD0),
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        onClick = {
                            val act = activity ?: com.example.auth.GoogleAuthManager.findActivity(context)
                            if (act != null) {
                                AdManager.showRewarded(
                                    activity = act,
                                    onRewardEarned = {
                                        SoundManager.playLevelWin()
                                        onWatchAdForOneLife()
                                    },
                                    onUnavailable = {
                                        android.widget.Toast.makeText(context, adUnavailableMsg, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                )
                            } else {
                                android.widget.Toast.makeText(context, adUnavailableMsg, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF7B1FA2),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .testTag("home_life_card_watch_ad")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "📺 +1 ❤️",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFFFD54F)
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            SoundManager.playButtonClick()
                            onOpenOutOfLivesDialog()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFF9100),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .testTag("home_life_card_refill")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "🪙 Refill",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dedicated Hearts Status & Out-of-Lives Popup showing:
 * - Visual 5-heart meter
 * - Live 30:00 countdown to next heart + total time until 5/5 full
 * - Watch Rewarded Ad for +1 Free Heart
 * - Refill All 5 Hearts for 100 Earned Coins
 * - Optional VIP Infinite Lives shortcut (respects Safe Minor Mode)
 */
@Composable
fun OutOfLivesDialog(
    profile: UserProfile,
    activity: Activity?,
    isSafeMinorMode: Boolean = false,
    onDismiss: () -> Unit,
    onWatchAdForOneLife: () -> Unit,
    onRefillAllWithCoins: () -> Unit,
    onOpenVipShop: () -> Unit,
    onSyncLifeRegeneration: () -> Unit = {}
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastSyncedEffectiveLives by remember(profile.lives, profile.lastLifeUpdate) { mutableIntStateOf(profile.lives) }
    LaunchedEffect(profile.lives, profile.maxLives, profile.lastLifeUpdate, profile.hasInfiniteLives) {
        nowMs = System.currentTimeMillis()
        if (!profile.hasInfiniteLives && profile.lives < profile.maxLives) {
            while (true) {
                delay(1000L)
                nowMs = System.currentTimeMillis()
                val snap = LifeRegenCalculator.compute(
                    currentLives = profile.lives,
                    maxLives = profile.maxLives,
                    lastLifeUpdateMs = profile.lastLifeUpdate,
                    nowMs = nowMs,
                    hasInfiniteLives = false
                )
                if (snap.effectiveLives > lastSyncedEffectiveLives) {
                    lastSyncedEffectiveLives = snap.effectiveLives
                    onSyncLifeRegeneration()
                }
            }
        }
    }

    val snapshot = remember(profile.lives, profile.maxLives, profile.lastLifeUpdate, nowMs, profile.hasInfiniteLives) {
        LifeRegenCalculator.compute(
            currentLives = profile.lives,
            maxLives = profile.maxLives,
            lastLifeUpdateMs = profile.lastLifeUpdate,
            nowMs = nowMs,
            hasInfiniteLives = profile.hasInfiniteLives
        )
    }

    val context = LocalContext.current
    val adUnavailableMsg = context.getString(R.string.bonbon_ad_unavailable)

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(12.dp)
                .testTag("out_of_lives_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = when {
                        snapshot.hasInfiniteLives -> "♾️ VIP INFINITE HEARTS"
                        snapshot.effectiveLives == 0 -> "💔 OUT OF LIVES!"
                        snapshot.isFull -> "❤️ HEARTS FULL (5/5)"
                        else -> "❤️ HEARTS RECHARGING"
                    },
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFD81B60),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "You only lose a heart if you fail or quit mid-level.\n1 ❤️ recharges automatically every 30 minutes!",
                    fontSize = 12.sp,
                    color = Color(0xFF6D4C41),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(14.dp))

                // 5-Heart Visual Meter
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(snapshot.maxLives) { idx ->
                        val filled = snapshot.hasInfiniteLives || idx < snapshot.effectiveLives
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filled) Color(0xFFFFEBEE) else Color(0xFFF5F5F5)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (filled) "❤️" else "🤍",
                                fontSize = 22.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Countdown Panel
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFFCE4EC),
                    border = BorderStroke(1.dp, Color(0xFFF48FB1)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (snapshot.hasInfiniteLives) {
                            Text(
                                text = "♾️ Unlimited Lives Active",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF880E4F)
                            )
                        } else if (snapshot.isFull) {
                            Text(
                                text = "✨ All 5/5 Hearts Ready to Play!",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF2E7D32)
                            )
                        } else {
                            Text(
                                text = "Next ❤️ in ${LifeRegenCalculator.formatMmSs(snapshot.msUntilNextLife)}",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFC2185B),
                                modifier = Modifier.testTag("out_of_lives_next_timer")
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Full 5/5 Hearts in ${LifeRegenCalculator.formatFullDuration(snapshot.msUntilFullLives)} • Notification armed 🔔",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF6A1B9A),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                if (!snapshot.isFull && !snapshot.hasInfiniteLives) {
                    Spacer(modifier = Modifier.height(16.dp))

                    // Watch Ad for +1 Free Heart
                    Button(
                        onClick = {
                            val act = activity ?: com.example.auth.GoogleAuthManager.findActivity(context)
                            if (act != null) {
                                AdManager.showRewarded(
                                    activity = act,
                                    onRewardEarned = {
                                        SoundManager.playLevelWin()
                                        onWatchAdForOneLife()
                                    },
                                    onUnavailable = {
                                        android.widget.Toast.makeText(context, adUnavailableMsg, android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                )
                            } else {
                                android.widget.Toast.makeText(context, adUnavailableMsg, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("out_of_lives_watch_ad_button"),
                        shape = RoundedCornerShape(25.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A))
                    ) {
                        Text(
                            text = "📺 Watch Ad: +1 Free Heart ❤️",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFFD54F)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Refill All 5 Hearts with 100 Coins
                    val hasEnoughCoins = profile.coins >= 100
                    Button(
                        onClick = {
                            if (hasEnoughCoins) {
                                SoundManager.playLevelWin()
                                onRefillAllWithCoins()
                                onDismiss()
                            } else {
                                android.widget.Toast.makeText(
                                    context,
                                    "Need 100 Coins (you have ${profile.coins} 🟡)",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("out_of_lives_coin_refill_button"),
                        shape = RoundedCornerShape(25.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (hasEnoughCoins) Color(0xFFFF9100) else Color(0xFFBDBDBD)
                        )
                    ) {
                        Text(
                            text = if (hasEnoughCoins) {
                                "🪙 Refill All 5 ❤️ (100 Coins)"
                            } else {
                                "🪙 Refill All 5 ❤️ (Need 100 🟡 • Have ${profile.coins})"
                            },
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }

                    if (!isSafeMinorMode) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenVipShop()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("out_of_lives_vip_button"),
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.5.dp, Color(0xFFFFB300))
                        ) {
                            Text(
                                text = "👑 Unlock Infinite Hearts with VIP",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE65100)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("out_of_lives_close_button"),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Text(
                        text = if (snapshot.effectiveLives > 0 || snapshot.hasInfiniteLives) "Continue" else "Close",
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF5D4037)
                    )
                }
            }
        }
    }
}

/**
 * Compact Skill Rank badge + Dynamic Coin Multiplier + Hard Mode 2× Toggle Bar
 * designed for both HomeScreen and WorldMapScreen.
 */
@Composable
fun SkillRankAndHardModeBar(
    skillRank: SkillRank,
    winStreak: Int,
    coinMultiplier: Float,
    hardModeEnabled: Boolean,
    onToggleHardMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Dynamic Skill Rank & Streak Multiplier Pill
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.Black.copy(alpha = 0.28f),
            border = BorderStroke(1.dp, Color(skillRank.accentHex).copy(alpha = 0.75f)),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .testTag("skill_rank_badge")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(skillRank.emoji, fontSize = 15.sp)
                    Spacer(modifier = Modifier.width(5.dp))
                    Column {
                        Text(
                            text = skillRank.title,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1
                        )
                        val multStr = if (coinMultiplier > 1.0f) {
                            "${"%.2f".format(coinMultiplier).trimEnd('0').trimEnd('.')}× Coins"
                        } else {
                            "1× Coins"
                        }
                        val streakPart = if (winStreak >= 2) " • 🔥$winStreak" else ""
                        Text(
                            text = "$multStr$streakPart",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFFD54F),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Optional Hard Mode Toggle (2x Coin Rewards)
        Surface(
            onClick = {
                SoundManager.playButtonClick()
                onToggleHardMode()
            },
            shape = RoundedCornerShape(18.dp),
            color = if (hardModeEnabled) Color(0xFFD84315) else Color.White.copy(alpha = 0.16f),
            border = BorderStroke(
                width = if (hardModeEnabled) 1.5.dp else 1.dp,
                color = if (hardModeEnabled) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.4f)
            ),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("hard_mode_toggle_chip")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (hardModeEnabled) "🔥" else "⚡", fontSize = 14.sp)
                Spacer(modifier = Modifier.width(5.dp))
                Column {
                    Text(
                        text = if (hardModeEnabled) "HARD ON" else "HARD MODE",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                        color = if (hardModeEnabled) Color(0xFFFFD54F) else Color.White
                    )
                    Text(
                        text = "2× Coins",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }
        }
    }
}

/**
 * Confirmation modal shown when quitting mid-level after making at least 1 move.
 * Prevents accidental heart loss while clearly stating the 1-heart forfeit rule.
 */
@Composable
fun QuitLevelConfirmDialog(
    hasInfiniteLives: Boolean,
    currentLives: Int,
    onKeepPlaying: () -> Unit,
    onConfirmQuit: () -> Unit
) {
    Dialog(onDismissRequest = onKeepPlaying) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .padding(14.dp)
                .testTag("quit_level_confirm_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (hasInfiniteLives) "Leave Level?" else "Leave Level? Lose 1 ❤️",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFD32F2F),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (hasInfiniteLives) {
                        "Your current board progress will be lost (VIP Infinite Lives protects your hearts)."
                    } else {
                        "Quitting mid-level after making a move costs 1 ❤️ (${(currentLives - 1).coerceAtLeast(0)}/5 remaining) and resets your win streak. Hearts recharge every 30:00!"
                    },
                    fontSize = 13.sp,
                    color = Color(0xFF5D4037),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onKeepPlaying,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("quit_dialog_keep_playing"),
                    shape = RoundedCornerShape(25.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853))
                ) {
                    Text(
                        text = "Keep Playing 🍬",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onConfirmQuit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("quit_dialog_confirm_quit"),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.5.dp, Color(0xFFE53935))
                ) {
                    Text(
                        text = if (hasInfiniteLives) "Quit to Map" else "Quit (-1 ❤️)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFFD32F2F)
                    )
                }
            }
        }
    }
}

/**
 * In-game Dynamic Difficulty status pill (Boss Challenge, Hard Mode 2×, Hot Streak, Rising Heat).
 */
@Composable
fun DynamicDifficultyBanner(
    profile: DynamicDifficultyProfile,
    modifier: Modifier = Modifier
) {
    if (profile.badgeText.isBlank()) return

    val reducedMotion = com.example.util.DeviceCapability.isReducedMotionEnabled
    val isPulsingTier = (profile.tier == DynamicDifficultyTier.SuddenDeathBoss ||
        profile.tier == DynamicDifficultyTier.HardModeChallenge) && !reducedMotion

    val scale = if (isPulsingTier) {
        val transition = rememberInfiniteTransition(label = "boss_banner_pulse")
        val anim by transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.025f,
            animationSpec = infiniteRepeatable(
                animation = tween(850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "banner_scale"
        )
        anim
    } else {
        1.0f
    }

    val gradientColors = when (profile.tier) {
        DynamicDifficultyTier.HardModeChallenge -> listOf(Color(0xFFD84315), Color(0xFFB71C1C))
        DynamicDifficultyTier.SuddenDeathBoss -> listOf(Color(0xFF6A1B9A), Color(0xFFC2185B))
        DynamicDifficultyTier.HotStreak -> listOf(Color(0xFFE65100), Color(0xFFFF8F00))
        DynamicDifficultyTier.RisingHeat -> listOf(Color(0xFF00838F), Color(0xFF1565C0))
        DynamicDifficultyTier.MercyRelief -> listOf(Color(0xFF00695C), Color(0xFF2E7D32))
        DynamicDifficultyTier.Balanced -> listOf(Color(0xFF455A64), Color(0xFF37474F))
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color(0xFFFFD54F).copy(alpha = 0.85f)),
        color = Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .testTag("dynamic_difficulty_banner")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(gradientColors))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = profile.badgeText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFFFFF8E1),
                textAlign = TextAlign.Center
            )
        }
    }
}
