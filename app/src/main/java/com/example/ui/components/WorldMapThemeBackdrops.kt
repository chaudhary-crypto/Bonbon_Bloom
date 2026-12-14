package com.example.ui.components

import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.MapThemeController
import com.example.game.WorldMapTheme
import com.example.util.DeviceCapability
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun worldMapThemeGradient(theme: WorldMapTheme): List<Color> {
    return when (theme) {
        WorldMapTheme.Isometric3DIslands -> listOf(
            Color(0xFF0E1B4C), Color(0xFF233288), Color(0xFF1A6FA8), Color(0xFF0B1C38)
        )
        WorldMapTheme.EmeraldJungle -> listOf(
            Color(0xFF1B5E20), Color(0xFF2E7D32), Color(0xFF00695C), Color(0xFF0D3B2E)
        )
        WorldMapTheme.WinterAlpine -> listOf(
            Color(0xFF1565C0), Color(0xFF0288D1), Color(0xFF26A69A), Color(0xFF0D2B4E)
        )
        WorldMapTheme.CandyMeadow -> listOf(
            Color(0xFFEC407A), Color(0xFFAB47BC), Color(0xFF7E57C2), Color(0xFF3949AB)
        )
        WorldMapTheme.GoldenDesert -> listOf(
            Color(0xFFF57C00), Color(0xFFE65100), Color(0xFFBF360C), Color(0xFF5D2906)
        )
        WorldMapTheme.CoralOcean -> listOf(
            Color(0xFF00838F), Color(0xFF006064), Color(0xFF01579B), Color(0xFF0A2240)
        )
        WorldMapTheme.VolcanoDragonfire -> listOf(
            Color(0xFFB71C1C), Color(0xFF880E4F), Color(0xFF4A148C), Color(0xFF1C0F24)
        )
        WorldMapTheme.SakuraTwilight -> listOf(
            Color(0xFF2A144D), Color(0xFF6A1B6A), Color(0xFFD81B60), Color(0xFF3E1340)
        )
        WorldMapTheme.CosmicGalaxy -> listOf(
            Color(0xFF06071A), Color(0xFF1A0F45), Color(0xFF3A106E), Color(0xFF090B26)
        )
        WorldMapTheme.CrystalAurora -> listOf(
            Color(0xFF071A30), Color(0xFF0E4D64), Color(0xFF1B7A78), Color(0xFF0B132B)
        )
        WorldMapTheme.CandyCarnival -> listOf(
            Color(0xFF1A1047), Color(0xFF4527A0), Color(0xFFC2185B), Color(0xFF1E1347)
        )
        WorldMapTheme.AutoBiome -> listOf(
            Color(0xFF1B5E20), Color(0xFF2E7D32), Color(0xFF00695C), Color(0xFF0D3B2E)
        )
    }
}

fun worldMapRoadColors(theme: WorldMapTheme): List<Color> {
    return when (theme) {
        WorldMapTheme.Isometric3DIslands -> listOf(Color(0xFF4CC9F0), Color(0xFFFFD54F))
        WorldMapTheme.EmeraldJungle -> listOf(Color(0xFFAEEA00), Color(0xFF00E676))
        WorldMapTheme.WinterAlpine -> listOf(Color(0xFF80D8FF), Color(0xFF40C4FF))
        WorldMapTheme.CandyMeadow -> listOf(Color(0xFFFFD54F), Color(0xFFFF80AB))
        WorldMapTheme.GoldenDesert -> listOf(Color(0xFFFFE082), Color(0xFFFF9100))
        WorldMapTheme.CoralOcean -> listOf(Color(0xFF64FFDA), Color(0xFF00B0FF))
        WorldMapTheme.VolcanoDragonfire -> listOf(Color(0xFFFFAB40), Color(0xFFFF5252))
        WorldMapTheme.SakuraTwilight -> listOf(Color(0xFFFFB2DD), Color(0xFFFFD54F))
        WorldMapTheme.CosmicGalaxy -> listOf(Color(0xFF00E5FF), Color(0xFFE040FB))
        WorldMapTheme.CrystalAurora -> listOf(Color(0xFF64FFDA), Color(0xFFB388FF))
        WorldMapTheme.CandyCarnival -> listOf(Color(0xFFFFEA00), Color(0xFFFF4081))
        WorldMapTheme.AutoBiome -> listOf(Color(0xFFFFD54F), Color(0xFF00E676))
    }
}

/**
 * Interactive horizontal picker allowing players to toggle between Auto Chapter Biomes,
 * the flagship 3D Floating Islands theme, and 10 living animated themes live on the World Map.
 */
