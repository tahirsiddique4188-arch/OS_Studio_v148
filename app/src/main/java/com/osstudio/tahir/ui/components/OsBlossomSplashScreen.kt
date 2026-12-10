package com.osstudio.tahir.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.osstudio.tahir.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class BranchCurve(
    val p0: Offset,
    val p1: Offset,
    val p2: Offset,
    val p3: Offset,
    val startWidthDp: Float,
    val endWidthDp: Float,
    val startDelay: Float, // 0..1 of branch growth phase
    val duration: Float
)

private data class BlossomNode(
    val xFrac: Float,
    val yFrac: Float,
    val sizeDp: Float,
    val isMaple: Boolean,
    val delayFrac: Float, // 0..1 of bloom phase
    val tintVariant: Int,
    val rotDeg: Float
)

private data class FallingPetalSeed(
    val startXFrac: Float,
    val startYFrac: Float,
    val speed: Float,
    val swayAmpDp: Float,
    val swayFreq: Float,
    val sizeDp: Float,
    val isMaple: Boolean,
    val phaseOffset: Float,
    val spinSpeed: Float,
    val driftX: Float
)

/**
 * Full-screen 60fps Cherry Blossom (Sakura) & Maple Tree Launch Splash Screen:
 * 1. Curved dark branches grow upward from BOTH left & right edges framing the screen.
 * 2. 5-petal pink cherry blossoms & crimson-coral maple leaves bloom in a cascading wave.
 * 3. Delicate petals & leaves detach and drift smoothly downward across the dark night sky.
 * 4. OS Studio glowing logo & title reveal in the center before seamlessly opening the app.
 */
