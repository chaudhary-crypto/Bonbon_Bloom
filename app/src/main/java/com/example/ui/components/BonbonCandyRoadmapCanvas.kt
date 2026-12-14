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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LevelProgress
import com.example.util.DeviceCapability
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Normalized waypoint coordinates matching the signature Bonbon Bloom 3D Candy Kingdom layout:
 * winding S-curve from Candy Mountains -> Strawberry Fields -> Chocolate River -> Bottom meadow.
 * Each 10-level scenic page displays levels cleanly along this exact sweeping trail.
 */
internal val BONBON_PAGE_NODE_COORDS: List<Pair<Float, Float>> = listOf(
    0.50f to 0.80f, // Slot 0 (bottom-center near Chocolate River)
    0.31f to 0.74f, // Slot 1 (lower-left meadow, active GO showcase spot)
    0.18f to 0.63f, // Slot 2 (mid-left hill)
    0.17f to 0.55f, // Slot 3 (left meadow)
    0.29f to 0.50f, // Slot 4 (center-left curve)
    0.45f to 0.49f, // Slot 5 (center ridge)
    0.63f to 0.53f, // Slot 6 (Strawberry Fields center)
    0.80f to 0.51f, // Slot 7 (right Berry Grove turn)
    0.79f to 0.43f, // Slot 8 (upper-right Strawberry Fields)
    0.52f to 0.41f, // Slot 9 (Candy Mountains overlook)
    0.28f to 0.36f  // Slot 10 (Mt. Gummy trailhead)
)

internal const val LEVELS_PER_CANDY_SCENE = 10

/**
 * Full-bleed animated 3D Bonbon Bloom Candy Kingdom Roadmap Canvas.
 * Renders the unified daytime Candy Kingdom world:
 * - Blue sky, drifting puffy clouds & gently bobbing floating candy sky islands
 * - Upper-right distant locked trail with 3D padlocks & peppermint dome castle
 * - Upper-left frosted Candy Mountains with icing drips, sprinkles, cherries & spinning lollipops
 * - Sunlit lime-emerald hills, giant 3D strawberries, berry bushes, mushrooms & wildflowers
 * - Lower-right flowing Chocolate River with animated cream ripples, bobbing popsicles & 3D wooden rope bridge
 * - Glowing cream-gold S-curve trail connecting raised 3D golden level medallions, active GO banner & locked padlocks
 */
@Composable
fun BonbonCandyKingdomScene(
    sceneLevels: List<Int>,
    highestUnlockedLevel: Int,
    progressMap: Map<Int, LevelProgress>,
    onLevelTapped: (Int, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = DeviceCapability.isReducedMotionEnabled
    val cloudDrift: Float
    val islandBob: Float
    val riverFlow: Float
    val lolliSpin: Float
    val goWave: Float

    if (reducedMotion) {
        cloudDrift = 0.5f
        islandBob = 0f
        riverFlow = 0f
        lolliSpin = 0f
        goWave = 0f
    } else {
        val anim = rememberInfiniteTransition(label = "bonbon_3d_roadmap")
        val c by anim.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(22000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cloud_drift"
        )
        val b by anim.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(3200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "island_bob"
        )
        val r by anim.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "river_flow"
        )
        val l by anim.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "lollipop_spin"
        )
        val g by anim.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "go_wave"
        )
        cloudDrift = c
        islandBob = b
        riverFlow = r
        lolliSpin = l
        goWave = g
    }

    val waypoints = BONBON_PAGE_NODE_COORDS.take(sceneLevels.size)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("bonbon_3d_candy_roadmap_scene")
    ) {
        val sceneWidth = maxWidth
        val sceneHeight = maxHeight

        // Layer 1: Full-bleed animated 3D Candy Kingdom illustration & glowing S-curve road
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawSkyAndClouds(cloudDrift)
            drawFloatingSkyIslands(islandBob)
            drawDistantLockedCastleHill(lolliSpin)
            drawCandyMountainsAndLollipops(lolliSpin, islandBob)
            drawSunlitMeadowHills()
            drawGiantStrawberriesAndBushes(islandBob)
            drawAnimatedChocolateRiver(riverFlow)
            drawWoodenRopeBridge()
            drawFloatingRiverPopsicles(islandBob)
            drawMeadowFlowersAndMushrooms(islandBob)
            drawGlowingLevelTrail(waypoints)
            drawBottomRightCloudBank(cloudDrift)
        }

        // Layer 2: Crisp wooden signpost boards & landmark titles (matching reference placements)
        WoodenLandmarkSign(
            text = "Mt. Gummy",
            rotationDeg = -7f,
            modifier = Modifier.offset(
                x = sceneWidth * 0.085f,
                y = sceneHeight * 0.425f
            )
        )
        LandmarkCaptionLabel(
            text = "Candy\nMountains",
            modifier = Modifier.offset(
                x = sceneWidth * 0.23f,
                y = sceneHeight * 0.455f
            )
        )
        WoodenLandmarkSign(
            text = "Berry\nGrove",
            rotationDeg = 6f,
            modifier = Modifier.offset(
                x = sceneWidth * 0.84f,
                y = sceneHeight * 0.455f
            )
        )
        LandmarkCaptionLabel(
            text = "Strawberry Fields",
            modifier = Modifier.offset(
                x = sceneWidth * 0.48f,
                y = sceneHeight * 0.562f
            )
        )
        WoodenLandmarkSign(
            text = "Cacao\nFalls",
            rotationDeg = 5f,
            modifier = Modifier.offset(
                x = sceneWidth * 0.83f,
                y = sceneHeight * 0.642f
            )
        )
        LandmarkCaptionLabel(
            text = "Chocolate\nRiver",
            modifier = Modifier.offset(
                x = sceneWidth * 0.675f,
                y = sceneHeight * 0.715f
            )
        )

        // Layer 3: Interactive raised 3D Level Medallions along the glowing S-curve path
        sceneLevels.forEachIndexed { idx, levelId ->
            val (nx, ny) = waypoints.getOrElse(idx) { 0.5f to 0.5f }
            val isUnlocked = levelId <= highestUnlockedLevel
            val isCurrent = levelId == highestUnlockedLevel
            val stars = progressMap[levelId]?.stars ?: if (levelId < highestUnlockedLevel) 3 else 0
            val nodeWidthDp = 64.dp
            val nodeHeightDp = 66.dp

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (sceneWidth.toPx() * nx - nodeWidthDp.toPx() / 2f).roundToInt(),
                            y = (sceneHeight.toPx() * ny - nodeHeightDp.toPx() / 2f).roundToInt()
                        )
                    }
            ) {
                CandyMedallionLevelNode(
                    levelId = levelId,
                    isUnlocked = isUnlocked,
                    isCurrent = isCurrent,
                    stars = stars,
                    goWave = goWave,
                    onClick = { onLevelTapped(levelId, isUnlocked) }
                )
            }
        }
    }
}

