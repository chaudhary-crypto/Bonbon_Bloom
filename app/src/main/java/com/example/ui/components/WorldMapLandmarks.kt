package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.game.LevelCatalog
import com.example.game.MapBiome
import com.example.util.DeviceCapability
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class LandmarkSceneKind {
    CottageAndTrees,
    RiverAndTrees,
    BridgeWaterfall,
    WatchtowerGrove,
    FortressRapids,
    DragonLairCastle
}

/**
 * Maps each level's difficulty and index to a rich illustrated roadside scene:
 * - Tutorial / Easy / Relief: peaceful houses/cottages, biome trees, and tranquil water streams/ponds.
 * - Normal: arched bridges over rivers/waterfalls, watchtowers, and lush groves.
 * - Hard: fortified stone outposts, churning rapids/magma water, and ancient gnarled trees.
 * - Boss: grand fortified citadel guarded by an animated biome Dragon.
 */
fun landmarkSceneForLevel(
    levelId: Int,
    difficulty: LevelCatalog.LevelDifficulty = LevelCatalog.getDifficultyForLevel(levelId)
): LandmarkSceneKind {
    return when (difficulty) {
        LevelCatalog.LevelDifficulty.Boss -> LandmarkSceneKind.DragonLairCastle
        LevelCatalog.LevelDifficulty.Hard -> LandmarkSceneKind.FortressRapids
        LevelCatalog.LevelDifficulty.Normal -> {
            if (levelId % 2 == 0) LandmarkSceneKind.BridgeWaterfall else LandmarkSceneKind.WatchtowerGrove
        }
        LevelCatalog.LevelDifficulty.Tutorial,
        LevelCatalog.LevelDifficulty.Easy,
        LevelCatalog.LevelDifficulty.Relief -> {
            if (levelId % 2 == 0) LandmarkSceneKind.CottageAndTrees else LandmarkSceneKind.RiverAndTrees
        }
    }
}

private data class BiomeScenePalette(
    val foliagePrimary: Color,
    val foliageHighlight: Color,
    val trunk: Color,
    val houseWall: Color,
    val houseRoof: Color,
    val houseWindowGlow: Color,
    val waterDeep: Color,
    val waterFoam: Color,
    val stone: Color,
    val dragonBody: Color,
    val dragonWing: Color,
    val dragonBreath: Color
)

private fun paletteForBiome(biome: MapBiome): BiomeScenePalette = when (biome) {
    MapBiome.Jungle -> BiomeScenePalette(
        foliagePrimary = Color(0xFF1B5E20),
        foliageHighlight = Color(0xFF69F0AE),
        trunk = Color(0xFF5D4037),
        houseWall = Color(0xFFD7A86E),
        houseRoof = Color(0xFF2E7D32),
        houseWindowGlow = Color(0xFFFFF176),
        waterDeep = Color(0xFF00ACC1),
        waterFoam = Color(0xFFB2EBF2),
        stone = Color(0xFF546E7A),
        dragonBody = Color(0xFF00C853),
        dragonWing = Color(0xFF1B5E20),
        dragonBreath = Color(0xFFB9F6CA)
    )
    MapBiome.Winter -> BiomeScenePalette(
        foliagePrimary = Color(0xFF1B5E7A),
        foliageHighlight = Color(0xFFE1F5FE),
        trunk = Color(0xFF4E342E),
        houseWall = Color(0xFF8D6E63),
        houseRoof = Color(0xFFE3F2FD),
        houseWindowGlow = Color(0xFFFFD54F),
        waterDeep = Color(0xFF29B6F6),
        waterFoam = Color(0xFFFFFFFF),
        stone = Color(0xFF90A4AE),
        dragonBody = Color(0xFF40C4FF),
        dragonWing = Color(0xFF01579B),
        dragonBreath = Color(0xFFE1F5FE)
    )
    MapBiome.Meadow -> BiomeScenePalette(
        foliagePrimary = Color(0xFFF06292),
        foliageHighlight = Color(0xFFFCE4EC),
        trunk = Color(0xFF6D4C41),
        houseWall = Color(0xFFFFF8E1),
        houseRoof = Color(0xFFE91E63),
        houseWindowGlow = Color(0xFFFFEE58),
        waterDeep = Color(0xFF26C6DA),
        waterFoam = Color(0xFFE0F7FA),
        stone = Color(0xFFB39DDB),
        dragonBody = Color(0xFFAB47BC),
        dragonWing = Color(0xFF6A1B9A),
        dragonBreath = Color(0xFFFF80AB)
    )
    MapBiome.Desert -> BiomeScenePalette(
        foliagePrimary = Color(0xFF558B2F),
        foliageHighlight = Color(0xFFAED581),
        trunk = Color(0xFF795548),
        houseWall = Color(0xFFFFCC80),
        houseRoof = Color(0xFFD84315),
        houseWindowGlow = Color(0xFFFFF59D),
        waterDeep = Color(0xFF00BCD4),
        waterFoam = Color(0xFF80DEEA),
        stone = Color(0xFFA1887F),
        dragonBody = Color(0xFFFF8F00),
        dragonWing = Color(0xFFBF360C),
        dragonBreath = Color(0xFFFFEA00)
    )
    MapBiome.Ocean -> BiomeScenePalette(
        foliagePrimary = Color(0xFF00BFA5),
        foliageHighlight = Color(0xFF64FFDA),
        trunk = Color(0xFF00695C),
        houseWall = Color(0xFFE0F7FA),
        houseRoof = Color(0xFF0288D1),
        houseWindowGlow = Color(0xFFFFF176),
        waterDeep = Color(0xFF0277BD),
        waterFoam = Color(0xFFB3E5FC),
        stone = Color(0xFF455A64),
        dragonBody = Color(0xFF00E5FF),
        dragonWing = Color(0xFF006064),
        dragonBreath = Color(0xFF84FFFF)
    )
    MapBiome.Volcano -> BiomeScenePalette(
        foliagePrimary = Color(0xFF4E342E),
        foliageHighlight = Color(0xFFFF7043),
        trunk = Color(0xFF3E2723),
        houseWall = Color(0xFF5D4037),
        houseRoof = Color(0xFFD50000),
        houseWindowGlow = Color(0xFFFFAB40),
        waterDeep = Color(0xFFFF5722),
        waterFoam = Color(0xFFFFD54F),
        stone = Color(0xFF37474F),
        dragonBody = Color(0xFFFF1744),
        dragonWing = Color(0xFF7F0000),
        dragonBreath = Color(0xFFFFAB40)
    )
}

