package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.example.game.LevelCatalog
import com.example.game.MapBiome
import com.example.util.DeviceCapability
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-bleed living 3D fantasy backdrop for HomeScreen:
 * - Volumetric 3D soaring candy dragon gliding across the sky with flapping wings & stardust sparks
 * - Cozy isometric 3D gingerbread house with glowing windows & rising chimney smoke puffs
 * - Slithering 3D emerald-gold garden snake with glossy scale highlights & flicking forked tongue
 * - Rotating 3D candy windmill, pastel hills, and drifting magical lanterns/butterflies
 */
@Composable
fun Animated3DHomeBackdrop(
    modifier: Modifier = Modifier
) {
    val reducedMotion = DeviceCapability.isReducedMotionEnabled
    val phase = if (reducedMotion) {
        0.28f
    } else {
        val transition = rememberInfiniteTransition(label = "home_3d_world")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "home_3d_phase"
        )
        p
    }
    val fastPhase = if (reducedMotion) {
        0.35f
    } else {
        val transition = rememberInfiniteTransition(label = "home_3d_creatures")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "home_3d_fast"
        )
        p
    }

    val slowAngle = phase * 2f * PI.toFloat()
    val fastAngle = fastPhase * 2f * PI.toFloat()

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
    ) {
        val w = size.width
        val h = size.height

        // Soft ambient floating clouds
        for (i in 0..3) {
            val drift = ((phase + i * 0.27f) % 1f) * (w + 180f) - 90f
            val cy = h * (0.11f + (i % 2) * 0.08f)
            drawOval(
                color = Color.White.copy(alpha = 0.14f),
                topLeft = Offset(drift, cy),
                size = Size(125.dp.toPx(), 34.dp.toPx())
            )
            drawOval(
                color = Color.White.copy(alpha = 0.12f),
                topLeft = Offset(drift + 28.dp.toPx(), cy - 12.dp.toPx()),
                size = Size(78.dp.toPx(), 28.dp.toPx())
            )
        }

        // Rolling layered 3D candy hills along lower horizon
        val backHill = Path().apply {
            moveTo(0f, h * 0.84f)
            quadraticTo(w * 0.28f, h * 0.72f, w * 0.56f, h * 0.81f)
            quadraticTo(w * 0.82f, h * 0.89f, w, h * 0.77f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = backHill,
            brush = Brush.verticalGradient(
                listOf(Color(0xFF8E24AA).copy(alpha = 0.34f), Color(0xFF311B92).copy(alpha = 0.52f))
            )
        )

        val frontHill = Path().apply {
            moveTo(0f, h * 0.88f)
            quadraticTo(w * 0.24f, h * 0.81f, w * 0.52f, h * 0.89f)
            quadraticTo(w * 0.78f, h * 0.95f, w, h * 0.85f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = frontHill,
            brush = Brush.verticalGradient(
                listOf(Color(0xFF00897B).copy(alpha = 0.30f), Color(0xFF1A237E).copy(alpha = 0.55f))
            )
        )

        // Rotating 3D Candy Windmill on far-right hillside
        drawBackdrop3DWindmill(
            baseX = w * 0.88f,
            baseY = h * 0.82f,
            heightPx = 68.dp.toPx(),
            angle = slowAngle * 2f,
            alpha = 0.58f
        )

        // Cozy Isometric 3D Gingerbread House on lower-left hill
        drawBackdrop3DHouse(
            centerX = w * 0.14f,
            baseY = h * 0.86f,
            widthPx = 68.dp.toPx(),
            heightPx = 56.dp.toPx(),
            wallFront = Color(0xFFFFE0B2),
            wallSide = Color(0xFFD7A86E),
            roofFront = Color(0xFFFF4081),
            roofSide = Color(0xFFC2185B),
            windowGlow = Color(0xFFFFF176),
            angle = fastAngle,
            alpha = 0.72f
        )

        // Slithering 3D Emerald-Gold Candy Snake along lower-right hillside
        drawBackdrop3DSnake(
            originX = w * 0.74f,
            originY = h * 0.91f,
            lengthPx = 76.dp.toPx(),
            bodyColor = Color(0xFF00E676),
            bellyColor = Color(0xFFFFF176),
            stripeColor = Color(0xFF00695C),
            angle = fastAngle,
            alpha = 0.78f
        )

        // Soaring 3D Dragon gliding smoothly across upper-right sky
        val dragonX = w * (0.15f + 0.70f * ((sin(slowAngle) + 1f) * 0.5f))
        val dragonY = h * 0.20f + sin(fastAngle) * 10.dp.toPx()
        val facingRight = cos(slowAngle) >= 0f
        drawBackdrop3DDragon(
            centerX = dragonX,
            centerY = dragonY,
            scale = 0.92f,
            bodyColor = Color(0xFFFF80AB),
            bellyColor = Color(0xFFFFE082),
            wingColor = Color(0xFF7B1FA2),
            breathColor = Color(0xFFFFEA00),
            facingRight = facingRight,
            angle = fastAngle,
            phase = fastPhase,
            alpha = 0.76f
        )

        // Floating glowing fireflies & fluttering candy butterflies
        for (i in 0..7) {
            val fx = w * ((i * 0.13f + phase * (0.3f + (i % 3) * 0.15f)) % 1f)
            val fy = h * (0.28f + (i % 4) * 0.16f) + sin(fastAngle + i * 1.3f) * 14.dp.toPx()
            val glowR = (3.5f + (i % 3) * 1.5f).dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFF59D).copy(alpha = 0.65f), Color.Transparent),
                    center = Offset(fx, fy),
                    radius = glowR * 2.2f
                ),
                radius = glowR * 2.2f,
                center = Offset(fx, fy)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.75f),
                radius = glowR * 0.45f,
                center = Offset(fx, fy)
            )
        }
    }
}