@Composable
private fun CandyMedallionLevelNode(
    levelId: Int,
    isUnlocked: Boolean,
    isCurrent: Boolean,
    stars: Int,
    goWave: Float,
    onClick: () -> Unit
) {
    val pulseScale = if (isCurrent) 1.04f + goWave * 0.035f else 1f
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .scale(pulseScale)
            .semantics {
                contentDescription = if (isUnlocked) "Play Level $levelId" else "Locked Level $levelId"
            }
            .testTag("roadmap_level_node_$levelId")
    ) {
        // Waving blue "GO" ribbon flag attached to active level (matching reference image!)
        if (isCurrent) {
            Surface(
                shape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 12.dp, bottomEnd = 12.dp),
                color = Color(0xFF2196F3),
                border = BorderStroke(1.5.dp, Color(0xFF0D47A1)),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = 34.dp, y = (goWave * 1.5f).dp)
            ) {
                Text(
                    text = " GO ",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clickable(onClick = onClick)
                .padding(2.dp)
        ) {
            // Arched 3-Star Crown above unlocked medallions
            if (isUnlocked) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(1.dp),
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier.offset(y = 5.dp)
                ) {
                    repeat(3) { starIdx ->
                        val earned = starIdx < stars
                        Text(
                            text = if (earned) "⭐" else "☆",
                            fontSize = if (starIdx == 1) 13.sp else 11.sp,
                            color = if (earned) Color(0xFFFFD600) else Color(0xFFFFECB3),
                            modifier = Modifier.offset(y = if (starIdx == 1) (-3).dp else 0.dp)
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Raised 3D Medallion Disc (>= 48dp touch target)
            val rimGradient = when {
                isCurrent -> listOf(Color(0xFF81D4FA), Color(0xFF0288D1), Color(0xFF01579B))
                isUnlocked -> listOf(Color(0xFFFFF176), Color(0xFFFFB300), Color(0xFFE65100))
                else -> listOf(Color(0xFFE0E6ED), Color(0xFF90A4AE), Color(0xFF546E7A))
            }
            val faceGradient = when {
                isCurrent -> listOf(Color(0xFFFFFFFF), Color(0xFFE1F5FE), Color(0xFFB3E5FC))
                isUnlocked -> listOf(Color(0xFFFFFDE7), Color(0xFFFFE082), Color(0xFFFFB300))
                else -> listOf(Color(0xFFECEFF1), Color(0xFFB0BEC5), Color(0xFF78909C))
            }
            val numberColor = when {
                isCurrent -> Color(0xFF1565C0)
                isUnlocked -> Color(0xFF6D3600)
                else -> Color(0xFF37474F)
            }

            Box(
                modifier = Modifier
                    .size(if (isCurrent) 54.dp else 50.dp)
                    .shadow(elevation = if (isCurrent) 9.dp else 5.dp, shape = CircleShape)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(rimGradient))
                    .border(
                        width = if (isCurrent) 2.5.dp else 1.8.dp,
                        color = if (isCurrent) Color.White else Color(0xFF5D3A00).copy(alpha = 0.55f),
                        shape = CircleShape
                    )
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(faceGradient)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isUnlocked) {
                        Text(
                            text = "$levelId",
                            fontSize = if (levelId >= 100) 14.sp else 17.sp,
                            fontWeight = FontWeight.Black,
                            color = numberColor
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🔒", fontSize = 14.sp)
                            Text(
                                text = "$levelId",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF263238)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WoodenLandmarkSign(
    text: String,
    rotationDeg: Float,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color(0xFFD69A5B),
            border = BorderStroke(1.8.dp, Color(0xFF5C3317)),
            shadowElevation = 4.dp
        ) {
            Text(
                text = text,
                fontSize = 9.5.sp,
                lineHeight = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF4A250C),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
        Box(
            modifier = Modifier
                .width(5.dp)
                .height(14.dp)
                .background(Color(0xFF6D401E))
        )
    }
}

@Composable
private fun LandmarkCaptionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        // Dark crisp outline simulation for readability over bright hills
        Text(
            text = text,
            fontSize = 11.5.sp,
            lineHeight = 12.5.sp,
            fontWeight = FontWeight.Black,
            color = Color(0xFF2D1B0E).copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
            modifier = Modifier.offset(x = 1.dp, y = 1.2.dp)
        )
        Text(
            text = text,
            fontSize = 11.5.sp,
            lineHeight = 12.5.sp,
            fontWeight = FontWeight.Black,
            color = Color.White,
            textAlign = TextAlign.Center
        )
    }
}

// ============================================================================================
// Procedural 3D Candy Kingdom Landscape Drawing Primitives (resolution-independent DrawScope)
// ============================================================================================

private fun DrawScope.drawSkyAndClouds(cloudDrift: Float) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF5EB8FF),
                Color(0xFF9DD8FF),
                Color(0xFFD6F0FF),
                Color(0xFFF0FAFF)
            ),
            startY = 0f,
            endY = h * 0.42f
        ),
        size = Size(w, h * 0.45f)
    )
    // Layered drifting clouds
    val shift1 = (cloudDrift - 0.5f) * w * 0.08f
    val shift2 = (0.5f - cloudDrift) * w * 0.06f
    drawPuffyCloud(Offset(w * 0.16f + shift1, h * 0.14f), w * 0.13f, Color.White.copy(alpha = 0.88f))
    drawPuffyCloud(Offset(w * 0.54f + shift2, h * 0.16f), w * 0.16f, Color.White.copy(alpha = 0.85f))
    drawPuffyCloud(Offset(w * 0.86f + shift1 * 0.6f, h * 0.12f), w * 0.14f, Color.White.copy(alpha = 0.84f))
    drawPuffyCloud(Offset(w * 0.42f + shift1 * 0.4f, h * 0.25f), w * 0.15f, Color.White.copy(alpha = 0.72f))
}

