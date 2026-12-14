package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.BoosterType
import com.example.game.GridPosition
import com.example.game.TutorialTrailStage
import com.example.util.DeviceCapability
import kotlin.math.PI
import kotlin.math.sin

/**
 * Compact coaching header pill for the universal 2-level Play & All-6-Powers Trail
 * with a 48dp-accessible Skip Trail control and dynamic guidance when a free power is armed.
 */
@Composable
fun GameplayTrailBanner(
    stage: TutorialTrailStage,
    activeBooster: BoosterType,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPowerArmed = stage.requiredBooster != null && activeBooster == stage.requiredBooster
    val isPowerStep = stage.requiredBooster != null

    val (stepBadge, title, subtitle) = when (stage) {
        TutorialTrailStage.MatchBasicsSwipe -> Triple(
            "STEP 1/8 • PLAY",
            "Swipe to Match 3 Candies!",
            "Follow the glowing hand trail on the board below."
        )
        TutorialTrailStage.SpecialCandyTip -> Triple(
            "STEP 2/8 • COMBO",
            "Match 4+ or Fire Special Candy!",
            "4-in-a-row creates Striped Line Blasts; T/L shapes create Bombs."
        )
        TutorialTrailStage.PowerHammer -> if (isPowerArmed) {
            Triple(
                "STEP 3/8 • FREE POWER",
                "Tap the Highlighted Candy to Smash!",
                "Hammer smashes any single candy, ice, or chocolate tile."
            )
        } else {
            Triple(
                "STEP 3/8 • FREE POWER",
                "Try 🔨 Hammer Power (FREE)!",
                "Tap the glowing 🔨 Hammer button in the bottom bar below."
            )
        }
        TutorialTrailStage.PowerShuffle -> Triple(
            "STEP 4/8 • FREE POWER",
            "Try 🔄 Shuffle Power (FREE)!",
            "Tap the glowing 🔄 Shuffle button below to rearrange the board."
        )
        TutorialTrailStage.PowerColorBlast -> if (isPowerArmed) {
            Triple(
                "STEP 5/8 • FREE POWER",
                "Tap Any Highlighted Candy to Blast Its Color!",
                "Color Blast clears every candy of that exact color at once."
            )
        } else {
            Triple(
                "STEP 5/8 • FREE POWER",
                "Try 🌈 Color Blast Power (FREE)!",
                "Tap the glowing 🌈 Color button in the bottom bar below."
            )
        }
        TutorialTrailStage.PowerMagicWand -> if (isPowerArmed) {
            Triple(
                "STEP 6/8 • SUPER POWER",
                "Tap the Highlighted Cluster to Transform!",
                "Magic Wand turns a 3×3 zone into a Rainbow Bomb & Specials!"
            )
        } else {
            Triple(
                "STEP 6/8 • SUPER POWER",
                "Try 🪄 Magic Wand Power (FREE)!",
                "Tap the glowing 🪄 Wand button in the bottom bar below."
            )
        }
        TutorialTrailStage.PowerCosmicBlast -> Triple(
            "STEP 7/8 • SUPER POWER",
            "Try 🌌 Cosmic Blast Power (FREE)!",
            "Tap the glowing 🌌 Cosmic button below for a full-board shockwave!"
        )
        TutorialTrailStage.PowerExtraMoves -> Triple(
            "STEP 8/8 • FREE POWER",
            "Try ➕ +5 Extra Moves (FREE)!",
            "Tap the glowing ➕ +5 button below to boost your move counter."
        )
        TutorialTrailStage.Part1CompleteWaitNextLevel,
        TutorialTrailStage.Completed -> return
    }

    val badgeBg = if (isPowerStep) Color(0xFF00E676) else Color(0xFFFFD54F)
    val borderColor = if (isPowerArmed) Color(0xFF00E5FF) else if (isPowerStep) Color(0xFF00E676) else Color(0xFFFFD54F)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF1A0E33).copy(alpha = 0.95f),
        border = BorderStroke(1.5.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("gameplay_trail_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = stepBadge,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF1B2A1E),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = title,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = Color(0xFFE1BEE7)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onSkip)
                    .semantics { contentDescription = "Skip play and powers trail" }
                    .testTag("gameplay_trail_skip_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Skip",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

/**
 * Brief celebratory banner shown when Part 1 or Part 2 of the Play & Powers Trail finishes.
 */
@Composable
fun TrailMilestoneBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF004D40).copy(alpha = 0.95f),
        border = BorderStroke(1.5.dp, Color(0xFF00E676)),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onDismiss)
            .testTag("trail_milestone_banner")
    ) {
        Text(
            text = message,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFFFFF59D),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

/**
 * Non-blocking animated swipe trail rendered directly on top of the live game board.
 * Spotlights the two suggested candies, draws sparkling luminous trail dots, and glides
 * a pointer hand from [fromPos] to [toPos] without intercepting board touch events.
 */
@Composable
fun GameplayBoardTrailOverlay(
    fromPos: GridPosition,
    toPos: GridPosition,
    cellSize: Dp,
    modifier: Modifier = Modifier
) {
    val reducedMotion = DeviceCapability.isReducedMotionEnabled
    val progress = if (reducedMotion) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "gameplay_trail_swipe")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1350, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "swipe_progress"
        )
        p
    }

    val pulse = if (reducedMotion) {
        1f
    } else {
        val pulseTransition = rememberInfiniteTransition(label = "gameplay_trail_pulse")
        val s by pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ring_pulse"
        )
        s
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellPx = cellSize.toPx()
            val startCenter = Offset(
                x = (fromPos.col + 0.5f) * cellPx,
                y = (fromPos.row + 0.5f) * cellPx
            )
            val endCenter = Offset(
                x = (toPos.col + 0.5f) * cellPx,
                y = (toPos.row + 0.5f) * cellPx
            )

            val pad = cellPx * 0.08f
            val boxSize = Size(cellPx - pad * 2f, cellPx - pad * 2f)
            val glowAlpha = 0.55f + 0.35f * sin(pulse * 2f * PI.toFloat())

            // Glowing rounded spotlight frame around both target candies
            listOf(fromPos to Color(0xFFFFEA00), toPos to Color(0xFF00E5FF)).forEach { (pos, color) ->
                val topLeft = Offset(pos.col * cellPx + pad, pos.row * cellPx + pad)
                drawRoundRect(
                    color = color.copy(alpha = 0.22f),
                    topLeft = topLeft,
                    size = boxSize,
                    cornerRadius = CornerRadius(cellPx * 0.24f, cellPx * 0.24f)
                )
                drawRoundRect(
                    color = color.copy(alpha = glowAlpha.coerceIn(0.45f, 1f)),
                    topLeft = topLeft,
                    size = boxSize,
                    cornerRadius = CornerRadius(cellPx * 0.24f, cellPx * 0.24f),
                    style = Stroke(width = 3.dp.toPx())
                )
            }

            // Luminous dotted guide rail connecting Candy A -> Candy B
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFFEA00), Color.White, Color(0xFF00E5FF)),
                    start = startCenter,
                    end = endCenter
                ),
                start = startCenter,
                end = endCenter,
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), -progress * 40f)
            )

            // Trailing sparkle dots behind the gliding finger
            for (i in 0..3) {
                val t = (progress - i * 0.14f).coerceIn(0f, 1f)
                val sx = startCenter.x + (endCenter.x - startCenter.x) * t
                val sy = startCenter.y + (endCenter.y - startCenter.y) * t
                val dotAlpha = (1f - i * 0.22f) * (1f - (progress - 0.85f).coerceAtLeast(0f) * 5f).coerceIn(0.2f, 1f)
                drawCircle(
                    color = Color(0xFFFFF59D).copy(alpha = dotAlpha.coerceIn(0f, 1f)),
                    radius = (6.5f - i * 1.2f).dp.toPx(),
                    center = Offset(sx, sy)
                )
            }

            // Active ripple around current touch point
            val tipX = startCenter.x + (endCenter.x - startCenter.x) * progress
            val tipY = startCenter.y + (endCenter.y - startCenter.y) * progress
            drawCircle(
                color = Color.White.copy(alpha = 0.72f),
                radius = (cellPx * 0.20f) * (0.85f + 0.25f * sin(progress * PI.toFloat())),
                center = Offset(tipX, tipY),
                style = Stroke(width = 2.5.dp.toPx())
            )
        }

        // Gliding hand pointer icon positioned dynamically along the trail
        val handCol = fromPos.col + (toPos.col - fromPos.col) * progress
        val handRow = fromPos.row + (toPos.row - fromPos.row) * progress
        Box(
            modifier = Modifier
                .offset(
                    x = cellSize * handCol + cellSize * 0.24f,
                    y = cellSize * handRow + cellSize * 0.34f
                )
                .size(34.dp)
                .background(Color(0xFF1A0E33).copy(alpha = 0.72f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "👆",
                fontSize = 20.sp
            )
        }
    }
}