/**
 * Illustrated procedural roadside scene rendered beside World Map level nodes.
 * Displays trees, houses, water streams/waterfalls, bridges, fortresses, and animated
 * dragons scaled to both the chapter biome and level difficulty.
 */
@Composable
fun WorldMapLandmarkScene(
    levelId: Int,
    biome: MapBiome,
    difficulty: LevelCatalog.LevelDifficulty,
    modifier: Modifier = Modifier
) {
    val scene = landmarkSceneForLevel(levelId, difficulty)
    val palette = paletteForBiome(biome)
    val reducedMotion = DeviceCapability.isReducedMotionEnabled

    val phase = if (reducedMotion) {
        0.25f
    } else {
        val transition = rememberInfiniteTransition(label = "landmark_$levelId")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (scene == LandmarkSceneKind.DragonLairCastle) 1800 else 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "landmark_phase_$levelId"
        )
        p
    }

    val angle = phase * 2f * PI.toFloat()
    val widthDp = if (scene == LandmarkSceneKind.DragonLairCastle) 118.dp else 94.dp
    val heightDp = if (scene == LandmarkSceneKind.DragonLairCastle) 92.dp else 72.dp

    val desc = "${biome.shortLabel} ${scene.name} landmark for level $levelId"

    Canvas(
        modifier = modifier
            .size(width = widthDp, height = heightDp)
            .testTag("map_landmark_${levelId}_${scene.name.lowercase()}")
            .semantics { contentDescription = desc }
    ) {
        val w = size.width
        val h = size.height

        // Soft ground mound anchoring the roadside diorama
        drawOval(
            color = Color.Black.copy(alpha = 0.22f),
            topLeft = Offset(w * 0.06f, h * 0.74f),
            size = Size(w * 0.88f, h * 0.22f)
        )

        when (scene) {
            LandmarkSceneKind.CottageAndTrees -> {
                drawBiomeTree(w * 0.20f, h * 0.76f, h * 0.44f, biome, palette, angle)
                drawBiomeTree(w * 0.82f, h * 0.78f, h * 0.36f, biome, palette, angle + 1.1f)
                drawBiomeHouse(w * 0.48f, h * 0.78f, w * 0.38f, h * 0.44f, palette, angle)
                // Gentle stream + glowing mushrooms + playful 3D garden snake & butterfly
                drawWaterPond(w * 0.10f, h * 0.83f, w * 0.36f, h * 0.11f, palette, angle)
                draw3DMushroomCluster(w * 0.80f, h * 0.84f, palette, angle)
                draw3DAnimatedSnake(w * 0.72f, h * 0.89f, w * 0.32f, palette, angle)
                drawFlutteringButterfly(w * 0.28f, h * 0.28f, palette, angle)
            }

            LandmarkSceneKind.RiverAndTrees -> {
                drawWaterPond(w * 0.10f, h * 0.66f, w * 0.80f, h * 0.24f, palette, angle)
                draw3DBobbingBoat(w * 0.34f, h * 0.78f, w * 0.20f, palette, angle)
                drawBiomeTree(w * 0.22f, h * 0.68f, h * 0.46f, biome, palette, angle)
                drawBiomeTree(w * 0.78f, h * 0.68f, h * 0.42f, biome, palette, angle + 1.5f)
                // 3D Lakeside boathouse + slithering 3D river snake
                drawBiomeHouse(w * 0.54f, h * 0.66f, w * 0.24f, h * 0.28f, palette, angle)
                draw3DAnimatedSnake(w * 0.82f, h * 0.87f, w * 0.30f, palette, angle + 1.2f)
            }

            LandmarkSceneKind.BridgeWaterfall -> {
                // Waterfall / flowing river band + 3D stone bridge + soaring mini dragon + 3D snake
                drawWaterPond(w * 0.10f, h * 0.68f, w * 0.80f, h * 0.24f, palette, angle)
                drawWaterfallStream(w * 0.64f, h * 0.24f, w * 0.18f, h * 0.52f, palette, phase)
                drawArchedBridge(w * 0.20f, h * 0.72f, w * 0.52f, h * 0.22f, palette)
                drawBiomeTree(w * 0.16f, h * 0.68f, h * 0.40f, biome, palette, angle)
                drawBiomeTree(w * 0.86f, h * 0.70f, h * 0.38f, biome, palette, angle + 0.8f)
                draw3DAnimatedSnake(w * 0.32f, h * 0.89f, w * 0.28f, palette, angle)
                drawAnimatedDragon(w * 0.36f, h * 0.22f, scale = 0.38f, palette = palette, angle = angle, phase = phase)
            }

            LandmarkSceneKind.WatchtowerGrove -> {
                drawBiomeTree(w * 0.16f, h * 0.76f, h * 0.46f, biome, palette, angle)
                draw3DRotatingWindmill(w * 0.34f, h * 0.78f, h * 0.46f, palette, angle)
                drawStoneTower(w * 0.66f, h * 0.78f, w * 0.25f, h * 0.58f, palette, angle)
                drawWaterPond(w * 0.12f, h * 0.82f, w * 0.40f, h * 0.12f, palette, angle)
                draw3DAnimatedSnake(w * 0.82f, h * 0.86f, w * 0.30f, palette, angle + 0.7f)
                drawFlutteringButterfly(w * 0.48f, h * 0.26f, palette, angle + 1.4f)
            }

            LandmarkSceneKind.FortressRapids -> {
                // Churning rapids or lava channel at base + 3D castle + flying 3D wyvern + 3D viper snake
                drawWaterPond(w * 0.06f, h * 0.74f, w * 0.88f, h * 0.20f, palette, angle * 1.6f)
                drawFortressCastle(w * 0.46f, h * 0.76f, w * 0.50f, h * 0.54f, palette, angle)
                drawBiomeTree(w * 0.12f, h * 0.74f, h * 0.38f, biome, palette, angle)
                draw3DAnimatedSnake(w * 0.78f, h * 0.89f, w * 0.34f, palette, angle * 1.3f)
                drawAnimatedDragon(
                    centerX = w * 0.78f,
                    centerY = h * 0.30f,
                    scale = 0.58f,
                    palette = palette,
                    angle = angle,
                    phase = phase
                )
            }

            LandmarkSceneKind.DragonLairCastle -> {
                // Boss moat (water/magma) + Grand 3D Citadel + Large Volumetric 3D Guardian Dragon + 3D Serpent
                drawWaterPond(w * 0.04f, h * 0.76f, w * 0.92f, h * 0.20f, palette, angle * 1.4f)
                drawFortressCastle(w * 0.35f, h * 0.78f, w * 0.48f, h * 0.60f, palette, angle)
                drawBiomeTree(w * 0.09f, h * 0.76f, h * 0.34f, biome, palette, angle)
                draw3DAnimatedSnake(w * 0.42f, h * 0.90f, w * 0.32f, palette, angle * 1.2f)
                drawAnimatedDragon(
                    centerX = w * 0.72f,
                    centerY = h * 0.36f,
                    scale = 1.0f,
                    palette = palette,
                    angle = angle,
                    phase = phase
                )
            }
        }
    }
}

