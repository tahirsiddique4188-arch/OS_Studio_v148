package com.osstudio.tahir.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.osstudio.tahir.ui.theme.LocalOsPalette
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private enum class MechanicState {
    IDLE,
    MOVE_LADDER,
    CLIMB_UP,
    WRENCHING,
    CELEBRATE,
    CLIMB_DOWN
}

private enum class CaretakerState {
    SWEEPING,
    WALK_TO_PLANT,
    WATERING,
    ADMIRE_BLOOM
}

private data class FlowerColorPalette(
    val tip: Color,
    val mid: Color,
    val base: Color,
    val core: Color,
    val coreInner: Color,
    val aura: Color
)

private val FLOWER_PALETTES = listOf(
    // 0: Cyan Neon Lotus
    FlowerColorPalette(Color(0xFFBAE6FD), Color(0xFF38BDF8), Color(0xFF2563EB), Color(0xFFFACC15), Color(0xFFFEF9C3), Color(0xFF38BDF8)),
    // 1: Rose Pink Blossom
    FlowerColorPalette(Color(0xFFFBCFE8), Color(0xFFF472B6), Color(0xFFDB2777), Color(0xFFFDE047), Color(0xFFFEF9C3), Color(0xFFF472B6)),
    // 2: Royal Violet Orchid
    FlowerColorPalette(Color(0xFFE9D5FF), Color(0xFFC084FC), Color(0xFF7E22CE), Color(0xFFFEF08A), Color(0xFFFFFFFF), Color(0xFFC084FC)),
    // 3: Golden Sunburst
    FlowerColorPalette(Color(0xFFFEF08A), Color(0xFFFACC15), Color(0xFFEA580C), Color(0xFFFFFBEB), Color(0xFFFFFFFF), Color(0xFFFACC15)),
    // 4: Emerald Mint Glow
    FlowerColorPalette(Color(0xFFA7F3D0), Color(0xFF34D399), Color(0xFF059669), Color(0xFFFDE047), Color(0xFFFEF9C3), Color(0xFF34D399)),
    // 5: Coral Sunset
    FlowerColorPalette(Color(0xFFFED7AA), Color(0xFFFB7185), Color(0xFFE11D48), Color(0xFFFEF9C3), Color(0xFFFFFFFF), Color(0xFFFB7185)),
    // 6: Electric Indigo
    FlowerColorPalette(Color(0xFFC7D2FE), Color(0xFF818CF8), Color(0xFF4338CA), Color(0xFF67E8F9), Color(0xFFE0F2FE), Color(0xFF818CF8))
)

private data class WorkshopTimeline(
    val mechanicState: MechanicState,
    val mechanicPhase: Float,     // 0..1 within current state
    val targetTile: Int,          // 0=H1, 1=H2, 2=M1, 3=M2
    val caretakerState: CaretakerState,
    val caretakerPhase: Float,    // 0..1 within current state
    val plantGrowth: Float,       // 0.35..1.0 stem & leaf lushness
    val flowerBloom: Float,       // 0..1 glowing flower bloom
    val flowerColorIndex: Int = 0 // cycles through FLOWER_PALETTES every bloom
)

/**
 * Illustrated 2-Worker Smart Flip-Clock Workshop Card (Dashboard Hero Header):
 * - Strictly synchronized to real clock time: the yellow-helmet chibi mechanic climbs his
 *   silver A-frame step-ladder right before each minute rollover, fixes the exact digit(s)
 *   about to change with his wrench & sparks, flips the digit on :00, and celebrates!
 * - Cyan-helmet chibi caretaker sweeps glowing dust beside the red toolbox and waters the
 *   terracotta potted plant until a glowing cyan lotus flower blooms.
 */
@Composable
fun OsWorkerClockBanner(modifier: Modifier = Modifier) {
    val p = LocalOsPalette.current
    var expanded by remember { mutableStateOf(true) }
    var hh by remember { mutableStateOf("12") }
    var mm by remember { mutableStateOf("00") }
    var ss by remember { mutableStateOf("00") }
    var amPm by remember { mutableStateOf("AM") }
    var dateText by remember { mutableStateOf("") }
    var secFloat by remember { mutableFloatStateOf(0f) }
    var targetDigitIndex by remember { mutableIntStateOf(3) }
    var lastChangedDigitIndex by remember { mutableIntStateOf(3) }
    var demoStartMs by remember { mutableLongStateOf(0L) }
    var demoElapsedSec by remember { mutableFloatStateOf(-1f) }
    var demoRunCount by remember { mutableIntStateOf(0) }
    var minuteSerial by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        val fH = SimpleDateFormat("hh", Locale.getDefault())
        val fM = SimpleDateFormat("mm", Locale.getDefault())
        val fS = SimpleDateFormat("ss", Locale.getDefault())
        val fA = SimpleDateFormat("a", Locale.getDefault())
        val fD = SimpleDateFormat("EEE, dd MMM", Locale.getDefault())
        var prevMinute = -1
        while (true) {
            val nowMs = System.currentTimeMillis()
            val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
            val nowDate = cal.time
            val curH = fH.format(nowDate)
            val curM = fM.format(nowDate)
            val curS = fS.format(nowDate)
            val curSec = cal.get(Calendar.SECOND)
            val curMs = cal.get(Calendar.MILLISECOND)
            val curMin = cal.get(Calendar.MINUTE)

            hh = curH
            mm = curM
            ss = curS
            amPm = fA.format(nowDate).uppercase(Locale.getDefault())
            dateText = fD.format(nowDate)
            secFloat = curSec + (curMs / 1000f)
            minuteSerial = cal.get(Calendar.HOUR_OF_DAY) * 60 + curMin

            // Determine exact digit(s) that will flip on the next minute rollover
            val nextCal = (cal.clone() as Calendar).apply { add(Calendar.MINUTE, 1) }
            val nextH = fH.format(nextCal.time)
            val nextM = fM.format(nextCal.time)
            val nextTarget = when {
                nextH[0] != curH[0] -> 0
                nextH[1] != curH[1] -> 1
                nextM[0] != curM[0] -> 2
                else -> 3
            }

            if (prevMinute != -1 && prevMinute != curMin) {
                lastChangedDigitIndex = targetDigitIndex
            }
            prevMinute = curMin
            targetDigitIndex = nextTarget

            // Optional 10-second live demo preview when user taps Play
            if (demoStartMs > 0L) {
                val elapsed = (nowMs - demoStartMs) / 1000f
                if (elapsed >= 10.5f) {
                    demoStartMs = 0L
                    demoElapsedSec = -1f
                } else {
                    demoElapsedSec = elapsed
                }
            }
            delay(33L)
        }
    }

    if (!expanded) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(14.dp))
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Schedule, null, tint = p.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = "$hh:$mm:$ss $amPm",
                color = p.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.width(8.dp))
            Text(dateText, color = p.textMuted, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text("OS Workshop", color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(3.dp))
            Icon(Icons.Rounded.ExpandMore, "Expand", tint = p.textMuted, modifier = Modifier.size(18.dp))
        }
        return
    }

    // Cycle to a brand-new flower color every minute rollover AND every Demo tap
    val flowerIdx = (minuteSerial + demoRunCount + if (secFloat >= 6.5f) 1 else 0)
    val timeline = remember(secFloat, targetDigitIndex, lastChangedDigitIndex, demoElapsedSec, flowerIdx) {
        val base = if (demoElapsedSec >= 0f) {
            computeDemoTimeline(demoElapsedSec, targetDigitIndex)
        } else {
            computeRealTimeTimeline(secFloat, targetDigitIndex, lastChangedDigitIndex)
        }
        base.copy(flowerColorIndex = flowerIdx)
    }

    OsIllustratedWorkshopCard(
        leftDigits = hh,
        rightDigits = mm,
        subBadge = "$dateText  •  $hh:$mm $amPm",
        timeline = timeline,
        onPlayDemo = {
            if (demoStartMs == 0L) {
                demoRunCount += 1
                demoStartMs = System.currentTimeMillis()
            }
        },
        onToggleCollapse = { expanded = false },
        modifier = modifier
            .fillMaxWidth()
            .height(216.dp)
    )
}

/**
 * Full-stage Live Build Worker Clock for LiveBuildAnimationOverlay:
 * Displays live build timer while the chibi mechanic actively builds with wrench & sparks
 * and the glowing cyan lotus blooms across build stages 1..4.
 */
@Composable
fun OsWorkerBuildStageCanvas(
    timerText: String,
    activeStage: Int,
    modifier: Modifier = Modifier
) {
    val parts = timerText.replace(" ", "").split(":")
    val left = parts.getOrNull(0)?.padStart(2, '0') ?: "00"
    val right = parts.getOrNull(1)?.padStart(2, '0') ?: "00"

    val infinite = rememberInfiniteTransition(label = "build_stage_loop")
    val buildLoop by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "build_loop"
    )

    val stageFrac = ((activeStage + 1) / 4f).coerceIn(0.35f, 1.0f)
    val timeline = WorkshopTimeline(
        mechanicState = if (activeStage >= 3) MechanicState.CELEBRATE else MechanicState.WRENCHING,
        mechanicPhase = buildLoop,
        targetTile = activeStage.coerceIn(0, 3),
        caretakerState = if (activeStage >= 2) CaretakerState.WATERING else CaretakerState.SWEEPING,
        caretakerPhase = buildLoop,
        plantGrowth = stageFrac,
        flowerBloom = ((activeStage - 1) / 2f).coerceIn(0f, 1f),
        flowerColorIndex = activeStage
    )

    OsIllustratedWorkshopCard(
        leftDigits = left,
        rightDigits = right,
        subBadge = "OS CLOUD BUILD  •  STAGE ${activeStage + 1}/4",
        timeline = timeline,
        onPlayDemo = null,
        onToggleCollapse = null,
        modifier = modifier
            .fillMaxWidth()
            .height(212.dp)
    )
}

/**
 * Maps real wall-clock seconds (0.0 .. 59.99) to exact synchronized worker choreography:
 * - 00.0 .. 03.8s : Mechanic celebrates the just-flipped minute with both wrenches raised!
 * - 03.8 .. 07.0s : Mechanic climbs down the A-frame ladder & returns to rest beside it.
 * - 07.0 .. 50.0s : Calm workshop idle (Mechanic rests on floor; Caretaker sweeps & waters).
 * - 50.0 .. 53.0s : Mechanic moves the silver A-frame ladder to the EXACT upcoming digit!
 * - 53.0 .. 56.5s : Mechanic climbs rung-by-rung up the ladder, headlamp shining on the digit.
 * - 56.5 .. 60.0s : Mechanic tightens the target digit with silver wrench + golden/cyan sparks
 *                   until the digit flips right on :00!
 */