@Composable
fun WorldMapThemePickerStrip(
    selectedTheme: WorldMapTheme,
    onSelectTheme: (WorldMapTheme) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("world_map_theme_picker_strip"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(WorldMapTheme.entries, key = { it.name }) { theme ->
            val isSelected = theme == selectedTheme
            val swatchColors = if (theme == WorldMapTheme.AutoBiome) {
                listOf(Color(0xFF00E676), Color(0xFF40C4FF), Color(0xFFFF80AB))
            } else {
                worldMapThemeGradient(theme).take(2)
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isSelected) Color(0xFFFFD54F) else Color(0xFF150A2B).copy(alpha = 0.84f),
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = when {
                        isSelected -> Color.White
                        theme.is3DDepthEnabled -> Color(0xFF4CC9F0)
                        else -> Color.White.copy(alpha = 0.30f)
                    }
                ),
                modifier = Modifier
                    .height(48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("map_theme_chip_${theme.name}")
                    .semantics {
                        contentDescription = "${theme.displayName} animated map theme" +
                            if (isSelected) ", selected" else ""
                    }
                    .clickable { onSelectTheme(theme) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(Brush.linearGradient(swatchColors), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(theme.emoji, fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = theme.shortLabel,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
                        color = if (isSelected) Color(0xFF3E2723) else Color.White
                    )
                    if (theme.is3DDepthEnabled) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isSelected) Color(0xFF1A237E) else Color(0xFF4CC9F0)
                        ) {
                            Text(
                                text = "3D",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isSelected) Color.White else Color(0xFF0A1931),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full-screen living animated theme backdrop with smooth crossfade between all 11 concrete
 * themes (including the flagship 3D Floating Islands theme with real 3D crystal projection
 * and floating isometric islands).
 */
@Composable
fun AnimatedWorldMapThemeBackdrop(
    chapterNumber: Int,
    selectedTheme: WorldMapTheme = WorldMapTheme.AutoBiome,
    modifier: Modifier = Modifier
) {
    val resolvedTheme = MapThemeController.resolveThemeForChapter(chapterNumber, selectedTheme)
    val reducedMotion = DeviceCapability.isReducedMotionEnabled

    val phase = if (reducedMotion) {
        0.18f
    } else {
        val transition = rememberInfiniteTransition(label = "world_map_theme_clock")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "world_map_theme_phase"
        )
        animated
    }

    Crossfade(
        targetState = resolvedTheme,
        animationSpec = tween(durationMillis = 480),
        label = "world_map_theme_crossfade",
        modifier = modifier.fillMaxSize()
    ) { theme ->
        val gradientColors = worldMapThemeGradient(theme)
        val anglePhase = phase * (2f * PI.toFloat())

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(colors = gradientColors))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                when (theme) {
                    WorldMapTheme.Isometric3DIslands -> drawIsometric3DIslandsScene(phase, anglePhase)
                    WorldMapTheme.EmeraldJungle -> drawLivingJungleScene(phase, anglePhase)
                    WorldMapTheme.WinterAlpine -> drawLivingWinterScene(phase, anglePhase)
                    WorldMapTheme.CandyMeadow -> drawLivingMeadowScene(phase, anglePhase)
                    WorldMapTheme.GoldenDesert -> drawLivingDesertScene(phase, anglePhase)
                    WorldMapTheme.CoralOcean -> drawLivingOceanScene(phase, anglePhase)
                    WorldMapTheme.VolcanoDragonfire -> drawLivingVolcanoScene(phase, anglePhase)
                    WorldMapTheme.SakuraTwilight -> drawSakuraTwilightScene(phase, anglePhase)
                    WorldMapTheme.CosmicGalaxy -> drawCosmicGalaxyScene(phase, anglePhase)
                    WorldMapTheme.CrystalAurora -> drawCrystalAuroraScene(phase, anglePhase)
                    WorldMapTheme.CandyCarnival -> drawCandyCarnivalScene(phase, anglePhase)
                    WorldMapTheme.AutoBiome -> drawLivingJungleScene(phase, anglePhase)
                }
            }
        }
    }
}

// =============================================================================
// 1. FLAGSHIP 3D FLOATING ISLANDS THEME (True 3D Crystal Rotation & Isometric Islands)
// =============================================================================

