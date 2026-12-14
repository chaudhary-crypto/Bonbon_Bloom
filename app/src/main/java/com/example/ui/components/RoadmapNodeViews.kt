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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.LevelCatalog
import com.example.game.MapThemeController
import com.example.game.WorldMapTheme
import com.example.util.DeviceCapability
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Six distinct animated node styles cycled per level across the Candy Road Map.
 */
enum class RoadmapAnimationStyle {
    OrbitSparkle,
    JellyBounce,
    GlazeShimmer,
    PulseRipple,
    PendulumFloat,
    PrismaticSpinRim
}

fun roadmapAnimationStyleForLevel(levelId: Int): RoadmapAnimationStyle {
    val entries = RoadmapAnimationStyle.entries
    val safeIndex = ((levelId - 1).coerceAtLeast(0)) % entries.size
    return entries[safeIndex]
}

fun roadmapHorizontalShiftDp(index: Int): Dp {
    val angle = (index % 8) * (PI / 4.0)
    val shift = sin(angle).toFloat() * 82f
    return shift.dp
}

fun roadmapBiomeGradient(chapterNumber: Int): List<Color> {
    return when (LevelCatalog.getBiomeForChapter(chapterNumber)) {
        com.example.game.MapBiome.Jungle -> listOf(
            Color(0xFF1B5E20), Color(0xFF2E7D32), Color(0xFF00695C), Color(0xFF0D3B2E)
        )
        com.example.game.MapBiome.Winter -> listOf(
            Color(0xFF1565C0), Color(0xFF0288D1), Color(0xFF26A69A), Color(0xFF0D2B4E)
        )
        com.example.game.MapBiome.Meadow -> listOf(
            Color(0xFFEC407A), Color(0xFFAB47BC), Color(0xFF7E57C2), Color(0xFF3949AB)
        )
        com.example.game.MapBiome.Desert -> listOf(
            Color(0xFFF57C00), Color(0xFFE65100), Color(0xFFBF360C), Color(0xFF5D2906)
        )
        com.example.game.MapBiome.Ocean -> listOf(
            Color(0xFF00838F), Color(0xFF006064), Color(0xFF01579B), Color(0xFF0A2240)
        )
        com.example.game.MapBiome.Volcano -> listOf(
            Color(0xFFB71C1C), Color(0xFF880E4F), Color(0xFF4A148C), Color(0xFF1C0F24)
        )
    }
}

fun gameBackgroundGradientForLevel(levelId: Int): List<Color> {
    val chapterNum = LevelCatalog.getWorldNumber(levelId)
    return when (LevelCatalog.getBiomeForChapter(chapterNum)) {
        com.example.game.MapBiome.Jungle -> listOf(Color(0xFF134E2E), Color(0xFF0B3B2B), Color(0xFF06231D))
        com.example.game.MapBiome.Winter -> listOf(Color(0xFF0D47A1), Color(0xFF0B3366), Color(0xFF071B36))
        com.example.game.MapBiome.Meadow -> listOf(Color(0xFF880E4F), Color(0xFF4A148C), Color(0xFF1A237E))
        com.example.game.MapBiome.Desert -> listOf(Color(0xFFBF360C), Color(0xFF6D2C0A), Color(0xFF331407))
        com.example.game.MapBiome.Ocean -> listOf(Color(0xFF006064), Color(0xFF003D5B), Color(0xFF071B30))
        com.example.game.MapBiome.Volcano -> listOf(Color(0xFF7F0000), Color(0xFF4A0E2E), Color(0xFF1B091D))
    }
}

/**
 * Atmospheric animated World Map backdrop delegating to [AnimatedWorldMapThemeBackdrop]
 * (supports Auto Chapter Biomes, 3D Floating Islands, and 10 living animated themes).
 */
@Composable
fun AnimatedRoadmapBackdrop(
    chapterNumber: Int,
    selectedTheme: WorldMapTheme = WorldMapTheme.AutoBiome,
    modifier: Modifier = Modifier
) {
    AnimatedWorldMapThemeBackdrop(
        chapterNumber = chapterNumber,
        selectedTheme = selectedTheme,
        modifier = modifier
    )
}

/**
 * Curved biome-tinted road connector with marching beads between consecutive roadmap levels.
 */