private fun DrawScope.drawBiomeTree(
    baseX: Float,
    baseY: Float,
    treeHeight: Float,
    biome: MapBiome,
    palette: BiomeScenePalette,
    angle: Float
) {
    val sway = sin(angle) * (treeHeight * 0.04f)
    val trunkW = treeHeight * 0.16f
    val trunkH = treeHeight * 0.44f

    // Trunk
    drawRoundRect(
        color = palette.trunk,
        topLeft = Offset(baseX - trunkW / 2f, baseY - trunkH),
        size = Size(trunkW, trunkH),
        cornerRadius = CornerRadius(trunkW * 0.4f, trunkW * 0.4f)
    )

    val crownY = baseY - trunkH
    when (biome) {
        MapBiome.Winter, MapBiome.Volcano -> {
            // Layered evergreen pine triangles
            for (tier in 0..2) {
                val tierW = treeHeight * (0.64f - tier * 0.14f)
                val tierBottom = crownY + treeHeight * 0.08f - tier * (treeHeight * 0.20f)
                val tierTop = tierBottom - treeHeight * 0.32f
                val path = Path().apply {
                    moveTo(baseX + sway * (tier + 1) * 0.35f, tierTop)
                    lineTo(baseX - tierW / 2f, tierBottom)
                    lineTo(baseX + tierW / 2f, tierBottom)
                    close()
                }
                drawPath(path, color = palette.foliagePrimary)
                // Snow cap or glowing rim on top tier
                if (tier == 2) {
                    val cap = Path().apply {
                        moveTo(baseX + sway * 1.05f, tierTop)
                        lineTo(baseX - tierW * 0.28f, tierTop + treeHeight * 0.13f)
                        lineTo(baseX + tierW * 0.28f, tierTop + treeHeight * 0.13f)
                        close()
                    }
                    drawPath(cap, color = palette.foliageHighlight.copy(alpha = 0.85f))
                }
            }
        }
        MapBiome.Jungle, MapBiome.Desert -> {
            // Curved tropical / oasis palm fronds
            val topX = baseX + sway
            val topY = crownY - treeHeight * 0.18f
            for (frond in -2..2) {
                val dir = frond * 0.45f
                val frondPath = Path().apply {
                    moveTo(topX, topY)
                    quadraticTo(
                        topX + dir * treeHeight * 0.45f,
                        topY - treeHeight * 0.22f,
                        topX + dir * treeHeight * 0.72f,
                        topY + treeHeight * 0.12f
                    )
                }
                drawPath(
                    path = frondPath,
                    color = if (frond % 2 == 0) palette.foliageHighlight else palette.foliagePrimary,
                    style = Stroke(width = (treeHeight * 0.11f).coerceAtLeast(3f), cap = StrokeCap.Round)
                )
            }
        }
        MapBiome.Meadow, MapBiome.Ocean -> {
            // Round fluffy blossom canopy or coral cluster
            val r = treeHeight * 0.28f
            drawCircle(palette.foliagePrimary, radius = r, center = Offset(baseX - r * 0.55f + sway * 0.6f, crownY - r * 0.45f))
            drawCircle(palette.foliagePrimary, radius = r, center = Offset(baseX + r * 0.55f + sway * 0.6f, crownY - r * 0.45f))
            drawCircle(palette.foliageHighlight, radius = r * 0.95f, center = Offset(baseX + sway, crownY - r * 0.95f))
        }
    }
}