private fun computeRealTimeTimeline(
    sec: Float,
    upcomingTile: Int,
    justChangedTile: Int
): WorkshopTimeline {
    val mechState: MechanicState
    val mechPhase: Float
    val activeTile: Int

    when {
        sec < 3.8f -> {
            mechState = MechanicState.CELEBRATE
            mechPhase = (sec / 3.8f).coerceIn(0f, 1f)
            activeTile = justChangedTile
        }
        sec < 7.0f -> {
            mechState = MechanicState.CLIMB_DOWN
            mechPhase = ((sec - 3.8f) / 3.2f).coerceIn(0f, 1f)
            activeTile = justChangedTile
        }
        sec < 50.0f -> {
            mechState = MechanicState.IDLE
            mechPhase = ((sec - 7.0f) / 43.0f).coerceIn(0f, 1f)
            activeTile = upcomingTile
        }
        sec < 53.0f -> {
            mechState = MechanicState.MOVE_LADDER
            mechPhase = ((sec - 50.0f) / 3.0f).coerceIn(0f, 1f)
            activeTile = upcomingTile
        }
        sec < 56.5f -> {
            mechState = MechanicState.CLIMB_UP
            mechPhase = ((sec - 53.0f) / 3.5f).coerceIn(0f, 1f)
            activeTile = upcomingTile
        }
        else -> {
            mechState = MechanicState.WRENCHING
            mechPhase = ((sec - 56.5f) / 3.5f).coerceIn(0f, 1f)
            activeTile = upcomingTile
        }
    }

    // Caretaker routine synchronized gently across the minute
    val careState: CaretakerState
    val carePhase: Float
    val growth: Float
    val bloom: Float

    when {
        sec < 6.5f -> {
            careState = CaretakerState.ADMIRE_BLOOM
            carePhase = (sec / 6.5f).coerceIn(0f, 1f)
            growth = 1.0f
            bloom = 1.0f - (sec / 16f).coerceIn(0f, 0.25f)
        }
        sec < 34.0f -> {
            careState = CaretakerState.SWEEPING
            carePhase = ((sec - 6.5f) / 27.5f).coerceIn(0f, 1f)
            growth = 0.52f
            bloom = 0.0f
        }
        sec < 38.0f -> {
            careState = CaretakerState.WALK_TO_PLANT
            carePhase = ((sec - 34.0f) / 4.0f).coerceIn(0f, 1f)
            growth = 0.56f
            bloom = 0.0f
        }
        sec < 54.0f -> {
            careState = CaretakerState.WATERING
            carePhase = ((sec - 38.0f) / 16.0f).coerceIn(0f, 1f)
            growth = 0.56f + 0.44f * carePhase
            bloom = ((carePhase - 0.55f) / 0.45f).coerceIn(0f, 0.72f)
        }
        else -> {
            careState = CaretakerState.ADMIRE_BLOOM
            carePhase = ((sec - 54.0f) / 6.0f).coerceIn(0f, 1f)
            growth = 1.0f
            bloom = (0.72f + 0.28f * carePhase).coerceIn(0f, 1f)
        }
    }

    return WorkshopTimeline(
        mechanicState = mechState,
        mechanicPhase = mechPhase,
        targetTile = activeTile,
        caretakerState = careState,
        caretakerPhase = carePhase,
        plantGrowth = growth,
        flowerBloom = bloom
    )
}

/**
 * 10.5-second preview choreography matching the reference video (sweep -> climb -> wrench + sparks -> water + bloom -> celebrate).
 */
private fun computeDemoTimeline(t: Float, targetTile: Int): WorkshopTimeline {
    val mechState: MechanicState
    val mechPhase: Float
    when {
        t < 1.2f -> {
            mechState = MechanicState.MOVE_LADDER
            mechPhase = (t / 1.2f).coerceIn(0f, 1f)
        }
        t < 3.0f -> {
            mechState = MechanicState.CLIMB_UP
            mechPhase = ((t - 1.2f) / 1.8f).coerceIn(0f, 1f)
        }
        t < 6.0f -> {
            mechState = MechanicState.WRENCHING
            mechPhase = ((t - 3.0f) / 3.0f).coerceIn(0f, 1f)
        }
        t < 8.8f -> {
            mechState = MechanicState.CELEBRATE
            mechPhase = ((t - 6.0f) / 2.8f).coerceIn(0f, 1f)
        }
        else -> {
            mechState = MechanicState.CLIMB_DOWN
            mechPhase = ((t - 8.8f) / 1.7f).coerceIn(0f, 1f)
        }
    }

    val careState: CaretakerState
    val carePhase: Float
    val growth: Float
    val bloom: Float
    when {
        t < 2.8f -> {
            careState = CaretakerState.SWEEPING
            carePhase = (t / 2.8f).coerceIn(0f, 1f)
            growth = 0.50f
            bloom = 0f
        }
        t < 4.0f -> {
            careState = CaretakerState.WALK_TO_PLANT
            carePhase = ((t - 2.8f) / 1.2f).coerceIn(0f, 1f)
            growth = 0.55f
            bloom = 0f
        }
        t < 7.5f -> {
            careState = CaretakerState.WATERING
            carePhase = ((t - 4.0f) / 3.5f).coerceIn(0f, 1f)
            growth = 0.55f + 0.45f * carePhase
            bloom = ((carePhase - 0.35f) / 0.65f).coerceIn(0f, 1f)
        }
        else -> {
            careState = CaretakerState.ADMIRE_BLOOM
            carePhase = ((t - 7.5f) / 3.0f).coerceIn(0f, 1f)
            growth = 1.0f
            bloom = 1.0f
        }
    }

    return WorkshopTimeline(
        mechanicState = mechState,
        mechanicPhase = mechPhase,
        targetTile = targetTile,
        caretakerState = careState,
        caretakerPhase = carePhase,
        plantGrowth = growth,
        flowerBloom = bloom
    )
}

@Composable
private fun OsIllustratedWorkshopCard(
    leftDigits: String,
    rightDigits: String,
    subBadge: String,
    timeline: WorkshopTimeline,
    onPlayDemo: (() -> Unit)?,
    onToggleCollapse: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "workshop_fx")
    val animClock by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "osc"
    )
    val fastOsc by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Restart),
        label = "fast_osc"
    )
    val sparkCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Restart),
        label = "spark"
    )
    val dropCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(640, easing = LinearEasing), RepeatMode.Restart),
        label = "drops"
    )
    val colonAlpha by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "colon"
    )

    val h1 = leftDigits.getOrNull(0)?.toString() ?: "0"
    val h2 = leftDigits.getOrNull(1)?.toString() ?: "0"
    val m1 = rightDigits.getOrNull(0)?.toString() ?: "0"
    val m2 = rightDigits.getOrNull(1)?.toString() ?: "0"

    val isWrenching = timeline.mechanicState == MechanicState.WRENCHING

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF0A1020))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(Color(0xFF22D3EE).copy(alpha = 0.45f), Color(0xFFD946EF).copy(alpha = 0.40f))
                ),
                shape = RoundedCornerShape(18.dp)
            )
    ) {
        // LAYER 1: Workshop Blueprint Background, Hanging Cyan Dome Lamp, macOS Neon Console & Floor
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawWorkshopBackdrop(
                w = size.width,
                h = size.height,
                lampGlowPulse = 0.90f + 0.10f * sin(animClock)
            )
        }

        // LAYER 2: Real Flip-Clock Digits centered inside the macOS Neon Console
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 48.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                WorkshopFlipDigitTile(
                    digit = h1,
                    isActive = isWrenching && timeline.targetTile == 0,
                    isLeftPair = true
                )
                WorkshopFlipDigitTile(
                    digit = h2,
                    isActive = isWrenching && timeline.targetTile == 1,
                    isLeftPair = true
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 3.dp)
                ) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFFE0F2FE).copy(alpha = colonAlpha))
                    )
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF38BDF8).copy(alpha = colonAlpha))
                    )
                }
                WorkshopFlipDigitTile(
                    digit = m1,
                    isActive = isWrenching && timeline.targetTile == 2,
                    isLeftPair = false
                )
                WorkshopFlipDigitTile(
                    digit = m2,
                    isActive = isWrenching && timeline.targetTile == 3,
                    isLeftPair = false
                )
            }
        }

        // LAYER 3: Foreground Illustrated Chibi Characters, Red Toolbox, Broom, Potted Blooming Flower, A-Frame Ladder & Sparks
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawWorkshopForeground(
                w = size.width,
                h = size.height,
                timeline = timeline,
                animClock = animClock,
                fastOsc = fastOsc,
                sparkCycle = sparkCycle,
                dropCycle = dropCycle
            )
        }

        // LAYER 4: Subtle Top-Left Date/Status Pill & Top-Right Demo / Collapse Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = subBadge,
                color = Color(0xFF94A3B8),
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onPlayDemo != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1E293B).copy(alpha = 0.78f))
                            .border(0.8.dp, Color(0xFF22D3EE).copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .clickable(onClick = onPlayDemo)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = "Preview",
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                "Demo",
                                color = Color(0xFFE0F2FE),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                if (onToggleCollapse != null) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1E293B).copy(alpha = 0.75f))
                            .clickable(onClick = onToggleCollapse),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.ExpandLess,
                            contentDescription = "Collapse",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkshopFlipDigitTile(
    digit: String,
    isActive: Boolean,
    isLeftPair: Boolean
) {
    val borderBrush = when {
        isActive -> Brush.linearGradient(listOf(Color(0xFFFACC15), Color(0xFF38BDF8)))
        isLeftPair -> Brush.linearGradient(listOf(Color(0xFF38BDF8).copy(alpha = 0.45f), Color(0xFF1E3A5F)))
        else -> Brush.linearGradient(listOf(Color(0xFF818CF8).copy(alpha = 0.45f), Color(0xFFD946EF).copy(alpha = 0.45f)))
    }

    Box(
        modifier = Modifier
            .width(38.dp)
            .height(54.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1B2740), Color(0xFF111A2E), Color(0xFF0D1426))
                )
            )
            .border(if (isActive) 1.6.dp else 1.dp, borderBrush, RoundedCornerShape(9.dp)),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = digit,
            transitionSpec = {
                (slideInVertically(tween(340, easing = FastOutSlowInEasing)) { -it } + fadeIn(tween(220)))
                    .togetherWith(
                        slideOutVertically(tween(340, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(200))
                    )
            },
            label = "flip_digit"
        ) { target ->
            Text(
                text = target,
                color = if (isActive) Color(0xFFFEF08A) else Color(0xFFF8FAFC),
                fontSize = 31.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.SansSerif
            )
        }
        // Mechanical center flip-hinge split line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.3.dp)
                .background(Color(0xFF070B16).copy(alpha = 0.85f))
                .align(Alignment.Center)
        )
    }
}