/**
 * Non-blocking animated target reticle rendered over a smart board cell when the player arms a
 * targeted free-trial power (Hammer, Color Blast, or Magic Wand).
 */
@Composable
fun GameplayBoardTargetOverlay(
    targetPos: GridPosition,
    powerEmoji: String,
    cellSize: Dp,
    modifier: Modifier = Modifier
) {
    val reducedMotion = DeviceCapability.isReducedMotionEnabled
    val pulse = if (reducedMotion) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "power_target_pulse")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "target_ring_phase"
        )
        p
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellPx = cellSize.toPx()
            val cx = (targetPos.col + 0.5f) * cellPx
            val cy = (targetPos.row + 0.5f) * cellPx
            val center = Offset(cx, cy)

            val pad = cellPx * 0.06f
            drawRoundRect(
                color = Color(0xFF00E676).copy(alpha = 0.25f),
                topLeft = Offset(targetPos.col * cellPx + pad, targetPos.row * cellPx + pad),
                size = Size(cellPx - pad * 2f, cellPx - pad * 2f),
                cornerRadius = CornerRadius(cellPx * 0.24f, cellPx * 0.24f)
            )
            drawRoundRect(
                color = Color(0xFF00E5FF).copy(alpha = 0.92f),
                topLeft = Offset(targetPos.col * cellPx + pad, targetPos.row * cellPx + pad),
                size = Size(cellPx - pad * 2f, cellPx - pad * 2f),
                cornerRadius = CornerRadius(cellPx * 0.24f, cellPx * 0.24f),
                style = Stroke(width = 3.dp.toPx())
            )

            // Expanding pulsing radar ring
            val ringRadius = cellPx * (0.42f + pulse * 0.52f)
            val ringAlpha = ((1f - pulse) * 0.85f).coerceIn(0f, 1f)
            drawCircle(
                color = Color(0xFFFFEA00).copy(alpha = ringAlpha),
                radius = ringRadius,
                center = center,
                style = Stroke(width = 3.dp.toPx())
            )
        }

        val tapBounceDp = if (reducedMotion) 0.dp else (sin(pulse * 2f * PI.toFloat()) * 4f).dp
        Box(
            modifier = Modifier
                .offset(
                    x = cellSize * targetPos.col + cellSize * 0.20f,
                    y = cellSize * targetPos.row + cellSize * 0.36f + tapBounceDp
                )
                .size(36.dp)
                .background(Color(0xFF1A0E33).copy(alpha = 0.82f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(text = powerEmoji, fontSize = 18.sp)
        }
    }
}
