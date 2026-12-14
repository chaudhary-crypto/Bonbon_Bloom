package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.game.BlastEffect
import com.example.game.BlastEffectType
import com.example.game.Particle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders animated side/row/column laser beams, cross blasts, bomb shockwave booms,
 * and rainbow energy waves over the match-3 board.
 */
@Composable
fun BlastEffectsOverlay(
    blastEffects: List<BlastEffect>,
    rows: Int,
    cols: Int,
    modifier: Modifier = Modifier
) {
    if (blastEffects.isEmpty() || rows <= 0 || cols <= 0) return

    Box(modifier = modifier.fillMaxSize()) {
        for (effect in blastEffects) {
            key(effect.id) {
                SingleBlastEffectCanvas(
                    effect = effect,
                    rows = rows,
                    cols = cols
                )
            }
        }
    }
}

@Composable
private fun SingleBlastEffectCanvas(
    effect: BlastEffect,
    rows: Int,
    cols: Int
) {
    val progress = remember(effect.id) { Animatable(0f) }

    LaunchedEffect(effect.id) {
        val durationMs = when (effect.type) {
            BlastEffectType.MegaBoom,
            BlastEffectType.MegaCrossBeam,
            BlastEffectType.RainbowWave -> 460
            else -> 380
        }
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
        )
    }

    val t = progress.value
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cellW = size.width / cols.toFloat()
        val cellH = size.height / rows.toFloat()
        val cx = (effect.col + 0.5f) * cellW
        val cy = (effect.row + 0.5f) * cellH
        val alpha = (1f - t * t).coerceIn(0f, 1f)

        when (effect.type) {
            BlastEffectType.RowBeam -> {
                drawHorizontalBeam(
                    cx = cx,
                    cy = cy,
                    thickness = cellH * 0.72f,
                    progress = t,
                    alpha = alpha,
                    color = effect.color
                )
            }
            BlastEffectType.ColBeam -> {
                drawVerticalBeam(
                    cx = cx,
                    cy = cy,
                    thickness = cellW * 0.72f,
                    progress = t,
                    alpha = alpha,
                    color = effect.color
                )
            }
            BlastEffectType.CrossBeam -> {
                drawHorizontalBeam(cx, cy, cellH * 0.78f, t, alpha, effect.color)
                drawVerticalBeam(cx, cy, cellW * 0.78f, t, alpha, effect.color)
                drawCenterFlash(cx, cy, minOf(cellW, cellH) * 1.15f, t, alpha, Color.White)
            }
            BlastEffectType.MegaCrossBeam -> {
                for (d in -1..1) {
                    val targetRow = effect.row + d
                    if (targetRow in 0 until rows) {
                        val rowY = (targetRow + 0.5f) * cellH
                        drawHorizontalBeam(cx, rowY, cellH * 0.85f, t, alpha, Color(0xFFFF9100))
                    }
                    val targetCol = effect.col + d
                    if (targetCol in 0 until cols) {
                        val colX = (targetCol + 0.5f) * cellW
                        drawVerticalBeam(colX, cy, cellW * 0.85f, t, alpha, Color(0xFFFF9100))
                    }
                }
                drawBoomExplosion(cx, cy, minOf(cellW, cellH) * 2.1f, t, alpha, Color(0xFFFFD54F), rays = 12)
            }
            BlastEffectType.BombBoom -> {
                drawBoomExplosion(
                    cx = cx,
                    cy = cy,
                    maxRadius = minOf(cellW, cellH) * 1.95f,
                    progress = t,
                    alpha = alpha,
                    color = effect.color,
                    rays = 10
                )
            }
            BlastEffectType.MegaBoom -> {
                drawBoomExplosion(
                    cx = cx,
                    cy = cy,
                    maxRadius = minOf(cellW, cellH) * 3.15f,
                    progress = t,
                    alpha = alpha,
                    color = Color(0xFFFF3D00),
                    rays = 14
                )
            }
            BlastEffectType.RainbowWave -> {
                drawRainbowWave(
                    cx = cx,
                    cy = cy,
                    maxRadius = maxOf(size.width, size.height) * 0.95f,
                    progress = t,
                    alpha = alpha
                )
            }
        }
    }
}