private fun DrawScope.drawWorkshopBackdrop(
    w: Float,
    h: Float,
    lampGlowPulse: Float
) {
    val floorY = h * 0.85f

    // 1. Deep navy studio wall gradient
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF13223C), Color(0xFF0B1325), Color(0xFF070C18)),
            center = Offset(w * 0.50f, h * 0.30f),
            radius = w * 0.72f
        )
    )

    // 2. Subtle architectural blueprint grid
    val gridStep = 18.dp.toPx()
    val gridColor = Color(0xFF22D3EE).copy(alpha = 0.06f)
    var gx = gridStep
    while (gx < w) {
        drawLine(gridColor, Offset(gx, 0f), Offset(gx, floorY), strokeWidth = 1f)
        gx += gridStep
    }
    var gy = gridStep
    while (gy < floorY) {
        drawLine(gridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
        gy += gridStep
    }

    // 3. Soft cyan ambient flare on left wall (like video)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x2822D3EE), Color.Transparent),
            center = Offset(w * 0.14f, h * 0.56f),
            radius = w * 0.22f
        ),
        radius = w * 0.22f,
        center = Offset(w * 0.14f, h * 0.56f)
    )

    // 4. Studio floor with subtle cyan reflection
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF14213A), Color(0xFF0B1222), Color(0xFF070B16)),
            startY = floorY,
            endY = h
        ),
        topLeft = Offset(0f, floorY),
        size = Size(w, h - floorY)
    )
    drawLine(
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, Color(0x5522D3EE), Color(0x44818CF8), Color.Transparent)
        ),
        start = Offset(w * 0.04f, floorY),
        end = Offset(w * 0.96f, floorY),
        strokeWidth = 1.5.dp.toPx()
    )
    // Soft floor light reflection under pendant lamp
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x2E22D3EE), Color.Transparent),
            center = Offset(w * 0.50f, floorY + h * 0.06f),
            radius = w * 0.34f
        ),
        topLeft = Offset(w * 0.16f, floorY + 2f),
        size = Size(w * 0.68f, h * 0.12f)
    )

    // 5. macOS-style Dark Neon Clock Console (behind the flip tiles)
    val consoleW = (w * 0.64f).coerceAtLeast(218.dp.toPx()).coerceAtMost(w * 0.84f)
    val consoleH = 104.dp.toPx()
    val consoleLeft = (w - consoleW) / 2f
    val consoleTop = 24.dp.toPx()

    // Outer console shadow
    drawRoundRect(
        color = Color(0xFF030712).copy(alpha = 0.65f),
        topLeft = Offset(consoleLeft + 2.dp.toPx(), consoleTop + 5.dp.toPx()),
        size = Size(consoleW, consoleH),
        cornerRadius = CornerRadius(14.dp.toPx())
    )
    // Outer console body
    drawRoundRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF1C2740), Color(0xFF121B2E)),
            startY = consoleTop,
            endY = consoleTop + consoleH
        ),
        topLeft = Offset(consoleLeft, consoleTop),
        size = Size(consoleW, consoleH),
        cornerRadius = CornerRadius(13.dp.toPx())
    )
    drawRoundRect(
        color = Color(0xFF334155).copy(alpha = 0.65f),
        topLeft = Offset(consoleLeft, consoleTop),
        size = Size(consoleW, consoleH),
        cornerRadius = CornerRadius(13.dp.toPx()),
        style = Stroke(width = 1.2.dp.toPx())
    )

    // 3 macOS window dots at top-left of console
    val dotY = consoleTop + 9.dp.toPx()
    val dotR = 2.6.dp.toPx()
    drawCircle(Color(0xFFFF5F56), dotR, Offset(consoleLeft + 11.dp.toPx(), dotY))
    drawCircle(Color(0xFFFFBD2E), dotR, Offset(consoleLeft + 19.dp.toPx(), dotY))
    drawCircle(Color(0xFF27C93F), dotR, Offset(consoleLeft + 27.dp.toPx(), dotY))

    // Inner glowing cyan -> purple neon frame around the clock display
    val innerPadX = 9.dp.toPx()
    val innerTop = consoleTop + 17.dp.toPx()
    val innerW = consoleW - innerPadX * 2f
    val innerH = consoleH - 25.dp.toPx()
    val neonBrush = Brush.horizontalGradient(
        colors = listOf(Color(0xFF22D3EE), Color(0xFF3B82F6), Color(0xFFA855F7), Color(0xFFD946EF)),
        startX = consoleLeft + innerPadX,
        endX = consoleLeft + innerPadX + innerW
    )
    // Neon outer soft glow
    drawRoundRect(
        brush = neonBrush,
        topLeft = Offset(consoleLeft + innerPadX, innerTop),
        size = Size(innerW, innerH),
        cornerRadius = CornerRadius(10.dp.toPx()),
        alpha = 0.24f,
        style = Stroke(width = 6.dp.toPx())
    )
    // Inner dark cavity
    drawRoundRect(
        color = Color(0xFF0A1020),
        topLeft = Offset(consoleLeft + innerPadX, innerTop),
        size = Size(innerW, innerH),
        cornerRadius = CornerRadius(10.dp.toPx())
    )
    // Crisp neon stroke
    drawRoundRect(
        brush = neonBrush,
        topLeft = Offset(consoleLeft + innerPadX, innerTop),
        size = Size(innerW, innerH),
        cornerRadius = CornerRadius(10.dp.toPx()),
        style = Stroke(width = 1.8.dp.toPx())
    )

    // 6. Hanging Cyan Dome Pendant Lamp + Volumetric Light Cone (top center)
    val lampX = w * 0.50f
    val lampTopY = 0f
    val domeY = 17.dp.toPx()
    val domeW = 34.dp.toPx()
    val domeH = 14.dp.toPx()

    // Volumetric light cone pouring down
    val conePath = Path().apply {
        moveTo(lampX - domeW * 0.42f, domeY + domeH * 0.4f)
        lineTo(lampX + domeW * 0.42f, domeY + domeH * 0.4f)
        lineTo(lampX + w * 0.24f, floorY)
        lineTo(lampX - w * 0.24f, floorY)
        close()
    }
    drawPath(
        path = conePath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF22D3EE).copy(alpha = 0.24f * lampGlowPulse),
                Color(0xFF22D3EE).copy(alpha = 0.07f * lampGlowPulse),
                Color.Transparent
            ),
            startY = domeY,
            endY = floorY
        )
    )

    // Cord
    drawLine(Color(0xFF334155), Offset(lampX, lampTopY), Offset(lampX, domeY - 4.dp.toPx()), 2.dp.toPx())
    // Glowing bulb core
    drawOval(
        color = Color(0xFFE0F2FE),
        topLeft = Offset(lampX - 6.dp.toPx(), domeY + 4.dp.toPx()),
        size = Size(12.dp.toPx(), 6.dp.toPx())
    )
    // Cyan dome shade
    val domePath = Path().apply {
        moveTo(lampX - domeW / 2f, domeY + domeH * 0.45f)
        cubicTo(
            lampX - domeW * 0.42f, domeY - domeH * 0.65f,
            lampX + domeW * 0.42f, domeY - domeH * 0.65f,
            lampX + domeW / 2f, domeY + domeH * 0.45f
        )
        close()
    }
    drawPath(
        path = domePath,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF0891B2), Color(0xFF22D3EE), Color(0xFF67E8F9)),
            startY = domeY - domeH * 0.5f,
            endY = domeY + domeH * 0.5f
        )
    )
    drawOval(
        color = Color(0xFFA5F3FC).copy(alpha = 0.85f),
        topLeft = Offset(lampX - domeW * 0.46f, domeY + domeH * 0.30f),
        size = Size(domeW * 0.92f, 3.5.dp.toPx())
    )
}

