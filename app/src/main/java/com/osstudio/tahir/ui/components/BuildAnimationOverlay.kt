package com.osstudio.tahir.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.osstudio.tahir.model.BuildStatus
import com.osstudio.tahir.ui.theme.LocalOsPalette
import kotlinx.coroutines.delay

@Composable
fun LiveBuildAnimationOverlay(
    projectName: String,
    buildStatus: BuildStatus,
    statusSubtitle: String,
    isAiBuilding: Boolean,
    onMinimize: () -> Unit,
    onCancel: () -> Unit
) {
    val p = LocalOsPalette.current
    val infiniteTransition = rememberInfiniteTransition(label = "forge_build")

    val outerAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "outer_rot"
    )
    val innerAngle by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing)),
        label = "inner_rot"
    )
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )

    var elapsedSec by remember { mutableStateOf(0) }
    var useWorkerScene by remember { mutableStateOf(true) }
    LaunchedEffect(buildStatus, isAiBuilding) {
        while (true) {
            delay(1000)
            elapsedSec++
        }
    }

    val activeStage = when {
        isAiBuilding -> 0
        buildStatus == BuildStatus.PUSHING -> 1
        buildStatus == BuildStatus.BUILDING -> 2
        buildStatus == BuildStatus.DOWNLOADING -> 3
        else -> 3
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bg.copy(alpha = 0.90f))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(p.surface)
                .border(1.5.dp, Brush.linearGradient(listOf(p.primary, p.secondary)), RoundedCornerShape(20.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isAiBuilding) "AI AUTONOMOUS APP FORGE" else "OS CLOUD BUILD ENGINE",
                color = p.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = projectName,
                color = p.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = useWorkerScene,
                    onClick = { useWorkerScene = true },
                    label = { Text("OS Workers", fontSize = 10.sp) }
                )
                FilterChip(
                    selected = !useWorkerScene,
                    onClick = { useWorkerScene = false },
                    label = { Text("Classic Ring", fontSize = 10.sp) }
                )
            }
            Spacer(Modifier.height(10.dp))

            val mm = (elapsedSec / 60).toString().padStart(2, '0')
            val ss = (elapsedSec % 60).toString().padStart(2, '0')
            if (useWorkerScene) {
                OsWorkerBuildStageCanvas(
                    timerText = "$mm : $ss",
                    activeStage = activeStage
                )
            } else Box(modifier = Modifier.size(148.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.minDimension / 2f

                    // Pulsing radar glow
                    drawCircle(
                        color = p.primary.copy(alpha = 0.10f),
                        radius = maxR * pulseRadius,
                        center = center
                    )

                    // Outer rotating neon arc
                    rotate(outerAngle, pivot = center) {
                        drawArc(
                            brush = Brush.sweepGradient(listOf(p.primary, p.secondary, p.primary.copy(alpha = 0.1f))),
                            startAngle = 0f,
                            sweepAngle = 260f,
                            useCenter = false,
                            topLeft = Offset(10f, 10f),
                            size = Size(size.width - 20f, size.height - 20f),
                            style = Stroke(width = 8f, cap = StrokeCap.Round)
                        )
                    }

                    // Inner counter-rotating arc
                    rotate(innerAngle, pivot = center) {
                        drawArc(
                            brush = Brush.sweepGradient(listOf(p.secondary, p.success, p.secondary.copy(alpha = 0.1f))),
                            startAngle = 40f,
                            sweepAngle = 210f,
                            useCenter = false,
                            topLeft = Offset(34f, 34f),
                            size = Size(size.width - 68f, size.height - 68f),
                            style = Stroke(width = 6f, cap = StrokeCap.Round)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = when {
                            isAiBuilding -> Icons.Rounded.AutoAwesome
                            buildStatus == BuildStatus.DOWNLOADING -> Icons.Rounded.DownloadDone
                            else -> Icons.Rounded.RocketLaunch
                        },
                        contentDescription = null,
                        tint = p.primary,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    val mm = elapsedSec / 60
                    val ss = elapsedSec % 60
                    Text(
                        text = String.format("%02d:%02d", mm, ss),
                        color = p.textPrimary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = statusSubtitle,
                color = p.textSecondary,
                fontSize = 12.sp,
                maxLines = 2
            )

            Spacer(Modifier.height(16.dp))

            // 4-Stage Animated Pipeline Stepper
            val stages = listOf("AI Prep", "Sync", "Compile", "APK")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                stages.forEachIndexed { idx, label ->
                    val done = idx < activeStage
                    val current = idx == activeStage
                    val badgeColor = when {
                        done -> p.success
                        current -> p.primary
                        else -> p.border
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(badgeColor.copy(alpha = if (done || current) 0.22f else 0.08f))
                                .border(1.5.dp, badgeColor, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (done) {
                                Icon(Icons.Rounded.Check, null, tint = p.success, modifier = Modifier.size(14.dp))
                            } else {
                                Text("${idx + 1}", color = if (current) p.primary else p.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(label, color = if (current || done) p.textPrimary else p.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onMinimize, modifier = Modifier.weight(1f)) {
                    Text("View Logs", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = p.error)
                ) {
                    Text("Cancel", fontSize = 12.sp)
                }
            }
        }
    }
}
