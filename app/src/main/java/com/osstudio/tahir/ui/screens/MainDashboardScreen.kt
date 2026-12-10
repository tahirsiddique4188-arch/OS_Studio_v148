package com.osstudio.tahir.ui.screens

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.osstudio.tahir.R
import com.osstudio.tahir.model.*
import com.osstudio.tahir.ui.components.OsWorkerClockBanner
import com.osstudio.tahir.ui.theme.LocalOsPalette
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MainDashboardScreen(
    settings: StudioSettings,
    projects: List<File>,
    githubRepos: List<GitHubRepoInfo>,
    allApks: List<ApkArtifactInfo>,
    buildStatus: BuildStatus,
    orbActive: Boolean,
    repoBusy: Boolean,
    onToggleFloatingOrb: () -> Unit,
    onOpenTerminal: () -> Unit,
    onCreateNewProject: () -> Unit,
    onOpenAiAppBuilder: () -> Unit,
    onOpenCloneAnyUrl: () -> Unit,
    onOpenWebToApk: () -> Unit,
    onOpenHtmlToApk: () -> Unit,
    onImportZip: () -> Unit,
    onOpenGitHubPages: () -> Unit,
    onOpenProject: (File) -> Unit,
    onDeleteLocalProject: (File) -> Unit,
    onToggleTheme: () -> Unit,
    onSelectAgentLanguage: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onRefreshRepos: () -> Unit,
    onRefreshApks: () -> Unit,
    onToggleRepoVisibility: (GitHubRepoInfo) -> Unit,
    onCloneRepo: (GitHubRepoInfo) -> Unit,
    onDeleteRepo: (GitHubRepoInfo) -> Unit,
    onDeleteReposBulk: (List<GitHubRepoInfo>) -> Unit,
    onInstallApk: (ApkArtifactInfo) -> Unit,
    onShareApk: (ApkArtifactInfo) -> Unit,
    onExportApkToDownloads: (ApkArtifactInfo, (String) -> Unit) -> Unit,
    onDeleteApk: (ApkArtifactInfo) -> Unit
) {
    val p = LocalOsPalette.current
    val context = LocalContext.current
    var activeSection by remember { mutableStateOf(0) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showMoreTools by remember { mutableStateOf(false) }
    var showLangDialog by remember { mutableStateOf(false) }
    var repoToDelete by remember { mutableStateOf<GitHubRepoInfo?>(null) }

    var multiSelectMode by remember { mutableStateOf(false) }
    val selectedRepoNames = remember { mutableStateListOf<String>() }
    var confirmBulkDelete by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Ultra-Clean 1-Line Top Bar with Real OS Studio Logo
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(p.surface)
                .border(1.dp, p.border)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_os_logo_fg),
                contentDescription = "OS Studio Logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, p.primary.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "OS Studio",
                    color = p.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (settings.githubUsername.isNotBlank()) "@${settings.githubUsername}" else "Tap menu to connect GitHub",
                    color = p.primary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Cute Floating Orb Toggle Button
            IconButton(onClick = onToggleFloatingOrb, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = Icons.Rounded.BubbleChart,
                    contentDescription = "Floating Orb",
                    tint = if (orbActive) p.success else p.secondary,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Theme Toggle
            IconButton(onClick = onToggleTheme, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = if (settings.themeMode == StudioThemeMode.BLACK_NEON) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = "Theme",
                    tint = p.primary,
                    modifier = Modifier.size(21.dp)
                )
            }

            // Clean Overflow Menu (No cramped icons!)
            Box {
                IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Rounded.MoreVert, "Menu", tint = p.textSecondary, modifier = Modifier.size(22.dp))
                }
                DropdownMenu(
                    expanded = showOverflowMenu,
                    onDismissRequest = { showOverflowMenu = false },
                    modifier = Modifier.background(p.surface)
                ) {
                    DropdownMenuItem(
                        text = { Text("Terminal & GitHub Login", color = p.textPrimary, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Terminal, null, tint = p.success, modifier = Modifier.size(18.dp)) },
                        onClick = { showOverflowMenu = false; onOpenTerminal() }
                    )
                    DropdownMenuItem(
                        text = { Text("Check Studio OTA Update", color = p.textPrimary, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.SystemUpdate, null, tint = p.primary, modifier = Modifier.size(18.dp)) },
                        onClick = { showOverflowMenu = false; onOpenUpdateDialog() }
                    )
                    DropdownMenuItem(
                        text = { Text("AI Agent Language", color = p.textPrimary, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Translate, null, tint = p.secondary, modifier = Modifier.size(18.dp)) },
                        onClick = { showOverflowMenu = false; showLangDialog = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Settings", color = p.textPrimary, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Settings, null, tint = p.textSecondary, modifier = Modifier.size(18.dp)) },
                        onClick = { showOverflowMenu = false; onOpenSettings() }
                    )
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
            // Animated 2-Worker Smart Flip-Clock right above OS Studio AI
            OsWorkerClockBanner()
            Spacer(Modifier.height(10.dp))

            // Hero Gradient OS Studio AI Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.horizontalGradient(listOf(p.secondary, p.primary)))
                    .clickable { onOpenAiAppBuilder() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("OS Studio AI", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Chat • Builder • Agent • Live DuckDuckGo Web", color = Color.White.copy(alpha = 0.88f), fontSize = 11.sp)
                }
                Icon(Icons.Rounded.ArrowForwardIos, null, tint = Color.White, modifier = Modifier.size(15.dp))
            }

            Spacer(Modifier.height(10.dp))

            // Sleek 5-Tile Quick Actions Bar
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickActionTile(Icons.Rounded.AddBox, "New App", p.primary, onCreateNewProject, Modifier.weight(1f))
                QuickActionTile(Icons.Rounded.Language, "Web2APK", p.secondary, onOpenWebToApk, Modifier.weight(1f))
                QuickActionTile(Icons.Rounded.CloudDownload, "Clone URL", p.success, onOpenCloneAnyUrl, Modifier.weight(1f))
                QuickActionTile(Icons.Rounded.Html, "HTML2APK", p.warning, onOpenHtmlToApk, Modifier.weight(1f))
                QuickActionTile(Icons.Rounded.FolderZip, "ZIP", p.textSecondary, onImportZip, Modifier.weight(0.85f))
            }

            // Compact Arrow Toggle directly below the ZIP button to reveal extra Web/PWA tools
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 5.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (showMoreTools) p.primary.copy(alpha = 0.16f) else p.surface)
                        .border(1.dp, if (showMoreTools) p.primary.copy(alpha = 0.50f) else p.border, RoundedCornerShape(10.dp))
                        .clickable { showMoreTools = !showMoreTools }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showMoreTools) "Hide" else "More",
                        color = if (showMoreTools) p.primary else p.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = if (showMoreTools) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "More tools",
                        tint = if (showMoreTools) p.primary else p.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            AnimatedVisibility(visible = showMoreTools) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(13.dp))
                            .background(p.surface)
                            .border(1.dp, p.primary.copy(alpha = 0.45f), RoundedCornerShape(13.dp))
                            .clickable { onOpenGitHubPages() }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Public, null, tint = p.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("GH Pages + PWA", color = p.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Free Live Link & PWA", color = p.textMuted, fontSize = 9.sp)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(13.dp))
                            .background(p.surface)
                            .border(1.dp, p.secondary.copy(alpha = 0.45f), RoundedCornerShape(13.dp))
                            .clickable { onOpenWebToApk() }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.InstallMobile, null, tint = p.secondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Live URL to APK", color = p.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Build Native Web2APK", color = p.textMuted, fontSize = 9.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Compact Status & Segment Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.surface)
                    .border(1.dp, p.border, RoundedCornerShape(12.dp))
                    .padding(4.dp)
            ) {
                listOf("Projects (${projects.size})", "GitHub", "APKs (${allApks.size})").forEachIndexed { idx, label ->
                    val sel = activeSection == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) p.primary.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable {
                                activeSection = idx
                                if (idx != 1) {
                                    multiSelectMode = false
                                    selectedRepoNames.clear()
                                }
                                if (idx == 1) onRefreshRepos()
                                if (idx == 2) onRefreshApks()
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (sel) p.primary else p.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            when (activeSection) {
                0 -> {
                    if (projects.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.FolderOpen, null, tint = p.textMuted, modifier = Modifier.size(44.dp))
                                Spacer(Modifier.height(8.dp))
                                Text("No projects yet. Tap AI Full App Builder or New App.", color = p.textMuted, fontSize = 12.sp)
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(projects, key = { it.absolutePath }) { proj ->
                                val isFlutter = File(proj, "pubspec.yaml").exists()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(p.surface)
                                        .border(1.dp, p.border, RoundedCornerShape(14.dp))
                                        .clickable { onOpenProject(proj) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isFlutter) p.primary.copy(alpha = 0.15f) else p.success.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            if (isFlutter) Icons.Rounded.FlutterDash else Icons.Rounded.Android,
                                            null,
                                            tint = if (isFlutter) p.primary else p.success,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(proj.name, color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Spacer(Modifier.height(2.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = if (isFlutter) "FLUTTER" else "GRADLE",
                                                color = if (isFlutter) p.primary else p.success,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background((if (isFlutter) p.primary else p.success).copy(alpha = 0.14f))
                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Tap to open IDE", color = p.textMuted, fontSize = 11.sp)
                                        }
                                    }
                                    IconButton(onClick = { onDeleteLocalProject(proj) }, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, "Delete", tint = p.error, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (multiSelectMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(p.elevated)
                                .border(1.dp, p.error.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${selectedRepoNames.size} selected", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                if (selectedRepoNames.size == githubRepos.size) selectedRepoNames.clear()
                                else {
                                    selectedRepoNames.clear()
                                    selectedRepoNames.addAll(githubRepos.map { it.fullName })
                                }
                            }) {
                                Text(if (selectedRepoNames.size == githubRepos.size) "Clear" else "Select All", fontSize = 11.sp)
                            }
                            Button(
                                onClick = { if (selectedRepoNames.isNotEmpty()) confirmBulkDelete = true },
                                enabled = selectedRepoNames.isNotEmpty() && !repoBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = p.error),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Delete (${selectedRepoNames.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { multiSelectMode = false; selectedRepoNames.clear() }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, "Cancel", tint = p.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Long-press any repo to multi-delete (${githubRepos.size})", color = p.textSecondary, fontSize = 11.sp)
                            TextButton(onClick = onRefreshRepos, enabled = !repoBusy) {
                                if (repoBusy) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                else Text("Refresh", color = p.primary, fontSize = 12.sp)
                            }
                        }
                    }

                    if (githubRepos.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(if (settings.githubToken.isBlank()) "Login to GitHub via Terminal to manage repos." else "No repositories found.", color = p.textMuted, fontSize = 12.sp)
                                if (settings.githubToken.isBlank()) {
                                    Spacer(Modifier.height(10.dp))
                                    Button(onClick = onOpenTerminal) { Text("Open Terminal & Login") }
                                }
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(githubRepos, key = { it.fullName }) { repo ->
                                val isTicked = selectedRepoNames.contains(repo.fullName)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (isTicked) p.error.copy(alpha = 0.12f) else p.surface)
                                        .border(1.dp, if (isTicked) p.error else p.border, RoundedCornerShape(14.dp))
                                        .combinedClickable(
                                            onClick = {
                                                if (multiSelectMode) {
                                                    if (isTicked) selectedRepoNames.remove(repo.fullName)
                                                    else selectedRepoNames.add(repo.fullName)
                                                }
                                            },
                                            onLongClick = {
                                                multiSelectMode = true
                                                if (!isTicked) selectedRepoNames.add(repo.fullName)
                                            }
                                        )
                                        .padding(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (multiSelectMode) {
                                            Checkbox(
                                                checked = isTicked,
                                                onCheckedChange = { checked ->
                                                    if (checked && !isTicked) selectedRepoNames.add(repo.fullName)
                                                    else if (!checked) selectedRepoNames.remove(repo.fullName)
                                                }
                                            )
                                        }
                                        Text(repo.name, color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val badgeColor = if (repo.isPrivate) p.warning else p.success
                                        Text(
                                            text = if (repo.isPrivate) "PRIVATE" else "PUBLIC",
                                            color = badgeColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(badgeColor.copy(alpha = 0.15f)).padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text("${repo.fullName} • Updated ${repo.updatedAt}", color = p.textMuted, fontSize = 10.sp)
                                    if (!multiSelectMode) {
                                        Spacer(Modifier.height(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedButton(onClick = { onToggleRepoVisibility(repo) }, modifier = Modifier.weight(1.2f).height(34.dp), contentPadding = PaddingValues(horizontal = 6.dp)) {
                                                Icon(if (repo.isPrivate) Icons.Rounded.Public else Icons.Rounded.Lock, null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (repo.isPrivate) "Public" else "Private", fontSize = 10.sp)
                                            }
                                            OutlinedButton(onClick = { onCloneRepo(repo) }, modifier = Modifier.weight(0.9f).height(34.dp), contentPadding = PaddingValues(horizontal = 6.dp)) {
                                                Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Clone", fontSize = 10.sp)
                                            }
                                            OutlinedButton(
                                                onClick = { repoToDelete = repo },
                                                modifier = Modifier.weight(0.9f).height(34.dp),
                                                contentPadding = PaddingValues(horizontal = 6.dp),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = p.error)
                                            ) {
                                                Icon(Icons.Rounded.Delete, null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Delete", fontSize = 10.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("All Built APKs (${allApks.size})", color = p.textSecondary, fontSize = 12.sp)
                        TextButton(onClick = onRefreshApks) { Text("Refresh", color = p.primary, fontSize = 12.sp) }
                    }
                    if (allApks.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No built APKs yet. Build any project to see signed APKs here.", color = p.textMuted, fontSize = 12.sp)
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(allApks, key = { it.file.absolutePath }) { apk ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(p.surface)
                                        .border(1.dp, p.border, RoundedCornerShape(14.dp))
                                        .padding(12.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Android, null, tint = p.success, modifier = Modifier.size(28.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(apk.fileName, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${apk.packageName} • v${apk.versionName} • ${apk.sizeMb}", color = p.textSecondary, fontSize = 10.sp)
                                            Text("Folder: ${apk.file.parentFile?.name ?: "Output"}", color = p.primary, fontSize = 10.sp)
                                        }
                                        IconButton(onClick = { onDeleteApk(apk) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.DeleteOutline, "Delete APK", tint = p.error, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                onExportApkToDownloads(apk) { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                                            },
                                            modifier = Modifier.weight(1f).height(36.dp),
                                            contentPadding = PaddingValues(horizontal = 4.dp)
                                        ) {
                                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("Save", fontSize = 11.sp)
                                        }
                                        OutlinedButton(
                                            onClick = { onShareApk(apk) },
                                            modifier = Modifier.weight(1f).height(36.dp),
                                            contentPadding = PaddingValues(horizontal = 4.dp)
                                        ) {
                                            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("Share", fontSize = 11.sp)
                                        }
                                        Button(
                                            onClick = { onInstallApk(apk) },
                                            modifier = Modifier.weight(1.1f).height(36.dp),
                                            contentPadding = PaddingValues(horizontal = 4.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = p.success)
                                        ) {
                                            Icon(Icons.Rounded.InstallMobile, null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("Install", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLangDialog) {
        AlertDialog(
            onDismissRequest = { showLangDialog = false },
            containerColor = p.surface,
            title = { Text("AI Agent Reply Language", color = p.primary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AgentLanguagePack.all.forEach { opt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (settings.agentLanguageCode == opt.code) p.primary.copy(alpha = 0.16f) else p.bg)
                                .clickable {
                                    onSelectAgentLanguage(opt.code)
                                    showLangDialog = false
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(opt.label, color = p.textPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            if (settings.agentLanguageCode == opt.code) {
                                Icon(Icons.Rounded.Check, null, tint = p.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLangDialog = false }) { Text("Close") } }
        )
    }

    if (repoToDelete != null) {
        val target = repoToDelete!!
        AlertDialog(
            onDismissRequest = { repoToDelete = null },
            containerColor = p.surface,
            title = { Text("Delete Repository?", color = p.error, fontWeight = FontWeight.Bold) },
            text = { Text("Permanently delete '${target.fullName}' from GitHub?", color = p.textPrimary, fontSize = 13.sp) },
            confirmButton = {
                Button(onClick = { onDeleteRepo(target); repoToDelete = null }, colors = ButtonDefaults.buttonColors(containerColor = p.error)) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { repoToDelete = null }) { Text("Cancel") } }
        )
    }

    if (confirmBulkDelete) {
        val targets = githubRepos.filter { selectedRepoNames.contains(it.fullName) }
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            containerColor = p.surface,
            title = { Text("Delete ${targets.size} Repositories?", color = p.error, fontWeight = FontWeight.Bold) },
            text = { Text("Permanently delete these ${targets.size} GitHub repos?\n\n" + targets.joinToString("\n") { "- ${it.name}" }, color = p.textPrimary, fontSize = 12.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteReposBulk(targets)
                        confirmBulkDelete = false
                        multiSelectMode = false
                        selectedRepoNames.clear()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.error)
                ) { Text("Delete All (${targets.size})") }
            },
            dismissButton = { TextButton(onClick = { confirmBulkDelete = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun QuickActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalOsPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(p.surface)
            .border(1.dp, p.border, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = p.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