@Composable
fun OsBlossomSplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val branchGrow = remember { Animatable(0f) }
    val bloomWave = remember { Animatable(0f) }
    val logoReveal = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }

    val blossomNodes = remember { buildBlossomNodes() }
    val fallingSeeds = remember { buildFallingPetals() }

    LaunchedEffect(Unit) {
        // Continuous 60fps clock for drifting falling petals & ambient sparkles
        val tickerJob = launch {
            val startNs = System.nanoTime()
            while (true) {
                elapsedSec = (System.nanoTime() - startNs) / 1_000_000_000f
                delay(16L)
            }
        }

        // Phase 1: Branches grow up from both bottom corners (0.0s .. 1.35s)
        launch {
            branchGrow.animateTo(
                targetValue = 1f,
                animationSpec = tween(1350, easing = CubicBezierEasing(0.22f, 0.85f, 0.36f, 1f))
            )
        }

        // Phase 2: Cherry blossoms & maple leaves bloom along twigs (0.75s .. 2.25s)
        launch {
            delay(750L)
            bloomWave.animateTo(
                targetValue = 1f,
                animationSpec = tween(1500, easing = FastOutSlowInEasing)
            )
        }

        // Phase 3: Center OS Studio Logo & Title reveal (1.35s .. 2.45s)
        launch {
            delay(1350L)
            logoReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(1050, easing = FastOutSlowInEasing)
            )
        }

        // Hold & let petals drift gracefully, then smooth crossfade out
        delay(3850L)
        exitAlpha.animateTo(0f, animationSpec = tween(420, easing = LinearEasing))
        tickerJob.cancel()
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .alpha(exitAlpha.value)
            .background(Color(0xFF070C1A))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                onFinished()
            },
        contentAlignment = Alignment.Center
    ) {
        // Full-screen 60fps Cherry Blossom & Maple Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 1. Deep midnight obsidian-navy gradient with soft cyan/violet center glow
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF152242), Color(0xFF0A1124), Color(0xFF050812)),
                    center = Offset(w * 0.5f, h * 0.48f),
                    radius = h * 0.62f
                )
            )
            // Soft cyan & rose ambient halo behind logo
            val haloAlpha = 0.20f + 0.16f * logoReveal.value
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF22D3EE).copy(alpha = haloAlpha), Color(0xFFA855F7).copy(alpha = haloAlpha * 0.55f), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.46f),
                    radius = w * 0.55f
                ),
                radius = w * 0.55f,
                center = Offset(w * 0.5f, h * 0.46f)
            )

            // Subtle twinkling night stars
            for (i in 0..18) {
                val sx = ((i * 73 + 19) % 100) / 100f * w
                val sy = ((i * 41 + 11) % 85) / 100f * h
                val twinkle = 0.20f + 0.45f * ((sin(elapsedSec * 2.2f + i * 1.3f) + 1f) * 0.5f)
                drawCircle(
                    color = Color(0xFFE0F2FE).copy(alpha = twinkle),
                    radius = (1.1f + (i % 3) * 0.55f).dp.toPx(),
                    center = Offset(sx, sy)
                )
            }

            // 2. Two-sided curved growing cherry blossom & maple branches
            val branches = buildSymmetricalBranches(w, h)
            val bProg = branchGrow.value
            branches.forEach { br ->
                val localT = ((bProg - br.startDelay) / br.duration).coerceIn(0f, 1f)
                if (localT > 0.005f) {
                    drawGrowingTaperedBranch(br, localT)
                }
            }

            // 3. Cascading Cherry Blossoms & Crimson Maple Leaves along both sides
            val blProg = bloomWave.value
            if (blProg > 0.01f) {
                val swayRad = sin(elapsedSec * 1.6f) * 2.5f
                blossomNodes.forEach { node ->
                    val localT = ((blProg - node.delayFrac) / 0.28f).coerceIn(0f, 1f)
                    if (localT > 0.01f) {
                        val popScale = easeOutBack(localT)
                        val center = Offset(node.xFrac * w, node.yFrac * h)
                        val sz = node.sizeDp.dp.toPx() * popScale
                        if (node.isMaple) {
                            drawMapleLeaf(
                                center = center,
                                sizePx = sz,
                                angleDeg = node.rotDeg + swayRad,
                                variant = node.tintVariant
                            )
                        } else {
                            drawCherryBlossomFlower(
                                center = center,
                                radiusPx = sz,
                                angleDeg = node.rotDeg + swayRad * 0.7f,
                                variant = node.tintVariant
                            )
                        }
                    }
                }
            }

            // 4. Gently drifting falling sakura petals & tiny maple leaves
            if (elapsedSec > 1.25f) {
                val fallActive = ((elapsedSec - 1.25f) / 0.65f).coerceIn(0f, 1f)
                val fallTime = (elapsedSec - 1.25f).coerceAtLeast(0f)
                fallingSeeds.forEach { seed ->
                    val cycle = ((fallTime * seed.speed + seed.phaseOffset) % 1.35f)
                    if (cycle <= 1.15f) {
                        val frac = (cycle / 1.15f).coerceIn(0f, 1f)
                        val py = (seed.startYFrac * h) + frac * (h * (1.08f - seed.startYFrac))
                        val px = (seed.startXFrac * w) +
                            sin(fallTime * seed.swayFreq + seed.phaseOffset * 8f) * seed.swayAmpDp.dp.toPx() +
                            frac * seed.driftX * w
                        val fadeInOut = when {
                            frac < 0.12f -> frac / 0.12f
                            frac > 0.82f -> (1f - frac) / 0.18f
                            else -> 1f
                        } * fallActive
                        val spin = fallTime * seed.spinSpeed + seed.phaseOffset * 180f
                        val sz = seed.sizeDp.dp.toPx()

                        if (seed.isMaple) {
                            drawMapleLeaf(
                                center = Offset(px, py),
                                sizePx = sz,
                                angleDeg = spin,
                                variant = 0,
                                alpha = fadeInOut * 0.92f
                            )
                        } else {
                            drawFallingSakuraPetal(
                                center = Offset(px, py),
                                sizePx = sz,
                                angleDeg = spin,
                                alpha = fadeInOut * 0.92f
                            )
                        }
                    }
                }
            }
        }

        // Center OS Studio Logo + Title Reveal
        val reveal = logoReveal.value
        if (reveal > 0.01f) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .scale(0.84f + 0.16f * reveal)
                    .alpha(reveal)
                    .padding(horizontal = 32.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(94.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF0F172A), Color(0xFF1E1B4B))
                            )
                        )
                        .border(
                            width = 2.dp,
                            brush = Brush.linearGradient(
                                listOf(Color(0xFF22D3EE), Color(0xFFF472B6), Color(0xFFA855F7))
                            ),
                            shape = RoundedCornerShape(24.dp)
                        )
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_os_logo_fg),
                        contentDescription = "OS Studio",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(20.dp))
                    )
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "OS Studio",
                    color = Color(0xFFF8FAFC),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.8.sp
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "MOBILE IDE  •  CLOUD BUILDER",
                    color = Color(0xFFF9A8D4).copy(alpha = 0.88f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp
                )

                Spacer(Modifier.height(18.dp))

                // Sleek glowing progress bar
                Box(
                    modifier = Modifier
                        .width(124.dp)
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF1E293B))
                ) {
                    val barFrac = (elapsedSec / 3.7f).coerceIn(0.08f, 1f)
                    Box(
                        modifier = Modifier
                            .width((124f * barFrac).dp)
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF22D3EE), Color(0xFFF472B6), Color(0xFFA855F7))
                                )
                            )
                    )
                }
            }
        }
    }
}