private fun DrawScope.drawPuffyCloud(center: Offset, radius: Float, color: Color) {
    drawCircle(color, radius = radius * 0.68f, center = Offset(center.x - radius * 0.55f, center.y + radius * 0.12f))
    drawCircle(color, radius = radius * 0.88f, center = center)
    drawCircle(color, radius = radius * 0.72f, center = Offset(center.x + radius * 0.60f, center.y + radius * 0.10f))
}

private fun DrawScope.drawFloatingSkyIslands(bob: Float) {
    val w = size.width
    val h = size.height
    val yOff = bob * h * 0.008f
    // Mid floating island
    val c1 = Offset(w * 0.57f, h * 0.23f + yOff)
    val rockPath1 = Path().apply {
        moveTo(c1.x - w * 0.075f, c1.y)
        lineTo(c1.x + w * 0.075f, c1.y)
        lineTo(c1.x + w * 0.02f, c1.y + h * 0.048f)
        lineTo(c1.x - w * 0.015f, c1.y + h * 0.042f)
        close()
    }
    drawPath(rockPath1, color = Color(0xFFB39DDB))
    drawOval(
        color = Color(0xFF81C784),
        topLeft = Offset(c1.x - w * 0.082f, c1.y - h * 0.012f),
        size = Size(w * 0.164f, h * 0.024f)
    )
    // Tiny pink candy dome & tree on island
    drawCircle(Color(0xFFF48FB1), radius = w * 0.022f, center = Offset(c1.x + w * 0.03f, c1.y - h * 0.015f))
    drawCircle(Color(0xFFCE93D8), radius = w * 0.018f, center = Offset(c1.x - w * 0.025f, c1.y - h * 0.018f))

    // Second distant right island
    val c2 = Offset(w * 0.75f, h * 0.255f - yOff * 0.8f)
    val rockPath2 = Path().apply {
        moveTo(c2.x - w * 0.055f, c2.y)
        lineTo(c2.x + w * 0.055f, c2.y)
        lineTo(c2.x, c2.y + h * 0.03f)
        close()
    }
    drawPath(rockPath2, color = Color(0xFF9FA8DA))
    drawOval(
        color = Color(0xFF80CBC4),
        topLeft = Offset(c2.x - w * 0.06f, c2.y - h * 0.008f),
        size = Size(w * 0.12f, h * 0.018f)
    )
    drawLine(
        color = Color(0xFF8D6E63),
        start = Offset(c2.x, c2.y - h * 0.008f),
        end = Offset(c2.x, c2.y - h * 0.025f),
        strokeWidth = 3f
    )
    drawCircle(Color(0xFFF48FB1), radius = w * 0.02f, center = Offset(c2.x, c2.y - h * 0.03f))
}

