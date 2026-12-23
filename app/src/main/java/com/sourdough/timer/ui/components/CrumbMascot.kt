package com.sourdough.timer.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.ui.theme.SourdoughTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated Crumb bread mascot matching the app icon's boule & curved eyes,
 * reflecting each baking stage cleanly at the bottom of the screen.
 */
@Composable
fun CrumbStageMascot(
    stage: BakeStage,
    status: TimerStatus,
    christmasMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = SourdoughTheme.colors
    val infinite = rememberInfiniteTransition(label = "crumbMascot")

    // Smooth continuous cycle (0..1) for particles, steam, bubbles, and waves
    val flowPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "flowPhase"
    )

    // Organic breath / squish / pulse wave (-1..1)
    val pulse by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    // Faster tremble cycle for freezing shiver in the fridge & oven heat shimmer
    val shiver by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 120, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shiver"
    )

    val isOvertime = stage == BakeStage.BAKING && status == TimerStatus.FINISHED
    val isCoolingActive = stage == BakeStage.COMPLETED &&
        (status == TimerStatus.RUNNING || status == TimerStatus.PAUSED)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(width = 180.dp, height = 108.dp)
        ) {
            val cx = size.width / 2f
            val baseCy = size.height * 0.60f
            val bouleSize = size.height * 0.66f

            // Subtle ground shadow (except when elevated on wire grid)
            if (stage != BakeStage.COMPLETED) {
                drawOval(
                    color = colors.border.copy(alpha = 0.25f),
                    topLeft = Offset(cx - bouleSize * 0.44f, baseCy + bouleSize * 0.34f),
                    size = Size(bouleSize * 0.88f, bouleSize * 0.14f)
                )
            }

            when (stage) {
                BakeStage.PREPARATION -> {
                    val bobY = pulse * 2.5.dp.toPx()
                    val sx = 1f - pulse * 0.025f
                    val sy = 1f + pulse * 0.025f
                    drawCrumbBoule(
                        center = Offset(cx, baseCy + bobY),
                        diameter = bouleSize,
                        scaleX = sx,
                        scaleY = sy,
                        santaHat = christmasMode
                    )
                    // Drifting flour specks or gentle hydration droplets during autolyse
                    val particleColor = if (status == TimerStatus.RUNNING) {
                        colors.info.copy(alpha = 0.7f)
                    } else {
                        Color(0xFFFAF6F0).copy(alpha = 0.55f)
                    }
                    val offsets = listOf(-0.68f, -0.34f, 0.36f, 0.66f)
                    offsets.forEachIndexed { idx, xFactor ->
                        val p = (flowPhase + idx * 0.25f) % 1f
                        val py = baseCy - bouleSize * 0.62f + p * bouleSize * 0.55f
                        val px = cx + bouleSize * xFactor + sin(p * 2 * PI).toFloat() * 3.dp.toPx()
                        val alpha = sin(p * PI).toFloat().coerceIn(0f, 1f)
                        drawCircle(
                            color = particleColor.copy(alpha = particleColor.alpha * alpha),
                            radius = (2.0f + (idx % 2) * 0.8f).dp.toPx(),
                            center = Offset(px, py)
                        )
                    }
                }

                BakeStage.BULK_FERMENTATION -> {
                    // Gently rising & puffing with rising fermentation bubbles
                    val rise = (pulse + 1f) * 0.5f // 0..1
                    val sx = 1f + rise * 0.055f
                    val sy = 1f + rise * 0.075f
                    val liftY = -rise * 3.dp.toPx()
                    drawCrumbBoule(
                        center = Offset(cx, baseCy + liftY),
                        diameter = bouleSize,
                        scaleX = sx,
                        scaleY = sy,
                        santaHat = christmasMode
                    )
                    val bubbleXs = listOf(-0.56f, -0.18f, 0.24f, 0.58f)
                    bubbleXs.forEachIndexed { idx, xFactor ->
                        val p = (flowPhase + idx * 0.27f) % 1f
                        val py = baseCy - bouleSize * 0.10f - p * bouleSize * 0.62f
                        val px = cx + bouleSize * xFactor + sin((p + idx) * 2 * PI).toFloat() * 3.dp.toPx()
                        val alpha = sin(p * PI).toFloat().coerceIn(0f, 1f)
                        val r = (2.4f + (idx % 3) * 1.0f).dp.toPx()
                        drawCircle(
                            color = colors.accentLight.copy(alpha = 0.72f * alpha),
                            radius = r,
                            center = Offset(px, py),
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                    }
                }

                BakeStage.FIRST_SHAPING -> {
                    // Playful kneading / massage squish with warm kneading arcs on both flanks
                    val squish = pulse * 0.09f
                    val sx = 1f + squish
                    val sy = 1f - squish
                    val tiltDeg = pulse * 3.5f
                    drawCrumbBoule(
                        center = Offset(cx, baseCy + squish * 8.dp.toPx()),
                        diameter = bouleSize,
                        scaleX = sx,
                        scaleY = sy,
                        rotationDeg = tiltDeg,
                        blushAlpha = 0.28f,
                        santaHat = christmasMode
                    )
                    // Left & right gentle massage pressure waves
                    val pressShift = (1f - pulse) * 3.5.dp.toPx()
                    val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    val arcColor = colors.accentLight.copy(alpha = 0.85f)

                    // Left massage hand arc
                    val leftArc = Path().apply {
                        val lx = cx - bouleSize * 0.58f - pressShift
                        moveTo(lx + 4.dp.toPx(), baseCy - 14.dp.toPx())
                        quadraticTo(lx - 6.dp.toPx(), baseCy, lx + 4.dp.toPx(), baseCy + 14.dp.toPx())
                    }
                    drawPath(leftArc, color = arcColor, style = stroke)

                    // Right massage hand arc
                    val rightArc = Path().apply {
                        val rx = cx + bouleSize * 0.58f + pressShift
                        moveTo(rx - 4.dp.toPx(), baseCy - 14.dp.toPx())
                        quadraticTo(rx + 6.dp.toPx(), baseCy, rx - 4.dp.toPx(), baseCy + 14.dp.toPx())
                    }
                    drawPath(rightArc, color = arcColor, style = stroke)

                    // Outer subtle secondary motion ticks
                    val outerAlpha = 0.42f
                    val leftOuter = Path().apply {
                        val lx = cx - bouleSize * 0.70f - pressShift
                        moveTo(lx + 2.dp.toPx(), baseCy - 9.dp.toPx())
                        quadraticTo(lx - 4.dp.toPx(), baseCy, lx + 2.dp.toPx(), baseCy + 9.dp.toPx())
                    }
                    val rightOuter = Path().apply {
                        val rx = cx + bouleSize * 0.70f + pressShift
                        moveTo(rx - 2.dp.toPx(), baseCy - 9.dp.toPx())
                        quadraticTo(rx + 4.dp.toPx(), baseCy, rx - 2.dp.toPx(), baseCy + 9.dp.toPx())
                    }
                    drawPath(leftOuter, color = colors.accentLight.copy(alpha = outerAlpha), style = stroke)
                    drawPath(rightOuter, color = colors.accentLight.copy(alpha = outerAlpha), style = stroke)
                }

                BakeStage.COLD_PROOF -> {
                    // Merged Banneton + Fridge: cozy in woven banneton when IDLE,
                    // freezing & shivering in its banneton with frost + snowflakes when RUNNING
                    val inFridge = status == TimerStatus.RUNNING
                    val frostColor = Color(0xFF7CC4FA)
                    val shiverX = if (inFridge) shiver * 2.2.dp.toPx() else 0f
                    val swayDeg = if (inFridge) 0f else pulse * 2.5f

                    if (inFridge) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    frostColor.copy(alpha = 0.34f),
                                    Color.Transparent
                                ),
                                center = Offset(cx, baseCy),
                                radius = bouleSize * 0.78f
                            ),
                            radius = bouleSize * 0.78f,
                            center = Offset(cx, baseCy)
                        )
                    }

                    withTransform({
                        if (swayDeg != 0f) {
                            rotate(degrees = swayDeg, pivot = Offset(cx, baseCy + bouleSize * 0.25f))
                        }
                    }) {
                        drawCrumbBoule(
                            center = Offset(cx + shiverX, baseCy - 4.dp.toPx()),
                            diameter = bouleSize * 0.90f,
                            scaleX = if (inFridge) 0.97f else 1f,
                            scaleY = if (inFridge) 1.02f else 1f,
                            tintOverlay = if (inFridge) frostColor.copy(alpha = 0.24f) else null,
                            santaHat = christmasMode
                        )
                        // Minimalist woven banneton cradle covering lower half
                        val bw = bouleSize * 1.12f
                        val bh = bouleSize * 0.42f
                        val topY = baseCy + 2.dp.toPx()
                        val basketCx = cx + shiverX * 0.45f
                        val basketPath = Path().apply {
                            moveTo(basketCx - bw / 2f, topY)
                            lineTo(basketCx - bw * 0.38f, topY + bh)
                            quadraticTo(basketCx, topY + bh + 6.dp.toPx(), basketCx + bw * 0.38f, topY + bh)
                            lineTo(basketCx + bw / 2f, topY)
                            close()
                        }
                        drawPath(
                            basketPath,
                            color = if (inFridge) Color(0xFFC5B8A8) else Color(0xFFD6B48A)
                        )
                        drawPath(
                            basketPath,
                            color = if (inFridge) Color(0xFF7D8E9B) else Color(0xFF9C764C),
                            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                        )
                        // Horizontal cane coils
                        for (i in 1..2) {
                            val ry = topY + bh * (i / 3f)
                            val inset = bw * 0.05f * i
                            drawLine(
                                color = (if (inFridge) Color(0xFF7D8E9B) else Color(0xFF9C764C)).copy(alpha = 0.7f),
                                start = Offset(basketCx - bw / 2f + inset, ry),
                                end = Offset(basketCx + bw / 2f - inset, ry),
                                strokeWidth = 1.4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    if (inFridge) {
                        // Drifting snowflakes
                        val flakeXs = listOf(-0.78f, -0.42f, 0.44f, 0.78f)
                        flakeXs.forEachIndexed { idx, xFactor ->
                            val p = (flowPhase + idx * 0.25f) % 1f
                            val py = baseCy - bouleSize * 0.68f + p * bouleSize * 0.95f
                            val px = cx + bouleSize * xFactor + sin((p + idx * 0.4f) * 2 * PI).toFloat() * 4.dp.toPx()
                            val alpha = sin(p * PI).toFloat().coerceIn(0f, 1f)
                            drawSnowflake(
                                center = Offset(px, py),
                                radius = (3.2f + (idx % 2) * 1.1f).dp.toPx(),
                                color = frostColor.copy(alpha = 0.85f * alpha)
                            )
                        }
                    }
                }

                BakeStage.BAKING -> {
                    // Getting hot in the oven: glowing amber/crimson heat aura + rising heat waves
                    val heatPulse = (pulse + 1f) * 0.5f
                    val hotCore = if (isOvertime) Color(0xFFFF4D2E) else Color(0xFFFF7A2F)
                    val glowRadius = bouleSize * (0.76f + heatPulse * 0.14f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                hotCore.copy(alpha = if (isOvertime) 0.55f else 0.40f),
                                Color(0xFFFFB347).copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(cx, baseCy),
                            radius = glowRadius
                        ),
                        radius = glowRadius,
                        center = Offset(cx, baseCy)
                    )
                    val jiggleX = if (isOvertime) shiver * 1.5.dp.toPx() else 0f
                    drawCrumbBoule(
                        center = Offset(cx + jiggleX, baseCy),
                        diameter = bouleSize,
                        scaleX = 1f + heatPulse * 0.03f,
                        scaleY = 1f + heatPulse * 0.03f,
                        tintOverlay = hotCore.copy(alpha = if (isOvertime) 0.26f else 0.14f),
                        blushAlpha = 0.45f,
                        santaHat = christmasMode
                    )
                    // 3 rising wavy heat lines above the loaf
                    val waveXs = listOf(-0.34f, 0f, 0.34f)
                    val heatStroke = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round)
                    waveXs.forEachIndexed { idx, xFactor ->
                        val p = (flowPhase + idx * 0.33f) % 1f
                        val startY = baseCy - bouleSize * 0.42f - p * 8.dp.toPx()
                        val endY = startY - 18.dp.toPx()
                        val wx = cx + bouleSize * xFactor
                        val sway = sin((p + idx) * 2 * PI).toFloat() * 3.5.dp.toPx()
                        val alpha = sin(p * PI).toFloat().coerceIn(0f, 1f)
                        val heatPath = Path().apply {
                            moveTo(wx, startY)
                            cubicTo(
                                wx - sway, startY - 6.dp.toPx(),
                                wx + sway, endY + 6.dp.toPx(),
                                wx, endY
                            )
                        }
                        drawPath(
                            heatPath,
                            color = hotCore.copy(alpha = 0.80f * alpha),
                            style = heatStroke
                        )
                    }
                }

                BakeStage.COMPLETED -> {
                    // Wire cooling grid with clear air gap underneath!
                    val gridY = baseCy + bouleSize * 0.28f
                    val gridHalfW = bouleSize * 0.74f
                    val legBottomY = gridY + 11.dp.toPx()
                    val gridColor = colors.textMuted.copy(alpha = 0.85f)
                    val gridStroke = 2.dp.toPx()

                    // Main horizontal wire rack bar
                    drawLine(
                        color = gridColor,
                        start = Offset(cx - gridHalfW, gridY),
                        end = Offset(cx + gridHalfW, gridY),
                        strokeWidth = gridStroke,
                        cap = StrokeCap.Round
                    )
                    // Left & right legs creating the visible air gap under the bread
                    drawLine(
                        color = gridColor,
                        start = Offset(cx - gridHalfW * 0.82f, gridY),
                        end = Offset(cx - gridHalfW * 0.82f, legBottomY),
                        strokeWidth = gridStroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = gridColor,
                        start = Offset(cx + gridHalfW * 0.82f, gridY),
                        end = Offset(cx + gridHalfW * 0.82f, legBottomY),
                        strokeWidth = gridStroke,
                        cap = StrokeCap.Round
                    )
                    // Subtle grid crossbars along the rack
                    for (slot in -3..3) {
                        val gx = cx + slot * (gridHalfW * 0.24f)
                        drawLine(
                            color = gridColor.copy(alpha = 0.55f),
                            start = Offset(gx, gridY - 2.dp.toPx()),
                            end = Offset(gx, gridY + 2.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Boule resting cleanly on top of the wire rack
                    val bobY = if (isCoolingActive) pulse * 1.2.dp.toPx() else pulse * 2.dp.toPx()
                    drawCrumbBoule(
                        center = Offset(cx, gridY - bouleSize * 0.34f + bobY),
                        diameter = bouleSize * 0.94f,
                        santaHat = christmasMode
                    )

                    if (isCoolingActive) {
                        // Gentle cooling steam wisps drifting away
                        val steamStroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round)
                        listOf(-0.24f, 0.22f).forEachIndexed { idx, xFactor ->
                            val p = (flowPhase + idx * 0.45f) % 1f
                            val sy = gridY - bouleSize * 0.72f - p * 12.dp.toPx()
                            val sx = cx + bouleSize * xFactor
                            val sway = sin((p + idx) * 2 * PI).toFloat() * 3.dp.toPx()
                            val alpha = sin(p * PI).toFloat().coerceIn(0f, 1f)
                            val wisp = Path().apply {
                                moveTo(sx, sy)
                                quadraticTo(sx + sway, sy - 7.dp.toPx(), sx - sway * 0.5f, sy - 14.dp.toPx())
                            }
                            drawPath(
                                wisp,
                                color = colors.textMuted.copy(alpha = 0.55f * alpha),
                                style = steamStroke
                            )
                        }
                    } else {
                        // Ready to slice: gentle warm golden sparkles!
                        val sparkleCoords = listOf(
                            Offset(cx - bouleSize * 0.62f, baseCy - bouleSize * 0.36f),
                            Offset(cx + bouleSize * 0.62f, baseCy - bouleSize * 0.30f),
                            Offset(cx, baseCy - bouleSize * 0.66f)
                        )
                        sparkleCoords.forEachIndexed { idx, pos ->
                            val p = (flowPhase + idx * 0.33f) % 1f
                            val scale = sin(p * PI).toFloat().coerceIn(0.2f, 1f)
                            drawSparkle(
                                center = pos,
                                radius = 4.5.dp.toPx() * scale,
                                color = colors.accentLight.copy(alpha = 0.85f * scale)
                            )
                        }
                    }
                }
            }
            // Gentle festive snowflakes when Christmas mode is active
            if (christmasMode && stage != BakeStage.COLD_PROOF) {
                val snowColor = Color(0xFFFAF6F0)
                val xs = listOf(-0.82f, -0.50f, 0.52f, 0.84f)
                xs.forEachIndexed { idx, xFactor ->
                    val p = (flowPhase + idx * 0.27f) % 1f
                    val py = baseCy - bouleSize * 0.66f + p * bouleSize * 0.98f
                    val px = cx + bouleSize * xFactor + sin((p + idx * 0.35f) * 2 * PI).toFloat() * 3.5.dp.toPx()
                    val alpha = sin(p * PI).toFloat().coerceIn(0f, 1f)
                    drawSnowflake(
                        center = Offset(px, py),
                        radius = (2.6f + (idx % 2) * 0.9f).dp.toPx(),
                        color = snowColor.copy(alpha = 0.60f * alpha)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawCrumbBoule(
    center: Offset,
    diameter: Float,
    scaleX: Float = 1f,
    scaleY: Float = 1f,
    rotationDeg: Float = 0f,
    tintOverlay: Color? = null,
    blushAlpha: Float = 0f,
    santaHat: Boolean = false
) {
    // Map our 108x108 icon boule (width 60, height 52, centered at 54,54) to `diameter`
    val unit = diameter / 60f

    fun pt(ix: Float, iy: Float): Offset = Offset(
        center.x + (ix - 54f) * unit,
        center.y + (iy - 54f) * unit
    )

    withTransform({
        rotate(degrees = rotationDeg, pivot = center)
        scale(scaleX = scaleX, scaleY = scaleY, pivot = center)
    }) {
        // Boule silhouette matching ic_launcher_foreground.xml
        val loafPath = Path().apply {
            val p0 = pt(54f, 28f)
            moveTo(p0.x, p0.y)
            cubicTo(pt(36f, 28f).x, pt(36f, 28f).y, pt(24f, 40f).x, pt(24f, 40f).y, pt(24f, 56f).x, pt(24f, 56f).y)
            cubicTo(pt(24f, 69f).x, pt(24f, 69f).y, pt(33f, 77f).x, pt(33f, 77f).y, pt(45f, 79f).x, pt(45f, 79f).y)
            cubicTo(pt(48f, 79.6f).x, pt(48f, 79.6f).y, pt(51f, 80f).x, pt(51f, 80f).y, pt(54f, 80f).x, pt(54f, 80f).y)
            cubicTo(pt(57f, 80f).x, pt(57f, 80f).y, pt(60f, 79.6f).x, pt(60f, 79.6f).y, pt(63f, 79f).x, pt(63f, 79f).y)
            cubicTo(pt(75f, 77f).x, pt(75f, 77f).y, pt(84f, 69f).x, pt(84f, 69f).y, pt(84f, 56f).x, pt(84f, 56f).y)
            cubicTo(pt(84f, 40f).x, pt(84f, 40f).y, pt(72f, 28f).x, pt(72f, 28f).y, p0.x, p0.y)
            close()
        }
        drawPath(loafPath, color = Color(0xFFB86B27))

        // Crust highlight
        val highlightPath = Path().apply {
            val h0 = pt(54f, 32f)
            moveTo(h0.x, h0.y)
            cubicTo(pt(40f, 32f).x, pt(40f, 32f).y, pt(30f, 41f).x, pt(30f, 41f).y, pt(29f, 53f).x, pt(29f, 53f).y)
            cubicTo(pt(37f, 46f).x, pt(37f, 46f).y, pt(46f, 43f).x, pt(46f, 43f).y, pt(54f, 43f).x, pt(54f, 43f).y)
            cubicTo(pt(62f, 43f).x, pt(62f, 43f).y, pt(71f, 46f).x, pt(71f, 46f).y, pt(79f, 53f).x, pt(79f, 53f).y)
            cubicTo(pt(78f, 41f).x, pt(78f, 41f).y, pt(68f, 32f).x, pt(68f, 32f).y, h0.x, h0.y)
            close()
        }
        drawPath(highlightPath, color = Color(0xFFD98E3E))

        if (tintOverlay != null) {
            drawPath(loafPath, color = tintOverlay)
        }

        if (blushAlpha > 0f) {
            val blushColor = Color(0xFFFF6B57).copy(alpha = blushAlpha)
            drawOval(
                color = blushColor,
                topLeft = Offset(pt(31f, 56f).x, pt(31f, 56f).y),
                size = Size(8f * unit, 4.5f * unit)
            )
            drawOval(
                color = blushColor,
                topLeft = Offset(pt(65f, 57f).x, pt(65f, 57f).y),
                size = Size(8f * unit, 4.5f * unit)
            )
        }

        // Thicker curved spherical eyes matching ic_launcher_foreground.xml
        val leftEye = Path().apply {
            val s = pt(40.8f, 51.0f)
            moveTo(s.x, s.y)
            cubicTo(pt(39.5f, 50.8f).x, pt(39.5f, 50.8f).y, pt(38.9f, 49.6f).x, pt(38.9f, 49.6f).y, pt(39.1f, 48.2f).x, pt(39.1f, 48.2f).y)
            cubicTo(pt(39.8f, 43.0f).x, pt(39.8f, 43.0f).y, pt(42.8f, 39.2f).x, pt(42.8f, 39.2f).y, pt(46.8f, 37.8f).x, pt(46.8f, 37.8f).y)
            cubicTo(pt(48.1f, 37.7f).x, pt(48.1f, 37.7f).y, pt(49.3f, 38.2f).x, pt(49.3f, 38.2f).y, pt(49.6f, 39.2f).x, pt(49.6f, 39.2f).y)
            cubicTo(pt(49.8f, 40.1f).x, pt(49.8f, 40.1f).y, pt(49.1f, 41.0f).x, pt(49.1f, 41.0f).y, pt(48.1f, 41.6f).x, pt(48.1f, 41.6f).y)
            cubicTo(pt(45.4f, 43.3f).x, pt(45.4f, 43.3f).y, pt(43.5f, 46.0f).x, pt(43.5f, 46.0f).y, pt(43.1f, 49.2f).x, pt(43.1f, 49.2f).y)
            cubicTo(pt(42.9f, 50.5f).x, pt(42.9f, 50.5f).y, pt(41.9f, 51.2f).x, pt(41.9f, 51.2f).y, s.x, s.y)
            close()
        }
        val rightEye = Path().apply {
            val s = pt(54.8f, 53.0f)
            moveTo(s.x, s.y)
            cubicTo(pt(53.5f, 52.8f).x, pt(53.5f, 52.8f).y, pt(52.9f, 51.6f).x, pt(52.9f, 51.6f).y, pt(53.1f, 50.2f).x, pt(53.1f, 50.2f).y)
            cubicTo(pt(53.9f, 44.9f).x, pt(53.9f, 44.9f).y, pt(57.1f, 41.0f).x, pt(57.1f, 41.0f).y, pt(61.2f, 39.5f).x, pt(61.2f, 39.5f).y)
            cubicTo(pt(62.5f, 39.1f).x, pt(62.5f, 39.1f).y, pt(63.4f, 39.8f).x, pt(63.4f, 39.8f).y, pt(63.6f, 40.8f).x, pt(63.6f, 40.8f).y)
            cubicTo(pt(63.7f, 41.7f).x, pt(63.7f, 41.7f).y, pt(63.1f, 42.7f).x, pt(63.1f, 42.7f).y, pt(62.1f, 43.3f).x, pt(62.1f, 43.3f).y)
            cubicTo(pt(59.3f, 45.0f).x, pt(59.3f, 45.0f).y, pt(57.5f, 47.9f).x, pt(57.5f, 47.9f).y, pt(57.1f, 51.2f).x, pt(57.1f, 51.2f).y)
            cubicTo(pt(56.9f, 52.5f).x, pt(56.9f, 52.5f).y, pt(55.9f, 53.1f).x, pt(55.9f, 53.1f).y, s.x, s.y)
            close()
        }
        drawPath(leftEye, color = Color(0xFFFAF6F0))
        drawPath(rightEye, color = Color(0xFFFAF6F0))

        // Festive little Santa hat perched on the boule crown
        if (santaHat) {
            val hatCap = Path().apply {
                val h0 = pt(41.5f, 30.8f)
                moveTo(h0.x, h0.y)
                cubicTo(pt(47.0f, 16.0f).x, pt(47.0f, 16.0f).y, pt(66.2f, 13.2f).x, pt(66.2f, 13.2f).y, pt(79.6f, 22.3f).x, pt(79.6f, 22.3f).y)
                cubicTo(pt(82.8f, 24.5f).x, pt(82.8f, 24.5f).y, pt(84.6f, 27.6f).x, pt(84.6f, 27.6f).y, pt(84.8f, 30.8f).x, pt(84.8f, 30.8f).y)
                cubicTo(pt(79.8f, 27.6f).x, pt(79.8f, 27.6f).y, pt(75.0f, 27.2f).x, pt(75.0f, 27.2f).y, pt(70.1f, 29.8f).x, pt(70.1f, 29.8f).y)
                cubicTo(pt(69.4f, 33.1f).x, pt(69.4f, 33.1f).y, pt(67.8f, 35.4f).x, pt(67.8f, 35.4f).y, pt(65.8f, 37.0f).x, pt(65.8f, 37.0f).y)
                close()
            }
            drawPath(hatCap, color = Color(0xFFC83232))

            val hatHighlight = Path().apply {
                val hl0 = pt(46.0f, 28.9f)
                moveTo(hl0.x, hl0.y)
                cubicTo(pt(51.2f, 18.8f).x, pt(51.2f, 18.8f).y, pt(65.0f, 16.5f).x, pt(65.0f, 16.5f).y, pt(75.6f, 22.1f).x, pt(75.6f, 22.1f).y)
                cubicTo(pt(69.1f, 20.7f).x, pt(69.1f, 20.7f).y, pt(57.1f, 22.7f).x, pt(57.1f, 22.7f).y, pt(51.2f, 30.4f).x, pt(51.2f, 30.4f).y)
                close()
            }
            drawPath(hatHighlight, color = Color(0xFFDF4A4A))

            val furBrim = Path().apply {
                val b0 = pt(39.0f, 29.6f)
                moveTo(b0.x, b0.y)
                cubicTo(pt(47.6f, 25.8f).x, pt(47.6f, 25.8f).y, pt(60.0f, 27.4f).x, pt(60.0f, 27.4f).y, pt(69.8f, 33.9f).x, pt(69.8f, 33.9f).y)
                cubicTo(pt(71.9f, 35.4f).x, pt(71.9f, 35.4f).y, pt(72.4f, 38.3f).x, pt(72.4f, 38.3f).y, pt(70.6f, 40.2f).x, pt(70.6f, 40.2f).y)
                cubicTo(pt(69.1f, 41.9f).x, pt(69.1f, 41.9f).y, pt(66.5f, 42.0f).x, pt(66.5f, 42.0f).y, pt(64.6f, 40.9f).x, pt(64.6f, 40.9f).y)
                cubicTo(pt(56.5f, 35.8f).x, pt(56.5f, 35.8f).y, pt(46.7f, 34.5f).x, pt(46.7f, 34.5f).y, pt(39.9f, 36.8f).x, pt(39.9f, 36.8f).y)
                cubicTo(pt(37.4f, 37.6f).x, pt(37.4f, 37.6f).y, pt(35.2f, 35.8f).x, pt(35.2f, 35.8f).y, pt(35.2f, 33.4f).x, pt(35.2f, 33.4f).y)
                cubicTo(pt(35.2f, 31.6f).x, pt(35.2f, 31.6f).y, pt(36.8f, 30.3f).x, pt(36.8f, 30.3f).y, b0.x, b0.y)
                close()
            }
            drawPath(furBrim, color = Color(0xFFFAF6F0))
            drawPath(
                furBrim,
                color = Color(0xFFE5DACB),
                style = Stroke(width = 0.8.dp.toPx())
            )

            drawCircle(
                color = Color(0xFFFAF6F0),
                radius = 5.5f * unit,
                center = pt(84.2f, 30.8f)
            )
            drawCircle(
                color = Color(0xFFE5DACB),
                radius = 5.5f * unit,
                center = pt(84.2f, 30.8f),
                style = Stroke(width = 0.7.dp.toPx())
            )
        }
    }
}

private fun DrawScope.drawSnowflake(center: Offset, radius: Float, color: Color) {
    val strokeW = 1.4.dp.toPx()
    for (angleDeg in listOf(0.0, 60.0, 120.0)) {
        val rad = angleDeg * PI / 180.0
        val dx = (cos(rad) * radius).toFloat()
        val dy = (sin(rad) * radius).toFloat()
        drawLine(
            color = color,
            start = Offset(center.x - dx, center.y - dy),
            end = Offset(center.x + dx, center.y + dy),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color = color)
}
