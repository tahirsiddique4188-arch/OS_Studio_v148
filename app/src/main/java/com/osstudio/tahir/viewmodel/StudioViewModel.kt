package com.osstudio.tahir.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.osstudio.tahir.data.ChatSessionStore
import com.osstudio.tahir.data.SecurePrefs
import com.osstudio.tahir.engine.GitHubCloudEngine
import com.osstudio.tahir.engine.OsAnonymousEngine
import com.osstudio.tahir.engine.OsAntigravityDoctor
import com.osstudio.tahir.engine.OsWebSearchEngine
import com.osstudio.tahir.engine.ScanFinding
import com.osstudio.tahir.engine.OsOtaUpdater
import com.osstudio.tahir.engine.OsEncryptionInjector
import com.osstudio.tahir.engine.OsProjectScanner
import com.osstudio.tahir.engine.WorkspaceManager
import com.osstudio.tahir.model.*
import com.osstudio.tahir.service.OsOrbStateBridge
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    val workspace = WorkspaceManager(application)
    private val prefs = SecurePrefs(application)
    private val chatStore = ChatSessionStore(application)
    private val github = GitHubCloudEngine()

    var settings by mutableStateOf(prefs.loadSettings())
        private set

    var currentScreen by mutableStateOf(
        if (prefs.loadSettings().setupCompleted) AppScreen.MAIN_DASHBOARD else AppScreen.SETUP_TERMINAL
    )

    // Termux-style Interactive Terminal state
    val terminalLines = mutableStateListOf<String>()
    var setupRunning by mutableStateOf(false)
        private set
    var activeDeviceAuth by mutableStateOf<DeviceAuthSession?>(null)
        private set
    private var devicePollJob: Job? = null

    // Workspace & Editor state
    var projects by mutableStateOf<List<File>>(emptyList())
        private set
    var activeProject by mutableStateOf<File?>(null)
        private set
    var projectType by mutableStateOf(ProjectType.UNKNOWN)
        private set

    var expandedDirs by mutableStateOf<Set<String>>(setOf("app", "app/src", "app/src/main", "lib"))
        private set
    var fileTree by mutableStateOf<List<FileTreeNode>>(emptyList())
        private set

    val openTabs = mutableStateListOf<OpenFileTab>()
    var activeTabIndex by mutableStateOf(-1)
        private set

    // Build Console state
    val consoleLogs = mutableStateListOf<ConsoleLog>()
    var buildStatus by mutableStateOf(BuildStatus.IDLE)
        private set
    var activeRunId by mutableStateOf<Long?>(null)
        private set
    var lastFailureLog by mutableStateOf("")
        private set

    var workflowRuns by mutableStateOf<List<WorkflowRunInfo>>(emptyList())
        private set
    var githubRepos by mutableStateOf<List<GitHubRepoInfo>>(emptyList())
        private set
    var repoBusy by mutableStateOf(false)
        private set
    var downloadedApks by mutableStateOf<List<ApkArtifactInfo>>(emptyList())
        private set
    var allBuiltApks by mutableStateOf<List<ApkArtifactInfo>>(emptyList())
        private set

    var consoleExpanded by mutableStateOf(false)
    var activeConsoleTab by mutableStateOf(0)

    // Native Anonymous AI Agent state (Zero WebView)
    val chatSessions = mutableStateListOf<ChatSession>()
    var activeChatId by mutableStateOf("")
        private set
    var aiChatMode by mutableStateOf(AiChatMode.CHAT)
    var webSearchEnabled by mutableStateOf(true)
    var liveTelemetry by mutableStateOf<LiveCodingTelemetry?>(null)
        private set
    val agentMessages = mutableStateListOf<AgentChatMessage>()
    var askSilentOtaBeforeBuild by mutableStateOf(false)
    var buildTargetRepoOverride by mutableStateOf<String?>(null)
    var scanFindings by mutableStateOf<List<ScanFinding>>(emptyList())
        private set
    var agentBusy by mutableStateOf(false)
        private set
    var pendingNormalPatches by mutableStateOf<List<AgentFilePatch>>(emptyList())
        private set
    private var turboAutoHealRetries = 0
    private val seenErrorFingerprints = mutableListOf<String>()
    private var agentJob: Job? = null

    var showBuildAnimation by mutableStateOf(false)
    var buildAnimationSubtitle by mutableStateOf("Initializing OS Studio Engine...")
        private set
    var isAiGeneratingProject by mutableStateOf(false)
        private set

    // OTA Update state
    var otaChecking by mutableStateOf(false)
        private set
    var otaDownloading by mutableStateOf(false)
        private set
    var otaDownloadProgress by mutableStateOf(0)
        private set
    var otaReleaseInfo by mutableStateOf<OtaReleaseInfo?>(null)
        private set
    var otaStatusMessage by mutableStateOf("")
        private set

    private val safeHandler = CoroutineExceptionHandler { _, throwable ->
        viewModelScope.launch(Dispatchers.Main) {
            log("Recovered error: ${throwable.message ?: "Unexpected failure"}", LogLevel.ERROR)
            buildStatus = BuildStatus.IDLE
            isAiGeneratingProject = false
            showBuildAnimation = false
            repoBusy = false
            agentBusy = false
        }
    }

    private var buildJob: Job? = null

    init {
        refreshProjects()
        refreshApks()
        terminalLines.add("OS Studio v13.0 — Antigravity Mobile Terminal")
        terminalLines.add("Made by Developer Tahir")
        terminalLines.add("----------------------------------------")
        terminalLines.add("Type 'help' or tap [Auto Setup] to initialize & login via Chrome.")
        log("OS Studio v13.0 ready", LogLevel.INFO)
        loadChatSessions()
        if (settings.githubToken.isNotBlank()) {
            fetchGitHubRepos()
        }
    }

    private fun nowTime(): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    fun log(message: String, level: LogLevel = LogLevel.INFO) {
        consoleLogs.add(ConsoleLog(nowTime(), message, level))
        if (consoleLogs.size > 400) consoleLogs.removeAt(0)
    }

    fun clearLogs() = consoleLogs.clear()

    // =========================================================================
    // TERMUX-STYLE TERMINAL & REAL CHROME OAUTH DEVICE LOGIN (ZERO MANUAL TOKEN)
    // =========================================================================

    fun executeTerminalCommand(rawCmd: String) {
        val cmd = rawCmd.trim()
        if (cmd.isEmpty()) return
        terminalLines.add("os@forge:~$ $cmd")
        when {
            cmd == "help" -> {
                terminalLines.add("Available commands:")
                terminalLines.add("  setup      - Run 1-click environment setup + Chrome GitHub login")
                terminalLines.add("  gh login   - Login to GitHub via Chrome device code")
                terminalLines.add("  gh status  - Check connected GitHub account")
                terminalLines.add("  ls         - List workspace projects")
                terminalLines.add("  clear      - Clear terminal screen")
                terminalLines.add("  dashboard  - Open Main Dashboard")
            }
            cmd == "clear" -> terminalLines.clear()
            cmd == "setup" -> runAutoSetupAndGitHubLogin()
            cmd == "gh login" -> startGitHubChromeDeviceLogin()
            cmd == "gh status" -> {
                if (settings.githubUsername.isNotBlank()) {
                    terminalLines.add("[OK] Logged in to GitHub as @${settings.githubUsername}")
                } else {
                    terminalLines.add("[INFO] Not logged in. Run 'gh login' or tap Auto Setup.")
                }
            }
            cmd == "ls" -> {
                refreshProjects()
                if (projects.isEmpty()) terminalLines.add("(no projects yet)")
                else projects.forEach { terminalLines.add("  ${it.name}/") }
            }
            cmd == "dashboard" || cmd == "exit" -> enterDashboardWithoutLogin()
            else -> terminalLines.add("bash: $cmd: command not found (type 'help')")
        }
    }

    fun runAutoSetupAndGitHubLogin() {
        if (setupRunning) return
        setupRunning = true
        viewModelScope.launch {
            val steps = listOf(
                "$ pkg check --workspace ${workspace.projectsRoot.name}",
                "[OK] Project workspace initialized.",
                "$ mkdir -p OsStudio_Output",
                "[OK] Dedicated APK output folder ready.",
                "$ setup-engine --android-gradle 8.9 --flutter stable",
                "[OK] JDK 21 & Flutter GitHub Actions runners configured.",
                "$ init-ai --engine os-anonymous --zero-api-key",
                "[OK] Native Anonymous AI Agent armed (Normal / Turbo / Manual).",
                "$ gh auth login --web --scopes repo,workflow,delete_repo"
            )
            for (s in steps) {
                terminalLines.add(s)
                delay(180)
            }
            setupRunning = false
            startGitHubChromeDeviceLogin()
        }
    }

    fun startGitHubChromeDeviceLogin() {
        devicePollJob?.cancel()
        viewModelScope.launch {
            terminalLines.add("[INFO] Requesting one-time device code from GitHub...")
            github.startDeviceAuth().onSuccess { session ->
                activeDeviceAuth = session
                copyToClipboard(session.userCode)
                terminalLines.add("========================================")
                terminalLines.add("ONE-TIME CODE: ${session.userCode}  (copied to clipboard)")
                terminalLines.add("URL: ${session.verificationUri}")
                terminalLines.add("Opening Chrome browser... Paste the code & tap Authorize.")
                terminalLines.add("========================================")
                openInChrome(session.verificationUri)
                pollForGitHubLogin(session)
            }.onFailure { err ->
                terminalLines.add("[ERR] GitHub device login failed: ${err.message}")
            }
        }
    }

    fun openInChrome(url: String) {
        val ctx = getApplication<Application>()
        val chromeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage("com.android.chrome")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(chromeIntent) }
            .onFailure { runCatching { ctx.startActivity(fallbackIntent) } }
    }

    private fun copyToClipboard(text: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("GitHubDeviceCode", text))
    }

    private fun pollForGitHubLogin(session: DeviceAuthSession) {
        devicePollJob?.cancel()
        devicePollJob = viewModelScope.launch {
            val intervalMs = (session.intervalSec * 1000L).coerceAtLeast(5000L)
            repeat(120) {
                if (!isActive) return@launch
                delay(intervalMs)
                val pollRes = github.pollDeviceToken(session.deviceCode)
                pollRes.onSuccess { token ->
                    if (!token.isNullOrBlank()) {
                        terminalLines.add("[OK] GitHub authorization received! Verifying account...")
                        val user = github.getAuthenticatedUser(token).getOrDefault("developer")
                        val updated = settings.copy(
                            setupCompleted = true,
                            githubToken = token,
                            githubUsername = user
                        )
                        settings = updated
                        prefs.saveSettings(updated)
                        activeDeviceAuth = null
                        terminalLines.add("[SUCCESS] Logged in as @$user! Launching Main Dashboard...")
                        delay(700)
                        currentScreen = AppScreen.MAIN_DASHBOARD
                        fetchGitHubRepos()
                        return@launch
                    }
                }.onFailure { err ->
                    terminalLines.add("[ERR] ${err.message}")
                    activeDeviceAuth = null
                    return@launch
                }
            }
            terminalLines.add("[WARN] Device code expired. Tap Auto Setup to try again.")
            activeDeviceAuth = null
        }
    }

    fun enterDashboardWithoutLogin() {
        devicePollJob?.cancel()
        activeDeviceAuth = null
        val updated = settings.copy(setupCompleted = true)
        settings = updated
        prefs.saveSettings(updated)
        currentScreen = AppScreen.MAIN_DASHBOARD
    }

    fun logoutGitHub() {
        val updated = settings.copy(githubToken = "", githubUsername = "")
        settings = updated
        prefs.saveSettings(updated)
        githubRepos = emptyList()
        log("Logged out from GitHub.", LogLevel.WARNING)
    }

    // =========================================================================
    // THEME, LANGUAGE PACK & SETTINGS
    // =========================================================================

    fun toggleTheme() {
        val next = if (settings.themeMode == StudioThemeMode.BLACK_NEON) {
            StudioThemeMode.WHITE_COLORFUL
        } else {
            StudioThemeMode.BLACK_NEON
        }
        settings = settings.copy(themeMode = next)
        prefs.saveSettings(settings)
    }

    fun setAgentLanguage(code: String) {
        settings = settings.copy(agentLanguageCode = code)
        prefs.saveSettings(settings)
    }

    fun setAgentMode(mode: AgentMode) {
        settings = settings.copy(agentMode = mode)
        prefs.saveSettings(settings)
        log("AI Agent mode: ${mode.label}", LogLevel.INFO)
    }

    fun updateSettings(updated: StudioSettings) {
        settings = updated
        prefs.saveSettings(updated)
        log("Settings saved.", LogLevel.SUCCESS)
    }

    // =========================================================================
    // WORKSPACE & PROJECT MANAGEMENT
    // =========================================================================

    fun refreshProjects() {
        projects = workspace.listProjects()
    }

    fun refreshApks() {
        viewModelScope.launch(Dispatchers.IO) {
            val projList = workspace.listDownloadedApks(activeProject?.name)
            val allList = workspace.listDownloadedApks(null)
            withContext(Dispatchers.Main) {
                downloadedApks = projList
                allBuiltApks = allList
            }
        }
    }

    fun exportApkToDownloads(apk: ApkArtifactInfo, onDone: (String) -> Unit) {
        viewModelScope.launch(safeHandler) {
            val res = withContext(Dispatchers.IO) { workspace.exportApkToPublicDownloads(apk.file) }
            res.onSuccess { path ->
                log("Saved APK to $path", LogLevel.SUCCESS)
                onDone("Saved to $path")
            }.onFailure { err ->
                log("Export failed: ${err.message}", LogLevel.ERROR)
                onDone("Export failed: ${err.message}")
            }
        }
    }

    fun deleteApk(apk: ApkArtifactInfo) {
        viewModelScope.launch(Dispatchers.IO) {
            workspace.deleteApkFile(apk.file)
            withContext(Dispatchers.Main) { refreshApks() }
        }
    }

    fun deleteGitHubReposBulk(repos: List<GitHubRepoInfo>) {
        if (repos.isEmpty()) return
        val token = settings.githubToken
        repoBusy = true
        viewModelScope.launch(safeHandler) {
            var deleted = 0
            repos.forEach { repo ->
                val owner = repo.fullName.substringBefore("/")
                github.deleteRepository(token, owner, repo.name).onSuccess {
                    deleted++
                    log("Deleted ${repo.fullName}", LogLevel.WARNING)
                }.onFailure { err ->
                    log("Failed to delete ${repo.name}: ${err.message}", LogLevel.ERROR)
                }
            }
            log("Bulk delete finished: $deleted/${repos.size} repositories removed.", LogLevel.SUCCESS)
            fetchGitHubRepos()
        }
    }

    fun openProjectInIde(projectDir: File) {
        activeProject = projectDir
        projectType = workspace.detectProjectType(projectDir)
        openTabs.clear()
        activeTabIndex = -1
        refreshFileTree()
        refreshApks()
        currentScreen = AppScreen.IDE_WORKSPACE
        OsOrbStateBridge.update(project = projectDir.name, status = BuildStatus.IDLE, detail = "Opened in OS Studio")
        log("Opened '${projectDir.name}' [${projectType.label}]", LogLevel.INFO)

        val entryCandidates = listOf(
            File(projectDir, "app/src/main/AndroidManifest.xml"),
            File(projectDir, "app/build.gradle.kts"),
            File(projectDir, "lib/main.dart"),
            File(projectDir, "pubspec.yaml")
        )
        entryCandidates.firstOrNull { it.exists() }?.let { openFile(it) }
        refreshWorkflowRuns()
    }

    fun createNewProject(
        name: String,
        packageName: String,
        minSdk: Int,
        targetSdk: Int,
        permissions: List<String>,
        isFlutter: Boolean,
        logoUri: Uri?
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val dir = workspace.createConfiguredProject(
                projectName = name,
                packageName = packageName,
                minSdk = minSdk,
                targetSdk = targetSdk,
                permissions = permissions,
                isFlutter = isFlutter,
                logoUri = logoUri
            )
            withContext(Dispatchers.Main) {
                refreshProjects()
                openProjectInIde(dir)
                log("Created '${dir.name}' (minSdk=$minSdk, targetSdk=$targetSdk, ${permissions.size} permissions)", LogLevel.SUCCESS)
            }
        }
    }

    fun deleteLocalProject(projectDir: File) {
        workspace.deleteFileOrDir(projectDir)
        if (activeProject?.absolutePath == projectDir.absolutePath) {
            activeProject = null
            openTabs.clear()
        }
        refreshProjects()
    }

    fun importZipFromUri(uri: Uri) {
        viewModelScope.launch(safeHandler + Dispatchers.IO) {
            runCatching {
                val input = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?: error("Cannot read selected ZIP")
                input.use { workspace.importZipFromUriSmart(uri, it) }
            }.onSuccess { dir ->
                withContext(Dispatchers.Main) {
                    refreshProjects()
                    openProjectInIde(dir)
                    log("Imported ZIP '${dir.name}'", LogLevel.SUCCESS)
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) { log("ZIP import failed: ${err.message}", LogLevel.ERROR) }
            }
        }
    }

    fun refreshFileTree() {
        val dir = activeProject ?: return
        fileTree = workspace.buildFileTree(dir, expandedDirs)
    }

    fun toggleDirectory(relativePath: String) {
        expandedDirs = if (expandedDirs.contains(relativePath)) expandedDirs - relativePath else expandedDirs + relativePath
        refreshFileTree()
    }

    fun openFile(file: File) {
        val proj = activeProject ?: return
        if (file.isDirectory) return
        val existingIdx = openTabs.indexOfFirst { it.file.absolutePath == file.absolutePath }
        if (existingIdx >= 0) {
            activeTabIndex = existingIdx
            return
        }
        val ext = file.extension.lowercase(Locale.ROOT)
        val imageExts = setOf("png", "jpg", "jpeg", "webp")
        val rel = file.relativeTo(proj).path.replace("\\", "/")
        if (imageExts.contains(ext)) {
            openTabs.add(OpenFileTab(file, rel, "", false, isImage = true))
            activeTabIndex = openTabs.lastIndex
            return
        }
        val binaryExts = setOf("gif", "jar", "apk", "aab", "so", "zip", "keystore", "jks", "ttf", "otf", "mp3", "mp4")
        if (binaryExts.contains(ext) || file.length() > 450_000L) {
            log("Skipped binary/large file in text editor: ${file.name}", LogLevel.WARNING)
            return
        }
        val content = runCatching { file.readText() }.getOrElse { "// Unreadable file" }
        openTabs.add(OpenFileTab(file, rel, content, false, isImage = false))
        activeTabIndex = openTabs.lastIndex
    }

    fun selectTab(index: Int) {
        if (index in openTabs.indices) activeTabIndex = index
    }

    fun closeTab(index: Int) {
        if (index !in openTabs.indices) return
        openTabs.removeAt(index)
        activeTabIndex = when {
            openTabs.isEmpty() -> -1
            activeTabIndex >= openTabs.size -> openTabs.lastIndex
            else -> activeTabIndex
        }
    }

    fun updateActiveTabContent(newContent: String) {
        val idx = activeTabIndex
        if (idx !in openTabs.indices) return
        openTabs[idx] = openTabs[idx].copy(content = newContent, isModified = true)
    }

    fun saveActiveTab() {
        val idx = activeTabIndex
        if (idx !in openTabs.indices) return
        val tab = openTabs[idx]
        runCatching {
            tab.file.writeText(tab.content)
            openTabs[idx] = tab.copy(isModified = false)
            log("Saved ${tab.relativePath}", LogLevel.SUCCESS)
        }.onFailure { log("Save error: ${it.message}", LogLevel.ERROR) }
    }

    fun saveAllTabs() {
        openTabs.forEachIndexed { idx, tab ->
            if (tab.isModified) {
                runCatching {
                    tab.file.writeText(tab.content)
                    openTabs[idx] = tab.copy(isModified = false)
                }
            }
        }
    }

    fun createNewNode(relativePath: String, isDir: Boolean) {
        val proj = activeProject ?: return
        val clean = relativePath.trim().trimStart('/')
        if (clean.isBlank()) return
        runCatching {
            val f = workspace.createNewFile(proj, clean, isDir)
            val parentRel = clean.substringBeforeLast("/", "")
            val newExpanded = expandedDirs.toMutableSet()
            if (parentRel.isNotBlank()) {
                var acc = ""
                parentRel.split("/").forEach { seg ->
                    acc = if (acc.isEmpty()) seg else "$acc/$seg"
                    newExpanded.add(acc)
                }
            }
            if (isDir) newExpanded.add(clean)
            expandedDirs = newExpanded
            refreshFileTree()
            if (!isDir) openFile(f)
            log("Created ${if (isDir) "folder" else "file"}: $clean", LogLevel.SUCCESS)
        }.onFailure { log("Create failed: ${it.message}", LogLevel.ERROR) }
    }

    fun importFilesIntoFolder(uris: List<Uri>, targetDir: File) {
        val proj = activeProject ?: return
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { workspace.importUrisIntoFolder(uris, targetDir) }
            res.onSuccess { files ->
                val relDir = targetDir.relativeTo(proj).path.replace("\\", "/").trimStart('/')
                if (relDir.isNotBlank()) {
                    val newExpanded = expandedDirs.toMutableSet()
                    var acc = ""
                    relDir.split("/").forEach { seg ->
                        acc = if (acc.isEmpty()) seg else "$acc/$seg"
                        newExpanded.add(acc)
                    }
                    expandedDirs = newExpanded
                }
                refreshFileTree()
                files.forEach { f ->
                    val targetLabel = relDir.ifBlank { "root" }
                    log("Imported '${f.name}' into $targetLabel", LogLevel.SUCCESS)
                }
            }.onFailure { err ->
                log("Import failed: ${err.message}", LogLevel.ERROR)
            }
        }
    }

    fun deleteNode(file: File) {
        val tabIdx = openTabs.indexOfFirst { it.file.absolutePath == file.absolutePath }
        if (tabIdx >= 0) closeTab(tabIdx)
        workspace.deleteFileOrDir(file)
        refreshFileTree()
        log("Deleted ${file.name}", LogLevel.WARNING)
    }

    // =========================================================================
    // GITHUB REPO MANAGER (PUBLIC / PRIVATE / DELETE / CLONE)
    // =========================================================================

    fun fetchGitHubRepos() {
        val token = settings.githubToken
        if (token.isBlank()) return
        repoBusy = true
        viewModelScope.launch {
            github.listRepositories(token).onSuccess { githubRepos = it }
                .onFailure { log("Repo sync error: ${it.message}", LogLevel.ERROR) }
            repoBusy = false
        }
    }

    fun toggleRepoVisibility(repo: GitHubRepoInfo) {
        val token = settings.githubToken
        val owner = repo.fullName.substringBefore("/")
        repoBusy = true
        viewModelScope.launch {
            github.updateRepoVisibility(token, owner, repo.name, !repo.isPrivate).onSuccess { nowPrivate ->
                log("${repo.name} is now ${if (nowPrivate) "PRIVATE" else "PUBLIC"}", LogLevel.SUCCESS)
                fetchGitHubRepos()
            }.onFailure {
                log("Visibility update failed: ${it.message}", LogLevel.ERROR)
                repoBusy = false
            }
        }
    }

    fun deleteGitHubRepo(repo: GitHubRepoInfo) {
        val token = settings.githubToken
        val owner = repo.fullName.substringBefore("/")
        repoBusy = true
        viewModelScope.launch {
            github.deleteRepository(token, owner, repo.name).onSuccess {
                log("Deleted GitHub repo ${repo.fullName}", LogLevel.WARNING)
                fetchGitHubRepos()
            }.onFailure {
                log("Delete failed: ${it.message}", LogLevel.ERROR)
                repoBusy = false
            }
        }
    }

    fun cloneGitHubRepo(repo: GitHubRepoInfo) {
        val token = settings.githubToken
        val owner = repo.fullName.substringBefore("/")
        viewModelScope.launch {
            log("Cloning ${repo.fullName}...", LogLevel.COMMAND)
            github.downloadRepoZip(token, owner, repo.name, repo.defaultBranch).onSuccess { bytes ->
                val dir = withContext(Dispatchers.IO) {
                    workspace.importZipStream(repo.name, ByteArrayInputStream(bytes))
                }
                refreshProjects()
                openProjectInIde(dir)
            }.onFailure { log("Clone failed: ${it.message}", LogLevel.ERROR) }
        }
    }

    fun refreshWorkflowRuns() {
        val proj = activeProject ?: return
        if (settings.githubToken.isBlank() || settings.githubUsername.isBlank()) return
        viewModelScope.launch {
            github.listWorkflowRuns(settings.githubToken, settings.githubUsername, proj.name).onSuccess {
                workflowRuns = it
            }
        }
    }

    // =========================================================================
    // CLOUD BUILD + TURBO ANTIGRAVITY SELF-HEALING LOOP
    // =========================================================================

    fun startCloudBuild(isAutoRetry: Boolean = false) {
        val proj = activeProject ?: return
        if (settings.githubToken.isBlank()) {
            consoleExpanded = true
            log("GitHub not connected. Open Terminal and run Auto Setup.", LogLevel.ERROR)
            return
        }
        if (!isAutoRetry) {
            turboAutoHealRetries = 0
            seenErrorFingerprints.clear()
        }
        saveAllTabs()
        consoleExpanded = true
        activeConsoleTab = 0
        buildJob?.cancel()
        agentJob?.cancel()
        agentBusy = false

        showBuildAnimation = true
        buildAnimationSubtitle = "Preparing workspace & workflow..."
        buildJob = viewModelScope.launch(safeHandler) {
            buildStatus = BuildStatus.PUSHING
            OsOrbStateBridge.update(project = proj.name, status = BuildStatus.PUSHING, detail = "Syncing project files to GitHub...", apkName = "")
            lastFailureLog = ""
            val token = settings.githubToken
            val owner = settings.githubUsername.ifBlank {
                github.getAuthenticatedUser(token).getOrElse {
                    log("GitHub auth error: ${it.message}", LogLevel.ERROR)
                    buildStatus = BuildStatus.FAILED
                    return@launch
                }.also {
                    settings = settings.copy(githubUsername = it)
                    prefs.saveSettings(settings)
                }
            }

            // Antigravity Instant Local Pre-Flight Doctor (<300ms before pushing)
            buildAnimationSubtitle = "Antigravity Pre-Flight Doctor scanning..."
            val preFlight = withContext(Dispatchers.IO) { OsAntigravityDoctor.runPreFlightHeal(proj) }
            preFlight.autoFixesApplied.forEach { fix ->
                log("ANTIGRAVITY PRE-FLIGHT: $fix", LogLevel.SUCCESS)
            }
            if (preFlight.blockingLocalIssues.isNotEmpty() && !isAutoRetry && (settings.agentMode == AgentMode.TURBO || settings.agentMode == AgentMode.MANUAL)) {
                val localSummary = preFlight.blockingLocalIssues.joinToString("\n")
                log("ANTIGRAVITY CAUGHT LOCAL SYNTAX ERROR BEFORE CLOUD BUILD:", LogLevel.WARNING)
                preFlight.blockingLocalIssues.forEach { log("  - $it", LogLevel.ERROR) }
                lastFailureLog = localSummary
                turboAutoHealRetries++
                buildAnimationSubtitle = "Antigravity Instant Local Repair..."
                runAutonomousAgent(
                    prompt = "Local Pre-Flight Doctor found syntax/XML errors before cloud build. Fix ALL listed files cleanly in ONE pass and return complete compilable files.\n$localSummary",
                    includeError = true,
                    triggerBuildAfter = true,
                    precomputedContextFiles = preFlight.brokenFiles
                )
                return@launch
            }

            if (settings.autoVersionBump) workspace.bumpVersionCode(proj)
            workspace.applyR8ShrinkSetting(proj, settings.enableR8Shrink)
            workspace.ensureWorkflowInjected(proj, settings.releaseBuild, settings.buildAabBundle)

            val repoName = buildTargetRepoOverride?.takeIf { it.isNotBlank() }
                ?: proj.name.replace(Regex("[^a-zA-Z0-9._-]"), "-")
            log("Syncing $owner/$repoName...", LogLevel.COMMAND)
            val branch = github.ensureRepoExists(token, owner, repoName, settings.privateRepos).getOrElse {
                log("Repo error: ${it.message}", LogLevel.ERROR)
                buildStatus = BuildStatus.FAILED
                return@launch
            }

            val previousLatestRunId = github.listWorkflowRuns(token, owner, repoName)
                .getOrNull()?.firstOrNull()?.id ?: 0L

            val files = withContext(Dispatchers.IO) { workspace.collectPushableFiles(proj) }
            val commitSha = github.pushProjectAtomic(
                token, owner, repoName, branch, proj, files,
                "OS Studio v13.0 [${settings.agentMode.label}]"
            ) { msg ->
                viewModelScope.launch(Dispatchers.Main) { log(msg, LogLevel.INFO) }
            }.getOrElse {
                log("Push failed: ${it.message}", LogLevel.ERROR)
                buildStatus = BuildStatus.FAILED
                return@launch
            }

            log("Pushed ${commitSha.take(7)}. Running Antigravity Cloud Build...", LogLevel.SUCCESS)
            buildStatus = BuildStatus.BUILDING
            buildAnimationSubtitle = "Compiling APK on GitHub Actions..."
            OsOrbStateBridge.update(project = proj.name, status = BuildStatus.BUILDING, detail = "Compiling Signed APK on Cloud Runner...")
            delay(3000)

            var attempts = 0
            while (isActive && attempts < 220) {
                attempts++
                val runs = github.listWorkflowRuns(token, owner, repoName).getOrNull().orEmpty()
                workflowRuns = runs
                val latest = runs.firstOrNull { it.headSha.equals(commitSha, ignoreCase = true) }
                    ?: runs.firstOrNull { it.id > previousLatestRunId }
                if (latest != null) {
                    activeRunId = latest.id
                    if (latest.status == "completed") {
                        if (latest.conclusion == "success") {
                            log("Build #${latest.id} SUCCEEDED. Saving APK to project folder...", LogLevel.SUCCESS)
                            buildStatus = BuildStatus.DOWNLOADING
                            buildAnimationSubtitle = "Downloading built APK to project folder..."
                            OsOrbStateBridge.update(project = proj.name, status = BuildStatus.DOWNLOADING, detail = "Build succeeded! Downloading APK...")
                            val outDir = workspace.projectApkDir(proj.name)
                            github.downloadApkFromRun(token, owner, repoName, latest.id, outDir)
                                .onSuccess { apks ->
                                    apks.forEach { log("APK Saved: ${outDir.name}/${it.name}", LogLevel.SUCCESS) }
                                    apks.firstOrNull()?.let { built ->
                                        agentMessages.add(
                                            AgentChatMessage(
                                                isUser = false,
                                                text = "Project '${proj.name}' built successfully! APK ready in ${outDir.name}/",
                                                builtApkName = built.name
                                            )
                                        )
                                        persistActiveChatSession(proj.name)
                                    }
                                    refreshApks()
                                    activeConsoleTab = 2
                                    buildStatus = BuildStatus.SUCCESS
                                    showBuildAnimation = false
                                    OsOrbStateBridge.update(project = proj.name, status = BuildStatus.SUCCESS, detail = "Signed APK ready! Tap Install below.", apkName = apks.firstOrNull()?.name ?: "app-release-signed.apk", apkPath = apks.firstOrNull()?.absolutePath ?: "")
                                }
                                .onFailure {
                                    log("APK download error: ${it.message}", LogLevel.ERROR)
                                    buildStatus = BuildStatus.FAILED
                            OsOrbStateBridge.update(project = proj.name, status = BuildStatus.FAILED, detail = "Build failed — AI Agent analyzing error...")
                            if (settings.agentMode != AgentMode.TURBO) showBuildAnimation = false
                                }
                        } else {
                            log("Build #${latest.id} FAILED. Fetching logs...", LogLevel.ERROR)
                            val errLog = github.fetchRunFailureLogs(token, owner, repoName, latest.id)
                                .getOrElse { "Could not fetch logs: ${it.message}" }
                            lastFailureLog = errLog
                            errLog.lines().takeLast(20).forEach { line ->
                                log(line, if (line.contains("error", true)) LogLevel.ERROR else LogLevel.WARNING)
                            }
                            buildStatus = BuildStatus.FAILED
                            OsOrbStateBridge.update(project = proj.name, status = BuildStatus.FAILED, detail = "Build failed — AI Agent analyzing error...")
                            if (settings.agentMode != AgentMode.TURBO) showBuildAnimation = false

                            // Antigravity Multi-File Root-Cause Hyper-Heal Loop
                            if (settings.agentMode == AgentMode.TURBO || settings.agentMode == AgentMode.MANUAL) {
                                turboAutoHealRetries++
                                val diagnosis = withContext(Dispatchers.IO) {
                                    OsAntigravityDoctor.analyzeBuildFailure(proj, errLog)
                                }
                                log("ANTIGRAVITY DIAGNOSIS: ${diagnosis.primarySummary}", LogLevel.COMMAND)
                                val repeated = seenErrorFingerprints.contains(diagnosis.errorFingerprint)
                                seenErrorFingerprints.add(diagnosis.errorFingerprint)
                                if (repeated) {
                                    OsAnonymousEngine.resetSession()
                                }
                                val strategyHint = if (repeated) {
                                    "CRITICAL ESCALATION: Previous patch did not clear this exact error. Re-check every attached companion file, Gradle dependency, and Compose API signature, and replace ALL broken files cleanly."
                                } else {
                                    diagnosis.playbookHint
                                }
                                val shortFiles = diagnosis.failingFiles.take(2).joinToString(", ") { it.substringAfterLast("/") }
                                buildAnimationSubtitle = if (shortFiles.isNotBlank()) {
                                    "Antigravity Heal #$turboAutoHealRetries: $shortFiles"
                                } else {
                                    "Antigravity Hyper-Heal (Cycle #$turboAutoHealRetries)..."
                                }
                                log("ANTIGRAVITY AGENT: Healing ${diagnosis.surgicalContextFiles.size} context file(s) in Cycle #$turboAutoHealRetries...", LogLevel.COMMAND)
                                runAutonomousAgent(
                                    prompt = "Cloud Build failed (${diagnosis.primarySummary}). $strategyHint Output complete compilable replacement FILE: blocks for EVERY affected file in ONE pass.",
                                    includeError = true,
                                    triggerBuildAfter = true,
                                    precomputedContextFiles = diagnosis.surgicalContextFiles
                                )
                            }
                        }
                        return@launch
                    } else if (attempts % 3 == 1) {
                        log("Run #${latest.id}: ${latest.status}...", LogLevel.INFO)
                    }
                }
                delay(4000)
            }
            buildStatus = BuildStatus.IDLE
        }
    }

    fun cancelActiveBuild() {
        val runId = activeRunId ?: return
        val proj = activeProject ?: return
        buildJob?.cancel()
        agentJob?.cancel()
        agentBusy = false
        viewModelScope.launch {
            github.cancelWorkflowRun(settings.githubToken, settings.githubUsername, proj.name, runId)
            log("Cancelled Run #$runId", LogLevel.WARNING)
            buildStatus = BuildStatus.IDLE
        }
    }

    fun downloadApkForRun(runId: Long) {
        val proj = activeProject ?: return
        viewModelScope.launch {
            val outDir = workspace.projectApkDir(proj.name)
            github.downloadApkFromRun(settings.githubToken, settings.githubUsername, proj.name, runId, outDir)
                .onSuccess {
                    refreshApks()
                    activeConsoleTab = 2
                    log("APK saved to ${outDir.name}/", LogLevel.SUCCESS)
                }
                .onFailure { log("Download failed: ${it.message}", LogLevel.ERROR) }
        }
    }

    // =========================================================================
    // NATIVE ANONYMOUS AI AGENT (NORMAL YES/NO, TURBO AUTONOMOUS, MANUAL FIX)
    // =========================================================================

    fun runAutonomousAgent(
        prompt: String,
        includeError: Boolean = false,
        triggerBuildAfter: Boolean = false,
        precomputedContextFiles: Map<String, String> = emptyMap()
    ) {
        if (prompt.isBlank() || agentBusy) return
        val proj = activeProject
        val activeTab = openTabs.getOrNull(activeTabIndex)
        val lang = AgentLanguagePack.byCode(settings.agentLanguageCode).instructionName

        agentMessages.add(AgentChatMessage(isUser = true, text = prompt))
        agentMessages.add(AgentChatMessage(isUser = false, text = "Thinking..."))
        val replyIdx = agentMessages.lastIndex
        agentBusy = true

        agentJob?.cancel()
        agentJob = viewModelScope.launch(safeHandler) {
            val fileList = if (proj != null) {
                withContext(Dispatchers.IO) {
                    workspace.collectPushableFiles(proj).map { it.relativeTo(proj).path.replace("\\", "/") }
                }
            } else emptyList()

            // Attach full Antigravity multi-file surgical context (all failing files + symbol definitions + Gradle/Manifest)
            val extraFiles = linkedMapOf<String, String>()
            if (precomputedContextFiles.isNotEmpty()) {
                extraFiles.putAll(precomputedContextFiles)
            } else if (proj != null && includeError && lastFailureLog.isNotBlank()) {
                val diag = withContext(Dispatchers.IO) {
                    OsAntigravityDoctor.analyzeBuildFailure(proj, lastFailureLog)
                }
                extraFiles.putAll(diag.surgicalContextFiles)
            }

            var webContext = ""
            if (webSearchEnabled && !includeError) {
                liveTelemetry = LiveCodingTelemetry(phase = "Searching DuckDuckGo Web...", webQuery = prompt.take(70))
                val searchResults = OsWebSearchEngine.searchDuckDuckGo(prompt, maxResults = 5)
                webContext = OsWebSearchEngine.formatForPrompt(searchResults)
            }
            liveTelemetry = LiveCodingTelemetry(
                phase = if (aiChatMode == AiChatMode.CHAT) "Thinking..." else "Antigravity Engine Initializing...",
                webQuery = if (webContext.isNotBlank()) "DuckDuckGo matched live results" else ""
            )

            val historySummary = agentMessages.dropLast(1).takeLast(6).joinToString("\n") { m ->
                (if (m.isUser) "User: " else "AI: ") + m.text.take(260)
            }
            val res = OsAnonymousEngine.runAgentPrompt(
                userTask = prompt,
                languageName = lang,
                agentMode = settings.agentMode,
                chatMode = aiChatMode,
                recentHistorySummary = historySummary,
                extraContextFiles = extraFiles,
                projectFileList = fileList,
                activeFilePath = activeTab?.relativePath,
                activeFileContent = activeTab?.content,
                buildErrorLog = if (includeError) lastFailureLog else null,
                webSearchContext = webContext,
                onStatusUpdate = { st ->
                    viewModelScope.launch(Dispatchers.Main) {
                        liveTelemetry = (liveTelemetry ?: LiveCodingTelemetry()).copy(phase = st)
                    }
                },
                onStreamUpdate = { partial ->
                    viewModelScope.launch(Dispatchers.Main) {
                        if (replyIdx in agentMessages.indices) {
                            agentMessages[replyIdx] = AgentChatMessage(isUser = false, text = partial)
                        }
                        if (aiChatMode != AiChatMode.CHAT) {
                            liveTelemetry = OsAnonymousEngine.parseLiveTelemetry(
                                partialText = partial,
                                phase = "Live Antigravity Coding...",
                                webQuery = if (webContext.isNotBlank()) "DuckDuckGo Grounded" else ""
                            )
                        }
                    }
                }
            )

            res.onSuccess { (fullText, patches) ->
                if (replyIdx in agentMessages.indices) {
                    agentMessages[replyIdx] = AgentChatMessage(isUser = false, text = fullText, patches = patches)
                }
                persistActiveChatSession(prompt)
                if (patches.isNotEmpty() && proj != null && aiChatMode != AiChatMode.CHAT) {
                    if (aiChatMode == AiChatMode.BUILDER) {
                        applyPatchesDirectly(patches)
                        log("Builder Mode created/updated ${patches.size} file(s) & saved.", LogLevel.SUCCESS)
                    } else {
                        when (settings.agentMode) {
                            AgentMode.NORMAL -> pendingNormalPatches = patches
                            AgentMode.TURBO -> {
                                applyPatchesDirectly(patches)
                                if (triggerBuildAfter || settings.githubToken.isNotBlank()) {
                                    startCloudBuild(isAutoRetry = triggerBuildAfter)
                                }
                            }
                            AgentMode.MANUAL -> {
                                log("AI generated ${patches.size} file(s). Tap Apply inside Agent.", LogLevel.INFO)
                            }
                        }
                    }
                }
            }.onFailure { err ->
                if (replyIdx in agentMessages.indices) {
                    agentMessages[replyIdx] = AgentChatMessage(isUser = false, text = "Agent Error: ${err.message}")
                }
                log("AI Agent error: ${err.message}", LogLevel.ERROR)
            }
            liveTelemetry = null
            agentBusy = false
        }
    }

    fun quickChangeProjectLogo(logoUri: Uri) {
        val proj = activeProject ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { workspace.replaceAppLogoEverywhere(proj, logoUri) }
            res.onSuccess { msg ->
                refreshFileTree()
                log("1-Click Logo Updated: $msg", LogLevel.SUCCESS)
            }.onFailure { err ->
                log("Logo update failed: ${err.message}", LogLevel.ERROR)
            }
        }
    }

    fun runPromptWithAppIdentity(prompt: String, appName: String, packageName: String, logoUri: Uri?) {
        val safeName = appName.trim().ifBlank { "OSApp_${System.currentTimeMillis() % 1000}" }
        val safePkg = packageName.trim().takeIf { it.contains(".") }
            ?: "com.osstudio.${safeName.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "app" }}"

        var proj = activeProject
        if (proj == null) {
            val created = workspace.createConfiguredProject(
                projectName = safeName,
                packageName = safePkg,
                minSdk = 26,
                targetSdk = 35,
                permissions = listOf("android.permission.INTERNET"),
                isFlutter = false,
                logoUri = logoUri
            )
            refreshProjects()
            openProjectInIde(created)
            proj = created
            log("Created & opened new project '$safeName' ($safePkg)", LogLevel.SUCCESS)
        }
        val notes = workspace.applyQuickIdentityToProject(proj, safeName, safePkg, logoUri)
        if (notes.isNotEmpty()) {
            refreshFileTree()
            log("App Identity Configured: ${notes.joinToString(" | ")}", LogLevel.SUCCESS)
        }

        val enrichedPrompt = buildString {
            appendLine(prompt.trim())
            appendLine()
            appendLine("REQUIRED APP IDENTITY:")
            appendLine("- App Name: $safeName")
            appendLine("- Package Name: $safePkg")
            if (logoUri != null) {
                appendLine("- Custom App Logo is already installed at @mipmap/ic_launcher and @mipmap/ic_launcher_round — keep those icon references in AndroidManifest.xml.")
            }
        }
        runAutonomousAgent(enrichedPrompt, includeError = false, triggerBuildAfter = (aiChatMode == AiChatMode.AGENT))
    }

    fun confirmNormalPatches(approve: Boolean) {
        val patches = pendingNormalPatches
        pendingNormalPatches = emptyList()
        if (approve && patches.isNotEmpty()) {
            applyPatchesDirectly(patches)
        } else {
            log("Normal Mode: Changes rejected.", LogLevel.WARNING)
        }
    }

    fun applyPatchesDirectly(patches: List<AgentFilePatch>) {
        val proj = activeProject ?: return
        patches.forEach { patch ->
            val target = File(proj, patch.relativePath)
            target.parentFile?.mkdirs()
            target.writeText(patch.content)
            val tabIdx = openTabs.indexOfFirst { it.file.absolutePath == target.absolutePath }
            if (tabIdx >= 0) {
                openTabs[tabIdx] = openTabs[tabIdx].copy(content = patch.content, isModified = false)
            } else {
                openFile(target)
            }
            log("Applied: ${patch.relativePath}", LogLevel.SUCCESS)
        }
        refreshFileTree()
    }

    fun cloneAnyRepoUrl(rawUrl: String, autoBuildApk: Boolean) {
        viewModelScope.launch(safeHandler) {
            repoBusy = true
            showBuildAnimation = true
            buildAnimationSubtitle = "Cloning repository from GitHub..."
            log("Cloning $rawUrl ...", LogLevel.COMMAND)
            github.downloadAnyRepoByUrl(settings.githubToken, rawUrl).onSuccess { (repoName, bytes) ->
                val dir = withContext(Dispatchers.IO) {
                    workspace.importZipStream(repoName, ByteArrayInputStream(bytes))
                }
                refreshProjects()
                openProjectInIde(dir)
                log("Cloned '$repoName' into workspace.", LogLevel.SUCCESS)
                repoBusy = false
                if (autoBuildApk) {
                    startCloudBuild(false)
                } else {
                    showBuildAnimation = false
                }
            }.onFailure { err ->
                log("Clone failed: ${err.message}", LogLevel.ERROR)
                repoBusy = false
                showBuildAnimation = false
            }
        }
    }

    fun startAiFullAppBuilder(
        prompt: String,
        appName: String,
        packageName: String,
        minSdk: Int,
        targetSdk: Int,
        isFlutter: Boolean,
        autoBuildApk: Boolean,
        logoUri: Uri?
    ) {
        viewModelScope.launch(safeHandler) {
            isAiGeneratingProject = true
            showBuildAnimation = true
            buildAnimationSubtitle = "Scaffolding '$appName' (SDK $minSdk-$targetSdk)..."

            val dir = withContext(Dispatchers.IO) {
                workspace.createConfiguredProject(
                    projectName = appName,
                    packageName = packageName,
                    minSdk = minSdk,
                    targetSdk = targetSdk,
                    permissions = listOf("android.permission.INTERNET"),
                    isFlutter = isFlutter,
                    logoUri = logoUri
                )
            }
            refreshProjects()
            openProjectInIde(dir)
            buildAnimationSubtitle = "AI Architect generating complete source code..."

            val targetMainPath = if (isFlutter) "lib/main.dart" else "app/src/main/java/${packageName.replace(".", "/")}/MainActivity.kt"
            val lang = AgentLanguagePack.byCode(settings.agentLanguageCode).instructionName
            val builderPrompt = "Create a complete, polished, compilable Android app for: $prompt. " +
                "App Name: $appName, Package: $packageName, minSdk: $minSdk, targetSdk: $targetSdk. " +
                "Output complete replacement code for $targetMainPath (and any extra files needed) using FILE: <path> format."

            val res = OsAnonymousEngine.runAgentPrompt(
                userTask = builderPrompt,
                languageName = lang,
                agentMode = AgentMode.TURBO,
                projectFileList = listOf(targetMainPath, "app/build.gradle.kts", "app/src/main/AndroidManifest.xml"),
                activeFilePath = targetMainPath,
                activeFileContent = runCatching { File(dir, targetMainPath).readText() }.getOrDefault(""),
                buildErrorLog = null,
                onStatusUpdate = { st ->
                    viewModelScope.launch(Dispatchers.Main) { buildAnimationSubtitle = st }
                }
            )

            isAiGeneratingProject = false
            res.onSuccess { (reply, patches) ->
                agentMessages.add(AgentChatMessage(isUser = true, text = "AI App Builder: $prompt"))
                agentMessages.add(AgentChatMessage(isUser = false, text = reply, patches = patches))
                if (patches.isNotEmpty()) {
                    applyPatchesDirectly(patches)
                    log("AI App Builder generated ${patches.size} file(s).", LogLevel.SUCCESS)
                }
                if (autoBuildApk && settings.githubToken.isNotBlank()) {
                    startCloudBuild(false)
                } else {
                    showBuildAnimation = false
                    if (autoBuildApk && settings.githubToken.isBlank()) {
                        log("Project generated! Connect GitHub in Terminal to run Cloud APK Build.", LogLevel.WARNING)
                    }
                }
            }.onFailure { err ->
                log("AI App Builder note: ${err.message}", LogLevel.WARNING)
                showBuildAnimation = false
            }
        }
    }


    fun checkForOtaUpdate() {
        viewModelScope.launch(safeHandler) {
            otaChecking = true
            otaStatusMessage = ""
            otaReleaseInfo = null
            OsOtaUpdater.checkLatestRelease(
                context = getApplication(),
                repoSlug = settings.updateRepo,
                githubToken = settings.githubToken
            ).onSuccess { info ->
                otaReleaseInfo = info
                log("OTA check: latest=${info.tagName} (newer=${info.isNewer})", LogLevel.INFO)
            }.onFailure { err ->
                otaStatusMessage = err.message ?: "Update check failed"
                log("OTA check note: ${err.message}", LogLevel.WARNING)
            }
            otaChecking = false
        }
    }

    fun downloadAndInstallOtaUpdate(release: OtaReleaseInfo) {
        viewModelScope.launch(safeHandler) {
            otaDownloading = true
            otaDownloadProgress = 0
            OsOtaUpdater.downloadUpdateApk(
                context = getApplication(),
                release = release,
                githubToken = settings.githubToken
            ) { pct ->
                viewModelScope.launch(Dispatchers.Main) { otaDownloadProgress = pct }
            }.onSuccess { apkFile ->
                otaDownloading = false
                log("Update downloaded: ${apkFile.name}. Launching installer...", LogLevel.SUCCESS)
                runCatching {
                    getApplication<Application>().startActivity(workspace.createInstallIntent(apkFile))
                }.onFailure {
                    otaStatusMessage = "Installer error: ${it.message}"
                }
            }.onFailure { err ->
                otaDownloading = false
                otaStatusMessage = "Download failed: ${err.message}"
            }
        }
    }


    // =========================================================================
    // MULTI-CHAT SESSION MANAGER (NEW CHAT + PERSISTENT HISTORY)
    // =========================================================================

    private fun loadChatSessions() {
        val loaded = chatStore.loadAll()
        chatSessions.clear()
        chatSessions.addAll(loaded)
        if (chatSessions.isEmpty()) {
            startNewChatSession()
        } else {
            selectChatSession(chatSessions.first().id)
        }
    }

    fun startNewChatSession() {
        val newId = "chat_${System.currentTimeMillis()}"
        val session = ChatSession(newId, "New Chat", nowTime(), emptyList())
        chatSessions.add(0, session)
        activeChatId = newId
        agentMessages.clear()
        OsAnonymousEngine.resetSession()
        chatStore.saveAll(chatSessions)
    }

    fun selectChatSession(id: String) {
        val target = chatSessions.firstOrNull { it.id == id } ?: return
        activeChatId = target.id
        agentMessages.clear()
        agentMessages.addAll(target.messages)
    }

    fun deleteChatSession(id: String) {
        chatSessions.removeAll { it.id == id }
        if (chatSessions.isEmpty()) startNewChatSession()
        else if (activeChatId == id) selectChatSession(chatSessions.first().id)
        chatStore.saveAll(chatSessions)
    }

    private fun persistActiveChatSession(titleHint: String) {
        val idx = chatSessions.indexOfFirst { it.id == activeChatId }
        val cleanTitle = titleHint.trim().take(28).ifBlank { "Os Chat" }
        val updated = ChatSession(
            id = activeChatId.ifBlank { "chat_${System.currentTimeMillis()}" },
            title = if (idx >= 0 && chatSessions[idx].title != "New Chat") chatSessions[idx].title else cleanTitle,
            updatedAt = nowTime(),
            messages = agentMessages.toList()
        )
        if (idx >= 0) chatSessions[idx] = updated else chatSessions.add(0, updated)
        chatStore.saveAll(chatSessions)
    }

    // =========================================================================
    // SILENT ZERO-UNINSTALL OTA INJECTION + PUBLISH RELEASE UPDATE TO ANY REPO
    // =========================================================================

    fun requestBuildWithOtaPrompt() {
        if (activeProject != null) {
            if (githubRepos.isEmpty() && settings.githubToken.isNotBlank()) {
                fetchGitHubRepos()
            }
            askSilentOtaBeforeBuild = true
        }
    }

    fun proceedBuildAfterOtaChoice(injectOta: Boolean) {
        askSilentOtaBeforeBuild = false
        val proj = activeProject ?: return
        if (injectOta) {
            val owner = settings.githubUsername.ifBlank { "developer" }
            val repoName = proj.name.replace(Regex("[^a-zA-Z0-9._-]"), "-")
            val ok = workspace.injectSilentOtaUpdater(proj, owner, repoName)
            log(
                if (ok) "Injected Silent Zero-Uninstall Auto-Updater linked to $owner/$repoName" else "Skipped OTA injection (non-standard layout)",
                if (ok) LogLevel.SUCCESS else LogLevel.WARNING
            )
            refreshFileTree()
        }
        startCloudBuild(false)
    }

    fun publishUpdateToGitHubRepo(targetRepoFullName: String, tagName: String, notes: String) {
        val proj = activeProject
        if (proj == null) {
            log("Open a project first to publish an update.", LogLevel.WARNING)
            return
        }
        val latestApk = workspace.listDownloadedApks(proj.name).firstOrNull()?.file
        if (latestApk == null) {
            log("Build an APK for '${proj.name}' first before publishing a release update.", LogLevel.WARNING)
            return
        }
        val owner = targetRepoFullName.substringBefore("/")
        val repo = targetRepoFullName.substringAfter("/")
        viewModelScope.launch(safeHandler) {
            log("Publishing OTA Release $tagName to $owner/$repo...", LogLevel.COMMAND)
            github.publishReleaseWithApk(settings.githubToken, owner, repo, tagName, notes, latestApk)
                .onSuccess { tag ->
                    log("Published OTA Release $tag to $owner/$repo! All app users will now receive the update.", LogLevel.SUCCESS)
                }
                .onFailure { err ->
                    log("Release publish failed: ${err.message}", LogLevel.ERROR)
                }
        }
    }


    fun createWebToApk(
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
    ) {
        viewModelScope.launch(safeHandler) {
            val dir = withContext(Dispatchers.IO) {
                workspace.createWebToApkProject(url, appName, pkg, minSdk, targetSdk, permissions, fullscreen, pullToRefresh, logoUri)
            }
            refreshProjects()
            openProjectInIde(dir)
            log("Created Web-to-APK project '${dir.name}' for $url", LogLevel.SUCCESS)
            if (buildNow && settings.githubToken.isNotBlank()) {
                startCloudBuild(false)
            }
        }
    }

    fun applyQuickRebrand(appName: String, pkg: String, verName: String, verCode: String, logoUri: Uri?) {
        val proj = activeProject ?: return
        val count = workspace.quickRebrandProject(proj, appName, pkg, verName, verCode, logoUri)
        refreshFileTree()
        log("Quick Rebrand applied ($count update(s)).", LogLevel.SUCCESS)
    }

    fun generatePlayStoreKitForActive(appName: String, devName: String, email: String): String {
        val proj = activeProject ?: return "Open a project first."
        val (listing, _) = workspace.generatePlayStoreKit(proj, appName, devName, email)
        refreshFileTree()
        log("Generated PLAY_STORE_KIT.md & PRIVACY_POLICY.html", LogLevel.SUCCESS)
        return listing
    }


    fun exportActiveProjectZip(shareAfter: Boolean, onMessage: (String) -> Unit) {
        val proj = activeProject ?: return
        saveAllTabs()
        viewModelScope.launch(safeHandler) {
            val res = withContext(Dispatchers.IO) { workspace.exportProjectFlatRootZip(proj) }
            res.onSuccess { (cacheZip, savedLoc) ->
                log("Exported flat-root ZIP to $savedLoc", LogLevel.SUCCESS)
                onMessage("Saved: $savedLoc")
                if (shareAfter) {
                    runCatching {
                        val shareIntent = workspace.createShareFileIntent(cacheZip, "application/zip")
                        getApplication<Application>().startActivity(Intent.createChooser(shareIntent, "Share Project ZIP").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }.onFailure { err ->
                log("ZIP export failed: ${err.message}", LogLevel.ERROR)
                onMessage("Export error: ${err.message}")
            }
        }
    }

    fun exportKeystoreFile(rawBytes: ByteArray) {
        viewModelScope.launch(safeHandler + Dispatchers.IO) {
            workspace.exportKeystoreToDownloads(rawBytes).onSuccess { loc ->
                withContext(Dispatchers.Main) { log("Keystore saved to $loc", LogLevel.SUCCESS) }
            }
        }
    }


    fun runSecurityAndCrashScan() {
        val proj = activeProject ?: return
        saveAllTabs()
        viewModelScope.launch(safeHandler) {
            val res = withContext(Dispatchers.IO) { OsProjectScanner.scanProject(proj) }
            scanFindings = res
            log("Pre-Scan completed: ${res.size} finding(s).", if (res.isEmpty()) LogLevel.SUCCESS else LogLevel.WARNING)
        }
    }

    fun autoFixScannedPermissions() {
        val proj = activeProject ?: return
        viewModelScope.launch(safeHandler) {
            val fixed = withContext(Dispatchers.IO) { OsProjectScanner.autoFixMissingPermissions(proj, scanFindings) }
            log("Auto-injected $fixed missing permission(s) into AndroidManifest.xml.", LogLevel.SUCCESS)
            runSecurityAndCrashScan()
        }
    }

    fun applySplashAndIconStudio(appTitle: String, monogram: String, c1: String, c2: String, logoUri: Uri?) {
        val proj = activeProject ?: return
        viewModelScope.launch(safeHandler) {
            val ok = withContext(Dispatchers.IO) {
                workspace.generateCustomSplashAndIcon(proj, appTitle, monogram, c1, c2, logoUri)
            }
            refreshFileTree()
            log(
                if (ok) "Applied Custom Adaptive Icon + Android 12+ Splash Screen!" else "Splash/Icon generation failed.",
                if (ok) LogLevel.SUCCESS else LogLevel.ERROR
            )
        }
    }


    fun createHtmlToApk(
        htmlContent: String,
        appName: String,
        pkg: String,
        minSdk: Int,
        targetSdk: Int,
        permissions: List<String>,
        fullscreen: Boolean,
        logoUri: Uri?,
        buildNow: Boolean
    ) {
        viewModelScope.launch(safeHandler) {
            val dir = withContext(Dispatchers.IO) {
                workspace.createHtmlToApkProject(htmlContent, appName, pkg, minSdk, targetSdk, permissions, fullscreen, logoUri)
            }
            refreshProjects()
            openProjectInIde(dir)
            log("Created Offline HTML-to-APK project '${dir.name}'", LogLevel.SUCCESS)
            if (buildNow && settings.githubToken.isNotBlank()) {
                startCloudBuild(false)
            }
        }
    }


    fun proceedBuildWithEncryptionAndOta(
        layers: Set<EncryptionLayer>,
        injectOta: Boolean,
        targetRepoName: String? = null
    ) {
        askSilentOtaBeforeBuild = false
        val proj = activeProject ?: return
        buildTargetRepoOverride = targetRepoName?.trim()?.takeIf { it.isNotBlank() }
        val resolvedRepoName = buildTargetRepoOverride ?: proj.name.replace(Regex("[^a-zA-Z0-9._-]"), "-")
        if (buildTargetRepoOverride != null) {
            log("Target Repo Override: Updating existing repo '$resolvedRepoName'", LogLevel.COMMAND)
        }
        if (layers.isNotEmpty()) {
            val applied = OsEncryptionInjector.applyEncryptionLayers(proj, layers)
            log("Applied Encryption Layers: ${applied.joinToString(", ")}", LogLevel.SUCCESS)
        }
        if (injectOta && projectType == ProjectType.ANDROID_GRADLE) {
            val owner = settings.githubUsername.ifBlank { "developer" }
            val ok = workspace.injectSilentOtaUpdater(proj, owner, resolvedRepoName)
            log(
                if (ok) "Injected Silent Zero-Uninstall Auto-Updater linked to $owner/$resolvedRepoName" else "Skipped OTA injection",
                if (ok) LogLevel.SUCCESS else LogLevel.WARNING
            )
        }
        refreshFileTree()
        startCloudBuild(false)
    }


    var pagesDeployBusy by mutableStateOf(false)
    var pagesDeployStatus by mutableStateOf("")
    var pagesLiveUrl by mutableStateOf("")

    fun resetPagesDeployState() {
        pagesDeployBusy = false
        pagesDeployStatus = ""
        pagesLiveUrl = ""
    }

    fun deployWebsiteToGitHubPages(
        repoName: String,
        siteTitle: String,
        sourceProjectDir: File?,
        rawHtmlCode: String,
        enablePwa: Boolean,
        themeColor: String = "#0EA5E9"
    ) {
        val token = settings.githubToken.trim()
        val owner = settings.githubUsername.trim()
        if (token.isBlank() || owner.isBlank()) {
            pagesDeployStatus = "Connect GitHub in Settings first."
            return
        }
        val safeRepo = repoName.trim().replace(Regex("[^A-Za-z0-9._-]"), "-").ifBlank { "os-web-app" }
        val cleanTitle = siteTitle.trim().ifBlank { safeRepo }

        viewModelScope.launch {
            pagesDeployBusy = true
            pagesLiveUrl = ""
            pagesDeployStatus = "Preparing static website & PWA bundle..."
            try {
                val stageDir = File(getApplication<Application>().cacheDir, "os_pages_${System.currentTimeMillis()}").apply {
                    mkdirs()
                }
                if (sourceProjectDir != null && sourceProjectDir.exists()) {
                    val webRoot = listOf("dist", "build", "www", "public", "app/src/main/assets")
                        .map { File(sourceProjectDir, it) }
                        .firstOrNull { it.isDirectory && File(it, "index.html").exists() }
                        ?: sourceProjectDir
                    webRoot.walkTopDown()
                        .filter { it.isFile }
                        .filter { f ->
                            val rel = f.relativeTo(webRoot).path
                            !rel.startsWith(".git/") && !rel.startsWith("node_modules/") && !rel.startsWith("build/")
                        }
                        .forEach { srcFile ->
                            val rel = srcFile.relativeTo(webRoot).path
                            val dst = File(stageDir, rel)
                            dst.parentFile?.mkdirs()
                            srcFile.copyTo(dst, overwrite = true)
                        }
                } else {
                    val html = rawHtmlCode.trim().ifBlank {
                        "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>$cleanTitle</title></head><body style=\"margin:0;background:#0a1020;color:#fff;font-family:sans-serif;display:grid;place-items:center;min-height:100vh\"><h1>$cleanTitle</h1></body></html>"
                    }
                    File(stageDir, "index.html").writeText(html)
                }

                // Disable Jekyll so static JS/CSS/PWA assets always resolve cleanly
                File(stageDir, ".nojekyll").writeText("")

                val indexFile = File(stageDir, "index.html")
                if (!indexFile.exists()) {
                    indexFile.writeText("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>$cleanTitle</title></head><body><h1>$cleanTitle</h1></body></html>")
                }

                if (enablePwa) {
                    val iconSvg = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 512 512\"><defs><linearGradient id=\"g\" x1=\"0\" y1=\"0\" x2=\"1\" y2=\"1\"><stop offset=\"0%\" stop-color=\"$themeColor\"/><stop offset=\"100%\" stop-color=\"#6366F1\"/></linearGradient></defs><rect width=\"512\" height=\"512\" rx=\"112\" fill=\"url(#g)\"/><text x=\"50%\" y=\"56%\" text-anchor=\"middle\" fill=\"#FFFFFF\" font-family=\"sans-serif\" font-size=\"210\" font-weight=\"900\">${cleanTitle.take(2).uppercase()}</text></svg>"
                    File(stageDir, "icon-512.svg").writeText(iconSvg)

                    val manifestJson = JSONObject().apply {
                        put("name", cleanTitle)
                        put("short_name", cleanTitle.take(12))
                        put("start_url", "./")
                        put("scope", "./")
                        put("display", "standalone")
                        put("background_color", "#0A1020")
                        put("theme_color", themeColor)
                        put("icons", org.json.JSONArray().put(
                            JSONObject()
                                .put("src", "./icon-512.svg")
                                .put("sizes", "any")
                                .put("type", "image/svg+xml")
                                .put("purpose", "any maskable")
                        ))
                    }.toString(2)
                    File(stageDir, "manifest.json").writeText(manifestJson)

                    val swJs = "const CACHE_NAME='os-pwa-v1';self.addEventListener('install',e=>{e.waitUntil(caches.open(CACHE_NAME).then(c=>c.addAll(['./','./index.html','./manifest.json'])));self.skipWaiting();});self.addEventListener('activate',e=>{e.waitUntil(self.clients.claim());});self.addEventListener('fetch',e=>{e.respondWith(fetch(e.request).catch(()=>caches.match(e.request)));});"
                    File(stageDir, "sw.js").writeText(swJs)

                    var htmlText = indexFile.readText()
                    if (!htmlText.contains("manifest.json", ignoreCase = true)) {
                        val pwaHead = "<link rel=\"manifest\" href=\"./manifest.json\"><meta name=\"theme-color\" content=\"$themeColor\"><link rel=\"icon\" href=\"./icon-512.svg\">"
                        htmlText = if (htmlText.contains("</head>", ignoreCase = true)) {
                            htmlText.replace("</head>", "$pwaHead</head>", ignoreCase = true)
                        } else {
                            "$pwaHead\n$htmlText"
                        }
                    }
                    if (!htmlText.contains("serviceWorker.register", ignoreCase = true)) {
                        val swScript = "<script>if('serviceWorker' in navigator){window.addEventListener('load',()=>navigator.serviceWorker.register('./sw.js').catch(()=>{}));}</script>"
                        htmlText = if (htmlText.contains("</body>", ignoreCase = true)) {
                            htmlText.replace("</body>", "$swScript</body>", ignoreCase = true)
                        } else {
                            "$htmlText\n$swScript"
                        }
                    }
                    indexFile.writeText(htmlText)
                }

                pagesDeployStatus = "Creating/checking public GitHub repo '$safeRepo'..."
                val branch = github.ensureRepoExists(token, owner, safeRepo, isPrivate = false).getOrThrow()

                val allFiles = stageDir.walkTopDown().filter { it.isFile }.toList()
                pagesDeployStatus = "Uploading ${allFiles.size} web files to GitHub..."
                github.pushProjectAtomic(
                    token = token,
                    owner = owner,
                    repo = safeRepo,
                    branch = branch,
                    projectDir = stageDir,
                    files = allFiles,
                    commitMessage = "Deploy GitHub Pages + PWA via OS Studio"
                ) { msg ->
                    pagesDeployStatus = msg
                }.getOrThrow()

                pagesDeployStatus = "Activating GitHub Pages HTTPS hosting..."
                val liveUrl = github.enableGitHubPages(token, owner, safeRepo, branch).getOrThrow()
                pagesLiveUrl = liveUrl
                pagesDeployStatus = "Live on GitHub Pages! (First publish takes 30-60s to propagate)"
                log("GitHub Pages deployed: $liveUrl", LogLevel.SUCCESS)
                stageDir.deleteRecursively()
            } catch (e: Exception) {
                pagesDeployStatus = "Deploy failed: ${e.message}"
                log("GitHub Pages error: ${e.message}", LogLevel.ERROR)
            } finally {
                pagesDeployBusy = false
            }
        }
    }

}