/**
 * Symmetrical left & right arching cherry blossom & maple branches growing from bottom edges upward.
 */
private fun buildSymmetricalBranches(w: Float, h: Float): List<BranchCurve> = listOf(
    // LEFT main trunk arching from bottom-left up toward top-left & curving inward
    BranchCurve(
        p0 = Offset(-w * 0.04f, h * 1.02f),
        p1 = Offset(w * 0.04f, h * 0.72f),
        p2 = Offset(w * 0.02f, h * 0.34f),
        p3 = Offset(w * 0.28f, h * 0.11f),
        startWidthDp = 15f,
        endWidthDp = 2.6f,
        startDelay = 0.0f,
        duration = 0.78f
    ),
    // LEFT upper-inward graceful bough
    BranchCurve(
        p0 = Offset(w * 0.06f, h * 0.30f),
        p1 = Offset(w * 0.18f, h * 0.26f),
        p2 = Offset(w * 0.30f, h * 0.22f),
        p3 = Offset(w * 0.42f, h * 0.18f),
        startWidthDp = 6.5f,
        endWidthDp = 1.6f,
        startDelay = 0.42f,
        duration = 0.45f
    ),
    // LEFT mid twig reaching gently inward
    BranchCurve(
        p0 = Offset(w * 0.03f, h * 0.56f),
        p1 = Offset(w * 0.13f, h * 0.50f),
        p2 = Offset(w * 0.19f, h * 0.43f),
        p3 = Offset(w * 0.24f, h * 0.36f),
        startWidthDp = 6.0f,
        endWidthDp = 1.5f,
        startDelay = 0.28f,
        duration = 0.44f
    ),
    // LEFT lower twig
    BranchCurve(
        p0 = Offset(w * 0.01f, h * 0.78f),
        p1 = Offset(w * 0.11f, h * 0.74f),
        p2 = Offset(w * 0.17f, h * 0.69f),
        p3 = Offset(w * 0.22f, h * 0.64f),
        startWidthDp = 5.5f,
        endWidthDp = 1.5f,
        startDelay = 0.16f,
        duration = 0.40f
    ),

    // RIGHT main trunk arching from bottom-right up toward top-right & curving inward
    BranchCurve(
        p0 = Offset(w * 1.04f, h * 1.02f),
        p1 = Offset(w * 0.96f, h * 0.72f),
        p2 = Offset(w * 0.98f, h * 0.34f),
        p3 = Offset(w * 0.72f, h * 0.11f),
        startWidthDp = 15f,
        endWidthDp = 2.6f,
        startDelay = 0.0f,
        duration = 0.78f
    ),
    // RIGHT upper-inward graceful bough
    BranchCurve(
        p0 = Offset(w * 0.94f, h * 0.30f),
        p1 = Offset(w * 0.82f, h * 0.26f),
        p2 = Offset(w * 0.70f, h * 0.22f),
        p3 = Offset(w * 0.58f, h * 0.18f),
        startWidthDp = 6.5f,
        endWidthDp = 1.6f,
        startDelay = 0.42f,
        duration = 0.45f
    ),
    // RIGHT mid twig reaching gently inward
    BranchCurve(
        p0 = Offset(w * 0.97f, h * 0.56f),
        p1 = Offset(w * 0.87f, h * 0.50f),
        p2 = Offset(w * 0.81f, h * 0.43f),
        p3 = Offset(w * 0.76f, h * 0.36f),
        startWidthDp = 6.0f,
        endWidthDp = 1.5f,
        startDelay = 0.28f,
        duration = 0.44f
    ),
    // RIGHT lower twig
    BranchCurve(
        p0 = Offset(w * 0.99f, h * 0.78f),
        p1 = Offset(w * 0.89f, h * 0.74f),
        p2 = Offset(w * 0.83f, h * 0.69f),
        p3 = Offset(w * 0.78f, h * 0.64f),
        startWidthDp = 5.5f,
        endWidthDp = 1.5f,
        startDelay = 0.16f,
        duration = 0.40f
    )
)