private fun DrawScope.drawHorizontalBeam(
    cx: Float,
    cy: Float,
    thickness: Float,
    progress: Float,
    alpha: Float,
    color: Color
) {
    val reach = (progress * 1.25f).coerceIn(0f, 1f)
    val leftX = cx * (1f - reach)
    val rightX = cx + (size.width - cx) * reach
    val currentThickness = thickness * (1f - progress * 0.45f)

    // Outer colored energy glow
    drawLine(
        color = color.copy(alpha = alpha * 0.65f),
        start = Offset(leftX, cy),
        end = Offset(rightX, cy),
        strokeWidth = currentThickness,
        cap = StrokeCap.Round
    )
    // Bright white hot core
    drawLine(
        color = Color.White.copy(alpha = alpha * 0.95f),
        start = Offset(leftX, cy),
        end = Offset(rightX, cy),
        strokeWidth = currentThickness * 0.42f,
        cap = StrokeCap.Round
    )

    // Rocket arrowheads flying left & right
    val tipSize = currentThickness * 0.72f
    if (alpha > 0.1f) {
        val leftHead = Path().apply {
            moveTo((leftX - tipSize * 0.6f).coerceAtLeast(0f), cy)
            lineTo(leftX + tipSize * 0.55f, cy - tipSize * 0.55f)
            lineTo(leftX + tipSize * 0.55f, cy + tipSize * 0.55f)
            close()
        }
        drawPath(leftHead, color = Color.White.copy(alpha = alpha))

        val rightHead = Path().apply {
            moveTo((rightX + tipSize * 0.6f).coerceAtMost(size.width), cy)
            lineTo(rightX - tipSize * 0.55f, cy - tipSize * 0.55f)
            lineTo(rightX - tipSize * 0.55f, cy + tipSize * 0.55f)
            close()
        }
        drawPath(rightHead, color = Color.White.copy(alpha = alpha))
    }

    drawCenterFlash(cx, cy, thickness * 1.05f, progress, alpha, color)
}

private fun DrawScope.drawVerticalBeam(
    cx: Float,
    cy: Float,
    thickness: Float,
    progress: Float,
    alpha: Float,
    color: Color
) {
    val reach = (progress * 1.25f).coerceIn(0f, 1f)
    val topY = cy * (1f - reach)
    val bottomY = cy + (size.height - cy) * reach
    val currentThickness = thickness * (1f - progress * 0.45f)

    // Outer colored energy glow
    drawLine(
        color = color.copy(alpha = alpha * 0.65f),
        start = Offset(cx, topY),
        end = Offset(cx, bottomY),
        strokeWidth = currentThickness,
        cap = StrokeCap.Round
    )
    // Bright white hot core
    drawLine(
        color = Color.White.copy(alpha = alpha * 0.95f),
        start = Offset(cx, topY),
        end = Offset(cx, bottomY),
        strokeWidth = currentThickness * 0.42f,
        cap = StrokeCap.Round
    )

    // Rocket arrowheads flying up & down
    val tipSize = currentThickness * 0.72f
    if (alpha > 0.1f) {
        val upHead = Path().apply {
            moveTo(cx, (topY - tipSize * 0.6f).coerceAtLeast(0f))
            lineTo(cx - tipSize * 0.55f, topY + tipSize * 0.55f)
            lineTo(cx + tipSize * 0.55f, topY + tipSize * 0.55f)
            close()
        }
        drawPath(upHead, color = Color.White.copy(alpha = alpha))

        val downHead = Path().apply {
            moveTo(cx, (bottomY + tipSize * 0.6f).coerceAtMost(size.height))
            lineTo(cx - tipSize * 0.55f, bottomY - tipSize * 0.55f)
            lineTo(cx + tipSize * 0.55f, bottomY - tipSize * 0.55f)
            close()
        }
        drawPath(downHead, color = Color.White.copy(alpha = alpha))
    }

    drawCenterFlash(cx, cy, thickness * 1.05f, progress, alpha, color)
}

private fun DrawScope.drawCenterFlash(
    cx: Float,
    cy: Float,
    maxRadius: Float,
    progress: Float,
    alpha: Float,
    color: Color
) {
    val flashAlpha = (1f - progress * 1.4f).coerceIn(0f, 1f) * alpha
    if (flashAlpha <= 0.01f) return
    val radius = (maxRadius * (0.35f + progress * 0.85f)).coerceAtLeast(1f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = flashAlpha),
                color.copy(alpha = flashAlpha * 0.6f),
                Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = radius
        ),
        radius = radius,
        center = Offset(cx, cy)
    )
}