private fun DrawScope.drawWorkshopForeground(
    w: Float,
    h: Float,
    timeline: WorkshopTimeline,
    animClock: Float,
    fastOsc: Float,
    sparkCycle: Float,
    dropCycle: Float
) {
    val floorY = h * 0.85f
    val u = (h / 216.dp.toPx()).coerceIn(0.85f, 1.25f) // responsive scale unit

    // 1. Red Metal Toolbox (far left on floor)
    val toolboxX = w * 0.11f
    drawRedToolbox(cx = toolboxX, floorY = floorY, u = u)

    // 2. Terracotta Potted Plant with Lush Leaves & Blooming Glowing Cyan Flower (center-right floor)
    val potX = w * 0.56f
    drawPottedGlowingPlant(
        cx = potX,
        floorY = floorY,
        u = u,
        growth = timeline.plantGrowth,
        bloom = timeline.flowerBloom,
        colorIndex = timeline.flowerColorIndex,
        sway = sin(animClock) * 2.2f * u,
        sparkPhase = sparkCycle
    )

    // 3. Worker #2 (Cyan-Helmet Chibi Caretaker) + Broom + Watering Can
    val sweepX = w * 0.25f
    val waterX = potX - 44.dp.toPx() * u

    when (timeline.caretakerState) {
        CaretakerState.SWEEPING -> {
            val sweepOsc = sin(animClock * 1.4f)
            val cx = sweepX + sweepOsc * 7.dp.toPx() * u
            drawGlowingDustParticles(
                cx = cx + 22.dp.toPx() * u,
                floorY = floorY,
                u = u,
                phase = animClock
            )
            drawChibiCaretaker(
                cx = cx,
                floorY = floorY,
                u = u,
                facingRight = true,
                holdingBroom = true,
                holdingWaterCan = false,
                actionOsc = sweepOsc,
                happy = false,
                dropCycle = dropCycle
            )
        }
        CaretakerState.WALK_TO_PLANT -> {
            // Broom parked neatly next to red toolbox
            drawParkedBroom(bx = toolboxX + 20.dp.toPx() * u, floorY = floorY, u = u)
            val walkT = smoothStep(timeline.caretakerPhase)
            val cx = lerp(sweepX, waterX, walkT)
            drawChibiCaretaker(
                cx = cx,
                floorY = floorY,
                u = u,
                facingRight = true,
                holdingBroom = false,
                holdingWaterCan = true,
                actionOsc = sin(fastOsc) * 0.5f,
                happy = false,
                dropCycle = 0f
            )
        }
        CaretakerState.WATERING -> {
            drawParkedBroom(bx = toolboxX + 20.dp.toPx() * u, floorY = floorY, u = u)
            drawChibiCaretaker(
                cx = waterX,
                floorY = floorY,
                u = u,
                facingRight = true,
                holdingBroom = false,
                holdingWaterCan = true,
                actionOsc = 1f, // tilted pouring
                happy = true,
                dropCycle = dropCycle
            )
        }
        CaretakerState.ADMIRE_BLOOM -> {
            drawParkedBroom(bx = toolboxX + 20.dp.toPx() * u, floorY = floorY, u = u)
            drawChibiCaretaker(
                cx = waterX - 4.dp.toPx() * u,
                floorY = floorY,
                u = u,
                facingRight = true,
                holdingBroom = false,
                holdingWaterCan = true,
                actionOsc = 0.25f + 0.15f * sin(animClock),
                happy = true,
                dropCycle = 0f
            )
        }
    }

    // 4. Silver A-Frame Step-Ladder + Worker #1 (Yellow-Helmet Chibi Mechanic)
    // Target X positions aligned to the 4 flip-clock tiles
    val tileXs = floatArrayOf(
        w * 0.34f, // H1
        w * 0.44f, // H2
        w * 0.58f, // M1
        w * 0.69f  // M2
    )
    val restLadderX = w * 0.82f
    val targetTileX = tileXs[timeline.targetTile.coerceIn(0, 3)]
    // Ladder sits cleanly just to the right of the target digit so the mechanic faces the digit
    val activeLadderX = (targetTileX + 34.dp.toPx() * u).coerceIn(w * 0.38f, w * 0.84f)
    val ladderTopY = h * 0.37f

    val ladderX: Float
    val climbFrac: Float
    when (timeline.mechanicState) {
        MechanicState.IDLE -> {
            ladderX = restLadderX
            climbFrac = 0f
        }
        MechanicState.MOVE_LADDER -> {
            ladderX = lerp(restLadderX, activeLadderX, smoothStep(timeline.mechanicPhase))
            climbFrac = 0f
        }
        MechanicState.CLIMB_UP -> {
            ladderX = activeLadderX
            climbFrac = smoothStep(timeline.mechanicPhase)
        }
        MechanicState.WRENCHING, MechanicState.CELEBRATE -> {
            ladderX = activeLadderX
            climbFrac = 1f
        }
        MechanicState.CLIMB_DOWN -> {
            if (timeline.mechanicPhase < 0.72f) {
                ladderX = activeLadderX
                climbFrac = 1f - smoothStep(timeline.mechanicPhase / 0.72f)
            } else {
                ladderX = lerp(activeLadderX, restLadderX, smoothStep((timeline.mechanicPhase - 0.72f) / 0.28f))
                climbFrac = 0f
            }
        }
    }

    // Draw realistic silver A-frame step-ladder
    drawSilverAFrameLadder(
        cx = ladderX,
        topY = ladderTopY,
        floorY = floorY,
        u = u
    )

    // Compute Mechanic position
    val mechFootY = lerp(floorY, ladderTopY + 34.dp.toPx() * u, climbFrac)
    val mechX = if (climbFrac > 0.02f) {
        ladderX - 4.dp.toPx() * u
    } else {
        (ladderX - 24.dp.toPx() * u).coerceAtLeast(w * 0.20f)
    }

    // Draw Mechanic's headlamp light beam when climbing or wrenching
    if (timeline.mechanicState == MechanicState.CLIMB_UP ||
        timeline.mechanicState == MechanicState.WRENCHING ||
        timeline.mechanicState == MechanicState.CELEBRATE
    ) {
        val headY = mechFootY - 48.dp.toPx() * u
        val beamPath = Path().apply {
            moveTo(mechX - 10.dp.toPx() * u, headY - 8.dp.toPx() * u)
            lineTo(targetTileX - 16.dp.toPx() * u, headY - 26.dp.toPx() * u)
            lineTo(targetTileX - 16.dp.toPx() * u, headY + 22.dp.toPx() * u)
            close()
        }
        drawPath(
            path = beamPath,
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0x55FEF08A), Color(0x18FACC15), Color.Transparent),
                startX = mechX - 10.dp.toPx() * u,
                endX = targetTileX - 16.dp.toPx() * u
            )
        )
    }

    // Draw Yellow-Helmet Chibi Mechanic
    drawChibiMechanic(
        cx = mechX,
        footY = mechFootY,
        u = u,
        state = timeline.mechanicState,
        animOsc = animClock,
        fastOsc = fastOsc
    )

    // Draw Energetic Golden & Cyan Sparks when wrenching!
    if (timeline.mechanicState == MechanicState.WRENCHING) {
        val sparkOrigin = Offset(
            x = mechX - 22.dp.toPx() * u,
            y = mechFootY - 36.dp.toPx() * u
        )
        drawWrenchSparks(
            origin = sparkOrigin,
            u = u,
            sparkCycle = sparkCycle
        )
    }
}

/**
 * Draws the cute illustrated Yellow-Helmet Chibi Mechanic (matching video Worker #1).
 */