private fun DrawScope.drawDistantLockedCastleHill(lolliSpin: Float) {
    val w = size.width
    val h = size.height
    // Pastel blue-teal hill sweeping up to top-right
    val hill = Path().apply {
        moveTo(w * 0.45f, h * 0.38f)
        quadraticTo(w * 0.68f, h * 0.22f, w * 1.05f, h * 0.24f)
        lineTo(w * 1.05f, h * 0.44f)
        lineTo(w * 0.45f, h * 0.44f)
        close()
    }
    drawPath(
        hill,
        brush = Brush.verticalGradient(
            listOf(Color(0xFF7FD1AE), Color(0xFF64B5F6)),
            startY = h * 0.22f,
            endY = h * 0.44f
        )
    )
    // Glowing distant locked road
    val distantRoad = Path().apply {
        moveTo(w * 0.54f, h * 0.37f)
        quadraticTo(w * 0.72f, h * 0.31f, w * 0.90f, h * 0.26f)
    }
    drawPath(
        distantRoad,
        color = Color(0xFFFFF8E1).copy(alpha = 0.8f),
        style = Stroke(width = w * 0.028f, cap = StrokeCap.Round)
    )
    // Pink Peppermint Castle Dome at top-right summit
    val castleCenter = Offset(w * 0.94f, h * 0.235f)
    drawOval(
        color = Color(0xFFF48FB1),
        topLeft = Offset(castleCenter.x - w * 0.065f, castleCenter.y - h * 0.035f),
        size = Size(w * 0.13f, h * 0.075f)
    )
    drawRoundRect(
        color = Color(0xFF8D4E65),
        topLeft = Offset(castleCenter.x - w * 0.02f, castleCenter.y - h * 0.005f),
        size = Size(w * 0.04f, h * 0.032f),
        cornerRadius = CornerRadius(18f, 18f)
    )
    // Spinning peppermint lollipop topper on castle
    drawSwirlLollipop(
        center = Offset(castleCenter.x + w * 0.01f, castleCenter.y - h * 0.048f),
        radius = w * 0.032f,
        primary = Color(0xFFFF4081),
        secondary = Color.White,
        spinDeg = lolliSpin
    )
    // Three grey 3D padlocks on the locked distant trail
    drawMini3DPadlock(Offset(w * 0.62f, h * 0.34f), w * 0.034f)
    drawMini3DPadlock(Offset(w * 0.75f, h * 0.305f), w * 0.032f)
    drawMini3DPadlock(Offset(w * 0.88f, h * 0.275f), w * 0.031f)
}

private fun DrawScope.drawMini3DPadlock(center: Offset, radius: Float) {
    drawCircle(Color(0xFF607D8B), radius = radius, center = Offset(center.x, center.y + 3f))
    drawCircle(Color(0xFFCFD8DC), radius = radius, center = center)
    drawCircle(Color(0xFF90A4AE), radius = radius * 0.78f, center = center, style = Stroke(width = 2.5f))
    // Shackle arch
    drawArc(
        color = Color(0xFF455A64),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(center.x - radius * 0.32f, center.y - radius * 0.65f),
        size = Size(radius * 0.64f, radius * 0.64f),
        style = Stroke(width = 4.5f, cap = StrokeCap.Round)
    )
    // Lock body
    drawRoundRect(
        color = Color(0xFF546E7A),
        topLeft = Offset(center.x - radius * 0.45f, center.y - radius * 0.16f),
        size = Size(radius * 0.90f, radius * 0.68f),
        cornerRadius = CornerRadius(6f, 6f)
    )
    drawCircle(Color(0xFF263238), radius = radius * 0.12f, center = Offset(center.x, center.y + radius * 0.14f))
}

private fun DrawScope.drawCandyMountainsAndLollipops(lolliSpin: Float, bob: Float) {
    val w = size.width
    val h = size.height
    // Left pink berry peak
    drawFrostedMountain(
        peak = Offset(w * 0.055f, h * 0.255f),
        baseWidth = w * 0.26f,
        baseY = h * 0.38f,
        bodyColor = Color(0xFFE57399),
        frostingColor = Color(0xFFFFF5F8),
        cherryColor = Color(0xFFFF9800)
    )
    // Right grape peak
    drawFrostedMountain(
        peak = Offset(w * 0.32f, h * 0.265f),
        baseWidth = w * 0.24f,
        baseY = h * 0.38f,
        bodyColor = Color(0xFF9C5EC9),
        frostingColor = Color(0xFFF3E5F5),
        cherryColor = Color(0xFFE91E63)
    )
    // Hero center chocolate mountain
    drawFrostedMountain(
        peak = Offset(w * 0.185f, h * 0.205f),
        baseWidth = w * 0.30f,
        baseY = h * 0.38f,
        bodyColor = Color(0xFF9E5A3C),
        frostingColor = Color(0xFFFFFBF2),
        cherryColor = Color(0xFFD50032)
    )

    // Lush emerald bushes at base of mountains
    drawCircle(Color(0xFF2E9E5B), radius = w * 0.09f, center = Offset(w * 0.06f, h * 0.365f))
    drawCircle(Color(0xFF39B568), radius = w * 0.11f, center = Offset(w * 0.21f, h * 0.36f))
    drawCircle(Color(0xFF2E9E5B), radius = w * 0.10f, center = Offset(w * 0.38f, h * 0.37f))

    // Spinning Swirl Lollipops (cyan, orange-yellow, pink)
    drawLollipopWithStick(Offset(w * 0.155f, h * 0.315f), h * 0.365f, w * 0.044f, Color(0xFF26C6DA), Color.White, lolliSpin)
    drawLollipopWithStick(Offset(w * 0.245f, h * 0.295f), h * 0.355f, w * 0.040f, Color(0xFFFF7043), Color(0xFFFFEE58), -lolliSpin * 0.8f)
    drawLollipopWithStick(Offset(w * 0.365f, h * 0.32f), h * 0.365f, w * 0.032f, Color(0xFFFFA726), Color(0xFFFFF59D), lolliSpin * 0.7f)
    drawLollipopWithStick(Offset(w * 0.43f, h * 0.295f), h * 0.355f, w * 0.038f, Color(0xFFEC407A), Color.White, -lolliSpin)

    // Pastel cotton-candy trees swaying gently
    val sway = bob * 4f
    drawCottonCandyTree(Offset(w * 0.08f, h * 0.405f), w * 0.055f, Color(0xFFF48FB1), sway)
    drawCottonCandyTree(Offset(w * 0.045f, h * 0.425f), w * 0.042f, Color(0xFFFFB74D), -sway)
    drawCottonCandyTree(Offset(w * 0.43f, h * 0.385f), w * 0.048f, Color(0xFFEF6C82), sway * 0.8f)
    drawCottonCandyTree(Offset(w * 0.50f, h * 0.388f), w * 0.038f, Color(0xFF8BC34A), -sway * 0.6f)
}

