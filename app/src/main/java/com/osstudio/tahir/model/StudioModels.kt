package com.osstudio.tahir.model

import java.io.File

enum class OrbStyle(val label: String) {
    CUTE_GHOST("Cute Ghost"),
    NEURAL_ORB("3D Neural Orb"),
    PASTEL_JELLYFISH("Pastel Jellyfish")
}

enum class OrbSize(val label: String, val dpSize: Int) {
    SMALL("Small", 56),
    MEDIUM("Medium", 70),
    LARGE("Large", 86)
}

enum class StudioThemeMode(val label: String) {
    BLACK_NEON("Black Neon"),
    WHITE_COLORFUL("White Colorful")
}

enum class AgentMode(val label: String, val desc: String) {
    NORMAL("Normal", "Asks Yes/No confirmation before applying each code change"),
    TURBO("Turbo", "Autonomous coding, auto-build & self-healing without asking"),
    MANUAL("Manual", "Manual coding; AI analyzes & fixes errors if build fails")
}

enum class AiChatMode(val label: String, val desc: String) {
    CHAT("Chat", "Text-to-chat assistant for questions & code help"),
    BUILDER("Builder", "Generates & saves ALL project folders and files automatically"),
    AGENT("Agent", "Full autonomous: builds entire project + compiles APK + self-heals")
}

data class ChatSession(
    val id: String,
    val title: String,
    val updatedAt: String,
    val messages: List<AgentChatMessage> = emptyList()
)

enum class AppScreen {
    SETUP_TERMINAL,
    MAIN_DASHBOARD,
    IDE_WORKSPACE
}

enum class ProjectType(val label: String) {
    ANDROID_GRADLE("GRADLE"),
    FLUTTER("FLUTTER"),
    UNKNOWN("GENERIC")
}

enum class BuildStatus(val label: String) {
    IDLE("IDLE"),
    PUSHING("SYNCING"),
    BUILDING("BUILDING"),
    DOWNLOADING("DOWNLOADING"),
    SUCCESS("SUCCESS"),
    FAILED("FAILED")
}

enum class LogLevel {
    INFO, SUCCESS, WARNING, ERROR, COMMAND
}

data class ConsoleLog(
    val timestamp: String,
    val message: String,
    val level: LogLevel = LogLevel.INFO
)

data class OpenFileTab(
    val file: File,
    val relativePath: String,
    val content: String,
    val isModified: Boolean = false,
    val isImage: Boolean = false
)

data class FileTreeNode(
    val file: File,
    val relativePath: String,
    val depth: Int,
    val isDirectory: Boolean
)

data class GitHubRepoInfo(
    val name: String,
    val fullName: String,
    val isPrivate: Boolean,
    val defaultBranch: String,
    val updatedAt: String
)

data class DeviceAuthSession(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val intervalSec: Int
)

data class WorkflowRunInfo(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String?,
    val createdAt: String,
    val htmlUrl: String,
    val headSha: String = ""
)

data class ApkArtifactInfo(
    val file: File,
    val fileName: String,
    val sizeMb: String,
    val packageName: String,
    val versionName: String,
    val versionCode: String
)

data class AgentFilePatch(
    val relativePath: String,
    val content: String
)

data class AgentChatMessage(
    val isUser: Boolean,
    val text: String,
    val patches: List<AgentFilePatch> = emptyList(),
    val builtApkName: String? = null
)

data class AgentLanguageOption(
    val code: String,
    val label: String,
    val instructionName: String
)

object AgentLanguagePack {
    val all = listOf(
        AgentLanguageOption("en", "English (Default)", "English"),
        AgentLanguageOption("bn", "Bengali", "Bengali"),
        AgentLanguageOption("hi", "Hindi", "Hindi"),
        AgentLanguageOption("ur", "Urdu", "Urdu"),
        AgentLanguageOption("ar", "Arabic", "Arabic"),
        AgentLanguageOption("es", "Spanish", "Spanish")
    )

    fun byCode(code: String): AgentLanguageOption = all.firstOrNull { it.code == code } ?: all.first()
}

data class StudioSettings(
    val setupCompleted: Boolean = false,
    val githubToken: String = "",
    val githubUsername: String = "",
    val themeMode: StudioThemeMode = StudioThemeMode.BLACK_NEON,
    val agentMode: AgentMode = AgentMode.TURBO,
    val agentLanguageCode: String = "en",
    val releaseBuild: Boolean = false,
    val autoVersionBump: Boolean = false,
    val privateRepos: Boolean = true,
    val keystoreBase64: String = "",
    val keystoreAlias: String = "",
    val updateRepo: String = "tahirsiddique4188-arch/OsStudio",
    val buildAabBundle: Boolean = false,
    val enableR8Shrink: Boolean = false
)

data class OtaReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val isNewer: Boolean
)


enum class EncryptionLayer(val title: String, val desc: String, val power: String) {
    R8_OBFUSCATION("1. R8 / ProGuard Obfuscation", "Renames classes & methods to unreadable symbols + shrinks APK", "Medium"),
    STRING_AES_XOR("2. AES-256 / XOR String Encryption", "Encrypts strings & URLs inside OsStringVault", "Med-High"),
    HARDWARE_KEYSTORE("3. Hardware Keystore (AES-GCM)", "Secures app tokens in AndroidKeyStore hardware chip", "Very High"),
    NATIVE_CPP_SHIELD("4. Native C/C++ NDK Shield", "Generates JNI C++ native security library (.so)", "High"),
    SIGNATURE_ANTI_TAMPER("5. APK Signature & Anti-Tamper", "Verifies SHA-256 signing cert & blocks mod APKs", "High"),
    DEX_ANTI_HOOK("6. DEX & Anti-Hook Shield", "Runtime Frida / Xposed / Debugger & ClassLoader guard", "Maximum")
}


data class LiveCodedFileProgress(
    val path: String,
    val lineCount: Int,
    val isWriting: Boolean
)

data class LiveCodingTelemetry(
    val phase: String = "",
    val webQuery: String = "",
    val files: List<LiveCodedFileProgress> = emptyList(),
    val liveSnippet: String = ""
)
