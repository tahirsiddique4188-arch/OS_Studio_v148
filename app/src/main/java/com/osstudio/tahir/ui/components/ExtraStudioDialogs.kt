package com.osstudio.tahir.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.osstudio.tahir.model.AndroidPermissionsCatalog
import com.osstudio.tahir.model.OtaReleaseInfo
import com.osstudio.tahir.ui.theme.LocalOsPalette

@Composable
fun CloneAnyRepoDialog(
    onDismiss: () -> Unit,
    onClone: (url: String, buildImmediately: Boolean) -> Unit
) {
    val p = LocalOsPalette.current
    var repoUrl by remember { mutableStateOf("") }
    var buildRightAway by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CloudDownload, null, tint = p.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Clone Any GitHub Repo", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste any GitHub repository URL (public or private) to clone and directly build an APK.",
                    color = p.textSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = repoUrl,
                    onValueChange = { repoUrl = it },
                    label = { Text("GitHub URL or owner/repo") },
                    placeholder = { Text("https://github.com/user/android-app") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = buildRightAway, onCheckedChange = { buildRightAway = it })
                    Spacer(Modifier.width(8.dp))
                    Text("Auto-Build APK after clone (OFF = Clone Only)", color = p.textPrimary, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (repoUrl.isNotBlank()) {
                        onClone(repoUrl.trim(), buildRightAway)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = p.primary)
            ) {
                Text(if (buildRightAway) "Clone & Build APK" else "Clone Repo", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AiAppBuilderDialog(
    onDismiss: () -> Unit,
    onStartAiBuild: (
        prompt: String,
        appName: String,
        packageName: String,
        minSdk: Int,
        targetSdk: Int,
        isFlutter: Boolean,
        autoBuildApk: Boolean,
        logoUri: Uri?
    ) -> Unit
) {
    val p = LocalOsPalette.current
    var prompt by remember { mutableStateOf("") }
    var appName by remember { mutableStateOf("OsGeneratedApp") }
    var packageName by remember { mutableStateOf("com.osstudio.generated") }
    var minSdk by remember { mutableStateOf(24) }
    var targetSdk by remember { mutableStateOf(35) }
    var minOpen by remember { mutableStateOf(false) }
    var targetOpen by remember { mutableStateOf(false) }
    var isFlutter by remember { mutableStateOf(false) }
    var autoBuild by remember { mutableStateOf(true) }
    var logoUri by remember { mutableStateOf<Uri?>(null) }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) logoUri = uri
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(16.dp))
                .background(p.surface)
                .border(1.dp, p.secondary.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = p.secondary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("AI Full App Builder", color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "Enter your prompt, pick an app logo, set Name, Package & SDKs — OS AI will architect, verify, and build the full APK automatically.",
                color = p.textSecondary,
                fontSize = 11.sp
            )

            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Describe the full app you want") },
                placeholder = { Text("e.g., Scientific calculator with neon dark UI, history & unit converter") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )

            // Project Logo Picker right inside AI App Builder!
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(p.elevated)
                    .border(1.dp, p.border, RoundedCornerShape(10.dp))
                    .clickable { logoPicker.launch("image/*") }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Image, null, tint = p.secondary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("App Logo", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (logoUri != null) "Custom logo selected (will be bundled in APK)" else "Tap to select app logo PNG/JPG",
                        color = p.textMuted,
                        fontSize = 11.sp
                    )
                }
                Icon(Icons.Rounded.Upload, null, tint = p.primary)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !isFlutter, onClick = { isFlutter = false }, label = { Text("Kotlin Gradle") })
                FilterChip(selected = isFlutter, onClick = { isFlutter = true }, label = { Text("Flutter Android") })
            }

            OutlinedTextField(
                value = appName,
                onValueChange = { appName = it },
                label = { Text("App Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = packageName,
                onValueChange = { packageName = it },
                label = { Text("Package Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { minOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Min SDK: $minSdk", fontSize = 12.sp)
                    }
                    DropdownMenu(expanded = minOpen, onDismissRequest = { minOpen = false }) {
                        AndroidPermissionsCatalog.sdkVersions.forEach { (api, label) ->
                            DropdownMenuItem(
                                text = { Text(label, fontSize = 12.sp) },
                                onClick = {
                                    minSdk = api
                                    if (targetSdk < minSdk) targetSdk = minSdk
                                    minOpen = false
                                }
                            )
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { targetOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Target SDK: $targetSdk", fontSize = 12.sp)
                    }
                    DropdownMenu(expanded = targetOpen, onDismissRequest = { targetOpen = false }) {
                        AndroidPermissionsCatalog.sdkVersions.filter { it.first >= minSdk }.forEach { (api, label) ->
                            DropdownMenuItem(
                                text = { Text(label, fontSize = 12.sp) },
                                onClick = {
                                    targetSdk = api
                                    targetOpen = false
                                }
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = autoBuild, onCheckedChange = { autoBuild = it })
                Spacer(Modifier.width(8.dp))
                Text("Auto-Build APK with Turbo Self-Healing", color = p.textPrimary, fontSize = 12.sp)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (prompt.isNotBlank()) {
                            onStartAiBuild(prompt.trim(), appName.trim(), packageName.trim(), minSdk, targetSdk, isFlutter, autoBuild, logoUri)
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.secondary)
                ) {
                    Icon(Icons.Rounded.RocketLaunch, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Generate & Build", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun OtaUpdateDialog(
    currentVersion: String,
    updateRepo: String,
    checking: Boolean,
    downloading: Boolean,
    downloadProgress: Int,
    statusMessage: String,
    releaseInfo: OtaReleaseInfo?,
    onCheckNow: () -> Unit,
    onInstallUpdate: (OtaReleaseInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalOsPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.SystemUpdate, null, tint = p.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("OS Studio OTA Update", color = p.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Installed: v$currentVersion • Repo: $updateRepo", color = p.textMuted, fontSize = 11.sp)
                if (checking) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Checking GitHub Releases...", color = p.textPrimary, fontSize = 12.sp)
                    }
                } else if (downloading) {
                    Text("Downloading update APK... $downloadProgress%", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    LinearProgressIndicator(
                        progress = { downloadProgress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (releaseInfo != null) {
                    Text(
                        text = if (releaseInfo.isNewer) "New Version Available: ${releaseInfo.tagName}" else "You are on the latest version (${releaseInfo.tagName})",
                        color = if (releaseInfo.isNewer) p.success else p.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(releaseInfo.releaseNotes.take(400), color = p.textSecondary, fontSize = 11.sp)
                } else if (statusMessage.isNotBlank()) {
                    Text(statusMessage, color = p.warning, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            if (releaseInfo != null && releaseInfo.isNewer && !downloading) {
                Button(
                    onClick = { onInstallUpdate(releaseInfo) },
                    colors = ButtonDefaults.buttonColors(containerColor = p.success)
                ) {
                    Text("Download & Update", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(onClick = onCheckNow, enabled = !checking && !downloading) {
                    Text("Check Update")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}


@Composable
fun WebToApkDialog(
    onDismiss: () -> Unit,
    onCreate: (
        url: String,
        appName: String,
        pkg: String,
        minSdk: Int,
        targetSdk: Int,
        permissions: List<String>,
        fullscreen: Boolean,
        pullToRefresh: Boolean,
        logoUri: Uri?,
        buildNow: Boolean
    ) -> Unit
) {
    val p = LocalOsPalette.current
    var url by remember { mutableStateOf("https://") }
    var appName by remember { mutableStateOf("MyWebApp") }
    var pkg by remember { mutableStateOf("com.osstudio.webapp") }
    var minSdk by remember { mutableStateOf(24) }
    var targetSdk by remember { mutableStateOf(35) }
    var minOpen by remember { mutableStateOf(false) }
    var targetOpen by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    var refreshBtn by remember { mutableStateOf(true) }
    var buildNow by remember { mutableStateOf(true) }
    var logoUri by remember { mutableStateOf<Uri?>(null) }

    var showPermDialog by remember { mutableStateOf(false) }
    val selectedPerms = remember {
        mutableStateListOf("android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE")
    }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) logoUri = uri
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
                Icon(Icons.Rounded.Language, null, tint = p.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("Instant Web-to-APK Builder", color = p.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Website URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("App Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = pkg, onValueChange = { pkg = it }, label = { Text("Package Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            // Min SDK & Target SDK Dropdowns (API 21..37)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { minOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Min SDK: $minSdk", fontSize = 12.sp)
                    }
                    DropdownMenu(expanded = minOpen, onDismissRequest = { minOpen = false }) {
                        AndroidPermissionsCatalog.sdkVersions.forEach { (api, label) ->
                            DropdownMenuItem(
                                text = { Text(label, fontSize = 12.sp) },
                                onClick = {
                                    minSdk = api
                                    if (targetSdk < minSdk) targetSdk = minSdk
                                    minOpen = false
                                }
                            )
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { targetOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Target SDK: $targetSdk", fontSize = 12.sp)
                    }
                    DropdownMenu(expanded = targetOpen, onDismissRequest = { targetOpen = false }) {
                        AndroidPermissionsCatalog.sdkVersions.filter { it.first >= minSdk }.forEach { (api, label) ->
                            DropdownMenuItem(
                                text = { Text(label, fontSize = 12.sp) },
                                onClick = { targetSdk = api; targetOpen = false }
                            )
                        }
                    }
                }
            }

            // A-to-Z Permissions Selector for Web2APK!
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(p.elevated)
                    .border(1.dp, p.primary.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable { showPermDialog = true }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.VerifiedUser, null, tint = p.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Permissions (A-Z)", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("${selectedPerms.size} selected (Camera, Mic, Location, Storage, etc.)", color = p.textMuted, fontSize = 10.sp)
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = p.textSecondary)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(p.elevated)
                    .clickable { logoPicker.launch("image/*") }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Image, null, tint = p.secondary)
                Spacer(Modifier.width(8.dp))
                Text(if (logoUri != null) "Custom App Logo Selected (Auto-Mipmap PNG)" else "Pick App Logo (Optional)", color = p.textPrimary, fontSize = 12.sp)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Fullscreen Mode", color = p.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Switch(checked = fullscreen, onCheckedChange = { fullscreen = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Quick Refresh Button", color = p.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Switch(checked = refreshBtn, onCheckedChange = { refreshBtn = it })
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
                        if (url.isNotBlank() && appName.isNotBlank()) {
                            onCreate(url, appName, pkg, minSdk, targetSdk, selectedPerms.toList(), fullscreen, refreshBtn, logoUri, buildNow)
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) { Text("Create Web App", fontWeight = FontWeight.Bold) }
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.surface)
                    .border(1.dp, p.border, RoundedCornerShape(16.dp))
                    .padding(14.dp)
            ) {
                Text("Web2APK Permissions (A-Z)", color = p.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    placeholder = { Text("Search permissions...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.lazy.LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(filtered.size) { idx ->
                        val item = filtered[idx]
                        val ticked = selectedPerms.contains(item.fullName)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (ticked) p.primary.copy(alpha = 0.12f) else p.bg)
                                .clickable {
                                    if (ticked) selectedPerms.remove(item.fullName) else selectedPerms.add(item.fullName)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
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
                Button(onClick = { showPermDialog = false }, modifier = Modifier.fillMaxWidth()) {
                    Text("Done (${selectedPerms.size} Permissions)")
                }
            }
        }
    }
}

@Composable
fun RebrandAndPlayStoreDialog(
    projectName: String,
    onDismiss: () -> Unit,
    onApplyRebrand: (appName: String, pkg: String, verName: String, verCode: String, logoUri: Uri?) -> Unit,
    onGenerateStoreKit: (appName: String, devName: String, email: String) -> String
) {
    val p = LocalOsPalette.current
    val context = LocalContext.current
    var tab by remember { mutableStateOf(0) } // 0 = Quick Rebrand, 1 = Play Store Kit
    var appName by remember { mutableStateOf(projectName) }
    var pkg by remember { mutableStateOf("") }
    var verName by remember { mutableStateOf("1.0.1") }
    var verCode by remember { mutableStateOf("2") }
    var logoUri by remember { mutableStateOf<Uri?>(null) }

    var devName by remember { mutableStateOf("Developer Tahir") }
    var email by remember { mutableStateOf("") }
    var generatedKit by remember { mutableStateOf("") }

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
            Text("Rebrand & Play Store Kit", color = p.primary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("1-Tap Rebrand") })
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Play Store Kit") })
            }

            if (tab == 0) {
                OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("New App Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = pkg, onValueChange = { pkg = it }, label = { Text("New Package ID (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = verName, onValueChange = { verName = it }, label = { Text("Version Name") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = verCode, onValueChange = { verCode = it }, label = { Text("Version Code") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.elevated)
                        .clickable { logoPicker.launch("image/*") }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Image, null, tint = p.secondary)
                    Spacer(Modifier.width(8.dp))
                    Text(if (logoUri != null) "New Logo Selected" else "Replace App Logo (Optional)", color = p.textPrimary, fontSize = 12.sp)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Close") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onApplyRebrand(appName, pkg, verName, verCode, logoUri)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = p.success)
                    ) { Text("Apply Rebrand", fontWeight = FontWeight.Bold) }
                }
            } else {
                OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("App Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = devName, onValueChange = { devName = it }, label = { Text("Developer / Brand Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Support Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = { generatedKit = onGenerateStoreKit(appName, devName, email) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) { Text("Generate Listing & Privacy Policy", fontWeight = FontWeight.Bold) }

                if (generatedKit.isNotBlank()) {
                    Text(generatedKit, color = p.textSecondary, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(p.bg).padding(10.dp))
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("PlayStoreKit", generatedKit))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Copy Listing (Also saved as PLAY_STORE_KIT.md & PRIVACY_POLICY.html)") }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Done") }
                }
            }
        }
    }
}
