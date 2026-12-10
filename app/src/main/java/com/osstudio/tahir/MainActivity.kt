package com.osstudio.tahir

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import com.osstudio.tahir.service.OsFloatingOrbService
import com.osstudio.tahir.service.OsOrbStateBridge
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.osstudio.tahir.model.*
import com.osstudio.tahir.ui.components.*
import com.osstudio.tahir.ui.screens.MainDashboardScreen
import com.osstudio.tahir.ui.screens.SetupTerminalScreen
import com.osstudio.tahir.ui.theme.LocalOsPalette
import com.osstudio.tahir.ui.theme.OsStudioTheme
import com.osstudio.tahir.viewmodel.StudioViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: StudioViewModel = viewModel()
            OsStudioTheme(mode = vm.settings.themeMode) {
                OsStudioRoot(vm)
            }
        }
    }
}

@Composable
fun OsStudioRoot(vm: StudioViewModel) {
    val context = LocalContext.current
    val p = LocalOsPalette.current
    var showCreateProject by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showAiAgent by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var targetFolderForNewNode by remember { mutableStateOf<java.io.File?>(null) }
    var targetFolderForImport by remember { mutableStateOf<java.io.File?>(null) }
    val quickLogoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.quickChangeProjectLogo(uri)
    }
    val folderFileImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val destDir = targetFolderForImport ?: vm.activeProject
        if (uris.isNotEmpty() && destDir != null) {
            vm.importFilesIntoFolder(uris, destDir)
        }
        targetFolderForImport = null
    }
    var showCloneAnyDialog by remember { mutableStateOf(false) }
    var showAiAppBuilder by remember { mutableStateOf(false) }
    var showOtaUpdateDialog by remember { mutableStateOf(false) }
    var showPublishReleaseDialog by remember { mutableStateOf(false) }
    var showWebToApkDialog by remember { mutableStateOf(false) }
    var showRebrandKitDialog by remember { mutableStateOf(false) }
    var orbActive by remember { mutableStateOf(OsOrbStateBridge.isOrbRunning) }
    var showSecurityScanner by remember { mutableStateOf(false) }
    var showSplashStudio by remember { mutableStateOf(false) }
    var showHtmlToApkDialog by remember { mutableStateOf(false) }
    var showGitHubPagesDialog by remember { mutableStateOf(false) }
    var showLaunchSplash by rememberSaveable { mutableStateOf(true) }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            vm.importZipFromUri(uri)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    when (vm.currentScreen) {
        AppScreen.SETUP_TERMINAL -> {
            SetupTerminalScreen(
                lines = vm.terminalLines,
                setupRunning = vm.setupRunning,
                deviceAuth = vm.activeDeviceAuth,
                onRunAutoSetup = vm::runAutoSetupAndGitHubLogin,
                onExecuteCommand = vm::executeTerminalCommand,
                onOpenChromeUrl = vm::openInChrome,
                onEnterDashboard = vm::enterDashboardWithoutLogin
            )
        }

        AppScreen.MAIN_DASHBOARD -> {
            MainDashboardScreen(
                settings = vm.settings,
                projects = vm.projects,
                githubRepos = vm.githubRepos,
                allApks = vm.allBuiltApks,
                buildStatus = vm.buildStatus,
                orbActive = orbActive,
                repoBusy = vm.repoBusy,
                onToggleFloatingOrb = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
                        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        context.startActivity(intent)
                    } else {
                        val svcIntent = Intent(context, OsFloatingOrbService::class.java)
                        if (OsOrbStateBridge.isOrbRunning) {
                            context.stopService(svcIntent)
                            orbActive = false
                        } else {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                context.startForegroundService(svcIntent)
                            } else {
                                context.startService(svcIntent)
                            }
                            orbActive = true
                        }
                    }
                },
                onOpenTerminal = { vm.currentScreen = AppScreen.SETUP_TERMINAL },
                onCreateNewProject = { showCreateProject = true },
                onOpenAiAppBuilder = { showAiAgent = true },
                onOpenCloneAnyUrl = { showCloneAnyDialog = true },
                onOpenWebToApk = { showWebToApkDialog = true },
                onOpenHtmlToApk = { showHtmlToApkDialog = true },
                onImportZip = { zipPicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                onOpenGitHubPages = { vm.resetPagesDeployState(); showGitHubPagesDialog = true },
                onOpenProject = vm::openProjectInIde,
                onDeleteLocalProject = vm::deleteLocalProject,
                onToggleTheme = vm::toggleTheme,
                onSelectAgentLanguage = vm::setAgentLanguage,
                onOpenSettings = { showSettings = true },
                onOpenUpdateDialog = {
                    showOtaUpdateDialog = true
                    vm.checkForOtaUpdate()
                },
                onRefreshRepos = vm::fetchGitHubRepos,
                onRefreshApks = vm::refreshApks,
                onToggleRepoVisibility = vm::toggleRepoVisibility,
                onCloneRepo = vm::cloneGitHubRepo,
                onDeleteRepo = vm::deleteGitHubRepo,
                onDeleteReposBulk = vm::deleteGitHubReposBulk,
                onInstallApk = { apk ->
                    runCatching { context.startActivity(vm.workspace.createInstallIntent(apk.file)) }
                },
                onShareApk = { apk ->
                    runCatching {
                        val shareIntent = vm.workspace.createShareFileIntent(apk.file, "application/vnd.android.package-archive")
                        context.startActivity(Intent.createChooser(shareIntent, "Share APK"))
                    }
                },
                onExportApkToDownloads = vm::exportApkToDownloads,
                onDeleteApk = vm::deleteApk
            )
        }

        AppScreen.IDE_WORKSPACE -> {
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()

            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(drawerContainerColor = p.surface, modifier = Modifier.width(295.dp)) {
                        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("PROJECT FILES", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                OutlinedButton(
                                    onClick = {
                                        targetFolderForImport = vm.activeProject
                                        folderFileImporter.launch(arrayOf("*/*"))
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Icon(Icons.Rounded.FileUpload, null, tint = p.success, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Import", fontSize = 10.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        targetFolderForNewNode = null
                                        showNewFileDialog = true
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Add", fontSize = 10.sp)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            var fileSearch by remember { mutableStateOf("") }
                            OutlinedTextField(
                                value = fileSearch,
                                onValueChange = { fileSearch = it },
                                placeholder = { Text("Search files or logos...", fontSize = 11.sp) },
                                leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(16.dp)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            val filteredTree = remember(vm.fileTree, fileSearch) {
                                if (fileSearch.isBlank()) vm.fileTree
                                else vm.fileTree.filter { it.file.name.contains(fileSearch, true) || it.relativePath.contains(fileSearch, true) }
                            }
                            LazyColumn(modifier = Modifier.weight(1f)) {
                                items(filteredTree, key = { it.relativePath }) { node ->
                                    val expanded = vm.expandedDirs.contains(node.relativePath)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                if (node.isDirectory) vm.toggleDirectory(node.relativePath)
                                                else {
                                                    vm.openFile(node.file)
                                                    scope.launch { drawerState.close() }
                                                }
                                            }
                                            .padding(start = (node.depth * 14 + 6).dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                node.isDirectory && expanded -> Icons.Rounded.FolderOpen
                                                node.isDirectory -> Icons.Rounded.Folder
                                                node.file.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp") -> Icons.Rounded.Image
                                                else -> Icons.Rounded.Code
                                            },
                                            contentDescription = null,
                                            tint = if (node.isDirectory) p.warning else p.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(node.file.name, color = p.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (node.isDirectory) {
                                            IconButton(
                                                onClick = {
                                                    targetFolderForNewNode = node.file
                                                    showNewFileDialog = true
                                                },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(Icons.Rounded.Add, "Add Inside Folder", tint = p.primary, modifier = Modifier.size(15.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    targetFolderForImport = node.file
                                                    folderFileImporter.launch(arrayOf("*/*"))
                                                },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(Icons.Rounded.FileUpload, "Import Into Folder", tint = p.success, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                        IconButton(onClick = { vm.deleteNode(node.file) }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Rounded.DeleteOutline, "Delete", tint = p.textMuted, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    var ideMenuOpen by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(p.surface)
                            .border(1.dp, p.border)
                            .statusBarsPadding()
                            .height(54.dp)
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { vm.currentScreen = AppScreen.MAIN_DASHBOARD }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Rounded.ArrowBack, "Back", tint = p.textPrimary, modifier = Modifier.size(20.dp))
                        }
                        IconButton(onClick = { scope.launch { drawerState.open() } }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Rounded.FolderCopy, "Files", tint = p.primary, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = vm.activeProject?.name ?: "Workspace",
                                color = p.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${vm.projectType.label} • ${vm.settings.agentMode.label}",
                                color = p.textMuted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { showAiAgent = true }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, "AI Agent", tint = p.secondary, modifier = Modifier.size(21.dp))
                        }
                        IconButton(onClick = vm::requestBuildWithOtaPrompt, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Rounded.PlayArrow, "Build APK", tint = p.success, modifier = Modifier.size(24.dp))
                        }
                        Box {
                            IconButton(onClick = { ideMenuOpen = true }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Rounded.MoreVert, "More", tint = p.textSecondary, modifier = Modifier.size(20.dp))
                            }
                            DropdownMenu(
                                expanded = ideMenuOpen,
                                onDismissRequest = { ideMenuOpen = false },
                                modifier = Modifier.background(p.surface)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Save Current File", color = p.textPrimary, fontSize = 13.sp) },
                                    leadingIcon = { Icon(Icons.Rounded.Save, null, tint = p.primary, modifier = Modifier.size(18.dp)) },
                                    onClick = { ideMenuOpen = false; vm.saveActiveTab() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Security & Crash Pre-Scan", color = p.textPrimary, fontSize = 13.sp) },
                                    leadingIcon = { Icon(Icons.Rounded.Security, null, tint = p.error, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        ideMenuOpen = false
                                        vm.runSecurityAndCrashScan()
                                        showSecurityScanner = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("1-Click Change App Logo", color = p.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
                                    leadingIcon = { Icon(Icons.Rounded.Image, null, tint = p.primary, modifier = Modifier.size(18.dp)) },
                                    onClick = { ideMenuOpen = false; quickLogoPicker.launch("image/*") }
                                )
                                DropdownMenuItem(
                                    text = { Text("Splash Screen & Icon Studio", color = p.textPrimary, fontSize = 13.sp) },
                                    leadingIcon = { Icon(Icons.Rounded.Palette, null, tint = p.secondary, modifier = Modifier.size(18.dp)) },
                                    onClick = { ideMenuOpen = false; showSplashStudio = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Rebrand & Play Store Kit", color = p.textPrimary, fontSize = 13.sp) },
                                    leadingIcon = { Icon(Icons.Rounded.Brush, null, tint = p.secondary, modifier = Modifier.size(18.dp)) },
                                    onClick = { ideMenuOpen = false; showRebrandKitDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Export & Share Project ZIP", color = p.textPrimary, fontSize = 13.sp) },
                                    leadingIcon = { Icon(Icons.Rounded.FolderZip, null, tint = p.success, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        ideMenuOpen = false
                                        vm.exportActiveProjectZip(shareAfter = true) { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Publish OTA Release", color = p.textPrimary, fontSize = 13.sp) },
                                    leadingIcon = { Icon(Icons.Rounded.Publish, null, tint = p.warning, modifier = Modifier.size(18.dp)) },
                                    onClick = { ideMenuOpen = false; showPublishReleaseDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Switch Theme (${vm.settings.themeMode.label})", color = p.textPrimary, fontSize = 13.sp) },
                                    leadingIcon = {
                                        Icon(
                                            if (vm.settings.themeMode == StudioThemeMode.BLACK_NEON) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                            null,
                                            tint = p.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = { ideMenuOpen = false; vm.toggleTheme() }
                                )
                            }
                        }
                    }

                    CodeEditorView(
                        openTabs = vm.openTabs,
                        activeTabIndex = vm.activeTabIndex,
                        onSelectTab = vm::selectTab,
                        onCloseTab = vm::closeTab,
                        onContentChange = vm::updateActiveTabContent,
                        modifier = Modifier.weight(1f)
                    )

                    BuildConsoleBar(
                        expanded = vm.consoleExpanded,
                        activeTab = vm.activeConsoleTab,
                        buildStatus = vm.buildStatus,
                        logs = vm.consoleLogs,
                        runs = vm.workflowRuns,
                        apks = vm.downloadedApks,
                        onToggleExpand = { vm.consoleExpanded = !vm.consoleExpanded },
                        onSelectTab = { vm.activeConsoleTab = it },
                        onClearLogs = vm::clearLogs,
                        onCancelBuild = vm::cancelActiveBuild,
                        onAiAnalyzeFailure = {
                            showAiAgent = true
                            vm.runAutonomousAgent("Analyze the build failure log and fix all errors completely.", includeError = true)
                        },
                        onDownloadRunApk = vm::downloadApkForRun,
                        onInstallApk = { apk ->
                            runCatching { context.startActivity(vm.workspace.createInstallIntent(apk.file)) }
                        }
                    )
                }
            }
        }
    }

    if (showCreateProject) {
        CreateProjectDialog(
            onDismiss = { showCreateProject = false },
            onConfirm = vm::createNewProject
        )
    }

    if (showSettings) {
        SettingsModal(
            current = vm.settings,
            onDismiss = { showSettings = false },
            onSave = vm::updateSettings,
            onExportKeystoreFile = vm::exportKeystoreFile,
            onOpenTerminalLogin = {
                vm.currentScreen = AppScreen.SETUP_TERMINAL
                vm.startGitHubChromeDeviceLogin()
            },
            onLogoutGitHub = vm::logoutGitHub
        )
    }

    if (showAiAgent) {
        val langOpt = AgentLanguagePack.byCode(vm.settings.agentLanguageCode)
        NativeAiAgentDialog(
            sessions = vm.chatSessions,
            activeChatId = vm.activeChatId,
            messages = vm.agentMessages,
            busy = vm.agentBusy,
            chatMode = vm.aiChatMode,
            agentMode = vm.settings.agentMode,
            agentLangLabel = langOpt.label,
            hasBuildError = vm.lastFailureLog.isNotBlank(),
            webSearchEnabled = vm.webSearchEnabled,
            liveTelemetry = vm.liveTelemetry,
            activeProjectName = vm.activeProject?.name ?: "MyApp",
            onToggleWebSearch = { vm.webSearchEnabled = it },
            onNewChat = vm::startNewChatSession,
            onSelectChat = vm::selectChatSession,
            onDeleteChat = vm::deleteChatSession,
            onSelectChatMode = { vm.aiChatMode = it },
            onSelectAgentMode = vm::setAgentMode,
            onRunPrompt = { prompt, incErr ->
                vm.runAutonomousAgent(prompt, incErr, triggerBuildAfter = (vm.aiChatMode == AiChatMode.AGENT))
            },
            onRunPromptWithIdentity = { prompt, appName, pkgName, logoUri ->
                vm.runPromptWithAppIdentity(prompt, appName, pkgName, logoUri)
            },
            onApplyPatches = { patches ->
                vm.applyPatchesDirectly(patches)
                showAiAgent = false
            },
            onDismiss = { showAiAgent = false }
        )
    }

    if (showNewFileDialog) {
        val baseRel = remember(targetFolderForNewNode, vm.activeProject) {
            val proj = vm.activeProject
            val tf = targetFolderForNewNode
            if (proj != null && tf != null && tf != proj) {
                tf.relativeTo(proj).path.replace("\\", "/").trim('/')
            } else ""
        }
        var newName by remember(baseRel) {
            mutableStateOf(if (baseRel.isBlank()) "app/src/main/java/NewFile.kt" else "")
        }
        var isDir by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {
                showNewFileDialog = false
                targetFolderForNewNode = null
            },
            containerColor = p.surface,
            title = {
                Column {
                    Text("Create File or Folder", color = p.textPrimary, fontWeight = FontWeight.Bold)
                    if (baseRel.isNotBlank()) {
                        Text("Inside: $baseRel/", color = p.primary, fontSize = 11.sp)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !isDir, onClick = { isDir = false }, label = { Text("File") })
                        FilterChip(selected = isDir, onClick = { isDir = true }, label = { Text("Folder") })
                    }
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text(if (baseRel.isBlank()) "Relative Path" else if (isDir) "Folder Name" else "File Name") },
                        placeholder = { Text(if (isDir) "e.g. components" else "e.g. Helper.kt", fontSize = 11.sp) },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        val trimmed = newName.trim().trimStart('/')
                        val fullRel = if (baseRel.isBlank()) trimmed else "$baseRel/$trimmed"
                        vm.createNewNode(fullRel, isDir)
                        showNewFileDialog = false
                        targetFolderForNewNode = null
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showNewFileDialog = false
                    targetFolderForNewNode = null
                }) { Text("Cancel") }
            }
        )
    }

    // Normal Mode Yes/No Confirmation Dialog
    if (vm.pendingNormalPatches.isNotEmpty()) {
        val fileNames = vm.pendingNormalPatches.joinToString("\n") { "- ${it.relativePath}" }
        AlertDialog(
            onDismissRequest = { vm.confirmNormalPatches(false) },
            containerColor = p.surface,
            title = { Text("Apply AI Agent Changes?", color = p.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = { Text("Normal Mode asks before modifying files:\n\n$fileNames", color = p.textPrimary, fontSize = 12.sp) },
            confirmButton = {
                Button(onClick = { vm.confirmNormalPatches(true) }, colors = ButtonDefaults.buttonColors(containerColor = p.success)) {
                    Text("Yes, Apply", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { vm.confirmNormalPatches(false) }) { Text("No, Cancel") }
            }
        )
    }

    if (showCloneAnyDialog) {
        CloneAnyRepoDialog(
            onDismiss = { showCloneAnyDialog = false },
            onClone = { url, autoBuild -> vm.cloneAnyRepoUrl(url, autoBuild) }
        )
    }

    if (showAiAppBuilder) {
        AiAppBuilderDialog(
            onDismiss = { showAiAppBuilder = false },
            onStartAiBuild = { prompt, name, pkg, minSdk, targetSdk, isFlutter, autoBuild, logoUri ->
                vm.startAiFullAppBuilder(prompt, name, pkg, minSdk, targetSdk, isFlutter, autoBuild, logoUri)
            }
        )
    }


    if (showOtaUpdateDialog) {
        OtaUpdateDialog(
            currentVersion = com.osstudio.tahir.engine.OsOtaUpdater.getInstalledVersionName(context),
            updateRepo = vm.settings.updateRepo,
            checking = vm.otaChecking,
            downloading = vm.otaDownloading,
            downloadProgress = vm.otaDownloadProgress,
            statusMessage = vm.otaStatusMessage,
            releaseInfo = vm.otaReleaseInfo,
            onCheckNow = vm::checkForOtaUpdate,
            onInstallUpdate = vm::downloadAndInstallOtaUpdate,
            onDismiss = { showOtaUpdateDialog = false }
        )
    }


    // Unified Target Repo Update + 6-Layer Encryption + Silent OTA Selector before Build
    if (vm.askSilentOtaBeforeBuild) {
        PreBuildEncryptionDialog(
            projectName = vm.activeProject?.name ?: "Project",
            isAndroidGradle = vm.projectType == ProjectType.ANDROID_GRADLE,
            githubRepos = vm.githubRepos,
            repoBusy = vm.repoBusy,
            onRefreshRepos = vm::fetchGitHubRepos,
            onDismiss = { vm.askSilentOtaBeforeBuild = false },
            onProceedBuild = vm::proceedBuildWithEncryptionAndOta
        )
    }

    // Publish OTA Release Update to Any GitHub Repo Dialog
    if (showPublishReleaseDialog) {
        val defaultRepo = "${vm.settings.githubUsername}/${vm.activeProject?.name ?: ""}"
        var targetRepo by remember { mutableStateOf(defaultRepo) }
        var tagVer by remember { mutableStateOf("v1.0.1") }
        var notes by remember { mutableStateOf("New update published via OS Studio") }
        AlertDialog(
            onDismissRequest = { showPublishReleaseDialog = false },
            containerColor = p.surface,
            title = { Text("Publish OTA Release Update", color = p.primary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = targetRepo, onValueChange = { targetRepo = it }, label = { Text("Target Repo (owner/repo)") }, singleLine = true)
                    OutlinedTextField(value = tagVer, onValueChange = { tagVer = it }, label = { Text("Release Version Tag") }, singleLine = true)
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Release Notes") }, maxLines = 3)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.publishUpdateToGitHubRepo(targetRepo.trim(), tagVer.trim(), notes.trim())
                        showPublishReleaseDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.success)
                ) { Text("Publish Update", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showPublishReleaseDialog = false }) { Text("Cancel") }
            }
        )
    }



    if (showGitHubPagesDialog) {
        GitHubPagesDeployDialog(
            projects = vm.projects,
            isBusy = vm.pagesDeployBusy,
            statusText = vm.pagesDeployStatus,
            liveUrl = vm.pagesLiveUrl,
            onDeploy = { repo, title, projDir, html, pwa ->
                vm.deployWebsiteToGitHubPages(repo, title, projDir, html, pwa)
            },
            onBuildWeb2Apk = { url, title ->
                showGitHubPagesDialog = false
                val safePkg = "com.osstudio." + title.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "webapp" }
                vm.createWebToApk(
                    url = url,
                    appName = title,
                    pkg = safePkg,
                    minSdk = 24,
                    targetSdk = 34,
                    permissions = listOf("android.permission.INTERNET"),
                    fullscreen = false,
                    pullToRefresh = true,
                    logoUri = null,
                    buildNow = false
                )
            },
            onDismiss = { showGitHubPagesDialog = false }
        )
    }

    if (showWebToApkDialog) {
        WebToApkDialog(
            onDismiss = { showWebToApkDialog = false },
            onCreate = { url, name, pkg, minSdk, targetSdk, perms, full, ref, logo, build ->
                vm.createWebToApk(url, name, pkg, minSdk, targetSdk, perms, full, ref, logo, build)
            }
        )
    }

    if (showRebrandKitDialog) {
        RebrandAndPlayStoreDialog(
            projectName = vm.activeProject?.name ?: "MyApp",
            onDismiss = { showRebrandKitDialog = false },
            onApplyRebrand = vm::applyQuickRebrand,
            onGenerateStoreKit = vm::generatePlayStoreKitForActive
        )
    }


    if (showSecurityScanner) {
        SecurityScannerDialog(
            findings = vm.scanFindings,
            onRescan = vm::runSecurityAndCrashScan,
            onAutoFixPermissions = vm::autoFixScannedPermissions,
            onAiFixAll = { prompt ->
                showAiAgent = true
                vm.runAutonomousAgent(prompt, includeError = false)
            },
            onDismiss = { showSecurityScanner = false }
        )
    }

    if (showSplashStudio) {
        SplashIconStudioDialog(
            projectName = vm.activeProject?.name ?: "MyApp",
            onDismiss = { showSplashStudio = false },
            onGenerate = vm::applySplashAndIconStudio
        )
    }


    if (showHtmlToApkDialog) {
        HtmlToApkDialog(
            onDismiss = { showHtmlToApkDialog = false },
            onCreate = { html, name, pkg, minSdk, targetSdk, perms, full, logo, build ->
                vm.createHtmlToApk(html, name, pkg, minSdk, targetSdk, perms, full, logo, build)
            }
        )
    }

    if (vm.showBuildAnimation) {
        LiveBuildAnimationOverlay(
            projectName = vm.activeProject?.name ?: "OS Studio Project",
            buildStatus = vm.buildStatus,
            statusSubtitle = vm.buildAnimationSubtitle,
            isAiBuilding = vm.isAiGeneratingProject,
            onMinimize = { vm.showBuildAnimation = false },
            onCancel = {
                vm.cancelActiveBuild()
                vm.showBuildAnimation = false
            }
        )
    }

    if (showLaunchSplash) {
        OsBlossomSplashScreen(
            onFinished = { showLaunchSplash = false }
        )
    }

    }
}