private fun DrawScope.drawChibiMechanic(
    cx: Float,
    footY: Float,
    u: Float,
    state: MechanicState,
    animOsc: Float,
    fastOsc: Float
) {
    val breathe = if (state == MechanicState.IDLE) sin(animOsc) * 1.4.dp.toPx() * u else 0f
    val bounce = if (state == MechanicState.CELEBRATE) abs(sin(fastOsc)) * 4.dp.toPx() * u else 0f
    val baseY = footY - bounce

    // Soft floor shadow when on ground
    if (state == MechanicState.IDLE || state == MechanicState.MOVE_LADDER) {
        drawOval(
            color = Color(0x66020617),
            topLeft = Offset(cx - 15.dp.toPx() * u, footY - 3.dp.toPx() * u),
            size = Size(30.dp.toPx() * u, 6.dp.toPx() * u)
        )
    }

    val legStep = when (state) {
        MechanicState.CLIMB_UP, MechanicState.CLIMB_DOWN, MechanicState.MOVE_LADDER -> sin(fastOsc) * 4.dp.toPx() * u
        else -> 0f
    }

    // Chunky work boots
    drawRoundRect(
        color = Color(0xFF1E293B),
        topLeft = Offset(cx - 11.dp.toPx() * u, baseY - 8.dp.toPx() * u + legStep * 0.4f),
        size = Size(9.5.dp.toPx() * u, 8.dp.toPx() * u),
        cornerRadius = CornerRadius(4.dp.toPx() * u)
    )
    drawRoundRect(
        color = Color(0xFF1E293B),
        topLeft = Offset(cx + 1.5.dp.toPx() * u, baseY - 8.dp.toPx() * u - legStep * 0.4f),
        size = Size(9.5.dp.toPx() * u, 8.dp.toPx() * u),
        cornerRadius = CornerRadius(4.dp.toPx() * u)
    )
    // Boot soles
    drawLine(Color(0xFF64748B), Offset(cx - 10.dp.toPx() * u, baseY - 1.dp.toPx() * u), Offset(cx - 2.dp.toPx() * u, baseY - 1.dp.toPx() * u), 1.8.dp.toPx() * u)
    drawLine(Color(0xFF64748B), Offset(cx + 2.dp.toPx() * u, baseY - 1.dp.toPx() * u), Offset(cx + 10.dp.toPx() * u, baseY - 1.dp.toPx() * u), 1.8.dp.toPx() * u)

    // Teal overalls torso & pants
    val bodyTop = baseY - 31.dp.toPx() * u + breathe
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF0EA5E9), Color(0xFF0284C7), Color(0xFF0369A1)),
            startY = bodyTop,
            endY = baseY - 6.dp.toPx() * u
        ),
        topLeft = Offset(cx - 11.dp.toPx() * u, bodyTop),
        size = Size(22.dp.toPx() * u, 25.dp.toPx() * u),
        cornerRadius = CornerRadius(8.dp.toPx() * u)
    )
    // White shirt upper chest collar
    drawRoundRect(
        color = Color(0xFFF1F5F9),
        topLeft = Offset(cx - 10.dp.toPx() * u, bodyTop),
        size = Size(20.dp.toPx() * u, 8.dp.toPx() * u),
        cornerRadius = CornerRadius(5.dp.toPx() * u)
    )
    // Overalls bib & straps + brass buttons
    drawRoundRect(
        color = Color(0xFF0284C7),
        topLeft = Offset(cx - 7.5.dp.toPx() * u, bodyTop + 4.dp.toPx() * u),
        size = Size(15.dp.toPx() * u, 13.dp.toPx() * u),
        cornerRadius = CornerRadius(3.dp.toPx() * u)
    )
    drawLine(Color(0xFF0284C7), Offset(cx - 5.5.dp.toPx() * u, bodyTop + 1.dp.toPx() * u), Offset(cx - 5.5.dp.toPx() * u, bodyTop + 7.dp.toPx() * u), 2.5.dp.toPx() * u)
    drawLine(Color(0xFF0284C7), Offset(cx + 5.5.dp.toPx() * u, bodyTop + 1.dp.toPx() * u), Offset(cx + 5.5.dp.toPx() * u, bodyTop + 7.dp.toPx() * u), 2.5.dp.toPx() * u)
    drawCircle(Color(0xFFFACC15), 1.4.dp.toPx() * u, Offset(cx - 5.5.dp.toPx() * u, bodyTop + 6.5.dp.toPx() * u))
    drawCircle(Color(0xFFFACC15), 1.4.dp.toPx() * u, Offset(cx + 5.5.dp.toPx() * u, bodyTop + 6.5.dp.toPx() * u))

    // Brown leather tool belt
    drawRoundRect(
        color = Color(0xFF92400E),
        topLeft = Offset(cx - 11.5.dp.toPx() * u, bodyTop + 14.dp.toPx() * u),
        size = Size(23.dp.toPx() * u, 4.dp.toPx() * u),
        cornerRadius = CornerRadius(2.dp.toPx() * u)
    )
    drawRoundRect(
        color = Color(0xFFFBBF24),
        topLeft = Offset(cx - 2.5.dp.toPx() * u, bodyTop + 14.3.dp.toPx() * u),
        size = Size(5.dp.toPx() * u, 3.4.dp.toPx() * u),
        cornerRadius = CornerRadius(1.dp.toPx() * u)
    )

    // Arms + Silver Wrenches
    val shoulderY = bodyTop + 6.dp.toPx() * u
    when (state) {
        MechanicState.WRENCHING -> {
            val crank = sin(fastOsc * 1.4f)
            val handPos = Offset(cx - 19.dp.toPx() * u, shoulderY - 3.dp.toPx() * u + crank * 3.dp.toPx() * u)
            // Left arm extended with wrench
            drawLine(Color(0xFFF1F5F9), Offset(cx - 9.dp.toPx() * u, shoulderY), handPos, 5.dp.toPx() * u, StrokeCap.Round)
            drawCircle(Color(0xFFFDE2C8), 3.4.dp.toPx() * u, handPos)
            drawSilverWrench(handPos, angleDeg = -45f + crank * 28f, u = u)
            // Right arm holding ladder rail
            drawLine(Color(0xFFF1F5F9), Offset(cx + 9.dp.toPx() * u, shoulderY), Offset(cx + 15.dp.toPx() * u, shoulderY + 6.dp.toPx() * u), 5.dp.toPx() * u, StrokeCap.Round)
            drawCircle(Color(0xFFFDE2C8), 3.2.dp.toPx() * u, Offset(cx + 15.dp.toPx() * u, shoulderY + 6.dp.toPx() * u))
        }
        MechanicState.CELEBRATE -> {
            val wave = sin(fastOsc) * 14f
            val lHand = Offset(cx - 17.dp.toPx() * u, shoulderY - 12.dp.toPx() * u)
            val rHand = Offset(cx + 17.dp.toPx() * u, shoulderY - 12.dp.toPx() * u)
            drawLine(Color(0xFFF1F5F9), Offset(cx - 9.dp.toPx() * u, shoulderY), lHand, 5.dp.toPx() * u, StrokeCap.Round)
            drawLine(Color(0xFFF1F5F9), Offset(cx + 9.dp.toPx() * u, shoulderY), rHand, 5.dp.toPx() * u, StrokeCap.Round)
            drawCircle(Color(0xFFFDE2C8), 3.4.dp.toPx() * u, lHand)
            drawCircle(Color(0xFFFDE2C8), 3.4.dp.toPx() * u, rHand)
            drawSilverWrench(lHand, angleDeg = -65f + wave, u = u)
            drawSilverWrench(rHand, angleDeg = 65f - wave, u = u)
        }
        else -> {
            val armSwing = sin(fastOsc) * (if (state == MechanicState.IDLE) 0.5f else 3.5f) * u
            val lHand = Offset(cx - 14.dp.toPx() * u, shoulderY + 10.dp.toPx() * u + armSwing)
            val rHand = Offset(cx + 14.dp.toPx() * u, shoulderY + 10.dp.toPx() * u - armSwing)
            drawLine(Color(0xFFF1F5F9), Offset(cx - 9.dp.toPx() * u, shoulderY), lHand, 5.dp.toPx() * u, StrokeCap.Round)
            drawLine(Color(0xFFF1F5F9), Offset(cx + 9.dp.toPx() * u, shoulderY), rHand, 5.dp.toPx() * u, StrokeCap.Round)
            drawCircle(Color(0xFFFDE2C8), 3.2.dp.toPx() * u, lHand)
            drawCircle(Color(0xFFFDE2C8), 3.2.dp.toPx() * u, rHand)
            if (state == MechanicState.IDLE) {
                drawSilverWrench(lHand, angleDeg = 135f, u = u)
            }
        }
    }

    // Big Cute Chibi Head
    val headR = 13.5.dp.toPx() * u
    val headCenter = Offset(cx, bodyTop - headR * 0.78f)
    // Ears
    drawCircle(Color(0xFFF5C49E), 3.dp.toPx() * u, Offset(headCenter.x - headR + 1f, headCenter.y + 1.dp.toPx() * u))
    drawCircle(Color(0xFFF5C49E), 3.dp.toPx() * u, Offset(headCenter.x + headR - 1f, headCenter.y + 1.dp.toPx() * u))
    // Face
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFECD8), Color(0xFFFCD6B4), Color(0xFFF0B88D)),
            center = Offset(headCenter.x - 3.dp.toPx() * u, headCenter.y - 3.dp.toPx() * u),
            radius = headR * 1.25f
        ),
        radius = headR,
        center = headCenter
    )
    // Rosy cheeks
    drawOval(
        color = Color(0xFFFB7185).copy(alpha = 0.42f),
        topLeft = Offset(headCenter.x - 9.5.dp.toPx() * u, headCenter.y + 2.dp.toPx() * u),
        size = Size(4.8.dp.toPx() * u, 2.8.dp.toPx() * u)
    )
    drawOval(
        color = Color(0xFFFB7185).copy(alpha = 0.42f),
        topLeft = Offset(headCenter.x + 4.7.dp.toPx() * u, headCenter.y + 2.dp.toPx() * u),
        size = Size(4.8.dp.toPx() * u, 2.8.dp.toPx() * u)
    )
    // Expressive dark eyes + white catchlights
    val lookOffset = if (state == MechanicState.WRENCHING) -1.5.dp.toPx() * u else 0f
    val eyeY = headCenter.y - 0.5.dp.toPx() * u
    drawCircle(Color(0xFF0F172A), 2.3.dp.toPx() * u, Offset(headCenter.x - 4.6.dp.toPx() * u + lookOffset, eyeY))
    drawCircle(Color(0xFF0F172A), 2.3.dp.toPx() * u, Offset(headCenter.x + 4.6.dp.toPx() * u + lookOffset, eyeY))
    drawCircle(Color.White, 0.9.dp.toPx() * u, Offset(headCenter.x - 5.2.dp.toPx() * u + lookOffset, eyeY - 0.8.dp.toPx() * u))
    drawCircle(Color.White, 0.9.dp.toPx() * u, Offset(headCenter.x + 4.0.dp.toPx() * u + lookOffset, eyeY - 0.8.dp.toPx() * u))

    // Cute smile
    val smilePath = Path().apply {
        moveTo(headCenter.x - 3.6.dp.toPx() * u, headCenter.y + 4.5.dp.toPx() * u)
        quadraticTo(
            headCenter.x,
            headCenter.y + (if (state == MechanicState.CELEBRATE) 9.dp.toPx() else 7.2.dp.toPx()) * u,
            headCenter.x + 3.6.dp.toPx() * u,
            headCenter.y + 4.5.dp.toPx() * u
        )
    }
    drawPath(smilePath, Color(0xFF7C2D12), style = Stroke(width = 1.6.dp.toPx() * u, cap = StrokeCap.Round))

    // Glossy Yellow Hardhat + Headlamp
    val helmetPath = Path().apply {
        moveTo(headCenter.x - headR * 1.15f, headCenter.y - 3.5.dp.toPx() * u)
        cubicTo(
            headCenter.x - headR * 1.05f, headCenter.y - headR * 1.55f,
            headCenter.x + headR * 1.05f, headCenter.y - headR * 1.55f,
            headCenter.x + headR * 1.15f, headCenter.y - 3.5.dp.toPx() * u
        )
        close()
    }
    drawPath(
        path = helmetPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFFEF08A), Color(0xFFFACC15), Color(0xFFCA8A04)),
            startY = headCenter.y - headR * 1.4f,
            endY = headCenter.y - 2.dp.toPx() * u
        )
    )
    // Hardhat brim
    drawRoundRect(
        color = Color(0xFFEAB308),
        topLeft = Offset(headCenter.x - headR * 1.24f, headCenter.y - 5.5.dp.toPx() * u),
        size = Size(headR * 2.48f, 3.6.dp.toPx() * u),
        cornerRadius = CornerRadius(2.dp.toPx() * u)
    )
    // Mounted headlamp + glowing bulb
    drawRoundRect(
        color = Color(0xFF334155),
        topLeft = Offset(headCenter.x - 10.dp.toPx() * u, headCenter.y - 10.5.dp.toPx() * u),
        size = Size(6.5.dp.toPx() * u, 5.dp.toPx() * u),
        cornerRadius = CornerRadius(1.8.dp.toPx() * u)
    )
    drawCircle(
        color = Color(0xFFFEF9C3),
        radius = 2.4.dp.toPx() * u,
        center = Offset(headCenter.x - 8.5.dp.toPx() * u, headCenter.y - 8.dp.toPx() * u)
    )
}

/**
 * Draws the cute illustrated Cyan-Helmet Chibi Caretaker (matching video Worker #2).
 */