private fun DrawScope.drawBoomExplosion(
    cx: Float,
    cy: Float,
    maxRadius: Float,
    progress: Float,
    alpha: Float,
    color: Color,
    rays: Int
) {
    val radius = (maxRadius * (0.2f + 0.85f * progress)).coerceAtLeast(2f)
    val center = Offset(cx, cy)

    // Fiery inner fireball glow
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = alpha * 0.9f),
                Color(0xFFFFEA00).copy(alpha = alpha * 0.7f),
                color.copy(alpha = alpha * 0.45f),
                Color.Transparent
            ),
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )

    // Expanding shockwave ring
    drawCircle(
        color = Color(0xFFFFF59D).copy(alpha = alpha * 0.92f),
        radius = radius * 0.92f,
        center = center,
        style = Stroke(width = (10.dp.toPx() * (1f - progress * 0.65f)).coerceAtLeast(2f))
    )

    // Secondary outer ring
    drawCircle(
        color = color.copy(alpha = alpha * 0.75f),
        radius = radius * 1.06f,
        center = center,
        style = Stroke(width = (5.dp.toPx() * (1f - progress * 0.5f)).coerceAtLeast(1.5f))
    )

    // Radial explosion starburst streaks
    val innerR = radius * 0.35f
    val outerR = radius * 1.12f
    for (i in 0 until rays) {
        val angle = (i * (360f / rays) + progress * 24f) * (PI / 180.0).toFloat()
        val sx = cx + cos(angle) * innerR
        val sy = cy + sin(angle) * innerR
        val ex = cx + cos(angle) * outerR
        val ey = cy + sin(angle) * outerR
        drawLine(
            color = if (i % 2 == 0) Color.White.copy(alpha = alpha * 0.9f) else Color(0xFFFFD54F).copy(alpha = alpha * 0.85f),
            start = Offset(sx, sy),
            end = Offset(ex, ey),
            strokeWidth = (4.dp.toPx() * (1f - progress * 0.5f)).coerceAtLeast(1.5f),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawRainbowWave(
    cx: Float,
    cy: Float,
    maxRadius: Float,
    progress: Float,
    alpha: Float
) {
    val radius = (maxRadius * progress).coerceAtLeast(4f)
    val center = Offset(cx, cy)
    drawCircle(
        brush = Brush.sweepGradient(
            colors = listOf(
                Color(0xFFFF1744),
                Color(0xFFFF9100),
                Color(0xFFFFEA00),
                Color(0xFF00E676),
                Color(0xFF00E5FF),
                Color(0xFF2979FF),
                Color(0xFFE040FB),
                Color(0xFFFF1744)
            ),
            center = center
        ),
        radius = radius,
        center = center,
        alpha = alpha * 0.9f,
        style = Stroke(width = (14.dp.toPx() * (1f - progress * 0.6f)).coerceAtLeast(3f))
    )
    drawCircle(
        color = Color.White.copy(alpha = alpha * 0.55f),
        radius = radius * 0.86f,
        center = center,
        style = Stroke(width = 4.dp.toPx())
    )
}

/**
 * Animated particle burst overlay where particles fly outward along (vx, vy)
 * with smooth deceleration, gentle gravity, and fade-out.
 */
@Composable
fun AnimatedParticlesOverlay(
    particles: List<Particle>,
    modifier: Modifier = Modifier
) {
    if (particles.isEmpty()) return

    val batchKey = particles.first().id
    val progress = remember(batchKey) { Animatable(0f) }

    LaunchedEffect(batchKey) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 390, easing = LinearOutSlowInEasing)
        )
    }

    val t = progress.value
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val fade = (1f - t).coerceIn(0f, 1f)
        for (p in particles) {
            val px = (p.x + p.vx * t * 2.2f) * w
            val py = (p.y + p.vy * t * 2.2f + 0.045f * t * t) * h
            val radius = (p.size * (1f - t * 0.45f)).coerceAtLeast(1.5f)
            drawCircle(
                color = p.color.copy(alpha = (p.alpha * fade).coerceIn(0f, 1f)),
                radius = radius,
                center = Offset(px, py)
            )
            // Tiny sparkle glint
            drawCircle(
                color = Color.White.copy(alpha = (fade * 0.7f).coerceIn(0f, 1f)),
                radius = radius * 0.35f,
                center = Offset(px - radius * 0.25f, py - radius * 0.25f)
            )
        }
    }
}
