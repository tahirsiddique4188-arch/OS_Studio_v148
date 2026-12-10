package com.osstudio.tahir.engine

import java.io.File

enum class ScanSeverity(val label: String) {
    CRITICAL("CRITICAL"),
    WARNING("WARNING"),
    INFO("INFO")
}

data class ScanFinding(
    val severity: ScanSeverity,
    val title: String,
    val detail: String,
    val relativePath: String,
    val missingPermission: String? = null
)

object OsProjectScanner {

    private val secretPatterns = listOf(
        "Hardcoded Google/Firebase API Key" to Regex("""AIza[0-9A-Za-z\-_]{20,}"""),
        "Hardcoded GitHub Token" to Regex("""(ghp_[0-9A-Za-z]{20,}|github_pat_[0-9A-Za-z_]{20,})"""),
        "Hardcoded OpenAI/Secret Key" to Regex("""sk-[0-9A-Za-z]{20,}"""),
        "Hardcoded Private Key Block" to Regex("""-----BEGIN (RSA |EC )?PRIVATE KEY-----""")
    )

    private val permissionUsageRules = listOf(
        Triple("android.permission.INTERNET", "Network/HTTP usage", Regex("""(OkHttpClient|HttpURLConnection|Retrofit|WebView|URL\()""")),
        Triple("android.permission.CAMERA", "Camera API usage", Regex("""(CameraManager|CameraX|ACTION_IMAGE_CAPTURE|android\.hardware\.camera)""")),
        Triple("android.permission.RECORD_AUDIO", "Microphone / AudioRecord usage", Regex("""(AudioRecord|MediaRecorder|SpeechRecognizer)""")),
        Triple("android.permission.ACCESS_FINE_LOCATION", "Location API usage", Regex("""(LocationManager|FusedLocationProviderClient)""")),
        Triple("android.permission.VIBRATE", "Vibrator API usage", Regex("""(Vibrator|VibrationEffect)""")),
        Triple("android.permission.SYSTEM_ALERT_WINDOW", "Floating Overlay usage", Regex("""(TYPE_APPLICATION_OVERLAY|canDrawOverlays)"""))
    )

    fun scanProject(projectDir: File): List<ScanFinding> {
        val findings = mutableListOf<ScanFinding>()
        val manifestFile = File(projectDir, "app/src/main/AndroidManifest.xml")
        val manifestText = if (manifestFile.exists()) runCatching { manifestFile.readText() }.getOrDefault("") else ""

        // Check Android 12+ exported attribute on launcher activity
        if (manifestText.isNotBlank() && manifestText.contains("android.intent.action.MAIN") && !manifestText.contains("android:exported=")) {
            findings.add(
                ScanFinding(
                    severity = ScanSeverity.CRITICAL,
                    title = "Missing android:exported on Launcher Activity",
                    detail = "Android 12+ (API 31+) requires android:exported=\"true\" on activities with intent-filters or installation will fail.",
                    relativePath = "app/src/main/AndroidManifest.xml"
                )
            )
        }

        val usedPermissions = mutableSetOf<Triple<String, String, String>>()
        val ignored = setOf(".git", "build", ".gradle", ".idea", "node_modules")

        projectDir.walkTopDown()
            .onEnter { !ignored.contains(it.name) }
            .filter { it.isFile && it.length() < 300_000L }
            .filter { it.extension.lowercase() in setOf("kt", "java", "xml", "dart", "kts", "gradle", "properties") }
            .forEach { file ->
                val rel = file.relativeTo(projectDir).path.replace("\\", "/")
                val text = runCatching { file.readText() }.getOrDefault("")

                // 1. Secret / Token scan
                secretPatterns.forEach { (label, regex) ->
                    if (regex.containsMatchIn(text)) {
                        findings.add(
                            ScanFinding(
                                severity = ScanSeverity.CRITICAL,
                                title = label,
                                detail = "Remove hardcoded credentials before building or pushing to GitHub.",
                                relativePath = rel
                            )
                        )
                    }
                }

                // 2. Brace balance crash/compile pre-check
                if (file.extension.lowercase() in setOf("kt", "java", "dart")) {
                    val opens = text.count { it == '{' }
                    val closes = text.count { it == '}' }
                    if (opens != closes) {
                        findings.add(
                            ScanFinding(
                                severity = ScanSeverity.CRITICAL,
                                title = "Unbalanced Curly Braces ({=$opens, }=$closes)",
                                detail = "This file will fail to compile until braces are balanced.",
                                relativePath = rel
                            )
                        )
                    }

                    // 3. Excessive unsafe !! check
                    val bangCount = Regex("!!").findAll(text).count()
                    if (bangCount >= 4) {
                        findings.add(
                            ScanFinding(
                                severity = ScanSeverity.WARNING,
                                title = "Unsafe Non-Null Assertions ($bangCount occurrences of !!)",
                                detail = "Consider replacing !! with safe calls (?.) or Elvis (?:) to prevent NullPointerException crashes.",
                                relativePath = rel
                            )
                        )
                    }

                    // 4. Collect used APIs for missing permission check
                    permissionUsageRules.forEach { (perm, reason, regex) ->
                        if (regex.containsMatchIn(text)) {
                            usedPermissions.add(Triple(perm, reason, rel))
                        }
                    }
                }
            }

        // Report missing manifest permissions
        if (manifestFile.exists()) {
            usedPermissions.distinctBy { it.first }.forEach { (perm, reason, rel) ->
                if (!manifestText.contains(perm)) {
                    findings.add(
                        ScanFinding(
                            severity = ScanSeverity.CRITICAL,
                            title = "Missing Permission: ${perm.substringAfterLast(".")}",
                            detail = "$reason detected in $rel, but $perm is missing from AndroidManifest.xml.",
                            relativePath = "app/src/main/AndroidManifest.xml",
                            missingPermission = perm
                        )
                    )
                }
            }
        }

        return findings.sortedBy { it.severity.ordinal }
    }

    fun autoFixMissingPermissions(projectDir: File, findings: List<ScanFinding>): Int {
        val manifestFile = File(projectDir, "app/src/main/AndroidManifest.xml")
        if (!manifestFile.exists()) return 0
        var txt = manifestFile.readText()
        var fixed = 0
        findings.mapNotNull { it.missingPermission }.distinct().forEach { perm ->
            if (!txt.contains(perm)) {
                txt = txt.replace("<application", "    <uses-permission android:name=\"$perm\" />\n    <application")
                fixed++
            }
        }
        if (fixed > 0) manifestFile.writeText(txt)
        return fixed
    }
}