private fun DrawScope.drawBiomeHouse(
    centerX: Float,
    baseY: Float,
    houseW: Float,
    houseH: Float,
    palette: BiomeScenePalette,
    angle: Float
) {
    val frontW = houseW * 0.74f
    val sideDepth = houseW * 0.26f
    val wallH = houseH * 0.56f
    val wallLeft = centerX - frontW * 0.56f
    val wallTop = baseY - wallH

    // Ground cast shadow for 3D depth
    drawOval(
        color = Color.Black.copy(alpha = 0.26f),
        topLeft = Offset(wallLeft - 3.dp.toPx(), baseY - 3.dp.toPx()),
        size = Size(houseW + 6.dp.toPx(), 7.dp.toPx())
    )

    // Chimney + rising twin smoke puffs
    val chimneyW = houseW * 0.15f
    drawRect(
        color = palette.stone,
        topLeft = Offset(wallLeft + frontW * 0.70f, wallTop - houseH * 0.36f),
        size = Size(chimneyW, houseH * 0.34f)
    )
    for (p in 0..1) {
        val t = ((sin(angle + p * 1.8f) + 1f) * 0.5f)
        drawCircle(
            color = Color.White.copy(alpha = (1f - t * 0.6f) * 0.55f),
            radius = houseW * (0.06f + t * 0.04f),
            center = Offset(wallLeft + frontW * 0.78f + p * 2.dp.toPx(), wallTop - houseH * 0.44f - t * houseH * 0.20f)
        )
    }

    // 3D Isometric extruded right side wall (shaded plane)
    val sideWall = Path().apply {
        moveTo(wallLeft + frontW, wallTop)
        lineTo(wallLeft + frontW + sideDepth, wallTop - houseH * 0.08f)
        lineTo(wallLeft + frontW + sideDepth, baseY - houseH * 0.08f)
        lineTo(wallLeft + frontW, baseY)
        close()
    }
    drawPath(sideWall, color = palette.trunk.copy(alpha = 0.58f))

    // Front lit wall with 3D vertical shading
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(palette.houseWall, palette.houseWall.copy(alpha = 0.82f))),
        topLeft = Offset(wallLeft, wallTop),
        size = Size(frontW, wallH),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
    )

    // 3D Isometric pitched roof (shaded side slope + bright front gable)
    val apexX = wallLeft + frontW * 0.5f
    val apexY = wallTop - houseH * 0.46f
    val sideRoof = Path().apply {
        moveTo(apexX, apexY)
        lineTo(apexX + sideDepth, apexY - houseH * 0.07f)
        lineTo(wallLeft + frontW + sideDepth + 2.dp.toPx(), wallTop - houseH * 0.05f)
        lineTo(wallLeft + frontW + 2.dp.toPx(), wallTop + 2.dp.toPx())
        close()
    }
    drawPath(sideRoof, color = palette.houseRoof.copy(alpha = 0.72f))

    val roofPath = Path().apply {
        moveTo(apexX, apexY)
        lineTo(wallLeft - houseW * 0.10f, wallTop + 2.dp.toPx())
        lineTo(wallLeft + frontW + houseW * 0.08f, wallTop + 2.dp.toPx())
        close()
    }
    drawPath(roofPath, color = palette.houseRoof)

    // Cozy arched door
    val doorW = frontW * 0.28f
    val doorH = wallH * 0.56f
    drawRoundRect(
        color = palette.trunk,
        topLeft = Offset(wallLeft + frontW * 0.54f, baseY - doorH),
        size = Size(doorW, doorH),
        cornerRadius = CornerRadius(doorW * 0.5f, doorW * 0.5f)
    )

    // Warm glowing window with inner frame
    val glowAlpha = 0.78f + 0.20f * sin(angle * 2f)
    val winSize = frontW * 0.26f
    drawRoundRect(
        color = palette.houseWindowGlow.copy(alpha = glowAlpha),
        topLeft = Offset(wallLeft + frontW * 0.14f, wallTop + wallH * 0.24f),
        size = Size(winSize, winSize),
        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
    )
}