/**
 * Draws a smooth tapered branch tip-by-tip up to progress [t] in 0..1.
 */
private fun DrawScope.drawGrowingTaperedBranch(br: BranchCurve, t: Float) {
    val steps = 26
    val maxStep = (steps * t).toInt().coerceAtLeast(1)
    var prev = br.p0
    for (i in 1..maxStep) {
        val frac = (i.toFloat() / steps).coerceAtMost(t)
        val cur = sampleCubicBezier(br.p0, br.p1, br.p2, br.p3, frac)
        val widthPx = (br.startWidthDp + (br.endWidthDp - br.startWidthDp) * frac).dp.toPx()
        // Main dark bark
        drawLine(
            color = Color(0xFF4A2E2B),
            start = prev,
            end = cur,
            strokeWidth = widthPx,
            cap = StrokeCap.Round
        )
        // Subtle moonlight highlight rim
        drawLine(
            color = Color(0xFF7C514B).copy(alpha = 0.55f),
            start = Offset(prev.x, prev.y - widthPx * 0.18f),
            end = Offset(cur.x, cur.y - widthPx * 0.18f),
            strokeWidth = (widthPx * 0.32f).coerceAtLeast(1f),
            cap = StrokeCap.Round
        )
        prev = cur
    }
}

private fun sampleCubicBezier(p0: Offset, p1: Offset, p2: Offset, p3: Offset, t: Float): Offset {
    val u = 1f - t
    val tt = t * t
    val uu = u * u
    val uuu = uu * u
    val ttt = tt * t
    return Offset(
        x = uuu * p0.x + 3f * uu * t * p1.x + 3f * u * tt * p2.x + ttt * p3.x,
        y = uuu * p0.y + 3f * uu * t * p1.y + 3f * u * tt * p2.y + ttt * p3.y
    )
}

/**
 * Draws a lush 5-petal Cherry Blossom (Sakura) flower with glowing golden stamen core.
 */