@Composable
fun RoadSegmentConnector(
    fromShift: Dp,
    toShift: Dp,
    isUnlockedSegment: Boolean,
    segmentIndex: Int,
    chapterNumber: Int = 1,
    selectedTheme: WorldMapTheme = WorldMapTheme.AutoBiome
) {
    val reducedMotion = DeviceCapability.isReducedMotionEnabled
    val marchProgress = if (reducedMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "road_march_$segmentIndex")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "road_phase_$segmentIndex"
        )
        p
    }

    val resolvedTheme = MapThemeController.resolveThemeForChapter(chapterNumber, selectedTheme)
    val unlockedRoadColors = worldMapRoadColors(resolvedTheme)
    val is3D = resolvedTheme.is3DDepthEnabled

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (is3D) 38.dp else 34.dp)
    ) {
        val centerX = size.width / 2f
        val startX = centerX + fromShift.toPx()
        val endX = centerX + toShift.toPx()
        val startY = 0f
        val endY = size.height
        val ctrlY1 = size.height * 0.48f
        val ctrlY2 = size.height * 0.52f

        val roadPath = Path().apply {
            moveTo(startX, startY)
            cubicTo(startX, ctrlY1, endX, ctrlY2, endX, endY)
        }

        // 3D elevated sky-bridge drop shadow & thickness wall
        if (is3D) {
            val shadowPath = Path().apply {
                moveTo(startX, startY + 7.dp.toPx())
                cubicTo(startX, ctrlY1 + 7.dp.toPx(), endX, ctrlY2 + 7.dp.toPx(), endX, endY + 7.dp.toPx())
            }
            drawPath(
                path = shadowPath,
                color = Color(0xFF060B24).copy(alpha = 0.52f),
                style = Stroke(width = 18.dp.toPx(), cap = StrokeCap.Round)
            )
            val wallPath = Path().apply {
                moveTo(startX, startY + 3.5.dp.toPx())
                cubicTo(startX, ctrlY1 + 3.5.dp.toPx(), endX, ctrlY2 + 3.5.dp.toPx(), endX, endY + 3.5.dp.toPx())
            }
            drawPath(
                path = wallPath,
                color = Color(0xFF1A3A7A).copy(alpha = 0.85f),
                style = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Outer track border
        drawPath(
            path = roadPath,
            color = if (isUnlockedSegment) Color(0xFFFFF8E1).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.24f),
            style = Stroke(width = 16.dp.toPx(), cap = StrokeCap.Round)
        )
        // Inner biome track
        drawPath(
            path = roadPath,
            brush = Brush.verticalGradient(
                if (isUnlockedSegment) {
                    unlockedRoadColors
                } else {
                    listOf(Color(0xFF90A4AE).copy(alpha = 0.62f), Color(0xFF78909C).copy(alpha = 0.52f))
                }
            ),
            style = Stroke(
                width = 9.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = if (!isUnlockedSegment) PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f) else null
            )
        )

        // Flowing luminous beads along unlocked segments
        if (isUnlockedSegment) {
            val dotCount = 3
            for (d in 0 until dotCount) {
                val t = ((d.toFloat() / dotCount) + marchProgress) % 1f
                val oneMinusT = 1f - t
                val bx = oneMinusT * oneMinusT * oneMinusT * startX +
                    3f * oneMinusT * oneMinusT * t * startX +
                    3f * oneMinusT * t * t * endX +
                    t * t * t * endX
                val by = oneMinusT * oneMinusT * oneMinusT * startY +
                    3f * oneMinusT * oneMinusT * t * ctrlY1 +
                    3f * oneMinusT * t * t * ctrlY2 +
                    t * t * t * endY
                drawCircle(
                    color = Color.White.copy(alpha = 0.92f),
                    radius = 3.2.dp.toPx(),
                    center = Offset(bx, by)
                )
            }
        }
    }
}

/**
 * Distinctly animated roadmap level node supporting 6 unique per-level motion themes,
 * boss/hard/relief badges, pulsing PLAY beacon on current stage, and staggered 3-star sparkle.
 */