private fun DrawScope.drawWaterPond(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    palette: BiomeScenePalette,
    angle: Float
) {
    drawOval(
        brush = Brush.horizontalGradient(listOf(palette.waterDeep, palette.waterFoam.copy(alpha = 0.72f), palette.waterDeep)),
        topLeft = Offset(left, top),
        size = Size(width, height)
    )
    // Animated shimmering water ripples
    val rippleShift = sin(angle) * (width * 0.06f)
    drawLine(
        color = palette.waterFoam.copy(alpha = 0.85f),
        start = Offset(left + width * 0.22f + rippleShift, top + height * 0.42f),
        end = Offset(left + width * 0.48f + rippleShift, top + height * 0.42f),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawLine(
        color = palette.waterFoam.copy(alpha = 0.65f),
        start = Offset(left + width * 0.52f - rippleShift, top + height * 0.66f),
        end = Offset(left + width * 0.76f - rippleShift, top + height * 0.66f),
        strokeWidth = 1.6.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawWaterfallStream(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    palette: BiomeScenePalette,
    phase: Float
) {
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(palette.waterFoam, palette.waterDeep)),
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(width * 0.4f, width * 0.4f)
    )
    val streakY = top + (phase * height * 0.7f)
    drawLine(
        color = Color.White.copy(alpha = 0.8f),
        start = Offset(left + width * 0.5f, streakY),
        end = Offset(left + width * 0.5f, (streakY + height * 0.25f).coerceAtMost(top + height)),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawArchedBridge(
    left: Float,
    baseY: Float,
    width: Float,
    height: Float,
    palette: BiomeScenePalette
) {
    val archPath = Path().apply {
        moveTo(left, baseY)
        quadraticTo(left + width * 0.5f, baseY - height * 1.1f, left + width, baseY)
    }
    drawPath(
        path = archPath,
        color = palette.trunk,
        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
    )
    drawPath(
        path = archPath,
        color = Color(0xFFFFE0B2).copy(alpha = 0.75f),
        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
    )
}

private fun DrawScope.drawStoneTower(
    centerX: Float,
    baseY: Float,
    towerW: Float,
    towerH: Float,
    palette: BiomeScenePalette,
    angle: Float
) {
    val left = centerX - towerW / 2f
    val top = baseY - towerH
    drawRoundRect(
        color = palette.stone,
        topLeft = Offset(left, top + towerH * 0.24f),
        size = Size(towerW, towerH * 0.76f),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
    )
    // Conical spire roof
    val roof = Path().apply {
        moveTo(centerX, top)
        lineTo(left - towerW * 0.18f, top + towerH * 0.30f)
        lineTo(left + towerW * 1.18f, top + towerH * 0.30f)
        close()
    }
    drawPath(roof, color = palette.houseRoof)
    // Glowing beacon window
    val pulse = 0.7f + 0.3f * sin(angle * 2f)
    drawCircle(
        color = palette.houseWindowGlow.copy(alpha = pulse),
        radius = towerW * 0.22f,
        center = Offset(centerX, top + towerH * 0.50f)
    )
}

private fun DrawScope.drawFortressCastle(
    centerX: Float,
    baseY: Float,
    castleW: Float,
    castleH: Float,
    palette: BiomeScenePalette,
    angle: Float
) {
    val left = centerX - castleW / 2f
    val mainWallH = castleH * 0.62f
    val wallTop = baseY - mainWallH

    // Central keep
    drawRoundRect(
        color = palette.stone,
        topLeft = Offset(left + castleW * 0.14f, wallTop),
        size = Size(castleW * 0.72f, mainWallH),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
    )
    // Left & right turrets
    val turretW = castleW * 0.26f
    val turretH = castleH * 0.82f
    drawRect(palette.stone, Offset(left, baseY - turretH), Size(turretW, turretH))
    drawRect(palette.stone, Offset(left + castleW - turretW, baseY - turretH), Size(turretW, turretH))

    // Turret spires
    listOf(left + turretW * 0.5f, left + castleW - turretW * 0.5f).forEach { tx ->
        val spire = Path().apply {
            moveTo(tx, baseY - castleH)
            lineTo(tx - turretW * 0.62f, baseY - turretH + 2.dp.toPx())
            lineTo(tx + turretW * 0.62f, baseY - turretH + 2.dp.toPx())
            close()
        }
        drawPath(spire, color = palette.houseRoof)
    }

    // Glowing castle gate arch
    val gateW = castleW * 0.24f
    val gateH = mainWallH * 0.54f
    drawRoundRect(
        color = Color(0xFF1A0D30),
        topLeft = Offset(centerX - gateW / 2f, baseY - gateH),
        size = Size(gateW, gateH),
        cornerRadius = CornerRadius(gateW * 0.5f, gateW * 0.5f)
    )
    // Waving banner flag on keep
    val wave = sin(angle * 2f) * 3.dp.toPx()
    drawLine(
        color = Color.White,
        start = Offset(centerX, wallTop),
        end = Offset(centerX, wallTop - castleH * 0.26f),
        strokeWidth = 1.6.dp.toPx()
    )
    val flagPath = Path().apply {
        moveTo(centerX, wallTop - castleH * 0.26f)
        lineTo(centerX + castleW * 0.22f, wallTop - castleH * 0.20f + wave)
        lineTo(centerX, wallTop - castleH * 0.13f)
        close()
    }
    drawPath(flagPath, color = Color(0xFFFFD54F))
}

private fun DrawScope.drawAnimatedDragon(
    centerX: Float,
    centerY: Float,
    scale: Float,
    palette: BiomeScenePalette,
    angle: Float,
    phase: Float
) {
    val unit = 22.dp.toPx() * scale
    val hoverY = sin(angle) * (unit * 0.16f)
    val wingFlap = sin(angle * 2f) * (unit * 0.34f)
    val cy = centerY + hoverY

    // Back Wing (animated flap)
    val backWing = Path().apply {
        moveTo(centerX - unit * 0.10f, cy - unit * 0.05f)
        lineTo(centerX + unit * 0.85f, cy - unit * 0.88f + wingFlap)
        lineTo(centerX + unit * 0.58f, cy + unit * 0.05f)
        close()
    }
    drawPath(backWing, color = palette.dragonWing.copy(alpha = 0.85f))

    // Curled dragon tail
    val tailPath = Path().apply {
        moveTo(centerX + unit * 0.25f, cy + unit * 0.25f)
        quadraticTo(centerX + unit * 0.88f, cy + unit * 0.55f, centerX + unit * 0.72f, cy + unit * 0.08f)
    }
    drawPath(
        path = tailPath,
        color = palette.dragonBody,
        style = Stroke(width = (unit * 0.20f).coerceAtLeast(3f), cap = StrokeCap.Round)
    )

    // Dragon Torso & Neck with 3D radial specular volume
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF59D), palette.dragonBody, palette.dragonWing),
            center = Offset(centerX - unit * 0.06f, cy - unit * 0.06f),
            radius = unit * 0.52f
        ),
        topLeft = Offset(centerX - unit * 0.32f, cy - unit * 0.18f),
        size = Size(unit * 0.74f, unit * 0.54f)
    )

    // Front Wing (animated opposite flutter with 3D sheen)
    val frontWing = Path().apply {
        moveTo(centerX + unit * 0.05f, cy + unit * 0.02f)
        lineTo(centerX + unit * 0.96f, cy - unit * 0.56f - wingFlap * 0.65f)
        lineTo(centerX + unit * 0.42f, cy + unit * 0.18f)
        close()
    }
    drawPath(
        path = frontWing,
        brush = Brush.linearGradient(listOf(palette.dragonBody, palette.dragonWing))
    )

    // Dragon Head + Snout facing left toward the fortress/node
    val headX = centerX - unit * 0.52f
    val headY = cy - unit * 0.24f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF59D), palette.dragonBody),
            center = Offset(headX - unit * 0.06f, headY - unit * 0.08f),
            radius = unit * 0.34f
        ),
        radius = unit * 0.28f,
        center = Offset(headX, headY)
    )
    // Horns
    val hornPath = Path().apply {
        moveTo(headX + unit * 0.04f, headY - unit * 0.22f)
        lineTo(headX + unit * 0.24f, headY - unit * 0.46f)
        lineTo(headX + unit * 0.18f, headY - unit * 0.16f)
        close()
    }
    drawPath(hornPath, color = Color(0xFFFFD54F))

    // Glowing Eye
    drawCircle(
        color = Color(0xFFFFEA00),
        radius = (unit * 0.07f).coerceAtLeast(2f),
        center = Offset(headX - unit * 0.08f, headY - unit * 0.04f)
    )

    // Animated Elemental Breath Sparks (fire / frost / emerald / golden dust)
    for (i in 0..2) {
        val t = (phase + i * 0.33f) % 1f
        val bx = headX - unit * (0.34f + t * 0.78f)
        val by = headY + unit * 0.06f + sin(angle + i * 2f) * (unit * 0.14f)
        val radius = (unit * (0.14f - t * 0.08f)).coerceAtLeast(2f)
        val alpha = (1f - t).coerceIn(0f, 0.92f)
        drawCircle(
            color = if (i % 2 == 0) palette.dragonBreath.copy(alpha = alpha) else Color(0xFFFFEA00).copy(alpha = alpha),
            radius = radius,
            center = Offset(bx, by)
        )
    }
}