private fun DrawScope.drawChibiCaretaker(
    cx: Float,
    floorY: Float,
    u: Float,
    facingRight: Boolean,
    holdingBroom: Boolean,
    holdingWaterCan: Boolean,
    actionOsc: Float,
    happy: Boolean,
    dropCycle: Float
) {
    val dir = if (facingRight) 1f else -1f
    val bob = abs(sin(actionOsc * 2f)) * 1.5.dp.toPx() * u
    val baseY = floorY - bob

    // Soft floor shadow
    drawOval(
        color = Color(0x66020617),
        topLeft = Offset(cx - 15.dp.toPx() * u, floorY - 3.dp.toPx() * u),
        size = Size(30.dp.toPx() * u, 6.dp.toPx() * u)
    )

    // Brown boots
    drawRoundRect(
        color = Color(0xFF451A03),
        topLeft = Offset(cx - 10.5.dp.toPx() * u, baseY - 7.5.dp.toPx() * u),
        size = Size(9.dp.toPx() * u, 7.5.dp.toPx() * u),
        cornerRadius = CornerRadius(3.8.dp.toPx() * u)
    )
    drawRoundRect(
        color = Color(0xFF451A03),
        topLeft = Offset(cx + 1.5.dp.toPx() * u, baseY - 7.5.dp.toPx() * u),
        size = Size(9.dp.toPx() * u, 7.5.dp.toPx() * u),
        cornerRadius = CornerRadius(3.8.dp.toPx() * u)
    )

    // Purple/indigo overalls
    val bodyTop = baseY - 29.dp.toPx() * u
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF818CF8), Color(0xFF6366F1), Color(0xFF4338CA)),
            startY = bodyTop,
            endY = baseY - 6.dp.toPx() * u
        ),
        topLeft = Offset(cx - 10.5.dp.toPx() * u, bodyTop),
        size = Size(21.dp.toPx() * u, 23.dp.toPx() * u),
        cornerRadius = CornerRadius(8.dp.toPx() * u)
    )
    // Light lavender shirt upper chest
    drawRoundRect(
        color = Color(0xFFE0E7FF),
        topLeft = Offset(cx - 9.5.dp.toPx() * u, bodyTop),
        size = Size(19.dp.toPx() * u, 7.5.dp.toPx() * u),
        cornerRadius = CornerRadius(4.5.dp.toPx() * u)
    )
    // Bib + straps + silver buttons
    drawRoundRect(
        color = Color(0xFF6366F1),
        topLeft = Offset(cx - 7.dp.toPx() * u, bodyTop + 4.dp.toPx() * u),
        size = Size(14.dp.toPx() * u, 12.dp.toPx() * u),
        cornerRadius = CornerRadius(3.dp.toPx() * u)
    )
    drawLine(Color(0xFF6366F1), Offset(cx - 5.dp.toPx() * u, bodyTop + 1.dp.toPx() * u), Offset(cx - 5.dp.toPx() * u, bodyTop + 6.5.dp.toPx() * u), 2.4.dp.toPx() * u)
    drawLine(Color(0xFF6366F1), Offset(cx + 5.dp.toPx() * u, bodyTop + 1.dp.toPx() * u), Offset(cx + 5.dp.toPx() * u, bodyTop + 6.5.dp.toPx() * u), 2.4.dp.toPx() * u)
    drawCircle(Color(0xFFE2E8F0), 1.3.dp.toPx() * u, Offset(cx - 5.dp.toPx() * u, bodyTop + 6.dp.toPx() * u))
    drawCircle(Color(0xFFE2E8F0), 1.3.dp.toPx() * u, Offset(cx + 5.dp.toPx() * u, bodyTop + 6.dp.toPx() * u))

    // Arms + Broom or Watering Can
    val shoulderY = bodyTop + 6.dp.toPx() * u
    if (holdingBroom) {
        val hand1 = Offset(cx + 8.dp.toPx() * u * dir, shoulderY + 7.dp.toPx() * u)
        val hand2 = Offset(cx + 15.dp.toPx() * u * dir, shoulderY + 11.dp.toPx() * u)
        // Broom wooden stick
        val broomTop = Offset(cx - 2.dp.toPx() * u * dir, shoulderY - 6.dp.toPx() * u)
        val broomTip = Offset(cx + (23.dp.toPx() + actionOsc * 7.dp.toPx()) * u * dir, floorY - 3.dp.toPx() * u)
        drawLine(Color(0xFFB45309), broomTop, broomTip, 3.dp.toPx() * u, StrokeCap.Round)
        // Straw broom bristles
        val bristlePath = Path().apply {
            moveTo(broomTip.x - 5.dp.toPx() * u, broomTip.y - 6.dp.toPx() * u)
            lineTo(broomTip.x + 5.dp.toPx() * u, broomTip.y - 6.dp.toPx() * u)
            lineTo(broomTip.x + 9.dp.toPx() * u, floorY)
            lineTo(broomTip.x - 9.dp.toPx() * u, floorY)
            close()
        }
        drawPath(
            path = bristlePath,
            brush = Brush.verticalGradient(listOf(Color(0xFFD97706), Color(0xFFFDE047)), broomTip.y - 6.dp.toPx() * u, floorY)
        )
        // Arms holding broom
        drawLine(Color(0xFFE0E7FF), Offset(cx - 7.dp.toPx() * u, shoulderY), hand1, 4.6.dp.toPx() * u, StrokeCap.Round)
        drawLine(Color(0xFFE0E7FF), Offset(cx + 8.dp.toPx() * u, shoulderY), hand2, 4.6.dp.toPx() * u, StrokeCap.Round)
        drawCircle(Color(0xFFFDE2C8), 3.1.dp.toPx() * u, hand1)
        drawCircle(Color(0xFFFDE2C8), 3.1.dp.toPx() * u, hand2)
    } else if (holdingWaterCan) {
        val handPos = Offset(cx + 15.dp.toPx() * u * dir, shoulderY + 8.dp.toPx() * u)
        drawLine(Color(0xFFE0E7FF), Offset(cx + 8.dp.toPx() * u, shoulderY), handPos, 4.6.dp.toPx() * u, StrokeCap.Round)
        drawLine(Color(0xFFE0E7FF), Offset(cx - 8.dp.toPx() * u, shoulderY), Offset(cx - 12.dp.toPx() * u, shoulderY + 10.dp.toPx() * u), 4.6.dp.toPx() * u, StrokeCap.Round)
        drawCircle(Color(0xFFFDE2C8), 3.1.dp.toPx() * u, handPos)
        drawCyanWateringCan(
            handPos = handPos,
            u = u,
            pouring = actionOsc > 0.7f,
            dropCycle = dropCycle
        )
    }

    // Cute Chibi Head
    val headR = 13.dp.toPx() * u
    val headCenter = Offset(cx, bodyTop - headR * 0.76f)
    drawCircle(Color(0xFFF5C49E), 2.8.dp.toPx() * u, Offset(headCenter.x - headR + 1f, headCenter.y + 1.dp.toPx() * u))
    drawCircle(Color(0xFFF5C49E), 2.8.dp.toPx() * u, Offset(headCenter.x + headR - 1f, headCenter.y + 1.dp.toPx() * u))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFECD8), Color(0xFFFCD6B4), Color(0xFFF0B88D)),
            center = Offset(headCenter.x - 3.dp.toPx() * u, headCenter.y - 3.dp.toPx() * u),
            radius = headR * 1.25f
        ),
        radius = headR,
        center = headCenter
    )
    // Rosy cheeks
    drawOval(
        color = Color(0xFFFB7185).copy(alpha = 0.42f),
        topLeft = Offset(headCenter.x - 9.dp.toPx() * u, headCenter.y + 2.dp.toPx() * u),
        size = Size(4.6.dp.toPx() * u, 2.6.dp.toPx() * u)
    )
    drawOval(
        color = Color(0xFFFB7185).copy(alpha = 0.42f),
        topLeft = Offset(headCenter.x + 4.4.dp.toPx() * u, headCenter.y + 2.dp.toPx() * u),
        size = Size(4.6.dp.toPx() * u, 2.6.dp.toPx() * u)
    )
    // Eyes
    val eyeY = headCenter.y - 0.5.dp.toPx() * u
    drawCircle(Color(0xFF0F172A), 2.2.dp.toPx() * u, Offset(headCenter.x - 4.2.dp.toPx() * u, eyeY))
    drawCircle(Color(0xFF0F172A), 2.2.dp.toPx() * u, Offset(headCenter.x + 4.8.dp.toPx() * u, eyeY))
    drawCircle(Color.White, 0.85.dp.toPx() * u, Offset(headCenter.x - 4.7.dp.toPx() * u, eyeY - 0.8.dp.toPx() * u))
    drawCircle(Color.White, 0.85.dp.toPx() * u, Offset(headCenter.x + 4.3.dp.toPx() * u, eyeY - 0.8.dp.toPx() * u))

    // Translucent Safety Goggles (matching video Worker #2)
    drawRoundRect(
        color = Color(0x44BAE6FD),
        topLeft = Offset(headCenter.x - 9.2.dp.toPx() * u, eyeY - 3.5.dp.toPx() * u),
        size = Size(8.dp.toPx() * u, 6.2.dp.toPx() * u),
        cornerRadius = CornerRadius(2.5.dp.toPx() * u)
    )
    drawRoundRect(
        color = Color(0x44BAE6FD),
        topLeft = Offset(headCenter.x + 1.4.dp.toPx() * u, eyeY - 3.5.dp.toPx() * u),
        size = Size(8.dp.toPx() * u, 6.2.dp.toPx() * u),
        cornerRadius = CornerRadius(2.5.dp.toPx() * u)
    )
    drawRoundRect(
        color = Color(0xFFE0F2FE).copy(alpha = 0.85f),
        topLeft = Offset(headCenter.x - 9.2.dp.toPx() * u, eyeY - 3.5.dp.toPx() * u),
        size = Size(8.dp.toPx() * u, 6.2.dp.toPx() * u),
        cornerRadius = CornerRadius(2.5.dp.toPx() * u),
        style = Stroke(1.1.dp.toPx() * u)
    )
    drawRoundRect(
        color = Color(0xFFE0F2FE).copy(alpha = 0.85f),
        topLeft = Offset(headCenter.x + 1.4.dp.toPx() * u, eyeY - 3.5.dp.toPx() * u),
        size = Size(8.dp.toPx() * u, 6.2.dp.toPx() * u),
        cornerRadius = CornerRadius(2.5.dp.toPx() * u),
        style = Stroke(1.1.dp.toPx() * u)
    )

    // Smile
    val smilePath = Path().apply {
        moveTo(headCenter.x - 3.2.dp.toPx() * u, headCenter.y + 4.4.dp.toPx() * u)
        quadraticTo(
            headCenter.x + 0.3.dp.toPx() * u,
            headCenter.y + (if (happy) 8.4.dp.toPx() else 6.8.dp.toPx()) * u,
            headCenter.x + 3.6.dp.toPx() * u,
            headCenter.y + 4.4.dp.toPx() * u
        )
    }
    drawPath(smilePath, Color(0xFF7C2D12), style = Stroke(1.5.dp.toPx() * u, cap = StrokeCap.Round))

    // Glossy Cyan Safety Hardhat
    val helmetPath = Path().apply {
        moveTo(headCenter.x - headR * 1.15f, headCenter.y - 3.5.dp.toPx() * u)
        cubicTo(
            headCenter.x - headR * 1.05f, headCenter.y - headR * 1.52f,
            headCenter.x + headR * 1.05f, headCenter.y - headR * 1.52f,
            headCenter.x + headR * 1.15f, headCenter.y - 3.5.dp.toPx() * u
        )
        close()
    }
    drawPath(
        path = helmetPath,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF7DD3FC), Color(0xFF38BDF8), Color(0xFF0284C7)),
            startY = headCenter.y - headR * 1.4f,
            endY = headCenter.y - 2.dp.toPx() * u
        )
    )
    drawRoundRect(
        color = Color(0xFF0EA5E9),
        topLeft = Offset(headCenter.x - headR * 1.22f, headCenter.y - 5.2.dp.toPx() * u),
        size = Size(headR * 2.44f, 3.4.dp.toPx() * u),
        cornerRadius = CornerRadius(2.dp.toPx() * u)
    )
}

/**
 * Draws the realistic 3D Silver A-Frame Step-Ladder (matching the video).
 */