private fun DrawScope.drawIsometric3DIslandsScene(phase: Float, anglePhase: Float) {
    val w = size.width
    val h = size.height

    // Volumetric diagonal sky sunbeams
    for (r in 0..3) {
        val beamX = w * (0.12f + r * 0.25f) + sin(anglePhase + r) * (w * 0.03f)
        val beamPath = Path().apply {
            moveTo(beamX, 0f)
            lineTo(beamX + w * 0.14f, 0f)
            lineTo(beamX - w * 0.08f, h * 0.72f)
            lineTo(beamX - w * 0.20f, h * 0.72f)
            close()
        }
        drawPath(
            path = beamPath,
            brush = Brush.verticalGradient(
                listOf(Color(0xFF80D8FF).copy(alpha = 0.13f), Color.Transparent)
            )
        )
    }

    // 3D Perspective Horizon Grid (receding into depth)
    val horizonY = h * 0.62f
    val vanishX = w * 0.5f
    for (i in -5..5) {
        val bottomX = vanishX + i * (w * 0.22f)
        drawLine(
            color = Color(0xFF4CC9F0).copy(alpha = 0.14f),
            start = Offset(vanishX + i * (w * 0.025f), horizonY),
            end = Offset(bottomX, h),
            strokeWidth = 1.2.dp.toPx()
        )
    }
    for (row in 0..6) {
        val t = ((row / 7f) + (phase * 0.45f)) % 1f
        val y = horizonY + (t * t) * (h - horizonY)
        drawLine(
            color = Color(0xFF4CC9F0).copy(alpha = 0.08f + t * 0.14f),
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = (0.8f + t * 1.4f).dp.toPx()
        )
    }

    // Distant floating 3D Isometric Islands with cascading waterfalls
    draw3DFloatingIsland(
        cx = w * 0.18f,
        cy = h * 0.26f + sin(anglePhase) * 9.dp.toPx(),
        rx = w * 0.14f,
        ry = 18.dp.toPx(),
        depth = 38.dp.toPx(),
        topColor = Color(0xFF43E97B),
        leftWallColor = Color(0xFF3E4E88),
        rightWallColor = Color(0xFF232B54),
        phase = phase,
        hasWaterfall = true
    )
    draw3DFloatingIsland(
        cx = w * 0.84f,
        cy = h * 0.42f + cos(anglePhase * 1.1f) * 11.dp.toPx(),
        rx = w * 0.16f,
        ry = 20.dp.toPx(),
        depth = 46.dp.toPx(),
        topColor = Color(0xFF38F9D7),
        leftWallColor = Color(0xFF533483),
        rightWallColor = Color(0xFF2D1B4E),
        phase = (phase + 0.35f) % 1f,
        hasWaterfall = true
    )
    draw3DFloatingIsland(
        cx = w * 0.22f,
        cy = h * 0.72f + sin(anglePhase * 0.9f + 1.4f) * 8.dp.toPx(),
        rx = w * 0.13f,
        ry = 16.dp.toPx(),
        depth = 34.dp.toPx(),
        topColor = Color(0xFFFF80AB),
        leftWallColor = Color(0xFF4527A0),
        rightWallColor = Color(0xFF281663),
        phase = (phase + 0.65f) % 1f,
        hasWaterfall = false
    )

    // True 3D projected rotating faceted octahedron crystals
    drawRotating3DCrystal(
        center = Offset(w * 0.80f, h * 0.18f + sin(anglePhase * 1.2f) * 6.dp.toPx()),
        radius = 22.dp.toPx(),
        yaw = anglePhase,
        pitch = 0.42f + sin(anglePhase) * 0.18f,
        fillLight = Color(0xFF80F9FF),
        fillDark = Color(0xFF3A86FF),
        edgeColor = Color.White.copy(alpha = 0.78f)
    )
    drawRotating3DCrystal(
        center = Offset(w * 0.14f, h * 0.50f + cos(anglePhase) * 7.dp.toPx()),
        radius = 18.dp.toPx(),
        yaw = -anglePhase * 1.25f,
        pitch = 0.38f,
        fillLight = Color(0xFFFFD54F),
        fillDark = Color(0xFFFF4081),
        edgeColor = Color(0xFFFFF59D).copy(alpha = 0.82f)
    )
    drawRotating3DCrystal(
        center = Offset(w * 0.86f, h * 0.76f + sin(anglePhase + 2f) * 6.dp.toPx()),
        radius = 16.dp.toPx(),
        yaw = anglePhase * 0.9f + 1f,
        pitch = 0.50f,
        fillLight = Color(0xFFB388FF),
        fillDark = Color(0xFF651FFF),
        edgeColor = Color(0xFFE1BEE7).copy(alpha = 0.75f)
    )

    // Ambient floating 3D light motes
    for (i in 0 until 14) {
        val mx = ((i * 0.19f + 0.07f) % 0.88f) + 0.06f
        val my = (1f - (((i * 0.13f) + phase * 0.75f) % 1f)) * h
        val alpha = 0.25f + 0.45f * ((sin(anglePhase * 2f + i) + 1f) * 0.5f)
        drawCircle(
            color = (if (i % 2 == 0) Color(0xFF80F9FF) else Color(0xFFFFEA00)).copy(alpha = alpha),
            radius = (2f + (i % 3) * 1.1f).dp.toPx(),
            center = Offset(w * mx + sin(anglePhase + i) * 10.dp.toPx(), my)
        )
    }
}

private fun DrawScope.draw3DFloatingIsland(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    depth: Float,
    topColor: Color,
    leftWallColor: Color,
    rightWallColor: Color,
    phase: Float,
    hasWaterfall: Boolean
) {
    // Ground ambient shadow below floating island
    drawOval(
        color = Color.Black.copy(alpha = 0.22f),
        topLeft = Offset(cx - rx * 0.72f, cy + depth + 16.dp.toPx()),
        size = Size(rx * 1.44f, ry * 0.62f)
    )

    // Left 3D faceted rocky underside
    val leftFacet = Path().apply {
        moveTo(cx - rx, cy)
        lineTo(cx, cy + ry)
        lineTo(cx, cy + depth + ry * 0.75f)
        lineTo(cx - rx * 0.48f, cy + depth * 0.68f)
        close()
    }
    drawPath(leftFacet, color = leftWallColor.copy(alpha = 0.88f))

    // Right 3D faceted rocky underside (darker shadow plane)
    val rightFacet = Path().apply {
        moveTo(cx, cy + ry)
        lineTo(cx + rx, cy)
        lineTo(cx + rx * 0.46f, cy + depth * 0.65f)
        lineTo(cx, cy + depth + ry * 0.75f)
        close()
    }
    drawPath(rightFacet, color = rightWallColor.copy(alpha = 0.90f))

    // Isometric diamond top deck
    val topDeck = Path().apply {
        moveTo(cx, cy - ry)
        lineTo(cx + rx, cy)
        lineTo(cx, cy + ry)
        lineTo(cx - rx, cy)
        close()
    }
    drawPath(
        path = topDeck,
        brush = Brush.linearGradient(
            listOf(topColor.copy(alpha = 0.92f), topColor.copy(alpha = 0.55f)),
            start = Offset(cx, cy - ry),
            end = Offset(cx, cy + ry)
        )
    )
    drawPath(
        path = topDeck,
        color = Color.White.copy(alpha = 0.52f),
        style = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round)
    )

    // Tiny 3D stylized candy crystal spire on top of island
    val spireH = ry * 1.25f
    val spireLeft = Path().apply {
        moveTo(cx, cy - ry * 0.25f - spireH)
        lineTo(cx - rx * 0.16f, cy - ry * 0.15f)
        lineTo(cx, cy + ry * 0.05f)
        close()
    }
    val spireRight = Path().apply {
        moveTo(cx, cy - ry * 0.25f - spireH)
        lineTo(cx + rx * 0.16f, cy - ry * 0.15f)
        lineTo(cx, cy + ry * 0.05f)
        close()
    }
    drawPath(spireLeft, color = Color(0xFFFFF59D).copy(alpha = 0.78f))
    drawPath(spireRight, color = Color(0xFFFFB300).copy(alpha = 0.62f))

    // Animated waterfall ribbon pouring off island front edge
    if (hasWaterfall) {
        val fallX = cx + rx * 0.24f
        val fallTop = cy + ry * 0.52f
        val fallH = depth * 1.45f
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color(0xFF80F9FF).copy(alpha = 0.78f), Color(0xFF00B0FF).copy(alpha = 0.15f)),
                startY = fallTop,
                endY = fallTop + fallH
            ),
            topLeft = Offset(fallX, fallTop),
            size = Size(rx * 0.16f, fallH)
        )
        // Falling sparkling foam droplets
        for (d in 0..2) {
            val dropY = fallTop + (((d / 3f) + phase * 1.6f) % 1f) * fallH
            drawCircle(
                color = Color.White.copy(alpha = 0.72f),
                radius = 2.dp.toPx(),
                center = Offset(fallX + rx * 0.08f, dropY)
            )
        }
    }
}

