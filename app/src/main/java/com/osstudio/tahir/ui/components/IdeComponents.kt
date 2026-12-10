package com.osstudio.tahir.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.osstudio.tahir.engine.OsAnonymousEngine
import com.osstudio.tahir.engine.OsKeystoreGenerator
import com.osstudio.tahir.model.*
import com.osstudio.tahir.ui.theme.LocalOsPalette

@Composable
fun CodeEditorView(
    openTabs: List<OpenFileTab>,
    activeTabIndex: Int,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onContentChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalOsPalette.current
    Column(modifier = modifier.fillMaxSize().background(p.bg)) {
        if (openTabs.isEmpty() || activeTabIndex !in openTabs.indices) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Open any file from the left Explorer or launch the AI Agent.", color = p.textMuted, fontSize = 13.sp)
            }
            return
        }

        var showTabSearch by remember { mutableStateOf(false) }
        var tabSearchQuery by remember { mutableStateOf("") }

        Row(
            modifier = Modifier.fillMaxWidth().background(p.surface).border(1.dp, p.border).padding(horizontal = 4.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { showTabSearch = !showTabSearch; if (!showTabSearch) tabSearchQuery = "" }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Search, "Search Tabs", tint = if (showTabSearch) p.primary else p.textSecondary, modifier = Modifier.size(17.dp))
            }
            if (showTabSearch) {
                OutlinedTextField(
                    value = tabSearchQuery,
                    onValueChange = { tabSearchQuery = it },
                    placeholder = { Text("Filter open tabs...", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                )
            } else {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(openTabs) { index, tab ->
                val sel = index == activeTabIndex
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) p.elevated else p.surface)
                        .border(1.dp, if (sel) p.primary else p.border, RoundedCornerShape(6.dp))
                        .clickable { onSelectTab(index) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (tab.isModified) "${tab.file.name} *" else tab.file.name,
                        color = if (sel) p.textPrimary else p.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.Close, "Close", tint = p.textMuted, modifier = Modifier.size(14.dp).clickable { onCloseTab(index) })
                }
            }
                }
            }
        }
        if (showTabSearch && tabSearchQuery.isNotBlank()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().background(p.elevated).padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(openTabs) { idx, t ->
                    if (t.file.name.contains(tabSearchQuery, true) || t.relativePath.contains(tabSearchQuery, true)) {
                        FilterChip(
                            selected = idx == activeTabIndex,
                            onClick = { onSelectTab(idx); showTabSearch = false; tabSearchQuery = "" },
                            label = { Text(t.file.name, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }

        val activeTab = openTabs[activeTabIndex]

        if (activeTab.isImage) {
            val bmp = remember(activeTab.file.absolutePath, activeTab.file.lastModified()) {
                runCatching { BitmapFactory.decodeFile(activeTab.file.absolutePath) }.getOrNull()
            }
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(activeTab.relativePath, color = p.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.dp))
                if (bmp != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(p.surface)
                            .border(1.dp, p.primary.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = activeTab.file.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.sizeIn(maxWidth = 280.dp, maxHeight = 280.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "${bmp.width} x ${bmp.height} px • ${activeTab.file.length() / 1024} KB",
                        color = p.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text("Unable to decode image preview.", color = p.error, fontSize = 12.sp)
                }
            }
            return
        }

        val vScroll = rememberScrollState()
        val hScroll = rememberScrollState()
        val lineCount = remember(activeTab.content) { maxOf(1, activeTab.content.count { it == '\n' } + 1) }

        Row(
            modifier = Modifier.fillMaxWidth().background(p.editorGutter).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = activeTab.relativePath,
                color = p.textMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "$lineCount lines",
                color = p.primary,
                fontSize = 10.sp,
                maxLines = 1,
                softWrap = false,
                fontWeight = FontWeight.SemiBold
            )
        }

        val highlightTransform = remember(activeTab.file.name, p) {
            VisualTransformation { text ->
                TransformedText(SyntaxHighlighter.highlight(text.text, activeTab.file.name, p), OffsetMapping.Identity)
            }
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(vScroll)) {
            Column(
                modifier = Modifier.width(42.dp).background(p.editorGutter).padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.End
            ) {
                for (i in 1..lineCount) {
                    Text("$i", color = p.textMuted, fontSize = 12.sp, lineHeight = 19.sp, fontFamily = FontFamily.Monospace)
                }
            }
            Box(modifier = Modifier.weight(1f).horizontalScroll(hScroll).padding(10.dp)) {
                BasicTextField(
                    value = activeTab.content,
                    onValueChange = onContentChange,
                    textStyle = TextStyle(color = p.textPrimary, fontSize = 12.sp, lineHeight = 19.sp, fontFamily = FontFamily.Monospace),
                    cursorBrush = SolidColor(p.primary),
                    visualTransformation = highlightTransform,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minWidth = 600.dp, minHeight = 400.dp)
                )
            }
        }

        // Editor Power Bar: Undo / Redo / Find & Replace + Quick Symbol Keys
        var showFindReplace by remember { mutableStateOf(false) }
        var findQuery by remember { mutableStateOf("") }
        var replaceText by remember { mutableStateOf("") }
        val undoStack = remember(activeTab.relativePath) { mutableStateListOf<String>() }
        val redoStack = remember(activeTab.relativePath) { mutableStateListOf<String>() }

        if (showFindReplace) {
            Row(
                modifier = Modifier.fillMaxWidth().background(p.surface).border(1.dp, p.border).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedTextField(
                    value = findQuery,
                    onValueChange = { findQuery = it },
                    placeholder = { Text("Find", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = replaceText,
                    onValueChange = { replaceText = it },
                    placeholder = { Text("Replace", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (findQuery.isNotEmpty() && activeTab.content.contains(findQuery)) {
                            undoStack.add(activeTab.content)
                            onContentChange(activeTab.content.replace(findQuery, replaceText))
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.height(36.dp)
                ) { Text("All", fontSize = 11.sp) }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().background(p.surface).border(1.dp, p.border).padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (undoStack.isNotEmpty()) {
                        redoStack.add(activeTab.content)
                        onContentChange(undoStack.removeAt(undoStack.lastIndex))
                    }
                },
                modifier = Modifier.size(30.dp)
            ) { Icon(Icons.Rounded.Undo, "Undo", tint = p.textSecondary, modifier = Modifier.size(17.dp)) }

            IconButton(
                onClick = {
                    if (redoStack.isNotEmpty()) {
                        undoStack.add(activeTab.content)
                        onContentChange(redoStack.removeAt(redoStack.lastIndex))
                    }
                },
                modifier = Modifier.size(30.dp)
            ) { Icon(Icons.Rounded.Redo, "Redo", tint = p.textSecondary, modifier = Modifier.size(17.dp)) }

            IconButton(
                onClick = { showFindReplace = !showFindReplace },
                modifier = Modifier.size(30.dp)
            ) { Icon(Icons.Rounded.FindReplace, "Find & Replace", tint = if (showFindReplace) p.primary else p.textSecondary, modifier = Modifier.size(17.dp)) }

            LazyRow(
                modifier = Modifier.weight(1f).padding(start = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val symbols = listOf("{", "}", "(", ")", "[", "]", "<", ">", "=", Char(34).toString(), ";", ":", "->", "    ")
                items(symbols) { sym ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(p.elevated)
                            .border(1.dp, p.border, RoundedCornerShape(6.dp))
                            .clickable {
                                undoStack.add(activeTab.content)
                                onContentChange(activeTab.content + sym)
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (sym == "    ") "TAB" else sym, color = p.primary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun BuildConsoleBar(
    expanded: Boolean,
    activeTab: Int,
    buildStatus: BuildStatus,
    logs: List<ConsoleLog>,
    runs: List<WorkflowRunInfo>,
    apks: List<ApkArtifactInfo>,
    onToggleExpand: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onClearLogs: () -> Unit,
    onCancelBuild: () -> Unit,
    onAiAnalyzeFailure: () -> Unit,
    onDownloadRunApk: (Long) -> Unit,
    onInstallApk: (ApkArtifactInfo) -> Unit
) {
    val p = LocalOsPalette.current
    val statusColor = when (buildStatus) {
        BuildStatus.SUCCESS -> p.success
        BuildStatus.FAILED -> p.error
        BuildStatus.IDLE -> p.textMuted
        else -> p.primary
    }

    Column(
        modifier = Modifier.fillMaxWidth().background(p.surface).border(1.dp, p.border).navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { onToggleExpand() }.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp, null, tint = p.textSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("BUILD CONSOLE", color = p.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text(
                text = buildStatus.label,
                color = statusColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(statusColor.copy(alpha = 0.16f)).padding(horizontal = 6.dp, vertical = 2.dp)
            )
            Spacer(Modifier.weight(1f))
            if (buildStatus == BuildStatus.BUILDING) {
                TextButton(onClick = onCancelBuild) { Text("Cancel", color = p.error, fontSize = 11.sp) }
            }
            if (buildStatus == BuildStatus.FAILED) {
                TextButton(onClick = onAiAnalyzeFailure) { Text("AI Analyze & Fix", color = p.secondary, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
        }

        if (expanded) {
            Row(modifier = Modifier.fillMaxWidth().background(p.bg).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("Output", "Runs", "APKs (${apks.size})").forEachIndexed { idx, label ->
                    val sel = activeTab == idx
                    Text(
                        text = label,
                        color = if (sel) p.primary else p.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(if (sel) p.elevated else p.bg).clickable { onSelectTab(idx) }.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Spacer(Modifier.weight(1f))
                if (activeTab == 0) {
                    IconButton(onClick = onClearLogs, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Rounded.DeleteSweep, "Clear", tint = p.textMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth().height(210.dp).background(p.bg).padding(8.dp)) {
                when (activeTab) {
                    0 -> LazyColumn {
                        items(logs) { entry ->
                            val c = when (entry.level) {
                                LogLevel.SUCCESS -> p.success
                                LogLevel.ERROR -> p.error
                                LogLevel.WARNING -> p.warning
                                LogLevel.COMMAND -> p.primary
                                LogLevel.INFO -> p.textSecondary
                            }
                            Text("[${entry.timestamp}] ${entry.message}", color = c, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                    1 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(runs, key = { it.id }) { run ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(p.surface).padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(run.name, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text("#${run.id} • ${run.status} / ${run.conclusion ?: "running"}", color = p.textMuted, fontSize = 10.sp)
                                }
                                if (run.conclusion == "success") {
                                    IconButton(onClick = { onDownloadRunApk(run.id) }) {
                                        Icon(Icons.Rounded.Download, "Download", tint = p.primary)
                                    }
                                }
                            }
                        }
                    }
                    2 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(apks, key = { it.file.absolutePath }) { apk ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(p.surface).border(1.dp, p.border, RoundedCornerShape(8.dp)).padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Android, null, tint = p.success, modifier = Modifier.size(24.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(apk.fileName, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${apk.packageName} • v${apk.versionName} • ${apk.sizeMb}", color = p.textSecondary, fontSize = 10.sp)
                                }
                                Button(
                                    onClick = { onInstallApk(apk) },
                                    colors = ButtonDefaults.buttonColors(containerColor = p.success),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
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

@Composable
fun NativeAiAgentDialog(
    sessions: List<ChatSession>,
    activeChatId: String,
    messages: List<AgentChatMessage>,
    busy: Boolean,
    chatMode: AiChatMode,
    agentMode: AgentMode,
    agentLangLabel: String,
    hasBuildError: Boolean,
    webSearchEnabled: Boolean,
    liveTelemetry: LiveCodingTelemetry?,
    activeProjectName: String,
    onToggleWebSearch: (Boolean) -> Unit,
    onNewChat: () -> Unit,
    onSelectChat: (String) -> Unit,
    onDeleteChat: (String) -> Unit,
    onSelectChatMode: (AiChatMode) -> Unit,
    onSelectAgentMode: (AgentMode) -> Unit,
    onRunPrompt: (String, Boolean) -> Unit,
    onRunPromptWithIdentity: (String, String, String, Uri?) -> Unit,
    onApplyPatches: (List<AgentFilePatch>) -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalOsPalette.current
    var promptInput by remember { mutableStateOf("") }
    var showChatsList by remember { mutableStateOf(false) }
    var modeMenuOpen by remember { mutableStateOf(false) }

    // Pre-Prompt App Identity Dialog for Builder & Agent Modes
    var pendingBuildPrompt by remember { mutableStateOf<String?>(null) }
    var setupAppName by remember(activeProjectName) { mutableStateOf(activeProjectName) }
    var setupPkgName by remember(activeProjectName) {
        val slug = activeProjectName.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "myapp" }
        mutableStateOf("com.osstudio.$slug")
    }
    var setupLogoUri by remember { mutableStateOf<Uri?>(null) }
    val identityLogoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) setupLogoUri = uri
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(16.dp))
                .padding(12.dp)
        ) {
            // Compact Top Bar: History | OS Studio AI | Mode Dropdown Pill | Web Toggle | New | Close
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showChatsList = !showChatsList }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.History, "Chats", tint = p.primary, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f)) {
                    Text("OS Studio AI", color = p.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("${chatMode.label} • $agentLangLabel", color = p.primary, fontSize = 10.sp, maxLines = 1)
                }

                // Compact Mode Switcher Pill (Chat / Builder / Agent)
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(p.primary.copy(alpha = 0.16f))
                            .border(1.dp, p.primary, RoundedCornerShape(10.dp))
                            .clickable { modeMenuOpen = true }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when (chatMode) {
                                AiChatMode.CHAT -> Icons.Rounded.ChatBubbleOutline
                                AiChatMode.BUILDER -> Icons.Rounded.Code
                                AiChatMode.AGENT -> Icons.Rounded.AutoAwesome
                            },
                            contentDescription = null,
                            tint = p.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(chatMode.label, color = p.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Icon(Icons.Rounded.ArrowDropDown, null, tint = p.primary, modifier = Modifier.size(14.dp))
                    }
                    DropdownMenu(
                        expanded = modeMenuOpen,
                        onDismissRequest = { modeMenuOpen = false },
                        modifier = Modifier.background(p.surface)
                    ) {
                        AiChatMode.entries.forEach { m ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(m.label, color = if (chatMode == m) p.primary else p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = when (m) {
                                                AiChatMode.CHAT -> "Normal AI chat + DuckDuckGo search"
                                                AiChatMode.BUILDER -> "Code & write files only (no APK build)"
                                                AiChatMode.AGENT -> "Full autonomous app + APK build + self-heal"
                                            },
                                            color = p.textMuted,
                                            fontSize = 10.sp
                                        )
                                    }
                                },
                                onClick = {
                                    onSelectChatMode(m)
                                    modeMenuOpen = false
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.width(4.dp))

                // Compact DuckDuckGo Web Search Pill
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (webSearchEnabled) p.success.copy(alpha = 0.16f) else p.elevated)
                        .border(1.dp, if (webSearchEnabled) p.success else p.border, RoundedCornerShape(10.dp))
                        .clickable { onToggleWebSearch(!webSearchEnabled) }
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Public, "DuckDuckGo Web", tint = if (webSearchEnabled) p.success else p.textMuted, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Web", color = if (webSearchEnabled) p.success else p.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.width(4.dp))
                IconButton(onClick = onNewChat, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Rounded.AddComment, "New Chat", tint = p.textSecondary, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Rounded.Close, "Close", tint = p.textSecondary, modifier = Modifier.size(17.dp))
                }
            }

            if (showChatsList) {
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    items(sessions, key = { it.id }) { s ->
                        val active = s.id == activeChatId
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) p.primary.copy(alpha = 0.2f) else p.elevated)
                                .border(1.dp, if (active) p.primary else p.border, RoundedCornerShape(8.dp))
                                .clickable { onSelectChat(s.id); showChatsList = false }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(s.title, color = p.textPrimary, fontSize = 11.sp, maxLines = 1)
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Rounded.Close,
                                "Delete Chat",
                                tint = p.textMuted,
                                modifier = Modifier.size(13.dp).clickable { onDeleteChat(s.id) }
                            )
                        }
                    }
                }
            }

            if (chatMode == AiChatMode.AGENT) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    AgentMode.entries.forEach { mode ->
                        FilterChip(
                            selected = agentMode == mode,
                            onClick = { onSelectAgentMode(mode) },
                            label = { Text(mode.label, fontSize = 10.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (hasBuildError) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { onRunPrompt("Analyze the build failure log and fix all broken files completely.", true) },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = p.secondary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.BuildCircle, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Auto-Analyze & Fix Build Failure", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = when (chatMode) {
                                    AiChatMode.CHAT -> "Chat Mode: Ask anything naturally — powered by Anonymous AI + Live DuckDuckGo Web Search."
                                    AiChatMode.BUILDER -> "Builder Mode: Unlimited live multi-file coding without triggering APK builds."
                                    AiChatMode.AGENT -> "Agent Mode: Antigravity Autonomous Engine — designs, codes, builds APK & self-heals non-stop."
                                },
                                color = p.textMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
                items(messages) { msg ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (msg.isUser) p.elevated else p.bg)
                            .border(1.dp, if (msg.builtApkName != null) p.success else p.border, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = if (msg.isUser) "You" else "OS Studio AI",
                            color = if (msg.isUser) p.primary else p.secondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(msg.text, color = p.textPrimary, fontSize = 12.sp, lineHeight = 18.sp)
                        if (msg.builtApkName != null) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Android, null, tint = p.success, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("APK Built: ${msg.builtApkName}", color = p.success, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (msg.patches.isNotEmpty() && chatMode != AiChatMode.CHAT) {
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { onApplyPatches(msg.patches) },
                                colors = ButtonDefaults.buttonColors(containerColor = p.success)
                            ) {
                                Text("Apply ${msg.patches.size} File(s)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Live Antigravity CLI Coding Telemetry Card (real-time files, line counts & streaming code!)
            if (busy && liveTelemetry != null) {
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.bg)
                        .border(1.dp, p.primary, RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = p.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(liveTelemetry.phase, color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (liveTelemetry.webQuery.isNotBlank()) {
                            Text("DDG", color = p.success, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (liveTelemetry.files.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(liveTelemetry.files) { fp ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (fp.isWriting) p.primary.copy(alpha = 0.2f) else p.elevated)
                                        .border(1.dp, if (fp.isWriting) p.primary else p.border, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 7.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        if (fp.isWriting) Icons.Rounded.Edit else Icons.Rounded.CheckCircle,
                                        null,
                                        tint = if (fp.isWriting) p.primary else p.success,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "${fp.path.substringAfterLast("/")} (${fp.lineCount}L)",
                                        color = p.textPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                    if (liveTelemetry.liveSnippet.isNotBlank()) {
                        Text(
                            text = liveTelemetry.liveSnippet,
                            color = p.textSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 13.sp,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(p.surface)
                                .padding(8.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = promptInput,
                    onValueChange = { promptInput = it },
                    placeholder = { Text("Message OS Studio AI (${chatMode.label})...", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = {
                        val text = promptInput.trim()
                        if (text.isNotBlank()) {
                            promptInput = ""
                            if (chatMode == AiChatMode.CHAT) {
                                onRunPrompt(text, false)
                            } else {
                                pendingBuildPrompt = text
                            }
                        }
                    },
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = p.bg)
                    else Text("Send", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Builder / Agent Pre-Prompt App Identity Setup Dialog (App Name, Package Name, Custom Logo)
    val queuedPrompt = pendingBuildPrompt
    if (queuedPrompt != null) {
        AlertDialog(
            onDismissRequest = { pendingBuildPrompt = null },
            containerColor = p.surface,
            title = {
                Column {
                    Text("Configure App Before ${chatMode.label}", color = p.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("Set App Name, Package ID & Logo (optional)", color = p.textMuted, fontSize = 11.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = setupAppName,
                        onValueChange = { setupAppName = it },
                        label = { Text("App Name", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = setupPkgName,
                        onValueChange = { setupPkgName = it },
                        label = { Text("Package Name", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { identityLogoPicker.launch("image/*") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Image, null, tint = p.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (setupLogoUri != null) "Custom Logo Selected (Tap to Change)" else "Pick App Logo Image (Overrides XML)",
                            fontSize = 11.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pText = queuedPrompt
                        pendingBuildPrompt = null
                        onRunPromptWithIdentity(pText, setupAppName, setupPkgName, setupLogoUri)
                        setupLogoUri = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.success)
                ) {
                    Text(if (chatMode == AiChatMode.AGENT) "Code & Build APK" else "Start Coding", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val pText = queuedPrompt
                        pendingBuildPrompt = null
                        onRunPrompt(pText, false)
                    }
                ) { Text("Skip Setup") }
            }
        )
    }
}

@Composable
fun SettingsModal(
    current: StudioSettings,
    onDismiss: () -> Unit,
    onSave: (StudioSettings) -> Unit,
    onExportKeystoreFile: (ByteArray) -> Unit,
    onOpenTerminalLogin: () -> Unit,
    onLogoutGitHub: () -> Unit
) {
    val p = LocalOsPalette.current
    val context = LocalContext.current
    var releaseBuild by remember { mutableStateOf(current.releaseBuild) }
    var buildAab by remember { mutableStateOf(current.buildAabBundle) }
    var enableR8 by remember { mutableStateOf(current.enableR8Shrink) }
    var autoBump by remember { mutableStateOf(current.autoVersionBump) }
    var privateRepos by remember { mutableStateOf(current.privateRepos) }
    var ksAlias by remember { mutableStateOf(current.keystoreAlias.ifBlank { "os_key" }) }
    var ksB64 by remember { mutableStateOf(current.keystoreBase64) }
    var updateRepo by remember { mutableStateOf(current.updateRepo) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(14.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("OS Studio Settings", color = p.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold)

            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(p.elevated).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("GitHub Account", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (current.githubUsername.isNotBlank()) "Connected as @${current.githubUsername}" else "Not connected",
                        color = p.textMuted,
                        fontSize = 11.sp
                    )
                }
                if (current.githubUsername.isNotBlank()) {
                    TextButton(onClick = onLogoutGitHub) { Text("Logout", color = p.error, fontSize = 11.sp) }
                } else {
                    Button(onClick = { onDismiss(); onOpenTerminalLogin() }) { Text("Chrome Login", fontSize = 11.sp) }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Signed Release APK Mode", color = p.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Switch(checked = releaseBuild, onCheckedChange = { releaseBuild = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Play Store .AAB Bundle Build", color = p.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Switch(checked = buildAab, onCheckedChange = { buildAab = it; if (it) releaseBuild = true })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("R8 Size Shrinker (Minify)", color = p.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Switch(checked = enableR8, onCheckedChange = { enableR8 = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Auto Version Bump", color = p.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Switch(checked = autoBump, onCheckedChange = { autoBump = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("New Repos Default Private", color = p.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Switch(checked = privateRepos, onCheckedChange = { privateRepos = it })
            }

            // In-App Permanent Keystore Vault
            Text("Permanent Keystore Vault (Zero-Uninstall OTA)", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = ksAlias, onValueChange = { ksAlias = it }, label = { Text("Key Alias") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        OsKeystoreGenerator.generatePermanentKeystoreBase64(alias = ksAlias.ifBlank { "os_key" })
                            .onSuccess { (b64, raw) ->
                                ksB64 = b64
                                onExportKeystoreFile(raw)
                                Toast.makeText(context, "Permanent Keystore generated & saved to Downloads!", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure {
                                Toast.makeText(context, "Keystore error: ${it.message}", Toast.LENGTH_SHORT).show()
                            }
                    },
                    modifier = Modifier.weight(1.2f),
                    colors = ButtonDefaults.buttonColors(containerColor = p.secondary)
                ) { Text("Generate Keystore", fontSize = 11.sp, fontWeight = FontWeight.Bold) }

                OutlinedButton(
                    onClick = {
                        if (ksB64.isNotBlank()) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("OS_KEYSTORE_B64", ksB64))
                            Toast.makeText(context, "OS_KEYSTORE_B64 copied!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = ksB64.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) { Text("Copy Base64", fontSize = 11.sp) }
            }
            OutlinedTextField(value = ksB64, onValueChange = { ksB64 = it }, label = { Text("OS_KEYSTORE_B64") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = updateRepo, onValueChange = { updateRepo = it }, label = { Text("OTA Release Repo (owner/repo)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Close") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    onSave(
                        current.copy(
                            releaseBuild = releaseBuild,
                            buildAabBundle = buildAab,
                            enableR8Shrink = enableR8,
                            autoVersionBump = autoBump,
                            privateRepos = privateRepos,
                            keystoreAlias = ksAlias,
                            keystoreBase64 = ksB64,
                            updateRepo = updateRepo
                        )
                    )
                    onDismiss()
                }) { Text("Save") }
            }
        }
    }
}
