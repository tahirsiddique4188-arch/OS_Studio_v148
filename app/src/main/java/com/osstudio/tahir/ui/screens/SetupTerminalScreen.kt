package com.osstudio.tahir.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.osstudio.tahir.model.DeviceAuthSession
import com.osstudio.tahir.ui.theme.LocalOsPalette

@Composable
fun SetupTerminalScreen(
    lines: List<String>,
    setupRunning: Boolean,
    deviceAuth: DeviceAuthSession?,
    onRunAutoSetup: () -> Unit,
    onExecuteCommand: (String) -> Unit,
    onOpenChromeUrl: (String) -> Unit,
    onEnterDashboard: () -> Unit
) {
    val p = LocalOsPalette.current
    var cmdInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(12.dp)
    ) {
        // Terminal Header
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Terminal, null, tint = p.primary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("OS FORGE TERMINAL", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("1-Click Auto Setup • Chrome GitHub Login", color = p.textMuted, fontSize = 11.sp)
            }
            TextButton(onClick = onEnterDashboard) {
                Text("Dashboard", color = p.primary, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(10.dp))

        // Live Device Code Banner when Chrome GitHub Login is active
        if (deviceAuth != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(p.elevated)
                    .border(1.dp, p.primary, RoundedCornerShape(10.dp))
                    .padding(12.dp)
            ) {
                Text("GITHUB ONE-TIME CODE (COPIED)", color = p.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = deviceAuth.userCode,
                        color = p.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onOpenChromeUrl(deviceAuth.verificationUri) },
                        colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Chrome", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("Waiting for authorization in Chrome browser...", color = p.success, fontSize = 11.sp)
            }
            Spacer(Modifier.height(10.dp))
        }

        // Terminal Output Buffer
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(lines) { line ->
                    val color = when {
                        line.startsWith("[OK]") || line.startsWith("[SUCCESS]") -> p.success
                        line.startsWith("[ERR]") -> p.error
                        line.startsWith("[WARN]") -> p.warning
                        line.startsWith("$") || line.startsWith("os@forge") || line.startsWith("ONE-TIME") -> p.primary
                        else -> p.textSecondary
                    }
                    Text(
                        text = line,
                        color = color,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Interactive Command Line Input
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = cmdInput,
                onValueChange = { cmdInput = it },
                placeholder = { Text("os@forge:~$ type command (help, setup, gh login)", fontSize = 11.sp, fontFamily = FontFamily.Monospace) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            IconButton(
                onClick = {
                    if (cmdInput.isNotBlank()) {
                        onExecuteCommand(cmdInput)
                        cmdInput = ""
                    }
                }
            ) {
                Icon(Icons.Rounded.Send, "Run Command", tint = p.primary)
            }
        }

        Spacer(Modifier.height(10.dp))

        // 1-Click Auto Setup Button
        Button(
            onClick = onRunAutoSetup,
            enabled = !setupRunning,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = p.primary)
        ) {
            if (setupRunning) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = p.bg)
                Spacer(Modifier.width(8.dp))
                Text("Running Auto Setup...", fontWeight = FontWeight.Bold)
            } else {
                Icon(Icons.Rounded.Bolt, null)
                Spacer(Modifier.width(8.dp))
                Text("Auto Setup & GitHub Chrome Login", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