private fun DrawScope.drawFrostedMountain(
    peak: Offset,
    baseWidth: Float,
    baseY: Float,
    bodyColor: Color,
    frostingColor: Color,
    cherryColor: Color
) {
    val halfW = baseWidth / 2f
    val mountain = Path().apply {
        moveTo(peak.x - halfW, baseY)
        quadraticTo(peak.x - halfW * 0.45f, peak.y + (baseY - peak.y) * 0.22f, peak.x, peak.y)
        quadraticTo(peak.x + halfW * 0.45f, peak.y + (baseY - peak.y) * 0.22f, peak.x + halfW, baseY)
        close()
    }
    drawPath(mountain, color = bodyColor)
    drawPath(mountain, color = Color(0xFF4E2A1E).copy(alpha = 0.28f), style = Stroke(width = 3f))

    // Dripping cream frosting cap
    val dripY = peak.y + (baseY - peak.y) * 0.36f
    val capW = halfW * 0.48f
    val frosting = Path().apply {
        moveTo(peak.x - capW, dripY)
        quadraticTo(peak.x - capW * 0.55f, peak.y + 8f, peak.x, peak.y)
        quadraticTo(peak.x + capW * 0.55f, peak.y + 8f, peak.x + capW, dripY)
        quadraticTo(peak.x + capW * 0.55f, dripY + 18f, peak.x + capW * 0.22f, dripY + 4f)
        quadraticTo(peak.x, dripY + 22f, peak.x - capW * 0.28f, dripY + 5f)
        quadraticTo(peak.x - capW * 0.65f, dripY + 18f, peak.x - capW, dripY)
        close()
    }
    drawPath(frosting, color = frostingColor)

    // Colorful sprinkles
    val sprinkleColors = listOf(Color(0xFF29B6F6), Color(0xFFFF4081), Color(0xFFFFCA28), Color(0xFF66BB6A))
    for (i in 0..5) {
        val sx = peak.x - capW * 0.55f + i * (capW * 0.22f)
        val sy = peak.y + (dripY - peak.y) * (0.45f + (i % 2) * 0.28f)
        drawLine(
            color = sprinkleColors[i % sprinkleColors.size],
            start = Offset(sx, sy),
            end = Offset(sx + 7f, sy + 4f),
            strokeWidth = 4.5f,
            cap = StrokeCap.Round
        )
    }

    // Cherry on top with glossy shine
    drawCircle(cherryColor, radius = baseWidth * 0.085f, center = Offset(peak.x, peak.y - baseWidth * 0.045f))
    drawCircle(Color.White.copy(alpha = 0.7f), radius = baseWidth * 0.025f, center = Offset(peak.x - baseWidth * 0.03f, peak.y - baseWidth * 0.07f))
    drawLine(
        color = Color(0xFF4E342E),
        start = Offset(peak.x, peak.y - baseWidth * 0.12f),
        end = Offset(peak.x - baseWidth * 0.06f, peak.y - baseWidth * 0.20f),
        strokeWidth = 3f,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawLollipopWithStick(
    center: Offset,
    groundY: Float,
    radius: Float,
    primary: Color,
    secondary: Color,
    spinDeg: Float
) {
    drawLine(
        color = Color(0xFFFFF8E1),
        start = Offset(center.x, center.y + radius * 0.8f),
        end = Offset(center.x, groundY),
        strokeWidth = 6f,
        cap = StrokeCap.Round
    )
    drawSwirlLollipop(center, radius, primary, secondary, spinDeg)
}

private fun DrawScope.drawSwirlLollipop(
    center: Offset,
    radius: Float,
    primary: Color,
    secondary: Color,
    spinDeg: Float
) {
    rotate(degrees = spinDeg, pivot = center) {
        drawCircle(primary, radius = radius, center = center)
        drawCircle(secondary, radius = radius * 0.72f, center = center, style = Stroke(width = radius * 0.24f))
        drawCircle(primary, radius = radius * 0.42f, center = center, style = Stroke(width = radius * 0.22f))
        drawCircle(secondary, radius = radius * 0.16f, center = center)
        drawCircle(Color.White.copy(alpha = 0.55f), radius = radius * 0.16f, center = Offset(center.x - radius * 0.35f, center.y - radius * 0.35f))
    }
}

private fun DrawScope.drawCottonCandyTree(base: Offset, radius: Float, puffColor: Color, swayPx: Float) {
    drawLine(
        color = Color(0xFF8D5524),
        start = Offset(base.x, base.y),
        end = Offset(base.x + swayPx * 0.35f, base.y - radius * 1.4f),
        strokeWidth = radius * 0.28f,
        cap = StrokeCap.Round
    )
    val top = Offset(base.x + swayPx, base.y - radius * 1.85f)
    drawCircle(puffColor, radius = radius * 0.9f, center = top)
    drawCircle(puffColor.copy(alpha = 0.92f), radius = radius * 0.65f, center = Offset(top.x - radius * 0.55f, top.y + radius * 0.25f))
    drawCircle(puffColor.copy(alpha = 0.92f), radius = radius * 0.65f, center = Offset(top.x + radius * 0.55f, top.y + radius * 0.25f))
}

private fun DrawScope.drawSunlitMeadowHills() {
    val w = size.width
    val h = size.height
    // Base lush emerald meadow
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF6CC84E), Color(0xFF89D948), Color(0xFF6AB53A), Color(0xFF4F8E2C)),
            startY = h * 0.35f,
            endY = h
        ),
        topLeft = Offset(0f, h * 0.35f),
        size = Size(w, h * 0.66f)
    )
    // Upper-left teal-green Candy Mountains foothill
    val foothill = Path().apply {
        moveTo(0f, h * 0.34f)
        quadraticTo(w * 0.36f, h * 0.32f, w * 0.64f, h * 0.42f)
        lineTo(0f, h * 0.52f)
        close()
    }
    drawPath(foothill, color = Color(0xFF53C27A))

    // Sunlit yellow-lime central Strawberry Fields rolling hill
    val berryHill = Path().apply {
        moveTo(0f, h * 0.53f)
        quadraticTo(w * 0.56f, h * 0.36f, w * 1.05f, h * 0.42f)
        lineTo(w * 1.05f, h * 0.68f)
        lineTo(0f, h * 0.72f)
        close()
    }
    drawPath(
        berryHill,
        brush = Brush.verticalGradient(
            listOf(Color(0xFFA9E34B), Color(0xFF7FD13B)),
            startY = h * 0.36f,
            endY = h * 0.72f
        )
    )
}