/**
 * Biome-aware subtle 3D fantasy backdrop rendered behind the Match-3 gameplay arena.
 * Low-opacity atmospheric depth keeps candies crisp and high-contrast while bringing
 * animated 3D dragons, castles/houses, and slithering guardian snakes into every level.
 */
@Composable
fun Animated3DGameplayBackdrop(
    levelId: Int,
    modifier: Modifier = Modifier
) {
    val biome = LevelCatalog.getChapterForLevel(levelId).biome
    val reducedMotion = DeviceCapability.isReducedMotionEnabled

    val phase = if (reducedMotion) {
        0.3f
    } else {
        val transition = rememberInfiniteTransition(label = "game_3d_bg_$levelId")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 10000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "game_3d_bg_phase"
        )
        p
    }
    val fastPhase = if (reducedMotion) {
        0.25f
    } else {
        val transition = rememberInfiniteTransition(label = "game_3d_fast_$levelId")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "game_3d_fast_phase"
        )
        p
    }

    val slowAngle = phase * 2f * PI.toFloat()
    val fastAngle = fastPhase * 2f * PI.toFloat()

    val palette = when (biome) {
        MapBiome.Jungle -> listOf(Color(0xFF00E676), Color(0xFF1B5E20), Color(0xFFB9F6CA), Color(0xFF69F0AE), Color(0xFF004D40), Color(0xFF2E7D32))
        MapBiome.Winter -> listOf(Color(0xFF40C4FF), Color(0xFF01579B), Color(0xFFE1F5FE), Color(0xFF80D8FF), Color(0xFF006064), Color(0xFF4FC3F7))
        MapBiome.Meadow -> listOf(Color(0xFFCE93D8), Color(0xFF6A1B9A), Color(0xFFFF80AB), Color(0xFFFFAB40), Color(0xFF880E4F), Color(0xFFE91E63))
        MapBiome.Desert -> listOf(Color(0xFFFFB74D), Color(0xFFBF360C), Color(0xFFFFEA00), Color(0xFFFFD54F), Color(0xFF6D4C41), Color(0xFFD84315))
        MapBiome.Ocean -> listOf(Color(0xFF18FFFF), Color(0xFF006064), Color(0xFF84FFFF), Color(0xFF64FFDA), Color(0xFF01579B), Color(0xFF0288D1))
        MapBiome.Volcano -> listOf(Color(0xFFFF5252), Color(0xFF7F0000), Color(0xFFFFAB40), Color(0xFFFF7043), Color(0xFF3E2723), Color(0xFFD50000))
    }
    val dragonBody = palette[0]
    val dragonWing = palette[1]
    val dragonBreath = palette[2]
    val snakeBody = palette[3]
    val snakeStripe = palette[4]
    val houseRoof = palette[5]

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
    ) {
        val w = size.width
        val h = size.height

        // Subtle atmospheric horizon silhouette
        val horizon = Path().apply {
            moveTo(0f, h * 0.90f)
            quadraticTo(w * 0.30f, h * 0.84f, w * 0.58f, h * 0.91f)
            quadraticTo(w * 0.84f, h * 0.96f, w, h * 0.88f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(horizon, color = Color.Black.copy(alpha = 0.18f))

        // Translucent 3D Biome House on lower-left corner behind boosters
        drawBackdrop3DHouse(
            centerX = w * 0.11f,
            baseY = h * 0.93f,
            widthPx = 56.dp.toPx(),
            heightPx = 46.dp.toPx(),
            wallFront = Color(0xFFFFF3E0),
            wallSide = Color(0xFFBCAAA4),
            roofFront = houseRoof,
            roofSide = houseRoof.copy(alpha = 0.72f),
            windowGlow = Color(0xFFFFF176),
            angle = fastAngle,
            alpha = 0.34f
        )

        // Subtle 3D Guardian Snake gliding near bottom-right
        drawBackdrop3DSnake(
            originX = w * 0.82f,
            originY = h * 0.94f,
            lengthPx = 64.dp.toPx(),
            bodyColor = snakeBody,
            bellyColor = Color(0xFFFFF59D),
            stripeColor = snakeStripe,
            angle = fastAngle,
            alpha = 0.38f
        )

        // Subtle 3D Biome Dragon soaring high behind top header
        val dx = w * (0.18f + 0.64f * ((sin(slowAngle + levelId) + 1f) * 0.5f))
        val dy = h * 0.14f + sin(fastAngle) * 7.dp.toPx()
        drawBackdrop3DDragon(
            centerX = dx,
            centerY = dy,
            scale = 0.78f,
            bodyColor = dragonBody,
            bellyColor = Color(0xFFFFF59D),
            wingColor = dragonWing,
            breathColor = dragonBreath,
            facingRight = cos(slowAngle + levelId) >= 0f,
            angle = fastAngle,
            phase = fastPhase,
            alpha = 0.38f
        )

        // Soft drifting biome ambient motes
        for (i in 0..5) {
            val mx = w * ((i * 0.19f + phase * 0.35f) % 1f)
            val my = h * ((0.18f + i * 0.14f + phase * 0.18f) % 0.92f)
            drawCircle(
                color = dragonBreath.copy(alpha = 0.22f),
                radius = (2.5f + (i % 3)).dp.toPx(),
                center = Offset(mx, my)
            )
        }
    }
}

private fun DrawScope.drawBackdrop3DHouse(
    centerX: Float,
    baseY: Float,
    widthPx: Float,
    heightPx: Float,
    wallFront: Color,
    wallSide: Color,
    roofFront: Color,
    roofSide: Color,
    windowGlow: Color,
    angle: Float,
    alpha: Float
) {
    val wallH = heightPx * 0.56f
    val wallW = widthPx * 0.68f
    val sideDepth = widthPx * 0.28f
    val left = centerX - wallW * 0.55f
    val top = baseY - wallH

    // Ground cast shadow
    drawOval(
        color = Color.Black.copy(alpha = 0.24f * alpha),
        topLeft = Offset(left - 6.dp.toPx(), baseY - 5.dp.toPx()),
        size = Size(widthPx + 10.dp.toPx(), 12.dp.toPx())
    )

    // 3D chimney + animated rising smoke puffs
    val chX = left + wallW * 0.72f
    val chTop = top - heightPx * 0.34f
    drawRect(
        color = wallSide.copy(alpha = alpha),
        topLeft = Offset(chX, chTop),
        size = Size(widthPx * 0.14f, heightPx * 0.32f)
    )
    for (p in 0..2) {
        val drift = ((angle / (2f * PI.toFloat()) + p * 0.33f) % 1f)
        drawCircle(
            color = Color.White.copy(alpha = (1f - drift) * 0.45f * alpha),
            radius = (3f + drift * 5f).dp.toPx(),
            center = Offset(chX + widthPx * 0.08f + sin(angle + p) * 4.dp.toPx(), chTop - drift * 22.dp.toPx())
        )
    }

    // 3D Extruded Right Side Wall (darker perspective plane)
    val sideWall = Path().apply {
        moveTo(left + wallW, top)
        lineTo(left + wallW + sideDepth, top - heightPx * 0.08f)
        lineTo(left + wallW + sideDepth, baseY - heightPx * 0.08f)
        lineTo(left + wallW, baseY)
        close()
    }
    drawPath(sideWall, color = wallSide.copy(alpha = alpha))

    // Front Lit Wall with subtle vertical gradient
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(wallFront.copy(alpha = alpha), wallSide.copy(alpha = alpha * 0.9f))),
        topLeft = Offset(left, top),
        size = Size(wallW, wallH),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
    )

    // 3D Isometric Roof (side slope + lit front gable)
    val apexX = left + wallW * 0.5f
    val apexY = top - heightPx * 0.44f
    val sideRoof = Path().apply {
        moveTo(apexX, apexY)
        lineTo(apexX + sideDepth, apexY - heightPx * 0.07f)
        lineTo(left + wallW + sideDepth + 4.dp.toPx(), top - heightPx * 0.06f)
        lineTo(left + wallW + 3.dp.toPx(), top + 2.dp.toPx())
        close()
    }
    drawPath(sideRoof, color = roofSide.copy(alpha = alpha))

    val frontRoof = Path().apply {
        moveTo(apexX, apexY)
        lineTo(left - 5.dp.toPx(), top + 2.dp.toPx())
        lineTo(left + wallW + 4.dp.toPx(), top + 2.dp.toPx())
        close()
    }
    drawPath(frontRoof, color = roofFront.copy(alpha = alpha))

    // Door & glowing warm window
    val doorW = wallW * 0.28f
    val doorH = wallH * 0.54f
    drawRoundRect(
        color = Color(0xFF5D4037).copy(alpha = alpha),
        topLeft = Offset(left + wallW * 0.52f, baseY - doorH),
        size = Size(doorW, doorH),
        cornerRadius = CornerRadius(doorW * 0.5f, doorW * 0.5f)
    )
    val pulse = 0.78f + 0.20f * sin(angle * 2f)
    drawRoundRect(
        color = windowGlow.copy(alpha = pulse * alpha),
        topLeft = Offset(left + wallW * 0.14f, top + wallH * 0.26f),
        size = Size(wallW * 0.24f, wallW * 0.24f),
        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
    )
}