/** Animated volumetric 3D slithering snake with specular scales and flicking forked tongue. */
private fun DrawScope.draw3DAnimatedSnake(
    headX: Float,
    baseY: Float,
    length: Float,
    palette: BiomeScenePalette,
    angle: Float
) {
    val segments = 7
    val pts = (0..segments).map { i ->
        val t = i.toFloat() / segments.toFloat()
        val x = headX - t * length
        val y = baseY + sin(angle * 1.8f + t * 4.8f) * (length * 0.11f)
        Offset(x, y)
    }
    // Ground contact shadow
    for (i in segments downTo 0) {
        val t = i.toFloat() / segments.toFloat()
        val r = (2.0f + (1f - t) * 2.6f).dp.toPx()
        drawOval(
            color = Color.Black.copy(alpha = 0.25f),
            topLeft = Offset(pts[i].x - r, pts[i].y + 1.dp.toPx()),
            size = Size(r * 2f, r * 1.1f)
        )
    }
    // Volumetric 3D scales from tail -> head
    for (i in segments downTo 0) {
        val t = i.toFloat() / segments.toFloat()
        val r = (2.0f + (1f - t) * 2.8f).dp.toPx()
        val pt = pts[i]
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFF59D), palette.dragonBody, palette.dragonWing),
                center = Offset(pt.x - r * 0.25f, pt.y - r * 0.30f),
                radius = r * 1.4f
            ),
            radius = r,
            center = pt
        )
    }
    // Snake head + eye + flicking forked tongue
    val head = pts.first()
    val headR = 4.5.dp.toPx()
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFF59D), palette.dragonBody),
            center = Offset(head.x - 1.dp.toPx(), head.y - 1.dp.toPx()),
            radius = headR * 1.4f
        ),
        topLeft = Offset(head.x - headR, head.y - headR * 0.72f),
        size = Size(headR * 2.0f, headR * 1.45f)
    )
    drawCircle(Color(0xFFFFEA00), radius = 1.4.dp.toPx(), center = Offset(head.x + 1.8.dp.toPx(), head.y - 1.4.dp.toPx()))
    if (sin(angle * 2.6f) > 0.1f) {
        val tStart = Offset(head.x + headR, head.y)
        val tMid = Offset(tStart.x + 4.dp.toPx(), tStart.y)
        drawLine(Color(0xFFFF1744), tStart, tMid, strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
        drawLine(Color(0xFFFF1744), tMid, Offset(tMid.x + 2.dp.toPx(), tMid.y - 1.8.dp.toPx()), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
        drawLine(Color(0xFFFF1744), tMid, Offset(tMid.x + 2.dp.toPx(), tMid.y + 1.8.dp.toPx()), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
    }
}

private fun DrawScope.draw3DRotatingWindmill(
    baseX: Float,
    baseY: Float,
    millH: Float,
    palette: BiomeScenePalette,
    angle: Float
) {
    val w = millH * 0.34f
    val topY = baseY - millH
    val body = Path().apply {
        moveTo(baseX - w * 0.34f, topY + millH * 0.20f)
        lineTo(baseX + w * 0.34f, topY + millH * 0.20f)
        lineTo(baseX + w * 0.56f, baseY)
        lineTo(baseX - w * 0.56f, baseY)
        close()
    }
    drawPath(body, brush = Brush.horizontalGradient(listOf(palette.houseWall, palette.stone)))
    val cap = Path().apply {
        moveTo(baseX, topY)
        lineTo(baseX - w * 0.46f, topY + millH * 0.22f)
        lineTo(baseX + w * 0.46f, topY + millH * 0.22f)
        close()
    }
    drawPath(cap, color = palette.houseRoof)
    val hub = Offset(baseX, topY + millH * 0.26f)
    val bladeLen = millH * 0.38f
    for (b in 0..3) {
        val rad = angle + b * (PI.toFloat() / 2f)
        drawLine(
            color = Color(0xFFFFF59D),
            start = hub,
            end = Offset(hub.x + cos(rad) * bladeLen, hub.y + sin(rad) * bladeLen),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
    drawCircle(Color.White, radius = 2.5.dp.toPx(), center = hub)
}

private fun DrawScope.draw3DBobbingBoat(
    centerX: Float,
    waterY: Float,
    boatW: Float,
    palette: BiomeScenePalette,
    angle: Float
) {
    val bobY = waterY + sin(angle * 2f) * 2.dp.toPx()
    val hull = Path().apply {
        moveTo(centerX - boatW * 0.5f, bobY)
        lineTo(centerX + boatW * 0.5f, bobY)
        lineTo(centerX + boatW * 0.32f, bobY + boatW * 0.30f)
        lineTo(centerX - boatW * 0.32f, bobY + boatW * 0.30f)
        close()
    }
    drawPath(hull, color = palette.trunk)
    val sail = Path().apply {
        moveTo(centerX, bobY - boatW * 0.65f)
        lineTo(centerX + boatW * 0.38f, bobY - boatW * 0.08f)
        lineTo(centerX, bobY - boatW * 0.08f)
        close()
    }
    drawPath(sail, color = Color.White.copy(alpha = 0.92f))
}

private fun DrawScope.draw3DMushroomCluster(
    baseX: Float,
    baseY: Float,
    palette: BiomeScenePalette,
    angle: Float
) {
    val glow = 0.72f + 0.25f * sin(angle * 2f)
    listOf(-5f to 7f, 3f to 5.5f).forEach { (dx, capR) ->
        val cx = baseX + dx.dp.toPx()
        drawRoundRect(
            color = Color(0xFFFFF8E1),
            topLeft = Offset(cx - 1.8.dp.toPx(), baseY - 6.dp.toPx()),
            size = Size(3.6.dp.toPx(), 6.dp.toPx()),
            cornerRadius = CornerRadius(2f, 2f)
        )
        drawOval(
            color = palette.houseRoof.copy(alpha = glow),
            topLeft = Offset(cx - capR.dp.toPx() * 0.6f, baseY - 9.dp.toPx()),
            size = Size(capR.dp.toPx() * 1.2f, 5.dp.toPx())
        )
        drawCircle(Color.White.copy(alpha = 0.85f), radius = 1.dp.toPx(), center = Offset(cx, baseY - 7.dp.toPx()))
    }
}

private fun DrawScope.drawFlutteringButterfly(
    centerX: Float,
    centerY: Float,
    palette: BiomeScenePalette,
    angle: Float
) {
    val fx = centerX + sin(angle) * 6.dp.toPx()
    val fy = centerY + cos(angle * 2f) * 4.dp.toPx()
    val wingSpread = (2.5f + 2.5f * kotlin.math.abs(sin(angle * 4f))).dp.toPx()
    drawOval(
        color = palette.houseWindowGlow.copy(alpha = 0.9f),
        topLeft = Offset(fx - wingSpread, fy - 2.5.dp.toPx()),
        size = Size(wingSpread, 4.5.dp.toPx())
    )
    drawOval(
        color = palette.houseWindowGlow.copy(alpha = 0.9f),
        topLeft = Offset(fx, fy - 2.5.dp.toPx()),
        size = Size(wingSpread, 4.5.dp.toPx())
    )
}