private fun DrawScope.drawSilverAFrameLadder(
    cx: Float,
    topY: Float,
    floorY: Float,
    u: Float
) {
    val topHalfW = 7.dp.toPx() * u
    val botHalfW = 19.dp.toPx() * u
    val railW = 3.2.dp.toPx() * u

    // Floor shadow
    drawOval(
        color = Color(0x55020617),
        topLeft = Offset(cx - botHalfW - 4.dp.toPx() * u, floorY - 2.5.dp.toPx() * u),
        size = Size((botHalfW + 4.dp.toPx() * u) * 2f, 5.dp.toPx() * u)
    )

    // Back support legs (darker metallic silver)
    drawLine(
        color = Color(0xFF64748B),
        start = Offset(cx + topHalfW * 0.5f, topY + 2.dp.toPx() * u),
        end = Offset(cx + botHalfW + 4.dp.toPx() * u, floorY),
        strokeWidth = railW * 0.85f,
        cap = StrokeCap.Round
    )
    // Horizontal cross-brace
    val midY = lerp(topY, floorY, 0.58f)
    drawLine(
        color = Color(0xFF475569),
        start = Offset(cx - lerp(topHalfW, botHalfW, 0.58f), midY),
        end = Offset(cx + lerp(topHalfW, botHalfW, 0.58f) + 2.dp.toPx() * u, midY),
        strokeWidth = 1.6.dp.toPx() * u
    )

    // Front A-frame rails (bright brushed silver)
    val leftTop = Offset(cx - topHalfW, topY)
    val rightTop = Offset(cx + topHalfW, topY)
    val leftBot = Offset(cx - botHalfW, floorY)
    val rightBot = Offset(cx + botHalfW - 3.dp.toPx() * u, floorY)

    // 5 metallic step rungs
    for (i in 1..5) {
        val frac = i / 6f
        val y = lerp(topY, floorY, frac)
        val lx = lerp(leftTop.x, leftBot.x, frac)
        val rx = lerp(rightTop.x, rightBot.x, frac)
        drawLine(
            brush = Brush.verticalGradient(listOf(Color(0xFFF1F5F9), Color(0xFF94A3B8)), y - 2f, y + 2f),
            start = Offset(lx, y),
            end = Offset(rx, y),
            strokeWidth = 2.6.dp.toPx() * u,
            cap = StrokeCap.Round
        )
    }

    drawLine(Color(0xFFE2E8F0), leftTop, leftBot, railW, StrokeCap.Round)
    drawLine(Color(0xFFCBD5E1), rightTop, rightBot, railW, StrokeCap.Round)

    // Top platform cap
    drawRoundRect(
        color = Color(0xFF94A3B8),
        topLeft = Offset(cx - topHalfW - 2.dp.toPx() * u, topY - 2.dp.toPx() * u),
        size = Size((topHalfW + 2.dp.toPx() * u) * 2f, 4.5.dp.toPx() * u),
        cornerRadius = CornerRadius(2.dp.toPx() * u)
    )
}

/**
 * Draws the Red Metal Toolbox on the left floor (matching the video).
 */
private fun DrawScope.drawRedToolbox(cx: Float, floorY: Float, u: Float) {
    val boxW = 30.dp.toPx() * u
    val boxH = 19.dp.toPx() * u
    val left = cx - boxW / 2f
    val top = floorY - boxH

    // Floor shadow
    drawOval(
        color = Color(0x66020617),
        topLeft = Offset(left - 2.dp.toPx() * u, floorY - 2.5.dp.toPx() * u),
        size = Size(boxW + 4.dp.toPx() * u, 5.dp.toPx() * u)
    )
    // Carry handle
    drawRoundRect(
        color = Color(0xFF475569),
        topLeft = Offset(cx - 6.dp.toPx() * u, top - 4.5.dp.toPx() * u),
        size = Size(12.dp.toPx() * u, 5.dp.toPx() * u),
        cornerRadius = CornerRadius(2.dp.toPx() * u),
        style = Stroke(width = 2.dp.toPx() * u)
    )
    // Crimson body
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFFEF4444), Color(0xFFDC2626), Color(0xFF991B1B)), top, floorY),
        topLeft = Offset(left, top),
        size = Size(boxW, boxH),
        cornerRadius = CornerRadius(3.5.dp.toPx() * u)
    )
    // Lid seam
    drawLine(Color(0xFF7F1D1D), Offset(left, top + 6.dp.toPx() * u), Offset(left + boxW, top + 6.dp.toPx() * u), 1.4.dp.toPx() * u)
    // Silver latch clasp
    drawRoundRect(
        color = Color(0xFFE2E8F0),
        topLeft = Offset(cx - 2.2.dp.toPx() * u, top + 4.2.dp.toPx() * u),
        size = Size(4.4.dp.toPx() * u, 4.2.dp.toPx() * u),
        cornerRadius = CornerRadius(1.dp.toPx() * u)
    )
}

/**
 * Draws the wooden push broom resting upright beside the toolbox while Worker #2 waters the plant.
 */
private fun DrawScope.drawParkedBroom(bx: Float, floorY: Float, u: Float) {
    val top = Offset(bx - 3.dp.toPx() * u, floorY - 46.dp.toPx() * u)
    val bot = Offset(bx + 2.dp.toPx() * u, floorY - 5.dp.toPx() * u)
    drawLine(Color(0xFFB45309), top, bot, 2.8.dp.toPx() * u, StrokeCap.Round)
    val bristlePath = Path().apply {
        moveTo(bot.x - 4.5.dp.toPx() * u, bot.y - 4.dp.toPx() * u)
        lineTo(bot.x + 4.5.dp.toPx() * u, bot.y - 4.dp.toPx() * u)
        lineTo(bot.x + 8.dp.toPx() * u, floorY)
        lineTo(bot.x - 8.dp.toPx() * u, floorY)
        close()
    }
    drawPath(
        path = bristlePath,
        brush = Brush.verticalGradient(listOf(Color(0xFFD97706), Color(0xFFFDE047)), bot.y - 4.dp.toPx() * u, floorY)
    )
}

/**
 * Draws the Cyan Watering Can + animated falling water droplets.
 */
private fun DrawScope.drawCyanWateringCan(
    handPos: Offset,
    u: Float,
    pouring: Boolean,
    dropCycle: Float
) {
    val tilt = if (pouring) 26f else 4f
    rotate(degrees = tilt, pivot = handPos) {
        val canW = 15.dp.toPx() * u
        val canH = 12.dp.toPx() * u
        // Handle
        drawArc(
            color = Color(0xFF0891B2),
            startAngle = 110f,
            sweepAngle = 210f,
            useCenter = false,
            topLeft = Offset(handPos.x - 5.dp.toPx() * u, handPos.y - 4.dp.toPx() * u),
            size = Size(10.dp.toPx() * u, 10.dp.toPx() * u),
            style = Stroke(width = 2.dp.toPx() * u, cap = StrokeCap.Round)
        )
        // Body
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF67E8F9), Color(0xFF06B6D4)), handPos.y - 2f, handPos.y + canH),
            topLeft = Offset(handPos.x, handPos.y - 2.dp.toPx() * u),
            size = Size(canW, canH),
            cornerRadius = CornerRadius(3.5.dp.toPx() * u)
        )
        // Spout
        drawLine(
            color = Color(0xFF22D3EE),
            start = Offset(handPos.x + canW - 1.dp.toPx() * u, handPos.y + 4.dp.toPx() * u),
            end = Offset(handPos.x + canW + 10.dp.toPx() * u, handPos.y - 3.dp.toPx() * u),
            strokeWidth = 2.6.dp.toPx() * u,
            cap = StrokeCap.Round
        )
        drawOval(
            color = Color(0xFFA5F3FC),
            topLeft = Offset(handPos.x + canW + 8.dp.toPx() * u, handPos.y - 5.5.dp.toPx() * u),
            size = Size(4.5.dp.toPx() * u, 4.5.dp.toPx() * u)
        )
    }

    // Falling cyan water droplets into the terracotta pot
    if (pouring) {
        val spoutTip = Offset(handPos.x + 25.dp.toPx() * u, handPos.y + 7.dp.toPx() * u)
        for (i in 0..4) {
            val f = (dropCycle + i * 0.20f) % 1f
            val dx = spoutTip.x + f * 10.dp.toPx() * u + (i - 2) * 1.4.dp.toPx() * u
            val dy = spoutTip.y + f * f * 24.dp.toPx() * u
            drawCircle(
                color = Color(0xFF67E8F9).copy(alpha = (1f - f) * 0.92f),
                radius = 1.9.dp.toPx() * u,
                center = Offset(dx, dy)
            )
        }
    }
}

/**
 * Draws the Terracotta Flowerpot, Lush Green Leaves & Radiant Blooming Glowing Cyan Flower.
 */