private fun DrawScope.drawBackdrop3DWindmill(
    baseX: Float,
    baseY: Float,
    heightPx: Float,
    angle: Float,
    alpha: Float
) {
    val towerW = heightPx * 0.34f
    val topY = baseY - heightPx
    val towerPath = Path().apply {
        moveTo(baseX - towerW * 0.34f, topY + heightPx * 0.18f)
        lineTo(baseX + towerW * 0.34f, topY + heightPx * 0.18f)
        lineTo(baseX + towerW * 0.56f, baseY)
        lineTo(baseX - towerW * 0.56f, baseY)
        close()
    }
    drawPath(
        path = towerPath,
        brush = Brush.horizontalGradient(
            listOf(Color(0xFFFFF8E1).copy(alpha = alpha), Color(0xFFD7CCC8).copy(alpha = alpha))
        )
    )
    // Conical dome cap
    val capPath = Path().apply {
        moveTo(baseX, topY)
        lineTo(baseX - towerW * 0.44f, topY + heightPx * 0.22f)
        lineTo(baseX + towerW * 0.44f, topY + heightPx * 0.22f)
        close()
    }
    drawPath(capPath, color = Color(0xFFE91E63).copy(alpha = alpha))

    // 4 rotating windmill sails
    val hub = Offset(baseX, topY + heightPx * 0.24f)
    val bladeLen = heightPx * 0.42f
    for (b in 0..3) {
        val rad = angle + b * (PI.toFloat() / 2f)
        val end = Offset(hub.x + cos(rad) * bladeLen, hub.y + sin(rad) * bladeLen)
        drawLine(
            color = Color(0xFFFFE082).copy(alpha = alpha),
            start = hub,
            end = end,
            strokeWidth = 3.5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
    drawCircle(color = Color.White.copy(alpha = alpha), radius = 4.dp.toPx(), center = hub)
}

private fun DrawScope.drawBackdrop3DSnake(
    originX: Float,
    originY: Float,
    lengthPx: Float,
    bodyColor: Color,
    bellyColor: Color,
    stripeColor: Color,
    angle: Float,
    alpha: Float
) {
    val segments = 9
    val points = (0..segments).map { idx ->
        val t = idx.toFloat() / segments.toFloat()
        val x = originX - t * lengthPx
        val y = originY + sin(angle * 1.6f + t * 5.2f) * (lengthPx * 0.12f)
        Offset(x, y)
    }

    // Cast ground shadow beneath snake coils
    val shadowPath = Path().apply {
        moveTo(points.first().x, points.first().y + 4.dp.toPx())
        for (i in 1 until points.size) {
            lineTo(points[i].x, points[i].y + 4.dp.toPx())
        }
    }
    drawPath(
        path = shadowPath,
        color = Color.Black.copy(alpha = 0.26f * alpha),
        style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Volumetric layered snake body segments (tail -> head)
    for (i in segments downTo 0) {
        val t = i.toFloat() / segments.toFloat()
        val r = (3.0f + (1f - t) * 4.5f).dp.toPx()
        val pt = points[i]
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    bellyColor.copy(alpha = alpha),
                    bodyColor.copy(alpha = alpha),
                    stripeColor.copy(alpha = alpha)
                ),
                center = Offset(pt.x - r * 0.25f, pt.y - r * 0.30f),
                radius = r * 1.4f
            ),
            radius = r,
            center = pt
        )
    }

    // Snake Head + Eyes + Animated Flicking Forked Tongue
    val head = points.first()
    val headR = 7.5.dp.toPx()
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(bellyColor.copy(alpha = alpha), bodyColor.copy(alpha = alpha)),
            center = Offset(head.x - 2.dp.toPx(), head.y - 2.dp.toPx()),
            radius = headR * 1.5f
        ),
        topLeft = Offset(head.x - headR, head.y - headR * 0.78f),
        size = Size(headR * 2.1f, headR * 1.55f)
    )
    // Glossy eyes
    drawCircle(Color(0xFFFFEA00).copy(alpha = alpha), radius = 2.2.dp.toPx(), center = Offset(head.x + 3.dp.toPx(), head.y - 2.5.dp.toPx()))
    drawCircle(Color.Black.copy(alpha = alpha), radius = 1.0.dp.toPx(), center = Offset(head.x + 3.4.dp.toPx(), head.y - 2.5.dp.toPx()))

    // Flicking forked tongue
    if (sin(angle * 2.5f) > 0.15f) {
        val tongueBase = Offset(head.x + headR * 1.05f, head.y + 0.5.dp.toPx())
        val tongueMid = Offset(tongueBase.x + 6.dp.toPx(), tongueBase.y)
        drawLine(Color(0xFFFF1744).copy(alpha = alpha), tongueBase, tongueMid, strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawLine(Color(0xFFFF1744).copy(alpha = alpha), tongueMid, Offset(tongueMid.x + 3.dp.toPx(), tongueMid.y - 2.5.dp.toPx()), strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
        drawLine(Color(0xFFFF1744).copy(alpha = alpha), tongueMid, Offset(tongueMid.x + 3.dp.toPx(), tongueMid.y + 2.5.dp.toPx()), strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawBackdrop3DDragon(
    centerX: Float,
    centerY: Float,
    scale: Float,
    bodyColor: Color,
    bellyColor: Color,
    wingColor: Color,
    breathColor: Color,
    facingRight: Boolean,
    angle: Float,
    phase: Float,
    alpha: Float
) {
    val dir = if (facingRight) 1f else -1f
    val unit = 22.dp.toPx() * scale
    val wingFlap = sin(angle * 2f) * (unit * 0.42f)

    // Back 3D shaded wing
    val backWing = Path().apply {
        moveTo(centerX - dir * unit * 0.12f, centerY - unit * 0.06f)
        lineTo(centerX - dir * unit * 0.96f, centerY - unit * 0.92f + wingFlap)
        lineTo(centerX - dir * unit * 0.56f, centerY + unit * 0.10f)
        close()
    }
    drawPath(backWing, color = wingColor.copy(alpha = 0.78f * alpha))

    // Whipping S-curved 3D tail
    val tailWag = sin(angle * 2.2f) * unit * 0.18f
    val tailPath = Path().apply {
        moveTo(centerX - dir * unit * 0.25f, centerY + unit * 0.16f)
        quadraticTo(centerX - dir * unit * 0.95f, centerY + unit * 0.46f + tailWag, centerX - dir * unit * 1.18f, centerY - unit * 0.04f - tailWag)
    }
    drawPath(
        path = tailPath,
        color = bodyColor.copy(alpha = alpha),
        style = Stroke(width = (unit * 0.20f).coerceAtLeast(3f), cap = StrokeCap.Round)
    )

    // Volumetric 3D Torso with radial specular highlight
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(bellyColor.copy(alpha = alpha), bodyColor.copy(alpha = alpha), wingColor.copy(alpha = alpha)),
            center = Offset(centerX + dir * unit * 0.08f, centerY - unit * 0.10f),
            radius = unit * 0.65f
        ),
        topLeft = Offset(centerX - unit * 0.42f, centerY - unit * 0.22f),
        size = Size(unit * 0.84f, unit * 0.54f)
    )

    // Front 3D shaded wing with specular ridge
    val frontWing = Path().apply {
        moveTo(centerX - dir * unit * 0.04f, centerY + unit * 0.04f)
        lineTo(centerX - dir * unit * 1.04f, centerY - unit * 0.56f - wingFlap * 0.75f)
        lineTo(centerX - dir * unit * 0.40f, centerY + unit * 0.22f)
        close()
    }
    drawPath(
        path = frontWing,
        brush = Brush.linearGradient(
            colors = listOf(bodyColor.copy(alpha = alpha), wingColor.copy(alpha = alpha))
        )
    )

    // Head, golden horns & glowing eye
    val headX = centerX + dir * unit * 0.56f
    val headY = centerY - unit * 0.20f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(bellyColor.copy(alpha = alpha), bodyColor.copy(alpha = alpha)),
            center = Offset(headX, headY - unit * 0.08f),
            radius = unit * 0.34f
        ),
        radius = unit * 0.28f,
        center = Offset(headX, headY)
    )
    val horn = Path().apply {
        moveTo(headX - dir * unit * 0.06f, headY - unit * 0.20f)
        lineTo(headX - dir * unit * 0.28f, headY - unit * 0.48f)
        lineTo(headX - dir * unit * 0.18f, headY - unit * 0.14f)
        close()
    }
    drawPath(horn, color = Color(0xFFFFD54F).copy(alpha = alpha))
    drawCircle(Color(0xFFFFEA00).copy(alpha = alpha), radius = (unit * 0.075f).coerceAtLeast(2f), center = Offset(headX + dir * unit * 0.10f, headY - unit * 0.04f))

    // Animated elemental breath sparkles
    for (i in 0..2) {
        val t = (phase + i * 0.33f) % 1f
        val bx = headX + dir * unit * (0.34f + t * 0.85f)
        val by = headY + unit * 0.05f + sin(angle + i * 2f) * unit * 0.12f
        val r = (unit * (0.14f - t * 0.07f)).coerceAtLeast(2f)
        drawCircle(
            color = breathColor.copy(alpha = (1f - t) * 0.85f * alpha),
            radius = r,
            center = Offset(bx, by)
        )
    }
}