private fun DrawScope.drawGiantStrawberriesAndBushes(bob: Float) {
    val w = size.width
    val h = size.height
    // Giant glossy 3D strawberries on the right hillside (matching reference!)
    draw3DStrawberry(Offset(w * 0.89f, h * 0.375f), w * 0.088f)
    draw3DStrawberry(Offset(w * 0.76f, h * 0.388f), w * 0.056f)
    draw3DStrawberry(Offset(w * 0.96f, h * 0.415f), w * 0.078f)

    // Plump berry bushes in Strawberry Fields
    drawBerryBush(Offset(w * 0.62f, h * 0.485f), w * 0.11f)
    drawBerryBush(Offset(w * 0.95f, h * 0.525f), w * 0.085f)
    drawBerryBush(Offset(w * 0.39f, h * 0.578f), w * 0.082f)
    drawBerryBush(Offset(w * 0.41f, h * 0.675f), w * 0.088f)

    // Pine tree on lower-left hill
    val px = w * 0.055f
    val py = h * 0.66f
    drawRect(Color(0xFF795548), topLeft = Offset(px - 8f, py), size = Size(16f, 34f))
    val pine = Path().apply {
        moveTo(px, py - 95f)
        lineTo(px + 48f, py + 4f)
        lineTo(px - 48f, py + 4f)
        close()
    }
    drawPath(pine, color = Color(0xFF43A047))
    drawPath(
        Path().apply {
            moveTo(px, py - 110f)
            lineTo(px + 34f, py - 45f)
            lineTo(px - 34f, py - 45f)
            close()
        },
        color = Color(0xFF66BB6A)
    )
}

private fun DrawScope.draw3DStrawberry(center: Offset, radius: Float) {
    val berryPath = Path().apply {
        moveTo(center.x, center.y - radius * 0.85f)
        cubicTo(
            center.x + radius * 1.15f, center.y - radius * 0.75f,
            center.x + radius * 0.95f, center.y + radius * 0.75f,
            center.x, center.y + radius * 0.95f
        )
        cubicTo(
            center.x - radius * 0.95f, center.y + radius * 0.75f,
            center.x - radius * 1.15f, center.y - radius * 0.75f,
            center.x, center.y - radius * 0.85f
        )
        close()
    }
    drawPath(
        berryPath,
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFF6B81), Color(0xFFE53935), Color(0xFFB71C1C)),
            center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f),
            radius = radius * 1.4f
        )
    )
    // Gloss highlight
    drawOval(
        color = Color.White.copy(alpha = 0.35f),
        topLeft = Offset(center.x - radius * 0.45f, center.y - radius * 0.45f),
        size = Size(radius * 0.32f, radius * 0.50f)
    )
    // Golden seeds
    val seedOffsets = listOf(
        -0.32f to -0.05f, 0.05f to -0.15f, 0.35f to 0.0f,
        -0.20f to 0.30f, 0.18f to 0.32f, 0.0f to 0.56f
    )
    seedOffsets.forEach { (sx, sy) ->
        drawCircle(
            color = Color(0xFFFFE082),
            radius = radius * 0.065f,
            center = Offset(center.x + sx * radius, center.y + sy * radius)
        )
    }
    // Green leafy crown
    drawOval(
        color = Color(0xFF43A047),
        topLeft = Offset(center.x - radius * 0.62f, center.y - radius * 0.95f),
        size = Size(radius * 1.24f, radius * 0.38f)
    )
}

private fun DrawScope.drawBerryBush(center: Offset, radius: Float) {
    drawCircle(Color(0xFF388E3C), radius = radius * 0.62f, center = Offset(center.x - radius * 0.45f, center.y))
    drawCircle(Color(0xFF43A047), radius = radius * 0.72f, center = Offset(center.x, center.y - radius * 0.12f))
    drawCircle(Color(0xFF388E3C), radius = radius * 0.58f, center = Offset(center.x + radius * 0.48f, center.y + radius * 0.05f))
    // Mini berries on bush
    val berries = listOf(-0.35f to 0.08f, 0.08f to -0.18f, 0.40f to 0.12f, -0.05f to 0.22f)
    berries.forEach { (bx, by) ->
        drawCircle(Color(0xFFE53935), radius = radius * 0.12f, center = Offset(center.x + bx * radius, center.y + by * radius))
    }
}