private fun DrawScope.drawCherryBlossomFlower(
    center: Offset,
    radiusPx: Float,
    angleDeg: Float,
    variant: Int
) {
    val tipCol = if (variant % 2 == 0) Color(0xFFFFF1F2) else Color(0xFFFCE7F3)
    val midCol = if (variant % 2 == 0) Color(0xFFF9A8D4) else Color(0xFFF472B6)
    val baseCol = Color(0xFFEC4899)

    // Soft pink blossom glow
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(midCol.copy(alpha = 0.32f), Color.Transparent),
            center = center,
            radius = radiusPx * 1.45f
        ),
        radius = radiusPx * 1.45f,
        center = center
    )

    // 5 heart-curved petals
    for (i in 0 until 5) {
        val deg = angleDeg + i * 72f
        rotate(degrees = deg, pivot = center) {
            val pLen = radiusPx
            val pW = radiusPx * 0.62f
            val path = Path().apply {
                moveTo(center.x, center.y)
                cubicTo(
                    center.x - pW * 0.72f, center.y - pLen * 0.36f,
                    center.x - pW * 0.62f, center.y - pLen * 0.96f,
                    center.x - pW * 0.14f, center.y - pLen
                )
                // Signature cherry blossom petal notch
                lineTo(center.x, center.y - pLen * 0.86f)
                lineTo(center.x + pW * 0.14f, center.y - pLen)
                cubicTo(
                    center.x + pW * 0.62f, center.y - pLen * 0.96f,
                    center.x + pW * 0.72f, center.y - pLen * 0.36f,
                    center.x, center.y
                )
                close()
            }
            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(tipCol, midCol, baseCol),
                    startY = center.y - pLen,
                    endY = center.y
                )
            )
        }
    }

    // Golden-rose stamen core
    drawCircle(Color(0xFFFDE047), radiusPx * 0.22f, center)
    drawCircle(Color(0xFFFFFBEB), radiusPx * 0.11f, center)
}

/**
 * Draws a stylized 5-pointed crimson-coral Autumn Maple Leaf.
 */
private fun DrawScope.drawMapleLeaf(
    center: Offset,
    sizePx: Float,
    angleDeg: Float,
    variant: Int,
    alpha: Float = 1f
) {
    val topCol = if (variant % 2 == 0) Color(0xFFFB923C).copy(alpha = alpha) else Color(0xFFF87171).copy(alpha = alpha)
    val baseCol = if (variant % 2 == 0) Color(0xFFDC2626).copy(alpha = alpha) else Color(0xFFBE123C).copy(alpha = alpha)

    rotate(degrees = angleDeg, pivot = center) {
        val r = sizePx
        val path = Path().apply {
            moveTo(center.x, center.y + r * 0.55f)
            // Left lower lobe
            lineTo(center.x - r * 0.65f, center.y + r * 0.30f)
            lineTo(center.x - r * 0.38f, center.y + r * 0.08f)
            // Left upper lobe
            lineTo(center.x - r * 0.85f, center.y - r * 0.25f)
            lineTo(center.x - r * 0.34f, center.y - r * 0.30f)
            // Center tall pointed lobe
            lineTo(center.x, center.y - r)
            // Right upper lobe
            lineTo(center.x + r * 0.34f, center.y - r * 0.30f)
            lineTo(center.x + r * 0.85f, center.y - r * 0.25f)
            // Right lower lobe
            lineTo(center.x + r * 0.38f, center.y + r * 0.08f)
            lineTo(center.x + r * 0.65f, center.y + r * 0.30f)
            close()
        }
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(topCol, baseCol),
                startY = center.y - r,
                endY = center.y + r * 0.55f
            )
        )
    }
}

/**
 * Draws a single delicate drifting sakura petal.
 */
private fun DrawScope.drawFallingSakuraPetal(
    center: Offset,
    sizePx: Float,
    angleDeg: Float,
    alpha: Float
) {
    rotate(degrees = angleDeg, pivot = center) {
        val path = Path().apply {
            moveTo(center.x, center.y + sizePx * 0.65f)
            cubicTo(
                center.x - sizePx * 0.72f, center.y + sizePx * 0.15f,
                center.x - sizePx * 0.58f, center.y - sizePx * 0.62f,
                center.x, center.y - sizePx * 0.75f
            )
            cubicTo(
                center.x + sizePx * 0.58f, center.y - sizePx * 0.62f,
                center.x + sizePx * 0.72f, center.y + sizePx * 0.15f,
                center.x, center.y + sizePx * 0.65f
            )
            close()
        }
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFFFF1F2).copy(alpha = alpha),
                    Color(0xFFF472B6).copy(alpha = alpha)
                ),
                startY = center.y - sizePx * 0.75f,
                endY = center.y + sizePx * 0.65f
            )
        )
    }
}

