package com.example.ui.components

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ads.AdManager
import com.example.audio.SoundManager
import com.example.data.UserProfile
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class WheelPrize(
    val name: String,
    val emoji: String,
    val color: Color
)

@Composable
fun LuckyWheelDialog(
    profile: UserProfile,
    activity: Activity?,
    onDismiss: () -> Unit,
    onClaimReward: (Int, (Pair<String, Int>) -> Unit) -> Unit,
    onGrantFreeSpin: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val resolvedActivity = remember(activity, context) {
        activity ?: run {
            var cur: android.content.Context? = context
            while (cur is android.content.ContextWrapper) {
                if (cur is Activity) return@run cur
                cur = cur.baseContext
            }
            null
        }
    }

    val coroutineScope = rememberCoroutineScope()
    var isSpinning by remember { mutableStateOf(false) }
    var wonRewardText by remember { mutableStateOf<String?>(null) }
    val rotationAngle = remember { Animatable(0f) }
    val isAdLoading by AdManager.isAdLoading.collectAsState()
    val ageState by com.example.compliance.AgeAssuranceManager.state.collectAsState()

    val prizes = remember {
        listOf(
            WheelPrize("3 Coins", "🟡", Color(0xFFFFD54F)),
            WheelPrize("1 Diamond", "💎", Color(0xFF40C4FF)),
            WheelPrize("Hammer", "🔨", Color(0xFFFF5252)),
            WheelPrize("+1 Move", "🔄", Color(0xFF69F0AE)),
            WheelPrize("8 Coins", "💰", Color(0xFFFFB300)),
            WheelPrize("Color Blast", "💥", Color(0xFFE040FB)),
            WheelPrize("15m Inf Lives", "♾️", Color(0xFFFF4081)),
            WheelPrize("Shuffle", "🔀", Color(0xFF7C4DFF))
        )
    }

    val canSpinFree = profile.freeLuckySpinsCount > 0

    Dialog(onDismissRequest = { if (!isSpinning) onDismiss() }) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF211438).copy(alpha = 0.96f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .border(
                    width = 2.dp,
                    brush = Brush.linearGradient(listOf(Color(0xFFFFD700), Color(0xFFFF4081))),
                    shape = RoundedCornerShape(28.dp)
                )
                .padding(4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (ageState.disableRandomizedWheel) "🎁 DAILY SAFE BONUS" else "🎡 LUCKY BONBON WHEEL",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFFFD54F)
                        )
                        Text(
                            text = when {
                                ageState.disableRandomizedWheel -> "Family-Safe Mode: Guaranteed fixed reward (no random spin)"
                                canSpinFree -> "Free Daily Spin Ready!"
                                else -> "Watch Ad for Extra Spin (No real money)"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        IconButton(
                            onClick = { if (!isSpinning) onDismiss() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Text("✕", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }

                // Prominent Player Coins & Gems Balance Section
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF140B22),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFFFD54F)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("🟡", fontSize = 18.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text("YOUR COINS", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD54F).copy(alpha = 0.8f))
                                Text("${profile.coins}", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFFD54F))
                            }
                        }
                        Box(modifier = Modifier.width(1.dp).height(24.dp).background(Color.White.copy(alpha = 0.2f)))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("💎", fontSize = 18.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text("YOUR GEMS", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF80D8FF).copy(alpha = 0.8f))
                                Text("${profile.diamonds}", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF80D8FF))
                            }
                        }
                    }
                }

                if (ageState.disableRandomizedWheel) {
                    // Deterministic Safe Bonus (Brazil Digital ECA & minor protection: zero randomized loot/wheel mechanics)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF004D40).copy(alpha = 0.85f),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF80CBC4)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("🛡️🎁", fontSize = 40.sp)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Guaranteed +3 Candy Coins",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFFFD54F)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Randomized prize wheels are disabled in Family-Safe Mode. You always know your exact reward upfront!",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.9f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    wonRewardText?.let { reward ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFFFFD54F).copy(alpha = 0.2f))
                                .border(1.dp, Color(0xFFFFD54F), RoundedCornerShape(14.dp))
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "🎉 Claimed: $reward!",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFFFFD54F)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    if (canSpinFree) {
                        Button(
                            onClick = {
                                SoundManager.playLevelWin()
                                // Deterministic index 0 -> guaranteed 3 Coins (no RNG)
                                onClaimReward(0) { result ->
                                    wonRewardText = "${result.first} (🟡)"
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853))
                        ) {
                            Text("🎁 CLAIM GUARANTEED +3 🟡 (${profile.freeLuckySpinsCount})", fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                    } else {
                        Button(
                            onClick = {
                                if (!isAdLoading) {
                                    val act = resolvedActivity ?: com.example.auth.GoogleAuthManager.findActivity(context)
                                    val unavailableMsg = context.getString(com.example.R.string.bonbon_ad_unavailable)
                                    if (act != null) {
                                        AdManager.showRewarded(
                                            activity = act,
                                            onRewardEarned = {
                                                onGrantFreeSpin()
                                                onClaimReward(0) { result ->
                                                    SoundManager.playLevelWin()
                                                    wonRewardText = "${result.first} (🟡)"
                                                }
                                            },
                                            onUnavailable = {
                                                android.widget.Toast.makeText(context, unavailableMsg, android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C4DFF))
                        ) {
                            Text("📺 WATCH AD FOR GUARANTEED +3 🟡", fontSize = 13.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    return@Column
                }

                // Wheel Container with Top Pointer
                Box(
                    modifier = Modifier.size(230.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Rotating Wheel
                    Canvas(
                        modifier = Modifier
                            .size(215.dp)
                            .rotate(rotationAngle.value)
                    ) {
                        val radius = size.width / 2f
                        val center = Offset(radius, radius)
                        val wedgeAngle = 360f / prizes.size

                        for (i in prizes.indices) {
                            val startAngle = i * wedgeAngle - 90f - (wedgeAngle / 2f)
                            drawArc(
                                color = prizes[i].color,
                                startAngle = startAngle,
                                sweepAngle = wedgeAngle,
                                useCenter = true,
                                size = Size(size.width, size.height),
                                topLeft = Offset.Zero
                            )

                            // Wedge border
                            drawArc(
                                color = Color.White.copy(alpha = 0.45f),
                                startAngle = startAngle,
                                sweepAngle = wedgeAngle,
                                useCenter = true,
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }

                        // Outer ring glow
                        drawCircle(
                            color = Color(0xFFFFD700),
                            radius = radius,
                            style = Stroke(width = 5.dp.toPx())
                        )

                        // Center hub
                        drawCircle(
                            color = Color(0xFF211438),
                            radius = 28.dp.toPx()
                        )
                        drawCircle(
                            color = Color(0xFFFF4081),
                            radius = 20.dp.toPx()
                        )

                        // Draw Emoji and Prize labels on each slice
                        drawIntoCanvas { canvas ->
                            val nativeCanvas = canvas.nativeCanvas
                            val textPaint = android.graphics.Paint().apply {
                                color = android.graphics.Color.WHITE
                                textSize = 9.sp.toPx()
                                isFakeBoldText = true
                                textAlign = android.graphics.Paint.Align.CENTER
                                setShadowLayer(4f, 0f, 2f, android.graphics.Color.BLACK)
                            }
                            val emojiPaint = android.graphics.Paint().apply {
                                textSize = 15.sp.toPx()
                                textAlign = android.graphics.Paint.Align.CENTER
                            }

                            for (i in prizes.indices) {
                                val midAngle = i * wedgeAngle - 90f
                                val rad = Math.toRadians(midAngle.toDouble())
                                val dist = radius * 0.65f
                                val cx = (radius + dist * cos(rad)).toFloat()
                                val cy = (radius + dist * sin(rad)).toFloat()

                                nativeCanvas.save()
                                nativeCanvas.rotate(midAngle + 90f, cx, cy)
                                nativeCanvas.drawText(prizes[i].emoji, cx, cy - 2f, emojiPaint)
                                nativeCanvas.drawText(prizes[i].name.split(" ").firstOrNull() ?: "", cx, cy + 14f, textPaint)
                                nativeCanvas.restore()
                            }
                        }
                    }

                    // Static Top Needle Pointer pointing down into the wheel
                    Canvas(
                        modifier = Modifier
                            .size(30.dp)
                            .align(Alignment.TopCenter)
                    ) {
                        val path = Path().apply {
                            moveTo(size.width / 2f, size.height)
                            lineTo(0f, 0f)
                            lineTo(size.width, 0f)
                            close()
                        }
                        drawPath(path, color = Color(0xFFFFD700))
                        drawPath(path, color = Color(0xFFD50000), style = Stroke(width = 2.dp.toPx()))
                    }

                    // Center Star Icon
                    Text(
                        text = "⭐",
                        fontSize = 18.sp,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                // Prizes Grid Summary (Coins & Items clearly visible)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🟡 3 Coins", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD54F))
                        Text("💰 8 Coins", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFB300))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("💎 1 Gem", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF40C4FF))
                        Text("🔨 Hammer", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF5252))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🔄 +1 Move", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF69F0AE))
                        Text("💥 Blast", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE040FB))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("♾️ 15m Lives", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF4081))
                        Text("🔀 Shuffle", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7C4DFF))
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Result announcement
                wonRewardText?.let { reward ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFFFD54F).copy(alpha = 0.2f))
                            .border(1.dp, Color(0xFFFFD54F), RoundedCornerShape(14.dp))
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🎉 Won: $reward!",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFFFD54F)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Action Buttons
                val startSpin = {
                    if (!isSpinning) {
                        isSpinning = true
                        wonRewardText = null
                        SoundManager.playButtonClick()
                        coroutineScope.launch {
                            // Weighted spin matching the transparent drop odds table
                            val roll = Random.nextInt(100)
                            val prizeIdx = when {
                                roll < 30 -> 0 // 3 Coins (30%)
                                roll < 35 -> 1 // 1 Diamond (5% rare!)
                                roll < 50 -> 2 // Hammer (15%)
                                roll < 65 -> 3 // +1 Move (15%)
                                roll < 75 -> 4 // 8 Coins (10%)
                                roll < 85 -> 5 // Color Blast (10%)
                                roll < 95 -> 6 // 15m Inf Lives (10%)
                                else -> 7      // Shuffle (5%)
                            }
                            val extraFullSpins = 5 + Random.nextInt(3)
                            val targetAngle = (extraFullSpins * 360f) + (prizeIdx * 45f)
                            
                            rotationAngle.animateTo(
                                targetValue = targetAngle,
                                animationSpec = tween(
                                    durationMillis = 3500,
                                    easing = FastOutSlowInEasing
                                )
                            )

                            // Grant reward
                            onClaimReward(prizeIdx) { result ->
                                SoundManager.playLevelWin()
                                wonRewardText = "${result.first} (${prizes[prizeIdx].emoji})"
                                isSpinning = false
                            }
                        }
                    }
                }

                // Drop Odds Disclosure
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        Text(
                            text = "🎁 Transparent Drop Odds:",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFFD54F)
                        )
                        Text(
                            text = "3 Coins: 30% • 1 Gem: 5% • Hammer: 15% • +1 Move: 15% • 8 Coins: 10% • Color Blast: 10% • 15m Inf Lives: 10% • Shuffle: 5%",
                            fontSize = 8.5.sp,
                            color = Color.White.copy(alpha = 0.75f),
                            lineHeight = 11.sp
                        )
                    }
                }

                if (canSpinFree) {
                    Button(
                        onClick = startSpin,
                        enabled = !isSpinning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFF4081),
                            disabledContainerColor = Color.Gray
                        )
                    ) {
                        Text(
                            text = if (isSpinning) "SPINNING... 🌀" else "FREE SPIN (${profile.freeLuckySpinsCount}) 🎲",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                    }
                } else {
                    Button(
                        onClick = {
                            if (!isSpinning && !isAdLoading) {
                                val act = resolvedActivity ?: com.example.auth.GoogleAuthManager.findActivity(context)
                                val unavailableMsg = context.getString(com.example.R.string.bonbon_ad_unavailable)
                                if (act != null) {
                                    AdManager.showRewarded(
                                        activity = act,
                                        onRewardEarned = {
                                            onGrantFreeSpin()
                                            startSpin()
                                        },
                                        onUnavailable = {
                                            android.widget.Toast.makeText(context, unavailableMsg, android.widget.Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                } else {
                                    android.widget.Toast.makeText(context, unavailableMsg, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isSpinning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF7C4DFF),
                            disabledContainerColor = Color.Gray
                        )
                    ) {
                        if (isAdLoading) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("LOADING AD... 🎬", fontSize = 14.sp, fontWeight = FontWeight.Black, color = Color.White)
                            }
                        } else {
                            Text(
                                text = if (isSpinning) "SPINNING... 🌀" else "📺 WATCH AD FOR EXTRA SPIN",
                                fontSize = 14.sp,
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
