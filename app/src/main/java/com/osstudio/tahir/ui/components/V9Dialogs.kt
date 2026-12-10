package com.osstudio.tahir.ui.components

import android.net.Uri
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import com.osstudio.tahir.engine.ScanFinding
import com.osstudio.tahir.model.AndroidPermissionsCatalog
import com.osstudio.tahir.model.EncryptionLayer
import com.osstudio.tahir.model.GitHubRepoInfo
import com.osstudio.tahir.engine.ScanSeverity
import com.osstudio.tahir.ui.theme.LocalOsPalette

@Composable
fun SecurityScannerDialog(
    findings: List<ScanFinding>,
    onRescan: () -> Unit,
    onAutoFixPermissions: () -> Unit,
    onAiFixAll: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalOsPalette.current
    val hasMissingPerms = findings.any { it.missingPermission != null }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Security, null, tint = p.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("AI Security & Crash Pre-Scanner", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (findings.isEmpty()) "All clear — 0 issues found!" else "${findings.size} issue(s) detected before build",
                        color = if (findings.isEmpty()) p.success else p.warning,
                        fontSize = 11.sp
                    )
                }
                IconButton(onClick = onRescan, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.Refresh, "Rescan", tint = p.primary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.Close, "Close", tint = p.textSecondary, modifier = Modifier.size(18.dp))
                }
            }

            Spacer(Modifier.height(10.dp))

            if (findings.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.VerifiedUser, null, tint = p.success, modifier = Modifier.size(54.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("Zero Hardcoded Secrets, Missing Permissions, or Brace Errors!", color = p.success, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(findings) { f ->
                        val sevColor = when (f.severity) {
                            ScanSeverity.CRITICAL -> p.error
                            ScanSeverity.WARNING -> p.warning
                            ScanSeverity.INFO -> p.primary
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(p.bg)
                                .border(1.dp, sevColor.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = f.severity.label,
                                    color = sevColor,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(sevColor.copy(alpha = 0.16f)).padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(f.title, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(f.detail, color = p.textSecondary, fontSize = 11.sp)
                            Text("File: ${f.relativePath}", color = p.primary, fontSize = 10.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            if (findings.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasMissingPerms) {
                        OutlinedButton(onClick = onAutoFixPermissions, modifier = Modifier.weight(1f)) {
                            Text("Fix Permissions", fontSize = 11.sp)
                        }
                    }
                    Button(
                        onClick = {
                            val summary = findings.joinToString("\n") { "- [${it.severity.label}] ${it.title} in ${it.relativePath}: ${it.detail}" }
                            onAiFixAll("Fix ALL of these pre-scan security and crash issues cleanly:\n$summary")
                            onDismiss()
                        },
                        modifier = Modifier.weight(1.2f),
                        colors = ButtonDefaults.buttonColors(containerColor = p.secondary)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("1-Click AI Fix All", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun SplashIconStudioDialog(
    projectName: String,
    onDismiss: () -> Unit,
    onGenerate: (appTitle: String, monogram: String, c1Hex: String, c2Hex: String, logoUri: Uri?) -> Unit
) {
    val p = LocalOsPalette.current
    var appTitle by remember { mutableStateOf(projectName) }
    var monogram by remember { mutableStateOf(projectName.take(2).uppercase()) }
    var logoUri by remember { mutableStateOf<Uri?>(null) }

    val presets = listOf(
        Triple("Obsidian Cyan", "#070B12", "#06B6D4"),
        Triple("Cyber Violet", "#1E1B4B", "#8B5CF6"),
        Triple("Royal Electric", "#0F172A", "#2563EB"),
        Triple("Neon Coral", "#3B0764", "#EC4899"),
        Triple("Emerald Matrix", "#064E3B", "#10B981")
    )
    var selectedPresetIdx by remember { mutableStateOf(0) }
    val activePreset = presets[selectedPresetIdx]

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) logoUri = uri
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(16.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(16.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Palette, null, tint = p.secondary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("Splash Screen & Icon Studio", color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }

            // Live Preview Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Color(android.graphics.Color.parseColor(activePreset.second)),
                                Color(android.graphics.Color.parseColor(activePreset.third))
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(monogram.ifBlank { "TF" }, color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
                    Text(appTitle, color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    if (logoUri != null) {
                        Text("(Custom Logo Overlay Active)", color = Color.White.copy(alpha = 0.75f), fontSize = 10.sp)
                    }
                }
            }

            Text("Gradient Style", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                presets.forEachIndexed { idx, preset ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color(android.graphics.Color.parseColor(preset.second)),
                                        Color(android.graphics.Color.parseColor(preset.third))
                                    )
                                )
                            )
                            .border(
                                if (selectedPresetIdx == idx) 2.dp else 1.dp,
                                if (selectedPresetIdx == idx) Color.White else p.border,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { selectedPresetIdx = idx }
                    )
                }
            }

            OutlinedTextField(value = appTitle, onValueChange = { appTitle = it }, label = { Text("Splash App Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = monogram, onValueChange = { monogram = it.take(3) }, label = { Text("Icon Monogram (1-3 chars)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(p.elevated)
                    .clickable { logoPicker.launch("image/*") }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Image, null, tint = p.primary)
                Spacer(Modifier.width(8.dp))
                Text(if (logoUri != null) "Custom Logo Selected" else "Overlay Custom Logo PNG/JPG (Optional)", color = p.textPrimary, fontSize = 12.sp)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onGenerate(appTitle, monogram, activePreset.second, activePreset.third, logoUri)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) { Text("Apply Icon & Splash", fontWeight = FontWeight.Bold) }
            }
        }
    }
}


@Composable
fun HtmlToApkDialog(
    onDismiss: () -> Unit,
    onCreate: (
        htmlContent: String,
        appName: String,
        pkg: String,
        minSdk: Int,
        targetSdk: Int,
        permissions: List<String>,
        fullscreen: Boolean,
        logoUri: Uri?,
        buildNow: Boolean
    ) -> Unit
) {
    val p = LocalOsPalette.current
    val context = LocalContext.current
    var htmlCode by remember { mutableStateOf("") }
    var htmlFileName by remember { mutableStateOf("") }
    var appName by remember { mutableStateOf("MyHtmlApp") }
    var pkg by remember { mutableStateOf("com.osstudio.htmlapp") }
    var minSdk by remember { mutableStateOf(24) }
    var targetSdk by remember { mutableStateOf(35) }
    var minOpen by remember { mutableStateOf(false) }
    var targetOpen by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var buildNow by remember { mutableStateOf(true) }
    var logoUri by remember { mutableStateOf<Uri?>(null) }

    var showPermDialog by remember { mutableStateOf(false) }
    val selectedPerms = remember { mutableStateListOf("android.permission.INTERNET") }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) logoUri = uri
    }
    val htmlPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { r ->
                    htmlCode = r.readText()
                    htmlFileName = uri.lastPathSegment?.substringAfterLast("/") ?: "index.html"
                }
            }
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(16.dp))
                .background(p.surface)
                .border(1.dp, p.primary, RoundedCornerShape(16.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Html, null, tint = p.primary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text("Offline HTML-to-APK Builder", color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = { htmlPicker.launch(arrayOf("text/html", "text/plain", "*/*")) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (htmlFileName.isNotBlank()) "Loaded: $htmlFileName (${htmlCode.length} chars)" else "Pick index.html File from Storage", fontSize = 12.sp)
            }

            OutlinedTextField(
                value = htmlCode,
                onValueChange = { htmlCode = it },
                label = { Text("Or Paste HTML/CSS/JS Code") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("App Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = pkg, onValueChange = { pkg = it }, label = { Text("Package Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { minOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Min SDK: $minSdk", fontSize = 12.sp)
                    }
                    DropdownMenu(expanded = minOpen, onDismissRequest = { minOpen = false }) {
                        AndroidPermissionsCatalog.sdkVersions.forEach { (api, label) ->
                            DropdownMenuItem(text = { Text(label, fontSize = 12.sp) }, onClick = { minSdk = api; if (targetSdk < minSdk) targetSdk = minSdk; minOpen = false })
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { targetOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Target SDK: $targetSdk", fontSize = 12.sp)
                    }
                    DropdownMenu(expanded = targetOpen, onDismissRequest = { targetOpen = false }) {
                        AndroidPermissionsCatalog.sdkVersions.filter { it.first >= minSdk }.forEach { (api, label) ->
                            DropdownMenuItem(text = { Text(label, fontSize = 12.sp) }, onClick = { targetSdk = api; targetOpen = false })
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.elevated).border(1.dp, p.primary.copy(alpha = 0.5f), RoundedCornerShape(10.dp)).clickable { showPermDialog = true }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.VerifiedUser, null, tint = p.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Permissions (A-Z)", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("${selectedPerms.size} selected", color = p.textMuted, fontSize = 10.sp)
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = p.textSecondary)
            }

            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(p.elevated).clickable { logoPicker.launch("image/*") }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Image, null, tint = p.secondary)
                Spacer(Modifier.width(8.dp))
                Text(if (logoUri != null) "Custom App Logo Selected" else "Pick App Logo PNG/JPG", color = p.textPrimary, fontSize = 12.sp)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Fullscreen Mode", color = p.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Switch(checked = fullscreen, onCheckedChange = { fullscreen = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Build Signed APK Immediately", color = p.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Switch(checked = buildNow, onCheckedChange = { buildNow = it })
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onCreate(htmlCode, appName, pkg, minSdk, targetSdk, selectedPerms.toList(), fullscreen, logoUri, buildNow)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) { Text("Build HTML APK", fontWeight = FontWeight.Bold) }
            }
        }
    }

    if (showPermDialog) {
        var q by remember { mutableStateOf("") }
        val filtered = remember(q) {
            if (q.isBlank()) AndroidPermissionsCatalog.allA2Z
            else AndroidPermissionsCatalog.allA2Z.filter { it.shortName.contains(q, true) || it.category.contains(q, true) }
        }
        Dialog(onDismissRequest = { showPermDialog = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp).clip(RoundedCornerShape(16.dp)).background(p.surface).border(1.dp, p.border, RoundedCornerShape(16.dp)).padding(14.dp)) {
                Text("HTML-to-APK Permissions (A-Z)", color = p.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = q, onValueChange = { q = it }, placeholder = { Text("Search permissions...") }, leadingIcon = { Icon(Icons.Rounded.Search, null) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(filtered, key = { it.fullName }) { item ->
                        val ticked = selectedPerms.contains(item.fullName)
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (ticked) p.primary.copy(alpha = 0.12f) else p.bg).clickable {
                                if (ticked) selectedPerms.remove(item.fullName) else selectedPerms.add(item.fullName)
                            }.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = ticked, onCheckedChange = { c ->
                                if (c && !selectedPerms.contains(item.fullName)) selectedPerms.add(item.fullName)
                                else if (!c) selectedPerms.remove(item.fullName)
                            })
                            Column(Modifier.weight(1f)) {
                                Text(item.shortName, color = p.textPrimary, fontSize = 12.sp)
                                Text(item.category, color = p.textMuted, fontSize = 10.sp)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { showPermDialog = false }, modifier = Modifier.fillMaxWidth()) { Text("Done (${selectedPerms.size})") }
            }
        }
    }
}


@Composable
fun PreBuildEncryptionDialog(
    projectName: String,
    isAndroidGradle: Boolean,
    githubRepos: List<GitHubRepoInfo>,
    repoBusy: Boolean,
    onRefreshRepos: () -> Unit,
    onDismiss: () -> Unit,
    onProceedBuild: (selectedLayers: Set<EncryptionLayer>, injectSilentOta: Boolean, targetRepoName: String?) -> Unit
) {
    val p = LocalOsPalette.current
    val selected = remember { mutableStateListOf<EncryptionLayer>() }
    var injectOta by remember { mutableStateOf(false) }
    var updateExistingRepo by remember { mutableStateOf(false) }
    var selectedRepoName by remember { mutableStateOf<String?>(null) }
    var repoSearch by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(16.dp))
                .background(p.surface)
                .border(1.dp, p.primary, RoundedCornerShape(16.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.EnhancedEncryption, null, tint = p.primary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Build Target & Encryption", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Project: $projectName", color = p.primary, fontSize = 11.sp)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.bg)
                    .border(1.dp, p.border, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CloudUpload, null, tint = p.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("GitHub Repository Target", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (updateExistingRepo) {
                        IconButton(onClick = onRefreshRepos, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Rounded.Refresh, "Refresh Repos", tint = p.primary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = !updateExistingRepo,
                        onClick = {
                            updateExistingRepo = false
                            selectedRepoName = null
                        },
                        label = { Text("New / Default", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = updateExistingRepo,
                        onClick = {
                            updateExistingRepo = true
                            if (githubRepos.isEmpty()) onRefreshRepos()
                        },
                        label = { Text("Update Repo", fontSize = 11.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (updateExistingRepo) {
                    OutlinedTextField(
                        value = repoSearch,
                        onValueChange = { repoSearch = it },
                        placeholder = { Text("Search your GitHub repos...", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(16.dp)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val filteredRepos = remember(githubRepos, repoSearch) {
                        if (repoSearch.isBlank()) githubRepos
                        else githubRepos.filter { it.name.contains(repoSearch, true) }
                    }
                    if (repoBusy && filteredRepos.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(6.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = p.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Loading your GitHub repositories...", color = p.textSecondary, fontSize = 11.sp)
                        }
                    } else if (filteredRepos.isEmpty()) {
                        Text("No repositories found. Tap Refresh or connect GitHub.", color = p.textMuted, fontSize = 11.sp)
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            filteredRepos.forEach { repo ->
                                val isPicked = selectedRepoName == repo.name
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isPicked) p.primary.copy(alpha = 0.16f) else p.surface)
                                        .border(1.dp, if (isPicked) p.primary else p.border, RoundedCornerShape(8.dp))
                                        .clickable { selectedRepoName = repo.name }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isPicked,
                                        onCheckedChange = { checked ->
                                            selectedRepoName = if (checked) repo.name else null
                                        },
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = repo.name,
                                        color = p.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (repo.isPrivate) "Private" else "Public",
                                        color = if (repo.isPrivate) p.warning else p.success,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        selected.clear()
                        selected.addAll(EncryptionLayer.entries)
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) { Text("Select All 6", fontSize = 11.sp) }

                OutlinedButton(
                    onClick = { selected.clear() },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp)
                ) { Text("None (Fast)", fontSize = 11.sp) }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                EncryptionLayer.entries.forEach { layer ->
                    val checked = selected.contains(layer)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (checked) p.primary.copy(alpha = 0.14f) else p.bg)
                            .border(1.dp, if (checked) p.primary else p.border, RoundedCornerShape(10.dp))
                            .clickable {
                                if (checked) selected.remove(layer) else selected.add(layer)
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { c ->
                                if (c && !selected.contains(layer)) selected.add(layer)
                                else if (!c) selected.remove(layer)
                            }
                        )
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(layer.title, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Text(
                                    text = layer.power,
                                    color = p.secondary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(p.secondary.copy(alpha = 0.15f)).padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                            Text(layer.desc, color = p.textSecondary, fontSize = 10.sp)
                        }
                    }
                }
            }

            if (isAndroidGradle) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.elevated)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Silent Zero-Uninstall OTA Updater", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("Users receive in-app updates from your GitHub repo", color = p.textMuted, fontSize = 10.sp)
                    }
                    Switch(checked = injectOta, onCheckedChange = { injectOta = it })
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                val canProceed = !updateExistingRepo || !selectedRepoName.isNullOrBlank()
                Button(
                    enabled = canProceed,
                    onClick = {
                        val chosenRepo = if (updateExistingRepo) selectedRepoName else null
                        onProceedBuild(selected.toSet(), injectOta, chosenRepo)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.success)
                ) {
                    Icon(Icons.Rounded.Shield, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            updateExistingRepo && !selectedRepoName.isNullOrBlank() -> "Update & Build"
                            selected.isEmpty() -> "Build Now"
                            else -> "Encrypt (${selected.size}) & Build"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}


@Composable
fun GitHubPagesDeployDialog(
    projects: List<File>,
    isBusy: Boolean,
    statusText: String,
    liveUrl: String,
    onDeploy: (repoName: String, siteTitle: String, projectDir: File?, rawHtml: String, enablePwa: Boolean) -> Unit,
    onBuildWeb2Apk: (url: String, siteTitle: String) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalOsPalette.current
    val context = LocalContext.current
    var mode by remember { mutableStateOf(0) } // 0 = Paste HTML, 1 = Local Project
    var siteTitle by remember { mutableStateOf("My Web App") }
    var repoName by remember { mutableStateOf("my-os-webapp") }
    var rawHtml by remember { mutableStateOf("") }
    var selectedProject by remember { mutableStateOf<File?>(projects.firstOrNull()) }
    var enablePwa by remember { mutableStateOf(true) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(18.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Public, null, tint = p.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("GitHub Pages + PWA Host", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Free HTTPS Website Link • Installable PWA • Web2APK", color = p.textMuted, fontSize = 11.sp)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, "Close", tint = p.textMuted)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Source mode switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(p.surfaceVariant)
                    .padding(4.dp)
            ) {
                listOf("Paste HTML", "Local Project (${projects.size})").forEachIndexed { idx, label ->
                    val sel = mode == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) p.primary.copy(alpha = 0.20f) else Color.Transparent)
                            .clickable { mode = idx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (sel) p.primary else p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = siteTitle,
                onValueChange = {
                    siteTitle = it
                    repoName = it.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "os-web-app" }
                },
                label = { Text("Website / PWA Name", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = repoName,
                onValueChange = { repoName = it },
                label = { Text("Public GitHub Repo Name", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            if (mode == 0) {
                OutlinedTextField(
                    value = rawHtml,
                    onValueChange = { rawHtml = it },
                    label = { Text("Paste HTML / CSS / JS Code (index.html)", fontSize = 11.sp) },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                if (projects.isEmpty()) {
                    Text("No local projects found. Switch to Paste HTML or import a ZIP first.", color = p.warning, fontSize = 11.sp)
                } else {
                    Text("Select Project Folder to Deploy:", color = p.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        projects.take(8).forEach { proj ->
                            val picked = selectedProject?.absolutePath == proj.absolutePath
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (picked) p.primary.copy(alpha = 0.16f) else p.surfaceVariant)
                                    .border(1.dp, if (picked) p.primary else p.border, RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedProject = proj
                                        siteTitle = proj.name
                                        repoName = proj.name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Folder, null, tint = if (picked) p.primary else p.textMuted, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(proj.name, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(p.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Auto-Generate Installable PWA", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Injects manifest.json, sw.js & app icon", color = p.textMuted, fontSize = 10.sp)
                }
                Switch(checked = enablePwa, onCheckedChange = { enablePwa = it })
            }

            if (statusText.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(statusText, color = if (liveUrl.isNotBlank()) p.success else p.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            if (liveUrl.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.success.copy(alpha = 0.12f))
                        .border(1.dp, p.success.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                ) {
                    Text("Live GitHub Pages URL", color = p.success, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(3.dp))
                    Text(liveUrl, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(liveUrl)))
                                }
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Open", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("GitHub Pages URL", liveUrl))
                                Toast.makeText(context, "Live link copied!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Copy", fontSize = 11.sp)
                        }
                        Button(
                            onClick = { onBuildWeb2Apk(liveUrl, siteTitle) },
                            modifier = Modifier.weight(1.25f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("Web2APK", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = {
                    onDeploy(
                        repoName,
                        siteTitle,
                        if (mode == 1) selectedProject else null,
                        rawHtml,
                        enablePwa
                    )
                },
                enabled = !isBusy && (mode == 0 || selectedProject != null),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text("Deploying to GitHub Pages...")
                } else {
                    Icon(Icons.Rounded.RocketLaunch, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Deploy to GitHub Pages + PWA", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