private fun DrawScope.drawRotating3DCrystal(
    center: Offset,
    radius: Float,
    yaw: Float,
    pitch: Float,
    fillLight: Color,
    fillDark: Color,
    edgeColor: Color
) {
    // 6 vertices of an octahedron in 3D space
    val rawVertices = arrayOf(
        floatArrayOf(0f, -1.35f, 0f), // 0: top
        floatArrayOf(0f, 1.35f, 0f),  // 1: bottom
        floatArrayOf(1f, 0f, 0f),     // 2: right
        floatArrayOf(0f, 0f, 1f),     // 3: front
        floatArrayOf(-1f, 0f, 0f),    // 4: left
        floatArrayOf(0f, 0f, -1f)     // 5: back
    )
    val cosY = cos(yaw)
    val sinY = sin(yaw)
    val cosP = cos(pitch)
    val sinP = sin(pitch)

    data class Projected(val x: Float, val y: Float, val z: Float)

    val projected = rawVertices.map { v ->
        val x1 = v[0] * cosY - v[2] * sinY
        val z1 = v[0] * sinY + v[2] * cosY
        val y2 = v[1] * cosP - z1 * sinP
        val z2 = v[1] * sinP + z1 * cosP
        val persp = 3.2f / (3.2f - z2 * 0.55f)
        Projected(
            x = center.x + x1 * radius * persp,
            y = center.y + y2 * radius * persp,
            z = z2
        )
    }

    val faces = listOf(
        Triple(0, 2, 3), Triple(0, 3, 4), Triple(0, 4, 5), Triple(0, 5, 2),
        Triple(1, 3, 2), Triple(1, 4, 3), Triple(1, 5, 4), Triple(1, 2, 5)
    ).sortedBy { (a, b, c) -> (projected[a].z + projected[b].z + projected[c].z) / 3f }

    faces.forEachIndexed { idx, (a, b, c) ->
        val pa = projected[a]
        val pb = projected[b]
        val pc = projected[c]
        val path = Path().apply {
            moveTo(pa.x, pa.y)
            lineTo(pb.x, pb.y)
            lineTo(pc.x, pc.y)
            close()
        }
        val avgZ = (pa.z + pb.z + pc.z) / 3f
        val color = if (avgZ > 0f && idx % 2 == 0) fillLight else fillDark
        drawPath(path, color = color.copy(alpha = (0.38f + (avgZ + 1f) * 0.22f).coerceIn(0.28f, 0.85f)))
        drawPath(path, color = edgeColor, style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round))
    }
}

// =============================================================================
// 2–7. ENRICHED LIVING BIOME THEMES
// =============================================================================