private fun DrawScope.drawPottedGlowingPlant(
    cx: Float,
    floorY: Float,
    u: Float,
    growth: Float,
    bloom: Float,
    colorIndex: Int,
    sway: Float,
    sparkPhase: Float
) {
    val palette = FLOWER_PALETTES[((colorIndex % FLOWER_PALETTES.size) + FLOWER_PALETTES.size) % FLOWER_PALETTES.size]
    val potH = 19.dp.toPx() * u
    val potTopW = 24.dp.toPx() * u
    val potBotW = 16.dp.toPx() * u
    val potTopY = floorY - potH

    // Floor shadow & subtle flower-colored puddle glow when blooming
    drawOval(
        color = Color(0x66020617),
        topLeft = Offset(cx - 14.dp.toPx() * u, floorY - 2.5.dp.toPx() * u),
        size = Size(28.dp.toPx() * u, 5.dp.toPx() * u)
    )
    if (bloom > 0.1f) {
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(palette.aura.copy(alpha = 0.42f * bloom), Color.Transparent),
                center = Offset(cx, floorY),
                radius = 28.dp.toPx() * u
            ),
            topLeft = Offset(cx - 28.dp.toPx() * u, floorY - 5.dp.toPx() * u),
            size = Size(56.dp.toPx() * u, 10.dp.toPx() * u)
        )
    }

    // Stem height scales with growth
    val stemH = (20.dp.toPx() + 28.dp.toPx() * growth) * u
    val tipX = cx + sway
    val tipY = potTopY - stemH

    // Curved lush green stem
    val stemPath = Path().apply {
        moveTo(cx, potTopY + 2.dp.toPx() * u)
        quadraticTo(cx + sway * 0.45f, potTopY - stemH * 0.5f, tipX, tipY)
    }
    drawPath(stemPath, Color(0xFF16A34A), style = Stroke(width = 3.2.dp.toPx() * u, cap = StrokeCap.Round))

    // Lush paired green leaves (always 2 lush pairs so the plant looks full and healthy)
    val leafBase1 = potTopY - stemH * 0.32f
    val leafBase2 = potTopY - stemH * 0.62f
    drawLushLeaf(Offset(cx, leafBase1), angleDeg = -32f, length = (15f + 5.5f * growth).dp.toPx() * u, flip = true)
    drawLushLeaf(Offset(cx, leafBase1), angleDeg = 32f, length = (15f + 5.5f * growth).dp.toPx() * u, flip = false)
    drawLushLeaf(Offset(cx + sway * 0.4f, leafBase2), angleDeg = -22f, length = (10.5f + 6f * growth).dp.toPx() * u, flip = true)
    drawLushLeaf(Offset(cx + sway * 0.4f, leafBase2), angleDeg = 22f, length = (10.5f + 6f * growth).dp.toPx() * u, flip = false)

    val flowerCenter = Offset(tipX, tipY)

    // Cute glowing flower bud (kuri) always visible on the stem tip before full bloom!
    if (bloom < 0.45f) {
        val budScale = (0.85f + bloom * 0.85f) * u
        val budAlpha = (1f - ((bloom - 0.18f) / 0.27f).coerceIn(0f, 1f))
        val budH = 11.5.dp.toPx() * budScale
        val budW = 7.8.dp.toPx() * budScale

        // Soft glowing halo around the bud previewing the next flower's color
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.aura.copy(alpha = 0.36f * budAlpha), Color.Transparent),
                center = Offset(tipX, tipY - budH * 0.45f),
                radius = 12.dp.toPx() * budScale
            ),
            radius = 12.dp.toPx() * budScale,
            center = Offset(tipX, tipY - budH * 0.45f)
        )

        // Plump teardrop colorful flower bud
        val budPath = Path().apply {
            moveTo(tipX, tipY + 1.dp.toPx() * u)
            cubicTo(
                tipX - budW * 0.85f, tipY - budH * 0.28f,
                tipX - budW * 0.55f, tipY - budH * 0.88f,
                tipX, tipY - budH
            )
            cubicTo(
                tipX + budW * 0.55f, tipY - budH * 0.88f,
                tipX + budW * 0.85f, tipY - budH * 0.28f,
                tipX, tipY + 1.dp.toPx() * u
            )
            close()
        }
        drawPath(
            path = budPath,
            brush = Brush.verticalGradient(
                colors = listOf(palette.tip.copy(alpha = budAlpha), palette.mid.copy(alpha = budAlpha), palette.base.copy(alpha = budAlpha)),
                startY = tipY - budH,
                endY = tipY + 1.dp.toPx() * u
            )
        )

        // Cute green calyx sepals cradling the base of the bud
        val leftSepal = Path().apply {
            moveTo(tipX, tipY + 1.5.dp.toPx() * u)
            quadraticTo(tipX - budW * 0.72f, tipY - budH * 0.15f, tipX - budW * 0.52f, tipY - budH * 0.48f)
            quadraticTo(tipX - budW * 0.18f, tipY - budH * 0.20f, tipX, tipY + 1.5.dp.toPx() * u)
            close()
        }
        val rightSepal = Path().apply {
            moveTo(tipX, tipY + 1.5.dp.toPx() * u)
            quadraticTo(tipX + budW * 0.72f, tipY - budH * 0.15f, tipX + budW * 0.52f, tipY - budH * 0.48f)
            quadraticTo(tipX + budW * 0.18f, tipY - budH * 0.20f, tipX, tipY + 1.5.dp.toPx() * u)
            close()
        }
        drawPath(leftSepal, Color(0xFF15803D).copy(alpha = budAlpha))
        drawPath(rightSepal, Color(0xFF22C55E).copy(alpha = budAlpha))
    }

    // Glowing Multi-Color 6-Petal Flower when blooming!
    if (bloom > 0.04f) {
        val glowR = (28.dp.toPx() * bloom) * u
        // Soft neon aura in the active flower color
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.aura.copy(alpha = 0.55f * bloom), palette.base.copy(alpha = 0.18f * bloom), Color.Transparent),
                center = flowerCenter,
                radius = glowR
            ),
            radius = glowR,
            center = flowerCenter
        )
        // 6 luminous petals
        val petalLen = (16.dp.toPx() * bloom) * u
        val petalW = (9.5.dp.toPx() * bloom) * u
        for (i in 0 until 6) {
            val deg = i * 60f - 90f
            rotate(degrees = deg, pivot = flowerCenter) {
                val pPath = Path().apply {
                    moveTo(flowerCenter.x, flowerCenter.y)
                    cubicTo(
                        flowerCenter.x - petalW * 0.55f, flowerCenter.y - petalLen * 0.42f,
                        flowerCenter.x - petalW * 0.38f, flowerCenter.y - petalLen * 0.92f,
                        flowerCenter.x, flowerCenter.y - petalLen
                    )
                    cubicTo(
                        flowerCenter.x + petalW * 0.38f, flowerCenter.y - petalLen * 0.92f,
                        flowerCenter.x + petalW * 0.55f, flowerCenter.y - petalLen * 0.42f,
                        flowerCenter.x, flowerCenter.y
                    )
                    close()
                }
                drawPath(
                    path = pPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(palette.tip, palette.mid, palette.base),
                        startY = flowerCenter.y - petalLen,
                        endY = flowerCenter.y
                    )
                )
            }
        }
        // Glowing flower core
        drawCircle(palette.core, (4.2.dp.toPx() * bloom) * u, flowerCenter)
        drawCircle(palette.coreInner, (2.2.dp.toPx() * bloom) * u, flowerCenter)

        // Floating fairy sparkles rising in matching flower tint
        for (i in 0..4) {
            val sf = (sparkPhase + i * 0.21f) % 1f
            val sx = flowerCenter.x + cos(i * 1.4f + sf * 3f) * (14.dp.toPx() * u)
            val sy = flowerCenter.y - sf * (22.dp.toPx() * u)
            drawCircle(
                color = palette.tip.copy(alpha = (1f - sf) * bloom),
                radius = 1.6.dp.toPx() * u,
                center = Offset(sx, sy)
            )
        }
    }

    // Terracotta pot body (trapezoid)
    val potPath = Path().apply {
        moveTo(cx - potTopW / 2f, potTopY + 3.dp.toPx() * u)
        lineTo(cx + potTopW / 2f, potTopY + 3.dp.toPx() * u)
        lineTo(cx + potBotW / 2f, floorY)
        lineTo(cx - potBotW / 2f, floorY)
        close()
    }
    drawPath(
        path = potPath,
        brush = Brush.horizontalGradient(
            colors = listOf(Color(0xFFEA580C), Color(0xFFF97316), Color(0xFF9A3412)),
            startX = cx - potTopW / 2f,
            endX = cx + potTopW / 2f
        )
    )
    // Flared terracotta rim
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color(0xFFF97316), Color(0xFFFB923C), Color(0xFFC2410C)),
            startX = cx - potTopW * 0.56f,
            endX = cx + potTopW * 0.56f
        ),
        topLeft = Offset(cx - potTopW * 0.56f, potTopY),
        size = Size(potTopW * 1.12f, 4.8.dp.toPx() * u),
        cornerRadius = CornerRadius(2.dp.toPx() * u)
    )
}

private fun DrawScope.drawLushLeaf(origin: Offset, angleDeg: Float, length: Float, flip: Boolean) {
    val dir = if (flip) -1f else 1f
    rotate(degrees = angleDeg, pivot = origin) {
        val path = Path().apply {
            moveTo(origin.x, origin.y)
            cubicTo(
                origin.x + dir * length * 0.35f, origin.y - length * 0.42f,
                origin.x + dir * length * 0.85f, origin.y - length * 0.36f,
                origin.x + dir * length, origin.y - length * 0.08f
            )
            cubicTo(
                origin.x + dir * length * 0.72f, origin.y + length * 0.25f,
                origin.x + dir * length * 0.28f, origin.y + length * 0.16f,
                origin.x, origin.y
            )
            close()
        }
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF4ADE80), Color(0xFF16A34A)),
                start = origin,
                end = Offset(origin.x + dir * length, origin.y)
            )
        )
    }
}

/**
 * Draws a crisp metallic Silver Open-End Wrench held by the mechanic.
 */
private fun DrawScope.drawSilverWrench(handPos: Offset, angleDeg: Float, u: Float) {
    rotate(degrees = angleDeg, pivot = handPos) {
        val len = 13.dp.toPx() * u
        // Handle shaft
        drawLine(
            color = Color(0xFFE2E8F0),
            start = Offset(handPos.x, handPos.y + 3.dp.toPx() * u),
            end = Offset(handPos.x, handPos.y - len),
            strokeWidth = 3.dp.toPx() * u,
            cap = StrokeCap.Round
        )
        // U-shaped jaw head
        val jawCenter = Offset(handPos.x, handPos.y - len - 2.dp.toPx() * u)
        drawArc(
            color = Color(0xFFF8FAFC),
            startAngle = 140f,
            sweepAngle = 260f,
            useCenter = false,
            topLeft = Offset(jawCenter.x - 4.2.dp.toPx() * u, jawCenter.y - 4.2.dp.toPx() * u),
            size = Size(8.4.dp.toPx() * u, 8.4.dp.toPx() * u),
            style = Stroke(width = 2.6.dp.toPx() * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Draws energetic golden-orange and cyan sparks bursting from the mechanic's wrench!
 */
private fun DrawScope.drawWrenchSparks(origin: Offset, u: Float, sparkCycle: Float) {
    val angles = floatArrayOf(-155f, -125f, -95f, -55f, -20f, 25f, 150f, 195f)
    angles.forEachIndexed { idx, deg ->
        val f = (sparkCycle + idx * 0.13f) % 1f
        val rad = deg * (PI / 180.0).toFloat()
        val dist = (5.dp.toPx() + 22.dp.toPx() * f) * u
        val sx = origin.x + cos(rad) * dist
        val sy = origin.y + sin(rad) * dist + f * f * 8.dp.toPx() * u
        val ex = origin.x + cos(rad) * (dist + 6.dp.toPx() * u * (1f - f * 0.4f))
        val ey = origin.y + sin(rad) * (dist + 6.dp.toPx() * u * (1f - f * 0.4f)) + f * f * 8.dp.toPx() * u
        val sparkColor = if (idx % 3 == 0) Color(0xFF38BDF8) else Color(0xFFFACC15)
        drawLine(
            color = sparkColor.copy(alpha = (1f - f).coerceIn(0f, 1f)),
            start = Offset(sx, sy),
            end = Offset(ex, ey),
            strokeWidth = (2.2.dp.toPx() * (1f - f * 0.5f)) * u,
            cap = StrokeCap.Round
        )
    }
    // Bright flash core
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xCCFEF9C3), Color(0x55FACC15), Color.Transparent),
            center = origin,
            radius = 12.dp.toPx() * u
        ),
        radius = 12.dp.toPx() * u,
        center = origin
    )
}

/**
 * Draws glowing cyan dust & sparkle swirls swept by Worker #2's broom.
 */
private fun DrawScope.drawGlowingDustParticles(cx: Float, floorY: Float, u: Float, phase: Float) {
    for (i in 0..4) {
        val offset = ((phase / (2f * PI.toFloat())) + i * 0.2f) % 1f
        val px = cx + (i - 2) * 4.dp.toPx() * u + sin(phase + i) * 3.dp.toPx() * u
        val py = floorY - 2.dp.toPx() * u - offset * 9.dp.toPx() * u
        drawCircle(
            color = Color(0xFF67E8F9).copy(alpha = (1f - offset) * 0.85f),
            radius = (1.8.dp.toPx() * (1f - offset * 0.4f)) * u,
            center = Offset(px, py)
        )
    }
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

private fun smoothStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}