@Composable
fun AnimatedRoadmapLevelNode(
    levelId: Int,
    isUnlocked: Boolean,
    isCurrent: Boolean,
    stars: Int,
    is3DTheme: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val style = roadmapAnimationStyleForLevel(levelId)
    val difficulty = LevelCatalog.getDifficultyForLevel(levelId)
    val isBoss = difficulty == LevelCatalog.LevelDifficulty.Boss
    val isHard = difficulty == LevelCatalog.LevelDifficulty.Hard
    val isRelief = difficulty == LevelCatalog.LevelDifficulty.Relief
    val reducedMotion = DeviceCapability.isReducedMotionEnabled

    val phase = if (reducedMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "node_anim_$levelId")
        val duration = 1700 + (levelId % 5) * 180
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "node_phase_$levelId"
        )
        animated
    }

    val wave = sin((phase * 2f * PI).toDouble()).toFloat()
    val cosWave = cos((phase * 2f * PI).toDouble()).toFloat()

    val orbSize = if (isBoss) 76.dp else 64.dp

    val orbGradient = when {
        isCurrent -> listOf(Color(0xFFFFEA00), Color(0xFFFF6D00))
        isBoss && isUnlocked -> listOf(Color(0xFFFF1744), Color(0xFF880E4F))
        isHard && isUnlocked -> listOf(Color(0xFFFF7043), Color(0xFFD84315))
        isRelief && isUnlocked -> listOf(Color(0xFF69F0AE), Color(0xFF00897B))
        isUnlocked -> when (style) {
            RoadmapAnimationStyle.OrbitSparkle -> listOf(Color(0xFF00E676), Color(0xFF00897B))
            RoadmapAnimationStyle.JellyBounce -> listOf(Color(0xFFFF80AB), Color(0xFFE91E63))
            RoadmapAnimationStyle.GlazeShimmer -> listOf(Color(0xFF40C4FF), Color(0xFF0277BD))
            RoadmapAnimationStyle.PulseRipple -> listOf(Color(0xFFB388FF), Color(0xFF651FFF))
            RoadmapAnimationStyle.PendulumFloat -> listOf(Color(0xFFFFD54F), Color(0xFFFF8F00))
            RoadmapAnimationStyle.PrismaticSpinRim -> listOf(Color(0xFF1DE9B6), Color(0xFF00B0FF))
        }
        else -> listOf(Color(0xFF9E9E9E), Color(0xFF616161))
    }

    val scaleX = when {
        reducedMotion -> 1f
        isCurrent -> 1.07f + wave * 0.06f
        isUnlocked && style == RoadmapAnimationStyle.JellyBounce -> 1f + wave * 0.07f
        else -> 1f
    }
    val scaleY = when {
        reducedMotion -> 1f
        isCurrent -> 1.07f + wave * 0.06f
        isUnlocked && style == RoadmapAnimationStyle.JellyBounce -> 1f - wave * 0.06f
        else -> 1f
    }
    val translateY = when {
        reducedMotion -> 0f
        isUnlocked && style == RoadmapAnimationStyle.PendulumFloat -> wave * 5.5f
        isCurrent -> wave * 3.5f
        else -> 0f
    }
    val tiltDeg = when {
        reducedMotion -> 0f
        isUnlocked && style == RoadmapAnimationStyle.PendulumFloat -> cosWave * 4.5f
        else -> 0f
    }

    val stateDesc = buildString {
        append("Level $levelId")
        if (isCurrent) append(", current playable level")
        else if (isUnlocked) append(", unlocked, $stars stars")
        else append(", locked")
        if (isBoss) append(", Chapter Boss")
    }

    Column(
        modifier = modifier
            .testTag(if (isCurrent) "roadmap_current_level_node" else "level_node_$levelId")
            .semantics { contentDescription = stateDesc }
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isCurrent) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFFEA00),
                border = BorderStroke(1.5.dp, Color(0xFF4A148C)),
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .offset(y = (if (reducedMotion) 0f else wave * 2.5f).dp)
            ) {
                Text(
                    text = "PLAY ▶",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF3E2723),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        Box(
            modifier = Modifier.size(orbSize + 18.dp),
            contentAlignment = Alignment.Center
        ) {
            // PulseRipple or Current Halo behind orb
            if (!reducedMotion && (isCurrent || (isUnlocked && style == RoadmapAnimationStyle.PulseRipple))) {
                val rippleAlpha = ((1f - phase) * 0.55f).coerceIn(0f, 0.6f)
                val rippleScale = 1f + phase * 0.34f
                Box(
                    modifier = Modifier
                        .size(orbSize)
                        .scale(rippleScale)
                        .clip(CircleShape)
                        .border(
                            width = 2.5.dp,
                            color = (if (isCurrent) Color(0xFFFFEA00) else Color.White).copy(alpha = rippleAlpha),
                            shape = CircleShape
                        )
                )
            }

            // PrismaticSpinRim rotating candy border
            if (!reducedMotion && isUnlocked && (style == RoadmapAnimationStyle.PrismaticSpinRim || isBoss)) {
                Box(
                    modifier = Modifier
                        .size(orbSize + 8.dp)
                        .rotate(phase * 360f)
                        .border(
                            width = 3.dp,
                            brush = Brush.sweepGradient(
                                listOf(
                                    Color(0xFFFFD54F),
                                    Color(0xFFFF4081),
                                    Color(0xFF18FFFF),
                                    Color(0xFF69F0AE),
                                    Color(0xFFFFD54F)
                                )
                            ),
                            shape = CircleShape
                        )
                )
            }

            // 3D Extruded Ground Shadow + Cylindrical Pedestal Base when 3D Theme is active
            if (is3DTheme) {
                Box(
                    modifier = Modifier
                        .size(orbSize + 8.dp)
                        .offset(y = 11.dp)
                        .graphicsLayer {
                            this.scaleY = 0.46f
                        }
                        .clip(CircleShape)
                        .background(Color(0xFF04091E).copy(alpha = 0.52f))
                )
                Box(
                    modifier = Modifier
                        .size(orbSize)
                        .offset(y = 7.dp)
                        .graphicsLayer {
                            rotationX = 24f
                            cameraDistance = 12f * density
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    orbGradient.last(),
                                    Color(0xFF0E1330)
                                )
                            )
                        )
                        .border(1.5.dp, Color(0xFF4CC9F0).copy(alpha = 0.65f), CircleShape)
                )
            }

            // Main Candy Orb (with real 3D perspective tilt in 3D Theme)
            Box(
                modifier = Modifier
                    .size(orbSize)
                    .graphicsLayer {
                        this.scaleX = scaleX
                        this.scaleY = scaleY
                        this.translationY = translateY
                        this.rotationZ = tiltDeg
                        if (is3DTheme) {
                            this.rotationX = 22f
                            this.cameraDistance = 12f * density
                        }
                    }
                    .clip(CircleShape)
                    .background(Brush.radialGradient(orbGradient))
                    .border(
                        width = if (isCurrent) 3.5.dp else 2.5.dp,
                        color = if (isCurrent) Color.White else Color.White.copy(alpha = 0.72f),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Glossy top specular dome highlight for 3D tactile depth
                if (is3DTheme) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawOval(
                            brush = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)
                            ),
                            topLeft = Offset(size.width * 0.18f, size.height * 0.08f),
                            size = androidx.compose.ui.geometry.Size(size.width * 0.64f, size.height * 0.34f)
                        )
                    }
                }
                // GlazeShimmer sweep overlay
                if (!reducedMotion && isUnlocked && style == RoadmapAnimationStyle.GlazeShimmer) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sheenOffset = (phase * 2.4f - 0.7f) * size.width
                        drawLine(
                            brush = Brush.linearGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.55f),
                                    Color.Transparent
                                ),
                                start = Offset(sheenOffset - 24f, 0f),
                                end = Offset(sheenOffset + 24f, size.height)
                            ),
                            start = Offset(sheenOffset - 10f, -10f),
                            end = Offset(sheenOffset + 22f, size.height + 10f),
                            strokeWidth = 14.dp.toPx()
                        )
                    }
                }

                if (isUnlocked) {
                    Text(
                        text = "$levelId",
                        fontSize = if (isBoss) 23.sp else 20.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                } else {
                    Text(text = "🔒", fontSize = 20.sp)
                }
            }

            // OrbitSparkle twin rotating starlight particles
            if (!reducedMotion && isUnlocked && style == RoadmapAnimationStyle.OrbitSparkle) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = size.minDimension * 0.46f
                    val c = Offset(size.width / 2f, size.height / 2f)
                    for (k in 0..1) {
                        val ang = phase * 2f * PI.toFloat() + k * PI.toFloat()
                        val sx = c.x + cos(ang) * radius
                        val sy = c.y + sin(ang) * radius
                        drawCircle(
                            color = if (k == 0) Color(0xFFFFEA00) else Color(0xFFFF80AB),
                            radius = 3.5.dp.toPx(),
                            center = Offset(sx, sy)
                        )
                    }
                }
            }

            // Role Badge: Boss Crown / Hard Flame / Relief Clover
            val roleEmoji = when {
                isBoss -> "👑"
                isHard -> "🔥"
                isRelief -> "🍀"
                else -> null
            }
            if (roleEmoji != null) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF1A0D30),
                    border = BorderStroke(1.5.dp, Color(0xFFFFD54F)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(24.dp)
                        .offset(y = (if (!reducedMotion) wave * 1.8f else 0f).dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(roleEmoji, fontSize = 12.sp)
                    }
                }
            }
        }

        // Animated Earned Stars Row below Unlocked Nodes
        if (isUnlocked) {
            Row(
                modifier = Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                repeat(3) { starIndex ->
                    val isEarned = starIndex < stars
                    val twinkle = if (!reducedMotion && isEarned) {
                        val offsetPhase = (phase + starIndex * 0.25f) % 1f
                        0.92f + 0.14f * sin((offsetPhase * 2f * PI).toDouble()).toFloat()
                    } else 1f
                    Text(
                        text = if (isEarned) "⭐" else "☆",
                        fontSize = 13.sp,
                        color = if (isEarned) Color(0xFFFFD700) else Color.White.copy(alpha = 0.45f),
                        modifier = Modifier
                            .scale(twinkle)
                            .alpha(if (isEarned) 1f else 0.7f)
                    )
                }
            }
        }
    }
}