private fun DrawScope.drawLivingJungleScene(phase: Float, anglePhase: Float) {
    val w = size.width
    val h = size.height

    // Layered canopy & mist bands
    drawCircle(Color(0xFF0A3D22).copy(alpha = 0.45f), w * 0.44f, Offset(0f, h * 0.28f))
    drawCircle(Color(0xFF0A3D22).copy(alpha = 0.42f), w * 0.40f, Offset(w, h * 0.56f))
    drawCircle(Color(0xFF1B5E20).copy(alpha = 0.36f), w * 0.46f, Offset(w * 0.12f, h * 0.88f))

    // Drifting rainforest mist ribbon
    val mistShift = sin(anglePhase) * (w * 0.08f)
    drawOval(
        color = Color(0xFFB9F6CA).copy(alpha = 0.09f),
        topLeft = Offset(-w * 0.15f + mistShift, h * 0.58f),
        size = Size(w * 1.3f, h * 0.14f)
    )

    // Swaying vines with leaves
    val vineXs = listOf(0.08f, 0.22f, 0.78f, 0.91f)
    vineXs.forEachIndexed { idx, fx ->
        val sway = sin(anglePhase + idx * 1.4f) * (w * 0.03f)
        val vineLen = h * (0.20f + (idx % 2) * 0.13f)
        val vinePath = Path().apply {
            moveTo(w * fx, 0f)
            quadraticTo(w * fx + sway, vineLen * 0.5f, w * fx + sway * 1.4f, vineLen)
        }
        drawPath(vinePath, Color(0xFF69F0AE).copy(alpha = 0.32f), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
    }

    // Soaring tropical bird silhouettes
    for (b in 0..1) {
        val bx = ((phase * 1.1f + b * 0.48f) % 1.2f - 0.1f) * w
        val by = h * (0.18f + b * 0.18f) + sin(anglePhase * 2f + b) * 10.dp.toPx()
        val wing = sin(anglePhase * 6f + b * 2f) * 6.dp.toPx()
        val birdPath = Path().apply {
            moveTo(bx - 10.dp.toPx(), by + wing)
            quadraticTo(bx - 4.dp.toPx(), by - 6.dp.toPx(), bx, by)
            quadraticTo(bx + 4.dp.toPx(), by - 6.dp.toPx(), bx + 10.dp.toPx(), by + wing)
        }
        drawPath(birdPath, Color(0xFFE6FF6B).copy(alpha = 0.45f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }

    // Glowing fireflies
    for (i in 0 until 14) {
        val fx = ((i * 0.19f + 0.08f) % 0.88f) + 0.06f
        val fy = ((i * 0.23f + 0.14f) % 0.78f) + 0.10f
        val dx = sin(anglePhase + i * 1.1f) * (w * 0.035f)
        val dy = cos(anglePhase * 0.8f + i) * (h * 0.025f)
        val glowAlpha = 0.22f + 0.42f * ((sin(anglePhase * 2f + i) + 1f) * 0.5f)
        drawCircle(Color(0xFFE6FF6B).copy(alpha = glowAlpha), (2.4f + (i % 3)).dp.toPx(), Offset(w * fx + dx, h * fy + dy))
    }
}

private fun DrawScope.drawLivingWinterScene(phase: Float, anglePhase: Float) {
    val w = size.width
    val h = size.height

    // Subtle northern aurora shimmer band
    val auroraPath = Path().apply {
        moveTo(0f, h * 0.18f)
        cubicTo(
            w * 0.30f, h * (0.10f + 0.04f * sin(anglePhase)),
            w * 0.68f, h * (0.26f + 0.04f * cos(anglePhase)),
            w, h * 0.15f
        )
    }
    drawPath(
        path = auroraPath,
        brush = Brush.horizontalGradient(listOf(Color(0xFF64FFDA).copy(alpha = 0.22f), Color(0xFF80D8FF).copy(alpha = 0.28f), Color(0xFFB388FF).copy(alpha = 0.18f))),
        style = Stroke(width = 24.dp.toPx(), cap = StrokeCap.Round)
    )

    // Layered alpine mountain peaks
    val m1 = Path().apply { moveTo(0f, h); lineTo(w * 0.28f, h * 0.62f); lineTo(w * 0.60f, h); close() }
    val m2 = Path().apply { moveTo(w * 0.42f, h); lineTo(w * 0.78f, h * 0.56f); lineTo(w * 1.1f, h); close() }
    drawPath(m1, Color.White.copy(alpha = 0.13f))
    drawPath(m2, Color(0xFFB3E5FC).copy(alpha = 0.17f))

    // Multi-depth falling snowflakes
    for (i in 0 until 24) {
        val baseX = ((i * 0.17f + 0.05f) % 0.94f) + 0.03f
        val speed = if (i % 3 == 0) 1.35f else 0.9f
        val fallY = (((i * 0.13f) + phase * speed) % 1f) * h
        val driftX = sin(anglePhase + i * 0.9f) * (w * 0.03f)
        val flakeR = (1.8f + (i % 3) * 1.4f).dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.55f - (i % 3) * 0.09f), flakeR, Offset(w * baseX + driftX, fallY))
    }
}

private fun DrawScope.drawLivingMeadowScene(phase: Float, anglePhase: Float) {
    val w = size.width
    val h = size.height

    // Drifting sunlit clouds
    for (c in 0..2) {
        val cx = ((phase * 0.6f + c * 0.36f) % 1.25f - 0.12f) * w
        val cy = h * (0.12f + c * 0.10f)
        drawOval(Color.White.copy(alpha = 0.12f), Offset(cx, cy), Size(86.dp.toPx(), 26.dp.toPx()))
    }

    // Rolling pastel hills
    drawCircle(Color.White.copy(alpha = 0.11f), w * 0.52f, Offset(w * 0.18f, h * 0.92f))
    drawCircle(Color.White.copy(alpha = 0.09f), w * 0.48f, Offset(w * 0.85f, h * 0.86f))

    // Fluttering candy butterflies
    for (b in 0..2) {
        val bx = ((phase * 0.85f + b * 0.33f) % 1.1f - 0.05f) * w
        val by = h * (0.28f + b * 0.22f) + sin(anglePhase * 3f + b) * 14.dp.toPx()
        val flap = 4.dp.toPx() + 4.dp.toPx() * ((sin(anglePhase * 10f + b) + 1f) * 0.5f)
        val wingColor = if (b % 2 == 0) Color(0xFFFFEA00) else Color(0xFF80F9FF)
        drawOval(wingColor.copy(alpha = 0.55f), Offset(bx - flap, by - 5.dp.toPx()), Size(flap, 8.dp.toPx()))
        drawOval(wingColor.copy(alpha = 0.55f), Offset(bx, by - 5.dp.toPx()), Size(flap, 8.dp.toPx()))
    }

    // Floating blossom petals
    for (i in 0 until 15) {
        val fx = ((i * 0.19f + 0.08f) % 0.88f) + 0.06f
        val fy = (((i * 0.15f) + phase * 0.85f) % 1f) * h
        val drift = sin(anglePhase + i * 1.1f) * 16.dp.toPx()
        drawOval(Color(0xFFFFCDD2).copy(alpha = 0.42f), Offset(w * fx + drift, fy), Size(7.dp.toPx(), 4.dp.toPx()))
    }
}

private fun DrawScope.drawLivingDesertScene(phase: Float, anglePhase: Float) {
    val w = size.width
    val h = size.height

    // Radiant pulsing desert sun + rays
    val sunCenter = Offset(w * 0.78f, h * 0.18f)
    drawCircle(Color(0xFFFFF176).copy(alpha = 0.22f + 0.06f * sin(anglePhase)), w * 0.28f, sunCenter)
    drawCircle(Color(0xFFFFEE58).copy(alpha = 0.34f), w * 0.11f, sunCenter)

    // Mirage shimmer horizon bands
    for (m in 0..2) {
        val my = h * (0.52f + m * 0.09f)
        val mx = sin(anglePhase * 1.5f + m) * 20.dp.toPx()
        drawLine(
            color = Color(0xFFFFE082).copy(alpha = 0.16f),
            start = Offset(w * 0.10f + mx, my),
            end = Offset(w * 0.85f + mx, my),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    // Layered sweeping dunes
    val dune = Path().apply {
        moveTo(0f, h * 0.76f)
        quadraticTo(w * 0.35f, h * 0.66f, w, h * 0.80f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(dune, Color(0xFFFFCC80).copy(alpha = 0.18f))

    // Gliding desert hawk silhouette
    val hx = ((1f - phase * 0.9f) % 1f) * w
    val hy = h * 0.30f + sin(anglePhase * 1.5f) * 8.dp.toPx()
    val hawkPath = Path().apply {
        moveTo(hx - 14.dp.toPx(), hy + 3.dp.toPx())
        quadraticTo(hx - 5.dp.toPx(), hy - 7.dp.toPx(), hx, hy)
        quadraticTo(hx + 5.dp.toPx(), hy - 7.dp.toPx(), hx + 14.dp.toPx(), hy + 3.dp.toPx())
    }
    drawPath(hawkPath, Color(0xFF4E2307).copy(alpha = 0.45f), style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))

    // Golden wind-blown sand motes
    for (i in 0 until 12) {
        val sx = (((i * 0.21f) + phase * 1.2f) % 1f) * w
        val sy = ((i * 0.17f + 0.18f) % 0.72f + 0.12f) * h + sin(anglePhase + i) * 6.dp.toPx()
        drawCircle(Color(0xFFFFE082).copy(alpha = 0.28f), (2.4f + (i % 2) * 1.6f).dp.toPx(), Offset(sx, sy))
    }
}

private fun DrawScope.drawLivingOceanScene(phase: Float, anglePhase: Float) {
    val w = size.width
    val h = size.height

    // Underwater sunbeams filtering down from surface
    for (s in 0..3) {
        val sx = w * (0.14f + s * 0.24f) + sin(anglePhase + s) * 14.dp.toPx()
        val ray = Path().apply {
            moveTo(sx, 0f)
            lineTo(sx + w * 0.10f, 0f)
            lineTo(sx + w * 0.18f, h * 0.68f)
            lineTo(sx - w * 0.04f, h * 0.68f)
            close()
        }
        drawPath(ray, Brush.verticalGradient(listOf(Color(0xFF84FFFF).copy(alpha = 0.14f), Color.Transparent)))
    }

    // Undulating ocean currents
    for (band in 0..2) {
        val baseY = h * (0.34f + band * 0.22f)
        val waveShift = sin(anglePhase + band * 1.3f) * (w * 0.06f)
        val wavePath = Path().apply {
            moveTo(0f, baseY)
            quadraticTo(w * 0.25f + waveShift, baseY - 22.dp.toPx(), w * 0.5f, baseY)
            quadraticTo(w * 0.75f + waveShift, baseY + 22.dp.toPx(), w, baseY)
        }
        drawPath(wavePath, Color(0xFF80DEEA).copy(alpha = 0.18f), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
    }

    // Swimming tropical fish silhouettes
    for (f in 0..2) {
        val fx = ((phase * (0.7f + f * 0.15f) + f * 0.34f) % 1.2f - 0.1f) * w
        val fy = h * (0.28f + f * 0.22f) + sin(anglePhase * 2f + f) * 10.dp.toPx()
        val fishColor = Color(0xFF80F9FF).copy(alpha = 0.34f)
        drawOval(fishColor, Offset(fx, fy), Size(18.dp.toPx(), 9.dp.toPx()))
        val tail = Path().apply {
            moveTo(fx, fy + 4.5.dp.toPx())
            lineTo(fx - 7.dp.toPx(), fy)
            lineTo(fx - 7.dp.toPx(), fy + 9.dp.toPx())
            close()
        }
        drawPath(tail, fishColor)
    }

    // Rising bubble streams
    for (i in 0 until 16) {
        val baseX = ((i * 0.19f + 0.06f) % 0.90f) + 0.05f
        val riseY = (1f - (((i * 0.14f) + phase) % 1f)) * h
        val wobble = sin(anglePhase * 1.5f + i) * 6.dp.toPx()
        drawCircle(
            color = Color(0xFFB2EBF2).copy(alpha = 0.34f),
            radius = (3f + (i % 4) * 1.6f).dp.toPx(),
            center = Offset(w * baseX + wobble, riseY),
            style = Stroke(1.5.dp.toPx())
        )
    }
}

private fun DrawScope.drawLivingVolcanoScene(phase: Float, anglePhase: Float) {
    val w = size.width
    val h = size.height

    // Subtle distant volcanic lightning flash
    val flashPulse = ((sin(anglePhase * 3f) - 0.86f) * 6f).coerceIn(0f, 0.22f)
    if (flashPulse > 0.01f) {
        drawRect(Color(0xFFFFD54F).copy(alpha = flashPulse))
    }

    // Volcanic ridges + glowing lava veins
    val ridge = Path().apply {
        moveTo(0f, h)
        lineTo(w * 0.22f, h * 0.68f)
        lineTo(w * 0.52f, h * 0.82f)
        lineTo(w * 0.84f, h * 0.62f)
        lineTo(w, h)
        close()
    }
    drawPath(ridge, Color(0xFF000000).copy(alpha = 0.30f))
    val lavaVein = Path().apply {
        moveTo(w * 0.84f, h * 0.62f)
        quadraticTo(w * 0.78f, h * 0.78f, w * 0.88f, h)
    }
    drawPath(lavaVein, Color(0xFFFF6D00).copy(alpha = 0.42f + 0.15f * sin(anglePhase * 2f)), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))

    // Gliding sky dragon silhouette across upper volcano sky
    val dx = ((1f - phase * 0.85f) % 1f) * w
    val dy = h * 0.22f + sin(anglePhase * 2f) * 12.dp.toPx()
    val wingFlap = sin(anglePhase * 5f) * 10.dp.toPx()
    val dragonWing = Path().apply {
        moveTo(dx - 22.dp.toPx(), dy + wingFlap)
        quadraticTo(dx - 8.dp.toPx(), dy - 12.dp.toPx(), dx, dy)
        quadraticTo(dx + 8.dp.toPx(), dy - 12.dp.toPx(), dx + 22.dp.toPx(), dy + wingFlap)
    }
    drawPath(dragonWing, Color(0xFFFFAB40).copy(alpha = 0.42f), style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round))

    // Rising glowing embers
    for (i in 0 until 18) {
        val baseX = ((i * 0.17f + 0.07f) % 0.88f) + 0.06f
        val riseY = (1f - (((i * 0.16f) + phase * 1.15f) % 1f)) * h
        val sway = sin(anglePhase + i * 1.2f) * 10.dp.toPx()
        drawCircle(
            color = (if (i % 2 == 0) Color(0xFFFFAB40) else Color(0xFFFF5252)).copy(alpha = 0.58f),
            radius = (2f + (i % 3) * 1.1f).dp.toPx(),
            center = Offset(w * baseX + sway, riseY)
        )
    }
}

// =============================================================================
// 8–11. BRAND-NEW BONUS ANIMATED FANTASY THEMES
// =============================================================================

private fun DrawScope.drawSakuraTwilightScene(phase: Float, anglePhase: Float) {
    val w = size.width
    val h = size.height

    // Luminous full moon with soft pink halo
    val moonCenter = Offset(w * 0.80f, h * 0.17f)
    drawCircle(Color(0xFFFFCDD2).copy(alpha = 0.18f), 54.dp.toPx(), moonCenter)
    drawCircle(Color(0xFFFFF8E1).copy(alpha = 0.82f), 26.dp.toPx(), moonCenter)

    // Floating warm twilight paper lanterns
    for (l in 0..4) {
        val lx = w * (0.12f + l * 0.20f) + sin(anglePhase + l * 1.3f) * 10.dp.toPx()
        val ly = (1f - (((l * 0.21f) + phase * 0.45f) % 1f)) * h
        drawCircle(Color(0xFFFFAB40).copy(alpha = 0.22f), 16.dp.toPx(), Offset(lx, ly))
        drawRoundRect(
            color = Color(0xFFFFD54F).copy(alpha = 0.72f),
            topLeft = Offset(lx - 5.dp.toPx(), ly - 7.dp.toPx()),
            size = Size(10.dp.toPx(), 14.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        )
    }

    // Drifting sakura cherry blossom petals
    for (i in 0 until 22) {
        val px = (((i * 0.17f) + phase * 0.55f) % 1f) * w
        val py = (((i * 0.13f) + phase * 0.90f) % 1f) * h
        val flutter = sin(anglePhase * 2f + i) * 14.dp.toPx()
        drawOval(
            color = (if (i % 2 == 0) Color(0xFFFFB2DD) else Color(0xFFFCE4EC)).copy(alpha = 0.55f),
            topLeft = Offset(px + flutter, py),
            size = Size((6f + (i % 3) * 2f).dp.toPx(), 4.dp.toPx())
        )
    }
}

private fun DrawScope.drawCosmicGalaxyScene(phase: Float, anglePhase: Float) {
    val w = size.width
    val h = size.height

    // Swirling cosmic nebula glows
    drawCircle(Color(0xFFE040FB).copy(alpha = 0.14f), w * 0.44f, Offset(w * 0.22f, h * 0.30f))
    drawCircle(Color(0xFF00E5FF).copy(alpha = 0.12f), w * 0.48f, Offset(w * 0.80f, h * 0.65f))

    // Ringed candy planet
    val planetCenter = Offset(w * 0.78f, h * 0.24f + sin(anglePhase) * 6.dp.toPx())
    drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFFFF80AB), Color(0xFF6A1B9A)), center = planetCenter),
        radius = 24.dp.toPx(),
        center = planetCenter
    )
    drawOval(
        color = Color(0xFFFFD54F).copy(alpha = 0.58f),
        topLeft = Offset(planetCenter.x - 42.dp.toPx(), planetCenter.y - 8.dp.toPx()),
        size = Size(84.dp.toPx(), 16.dp.toPx()),
        style = Stroke(width = 3.dp.toPx())
    )

    // Twinkling starfield
    for (i in 0 until 32) {
        val sx = ((i * 0.29f + 0.04f) % 0.94f + 0.03f) * w
        val sy = ((i * 0.19f + 0.07f) % 0.92f + 0.04f) * h
        val twinkle = 0.25f + 0.70f * ((sin(anglePhase * 3f + i * 1.4f) + 1f) * 0.5f)
        drawCircle(Color.White.copy(alpha = twinkle), (1.3f + (i % 3) * 0.9f).dp.toPx(), Offset(sx, sy))
    }

    // Animated shooting stars
    for (s in 0..1) {
        val t = (phase * 1.5f + s * 0.52f) % 1f
        if (t < 0.35f) {
            val prog = t / 0.35f
            val startX = w * (0.15f + s * 0.45f) + prog * (w * 0.45f)
            val startY = h * (0.10f + s * 0.28f) + prog * (h * 0.22f)
            drawLine(
                brush = Brush.linearGradient(listOf(Color.Transparent, Color(0xFF80F9FF), Color.White)),
                start = Offset(startX - 46.dp.toPx(), startY - 22.dp.toPx()),
                end = Offset(startX, startY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawCrystalAuroraScene(phase: Float, anglePhase: Float) {
    val w = size.width
    val h = size.height

    // Multi-layered flowing aurora borealis curtains
    val ribbonColors = listOf(
        Color(0xFF00E676).copy(alpha = 0.22f),
        Color(0xFF00E5FF).copy(alpha = 0.20f),
        Color(0xFFE040FB).copy(alpha = 0.18f)
    )
    ribbonColors.forEachIndexed { idx, color ->
        val baseY = h * (0.18f + idx * 0.14f)
        val ribbon = Path().apply {
            moveTo(0f, baseY)
            cubicTo(
                w * 0.33f, baseY + sin(anglePhase + idx * 1.6f) * 48.dp.toPx(),
                w * 0.66f, baseY + cos(anglePhase + idx * 1.2f) * 48.dp.toPx(),
                w, baseY - sin(anglePhase + idx) * 26.dp.toPx()
            )
        }
        drawPath(ribbon, color = color, style = Stroke(width = 34.dp.toPx(), cap = StrokeCap.Round))
    }

    // Shimmering floating crystal diamond shards
    for (i in 0 until 14) {
        val cx = ((i * 0.21f + 0.06f) % 0.88f + 0.06f) * w + sin(anglePhase + i) * 10.dp.toPx()
        val cy = (1f - (((i * 0.15f) + phase * 0.65f) % 1f)) * h
        val sz = (5f + (i % 3) * 2.5f).dp.toPx()
        val diamond = Path().apply {
            moveTo(cx, cy - sz)
            lineTo(cx + sz * 0.65f, cy)
            lineTo(cx, cy + sz)
            lineTo(cx - sz * 0.65f, cy)
            close()
        }
        val glow = 0.30f + 0.45f * ((sin(anglePhase * 2.5f + i) + 1f) * 0.5f)
        drawPath(diamond, Color(0xFF80F9FF).copy(alpha = glow))
    }
}

private fun DrawScope.drawCandyCarnivalScene(phase: Float, anglePhase: Float) {
    val w = size.width
    val h = size.height

    // Radial festive pastel firework bursts
    val burstCenters = listOf(
        Offset(w * 0.24f, h * 0.22f) to Color(0xFFFFEA00),
        Offset(w * 0.78f, h * 0.32f) to Color(0xFFFF4081),
        Offset(w * 0.50f, h * 0.58f) to Color(0xFF00E5FF)
    )
    burstCenters.forEachIndexed { idx, (center, color) ->
        val localT = (phase * 1.4f + idx * 0.33f) % 1f
        val radius = localT * 52.dp.toPx()
        val alpha = (1f - localT).coerceIn(0f, 0.72f)
        for (ray in 0 until 10) {
            val ang = ray * (2f * PI.toFloat() / 10f)
            val px = center.x + cos(ang) * radius
            val py = center.y + sin(ang) * radius
            drawCircle(color.copy(alpha = alpha), 2.8.dp.toPx(), Offset(px, py))
        }
    }

    // Floating carnival balloons & confetti sparkles
    for (i in 0 until 16) {
        val bx = ((i * 0.19f + 0.05f) % 0.90f + 0.05f) * w + sin(anglePhase + i) * 10.dp.toPx()
        val by = (1f - (((i * 0.14f) + phase * 0.7f) % 1f)) * h
        val c = when (i % 4) {
            0 -> Color(0xFFFF4081)
            1 -> Color(0xFFFFEA00)
            2 -> Color(0xFF00E5FF)
            else -> Color(0xFF69F0AE)
        }
        drawCircle(c.copy(alpha = 0.42f), (3.2f + (i % 3) * 1.4f).dp.toPx(), Offset(bx, by))
    }
}