private fun DrawScope.drawAnimatedChocolateRiver(riverFlow: Float) {
    val w = size.width
    val h = size.height
    // Main Chocolate River stream curving from mid-left through center-right to bottom-right
    val mainRiver = Path().apply {
        moveTo(w * 0.40f, h * 0.565f)
        cubicTo(w * 0.22f, h * 0.57f, w * 0.24f, h * 0.64f, w * 0.52f, h * 0.655f)
        cubicTo(w * 0.76f, h * 0.67f, w * 0.86f, h * 0.77f, w * 0.84f, h * 0.96f)
    }
    // Secondary tributary coming in from right hillside (Cacao Falls)
    val sideStream = Path().apply {
        moveTo(w * 1.02f, h * 0.56f)
        cubicTo(w * 0.82f, h * 0.57f, w * 0.80f, h * 0.63f, w * 0.68f, h * 0.665f)
    }
    // Lower-left chocolate pool beneath level 26
    val lowerBranch = Path().apply {
        moveTo(w * 0.58f, h * 0.66f)
        cubicTo(w * 0.48f, h * 0.75f, w * 0.30f, h * 0.82f, w * 0.14f, h * 0.94f)
    }

    // Dark chocolate riverbanks
    drawPath(mainRiver, color = Color(0xFF4E230F), style = Stroke(width = w * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(sideStream, color = Color(0xFF4E230F), style = Stroke(width = w * 0.11f, cap = StrokeCap.Round))
    drawPath(lowerBranch, color = Color(0xFF4E230F), style = Stroke(width = w * 0.16f, cap = StrokeCap.Round))

    // Rich milk-chocolate flow
    drawPath(mainRiver, color = Color(0xFF7B3F1D), style = Stroke(width = w * 0.105f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(sideStream, color = Color(0xFF7B3F1D), style = Stroke(width = w * 0.082f, cap = StrokeCap.Round))
    drawPath(lowerBranch, color = Color(0xFF7B3F1D), style = Stroke(width = w * 0.125f, cap = StrokeCap.Round))

    // Animated glossy caramel ripples gliding downstream
    for (i in 0..5) {
        val t = (riverFlow + i / 6f) % 1f
        val rx = w * (0.30f + t * 0.52f)
        val ry = h * (0.625f + t * 0.24f) + sin(t * 2f * PI).toFloat() * 14f
        drawArc(
            color = Color(0xFFD7A074).copy(alpha = 0.55f * (1f - kotlin.math.abs(t - 0.5f) * 1.5f).coerceIn(0.1f, 1f)),
            startAngle = 15f,
            sweepAngle = 120f,
            useCenter = false,
            topLeft = Offset(rx - 22f, ry - 9f),
            size = Size(44f, 18f),
            style = Stroke(width = 4f, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawWoodenRopeBridge() {
    val w = size.width
    val h = size.height
    val bx = w * 0.635f
    val by = h * 0.672f
    val bw = w * 0.27f
    val bh = h * 0.055f

    withTransform({
        rotate(degrees = -22f, pivot = Offset(bx, by))
    }) {
        // Cast shadow on chocolate river
        drawRoundRect(
            color = Color(0xFF2B1105).copy(alpha = 0.45f),
            topLeft = Offset(bx - bw / 2f + 4f, by - bh / 2f + 12f),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(10f, 10f)
        )
        // Individual beveled timber planks
        val plankCount = 7
        val plankW = bw / plankCount
        for (i in 0 until plankCount) {
            val px = bx - bw / 2f + i * plankW
            drawRoundRect(
                color = if (i % 2 == 0) Color(0xFFB5743E) else Color(0xFFA06331),
                topLeft = Offset(px + 2f, by - bh / 2f),
                size = Size(plankW - 4f, bh),
                cornerRadius = CornerRadius(5f, 5f)
            )
            drawRoundRect(
                color = Color(0xFF5D3313),
                topLeft = Offset(px + 2f, by - bh / 2f),
                size = Size(plankW - 4f, bh),
                cornerRadius = CornerRadius(5f, 5f),
                style = Stroke(width = 2f)
            )
        }
        // Wooden corner posts & rope handrails
        val postPositions = listOf(
            Offset(bx - bw / 2f, by - bh / 2f - 10f),
            Offset(bx + bw / 2f, by - bh / 2f - 10f),
            Offset(bx - bw / 2f, by + bh / 2f - 8f),
            Offset(bx + bw / 2f, by + bh / 2f - 8f)
        )
        // Top & bottom ropes
        drawLine(Color(0xFFE0C097), postPositions[0], postPositions[1], strokeWidth = 4.5f, cap = StrokeCap.Round)
        drawLine(Color(0xFFE0C097), postPositions[2], postPositions[3], strokeWidth = 4.5f, cap = StrokeCap.Round)
        postPositions.forEach { p ->
            drawRoundRect(
                color = Color(0xFF7B441C),
                topLeft = Offset(p.x - 5f, p.y - 6f),
                size = Size(10f, 22f),
                cornerRadius = CornerRadius(4f, 4f)
            )
            drawCircle(Color(0xFFD7A06A), radius = 5f, center = Offset(p.x, p.y - 4f))
        }
    }
}

private fun DrawScope.drawFloatingRiverPopsicles(bob: Float) {
    val w = size.width
    val h = size.height
    val dy = bob * 5f
    // Purple striped popsicle on river bank
    val p1 = Offset(w * 0.68f, h * 0.76f + dy)
    drawLine(Color(0xFFFFE0B2), Offset(p1.x, p1.y + 12f), Offset(p1.x, p1.y + 34f), strokeWidth = 7f, cap = StrokeCap.Round)
    drawRoundRect(Color(0xFF9575CD), Offset(p1.x - 16f, p1.y - 24f), Size(32f, 40f), CornerRadius(14f, 14f))
    drawRoundRect(Color(0xFFD1C4E9), Offset(p1.x - 10f, p1.y - 18f), Size(8f, 24f), CornerRadius(4f, 4f))

    // Pink round lollipop next to it
    val p2 = Offset(w * 0.645f, h * 0.79f - dy * 0.8f)
    drawLine(Color(0xFFFFF8E1), Offset(p2.x, p2.y + 10f), Offset(p2.x, p2.y + 28f), strokeWidth = 5f, cap = StrokeCap.Round)
    drawCircle(Color(0xFFFF4081), radius = 14f, center = p2)
    drawCircle(Color.White.copy(alpha = 0.6f), radius = 4f, center = Offset(p2.x - 4f, p2.y - 4f))
}

private fun DrawScope.drawMeadowFlowersAndMushrooms(bob: Float) {
    val w = size.width
    val h = size.height
    val mushrooms = listOf(
        Offset(w * 0.72f, h * 0.59f),
        Offset(w * 0.28f, h * 0.665f)
    )
    mushrooms.forEach { m ->
        drawRoundRect(Color(0xFFFFF3E0), Offset(m.x - 6f, m.y), Size(12f, 16f), CornerRadius(4f, 4f))
        drawOval(Color(0xFFEC407A), Offset(m.x - 16f, m.y - 11f), Size(32f, 18f))
        drawCircle(Color.White, radius = 3.5f, center = Offset(m.x - 6f, m.y - 4f))
        drawCircle(Color.White, radius = 3f, center = Offset(m.x + 6f, m.y - 3f))
    }

    val flowers = listOf(
        Offset(w * 0.11f, h * 0.50f) to Color(0xFFFF80AB),
        Offset(w * 0.06f, h * 0.55f) to Color(0xFFFFFFFF),
        Offset(w * 0.50f, h * 0.595f) to Color(0xFFFFFFFF),
        Offset(w * 0.30f, h * 0.64f) to Color(0xFFFFD54F),
        Offset(w * 0.35f, h * 0.645f) to Color(0xFFFFCA28),
        Offset(w * 0.94f, h * 0.71f) to Color(0xFFFFFFFF)
    )
    flowers.forEachIndexed { idx, (pos, color) ->
        val fx = pos.x + sin((bob + idx) * 1.4f) * 2f
        val fy = pos.y
        for (p in 0..4) {
            val angle = p * (2.0 * PI / 5.0)
            drawCircle(
                color = color,
                radius = 5.5f,
                center = Offset(fx + (cos(angle) * 7f).toFloat(), fy + (sin(angle) * 7f).toFloat())
            )
        }
        drawCircle(Color(0xFFFFB300), radius = 4f, center = Offset(fx, fy))
    }
}

private fun DrawScope.drawGlowingLevelTrail(waypoints: List<Pair<Float, Float>>) {
    if (waypoints.size < 2) return
    val w = size.width
    val h = size.height
    val pts = waypoints.map { Offset(it.first * w, it.second * h) }
    val trailPath = Path().apply {
        moveTo(pts.first().x, pts.first().y)
        for (i in 0 until pts.lastIndex) {
            val p0 = pts[i]
            val p1 = pts[i + 1]
            val mid = Offset((p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f)
            if (i == 0) {
                lineTo(mid.x, mid.y)
            } else {
                quadraticTo(p0.x, p0.y, mid.x, mid.y)
            }
        }
        lineTo(pts.last().x, pts.last().y)
    }

    // Warm outer golden halo glow
    drawPath(
        trailPath,
        color = Color(0xFFFFE082).copy(alpha = 0.45f),
        style = Stroke(width = w * 0.088f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    // Cream-gold road body
    drawPath(
        trailPath,
        color = Color(0xFFFFF3C4),
        style = Stroke(width = w * 0.056f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    // Luminous white center shimmer
    drawPath(
        trailPath,
        color = Color.White.copy(alpha = 0.85f),
        style = Stroke(width = w * 0.022f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawBottomRightCloudBank(cloudDrift: Float) {
    val w = size.width
    val h = size.height
    val dx = (cloudDrift - 0.5f) * 14f
    val cColor = Color(0xFFF3EEFF).copy(alpha = 0.94f)
    drawCircle(cColor, radius = w * 0.16f, center = Offset(w * 0.96f + dx, h * 0.96f))
    drawCircle(cColor, radius = w * 0.14f, center = Offset(w * 0.84f + dx, h * 0.95f))
    drawCircle(cColor, radius = w * 0.11f, center = Offset(w * 0.75f + dx, h * 0.98f))
    drawCircle(Color.White.copy(alpha = 0.92f), radius = w * 0.13f, center = Offset(w * 0.92f, h * 0.87f))
}