private fun buildBlossomNodes(): List<BlossomNode> {
    val leftSide = listOf(
        // Lower-left twig
        BlossomNode(0.11f, 0.73f, 13f, false, 0.05f, 0, -15f),
        BlossomNode(0.19f, 0.67f, 15f, false, 0.10f, 1, 12f),
        BlossomNode(0.23f, 0.63f, 12f, true, 0.14f, 0, -28f),
        BlossomNode(0.07f, 0.65f, 11f, true, 0.12f, 1, 20f),
        // Mid-left twig
        BlossomNode(0.08f, 0.52f, 14f, false, 0.22f, 1, 8f),
        BlossomNode(0.16f, 0.47f, 16f, false, 0.28f, 0, -18f),
        BlossomNode(0.22f, 0.39f, 13f, false, 0.34f, 1, 25f),
        BlossomNode(0.26f, 0.35f, 13f, true, 0.38f, 0, -14f),
        BlossomNode(0.11f, 0.41f, 11f, true, 0.32f, 1, 32f),
        // Upper-left crown & arching bough
        BlossomNode(0.09f, 0.29f, 15f, false, 0.44f, 0, -10f),
        BlossomNode(0.17f, 0.25f, 17f, false, 0.50f, 1, 14f),
        BlossomNode(0.26f, 0.22f, 15f, false, 0.56f, 0, -20f),
        BlossomNode(0.35f, 0.20f, 14f, false, 0.62f, 1, 18f),
        BlossomNode(0.42f, 0.18f, 12f, true, 0.66f, 0, -22f),
        BlossomNode(0.22f, 0.15f, 16f, false, 0.58f, 0, 6f),
        BlossomNode(0.29f, 0.11f, 14f, false, 0.64f, 1, -12f),
        BlossomNode(0.14f, 0.19f, 12f, true, 0.54f, 1, 24f)
    )
    // Mirror symmetrically onto the right side!
    val rightSide = leftSide.mapIndexed { idx, n ->
        n.copy(
            xFrac = 1f - n.xFrac,
            rotDeg = -n.rotDeg,
            tintVariant = (n.tintVariant + 1) % 2,
            delayFrac = (n.delayFrac + 0.03f).coerceAtMost(0.70f)
        )
    }
    return leftSide + rightSide
}

private fun buildFallingPetals(): List<FallingPetalSeed> {
    val list = mutableListOf<FallingPetalSeed>()
    for (i in 0 until 26) {
        val fromLeft = i % 2 == 0
        val baseX = if (fromLeft) 0.08f + ((i * 17) % 36) / 100f else 0.92f - ((i * 19) % 36) / 100f
        val baseY = 0.10f + ((i * 13) % 32) / 100f
        list.add(
            FallingPetalSeed(
                startXFrac = baseX,
                startYFrac = baseY,
                speed = 0.22f + (i % 5) * 0.045f,
                swayAmpDp = 16f + (i % 4) * 7f,
                swayFreq = 1.6f + (i % 3) * 0.55f,
                sizeDp = if (i % 4 == 0) 8.5f else 6.5f + (i % 3) * 1.4f,
                isMaple = (i % 4 == 0),
                phaseOffset = (i * 0.17f) % 1.15f,
                spinSpeed = (if (fromLeft) 1f else -1f) * (42f + (i % 4) * 22f),
                driftX = if (fromLeft) 0.12f else -0.12f
            )
        )
    }
    return list
}

private fun easeOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val x = t.coerceIn(0f, 1f) - 1f
    return (1f + c3 * x * x * x + c1 * x * x).coerceIn(0f, 1.18f)
}
