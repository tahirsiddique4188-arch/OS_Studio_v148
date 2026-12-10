package com.osstudio.tahir.engine

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

data class PreFlightReport(
    val autoFixesApplied: List<String>,
    val blockingLocalIssues: List<String>,
    val brokenFiles: Map<String, String>
)

data class AntigravityDiagnosis(
    val category: String,
    val primarySummary: String,
    val failingFiles: List<String>,
    val missingSymbols: List<String>,
    val surgicalContextFiles: Map<String, String>,
    val playbookHint: String,
    val errorFingerprint: String
)

object OsAntigravityDoctor {

    /**
     * Runs locally on-device in <300ms BEFORE pushing to GitHub Actions.
     * Auto-fixes deterministic Gradle cache/AndroidX issues and catches broken Kotlin/XML
     * syntax immediately so you never waste a 3-minute cloud build on a simple typo.
     */
    fun runPreFlightHeal(projectDir: File): PreFlightReport {
        val autoFixes = mutableListOf<String>()
        val blockingIssues = mutableListOf<String>()
        val brokenFiles = linkedMapOf<String, String>()

        // 1. Ensure fast Gradle build caching & AndroidX in gradle.properties
        val isAndroidGradle = File(projectDir, "app/build.gradle.kts").exists() ||
            File(projectDir, "app/build.gradle").exists()
        if (isAndroidGradle) {
            val propsFile = File(projectDir, "gradle.properties")
            val existing = if (propsFile.exists()) runCatching { propsFile.readText() }.getOrDefault("") else ""
            val additions = mutableListOf<String>()
            if (!existing.contains("android.useAndroidX=true")) {
                additions.add("android.useAndroidX=true")
            }
            if (!existing.contains("org.gradle.caching=true")) {
                additions.add("org.gradle.caching=true")
            }
            if (!existing.contains("org.gradle.parallel=true")) {
                additions.add("org.gradle.parallel=true")
            }
            if (!existing.contains("org.gradle.jvmargs=")) {
                additions.add("org.gradle.jvmargs=-Xmx3072m -Dfile.encoding=UTF-8")
            }
            if (additions.isNotEmpty()) {
                val merged = buildString {
                    if (existing.isNotBlank()) {
                        append(existing.trimEnd())
                        append("\n")
                    }
                    additions.forEach { appendLine(it) }
                }
                runCatching {
                    propsFile.writeText(merged)
                    autoFixes.add("Enabled Gradle cache + parallel build in gradle.properties")
                }
            }
        }

        // 2. Fast local Kotlin brace/paren & XML syntax pre-check
        val srcRoot = File(projectDir, "app/src/main")
        if (srcRoot.exists()) {
            srcRoot.walkTopDown()
                .filter { it.isFile && it.length() < 250_000L }
                .forEach { file ->
                    val rel = file.relativeTo(projectDir).path.replace("\\", "/")
                    when (file.extension.lowercase()) {
                        "kt" -> {
                            val code = runCatching { file.readText() }.getOrDefault("")
                            val syntaxErr = checkKotlinStructure(code)
                            if (syntaxErr != null) {
                                blockingIssues.add("$rel: $syntaxErr")
                                if (brokenFiles.size < 6) {
                                    brokenFiles[rel] = code.take(12_000)
                                }
                            }
                        }
                        "xml" -> {
                            val xmlErr = checkXmlValid(file)
                            if (xmlErr != null) {
                                blockingIssues.add("$rel: $xmlErr")
                                if (brokenFiles.size < 6) {
                                    brokenFiles[rel] = runCatching { file.readText() }.getOrDefault("").take(12_000)
                                }
                            }
                        }
                    }
                }
        }

        return PreFlightReport(
            autoFixesApplied = autoFixes,
            blockingLocalIssues = blockingIssues,
            brokenFiles = brokenFiles
        )
    }

    /**
     * Antigravity-grade multi-file root-cause analyzer for failed Cloud Builds.
     * Extracts ALL failing files + exact error line numbers, greps companion symbol definitions,
     * and constructs targeted surgical code slices so AI fixes ALL errors in 1 single cycle.
     */
    fun analyzeBuildFailure(projectDir: File, rawErrorLog: String): AntigravityDiagnosis {
        val cleanedLog = stripNoiseLines(rawErrorLog)
        val fileLineMap = extractAllFailingFilesAndLines(projectDir, cleanedLog)
        val missingSymbols = extractMissingSymbols(cleanedLog)
        val category = classifyFailureCategory(cleanedLog)

        val surgicalContext = linkedMapOf<String, String>()

        // 1. Attach ALL failing files (up to 7) with surgical line-window slicing around EVERY error line
        fileLineMap.entries.take(7).forEach { (relPath, errorLines) ->
            val file = File(projectDir, relPath)
            if (file.exists() && file.length() < 250_000L) {
                val content = runCatching { file.readText() }.getOrDefault("")
                if (content.isNotBlank()) {
                    surgicalContext[relPath] = buildSurgicalSlice(content, errorLines, maxChars = 11_500)
                }
            }
        }

        // 2. Cross-file symbol lookup: find where unresolved symbols are defined across the project
        if (missingSymbols.isNotEmpty() && surgicalContext.size < 9) {
            val symbolDefs = findSymbolDefinitionFiles(projectDir, missingSymbols, surgicalContext.keys)
            symbolDefs.entries.take(3).forEach { (relPath, content) ->
                if (surgicalContext.size < 10) {
                    surgicalContext[relPath] = content.take(8_000)
                }
            }
        }

        // 3. Always include build configuration files if Gradle/Compose/Dependency/Manifest error
        val alwaysInclude = listOf(
            "app/build.gradle.kts",
            "app/build.gradle",
            "build.gradle.kts",
            "gradle/libs.versions.toml",
            "app/src/main/AndroidManifest.xml"
        )
        alwaysInclude.forEach { rel ->
            if (!surgicalContext.containsKey(rel) && surgicalContext.size < 11) {
                val f = File(projectDir, rel)
                if (f.exists() && f.length() < 45_000L) {
                    val txt = runCatching { f.readText() }.getOrDefault("")
                    if (txt.isNotBlank()) surgicalContext[rel] = txt.take(7_000)
                }
            }
        }

        val playbook = buildPlaybookHint(category, fileLineMap.keys.toList(), missingSymbols)
        val highSignal = OsAnonymousEngine.extractHighSignalErrorLog(cleanedLog)
        val fingerprint = "$category|" + fileLineMap.keys.sorted().joinToString(",") + "|" +
            highSignal.lines().take(4).joinToString(" ").take(160)

        val summary = buildString {
            append("[$category] ")
            if (fileLineMap.isNotEmpty()) {
                append("${fileLineMap.size} file(s): ${fileLineMap.keys.take(3).joinToString(", ") { it.substringAfterLast("/") }}")
            } else {
                append("Build configuration error")
            }
            if (missingSymbols.isNotEmpty()) {
                append(" | Symbols: ${missingSymbols.take(4).joinToString(", ")}")
            }
        }

        return AntigravityDiagnosis(
            category = category,
            primarySummary = summary,
            failingFiles = fileLineMap.keys.toList(),
            missingSymbols = missingSymbols,
            surgicalContextFiles = surgicalContext,
            playbookHint = playbook,
            errorFingerprint = fingerprint
        )
    }

    private fun stripNoiseLines(raw: String): String {
        val tsRegex = Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d+Z\\s*")
        return raw.lines()
            .map { tsRegex.replace(it, "") }
            .filterNot { l ->
                l.contains("Node.js 20 actions are deprecated", ignoreCase = true) ||
                    l.contains("FORCE_JAVASCRIPT_ACTIONS_TO_NODE24", ignoreCase = true) ||
                    l.contains("deprecation-of-node-20", ignoreCase = true) ||
                    l.contains("actions/setup-java@v4", ignoreCase = true)
            }
            .joinToString("\n")
    }

    private fun extractAllFailingFilesAndLines(
        projectDir: File,
        log: String
    ): LinkedHashMap<String, MutableSet<Int>> {
        val result = linkedMapOf<String, MutableSet<Int>>()
        val pattern = Regex(
            "(?:file:///)?(?:[^\\s:]*?/)?((?:app/src/main/[^\\s:]+\\.(?:kt|java|xml))|(?:lib/[^\\s:]+\\.dart)|(?:app/build\\.gradle(?:\\.kts)?)|(?:build\\.gradle(?:\\.kts)?)|(?:settings\\.gradle(?:\\.kts)?))(?::(\\d+))?"
        )
        pattern.findAll(log).forEach { m ->
            val rel = m.groupValues[1].trimStart('/')
            val lineNum = m.groupValues.getOrNull(2)?.toIntOrNull()
            if (File(projectDir, rel).exists()) {
                val set = result.getOrPut(rel) { linkedSetOf() }
                if (lineNum != null && lineNum > 0) set.add(lineNum)
            }
        }
        return result
    }

    private fun extractMissingSymbols(log: String): List<String> {
        val symbols = linkedSetOf<String>()
        val patterns = listOf(
            Regex("Unresolved reference:?\\s+([A-Za-z_][A-Za-z0-9_]*)"),
            Regex("Cannot find symbol.*?([A-Za-z_][A-Za-z0-9_]*)"),
            Regex("No value passed for parameter '([A-Za-z_][A-Za-z0-9_]*)'"),
            Regex("Class '([A-Za-z_][A-Za-z0-9_]*)' is not abstract")
        )
        patterns.forEach { rx ->
            rx.findAll(log).forEach { m ->
                val sym = m.groupValues.getOrNull(1)?.trim().orEmpty()
                if (sym.length >= 2) symbols.add(sym)
            }
        }
        return symbols.take(10)
    }

    private fun findSymbolDefinitionFiles(
        projectDir: File,
        symbols: List<String>,
        alreadyIncluded: Set<String>
    ): Map<String, String> {
        val found = linkedMapOf<String, String>()
        val srcDir = File(projectDir, "app/src/main/java")
        if (!srcDir.exists()) return found

        val defPatterns = symbols.map { sym ->
            Regex("\\b(?:class|interface|object|enum\\s+class|data\\s+class|sealed\\s+class|fun|typealias)\\s+${Regex.escape(sym)}\\b")
        }

        srcDir.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java") && it.length() < 120_000L }
            .forEach { file ->
                if (found.size >= 4) return@forEach
                val rel = file.relativeTo(projectDir).path.replace("\\", "/")
                if (rel in alreadyIncluded) return@forEach
                val text = runCatching { file.readText() }.getOrDefault("")
                if (defPatterns.any { it.containsMatchIn(text) }) {
                    found[rel] = text
                }
            }
        return found
    }

    private fun buildSurgicalSlice(content: String, errorLines: Set<Int>, maxChars: Int): String {
        if (content.length <= maxChars || errorLines.isEmpty()) {
            return content.take(maxChars)
        }
        val lines = content.lines()
        val keep = BooleanArray(lines.size)
        // Always keep package + imports header (first 40 lines)
        for (i in 0 until minOf(40, lines.size)) keep[i] = true
        // Keep +-45 lines around every failing line number
        errorLines.forEach { errLine ->
            val idx = (errLine - 1).coerceIn(0, lines.lastIndex)
            val from = (idx - 45).coerceAtLeast(0)
            val to = (idx + 45).coerceAtMost(lines.lastIndex)
            for (i in from..to) keep[i] = true
        }

        val sb = StringBuilder()
        var skipping = false
        for (i in lines.indices) {
            if (keep[i]) {
                skipping = false
                val marker = if ((i + 1) in errorLines) " // <--- COMPILER ERROR LINE ${i + 1}" else ""
                sb.appendLine("${i + 1}: ${lines[i]}$marker")
            } else if (!skipping) {
                skipping = true
                sb.appendLine("// ... [unchanged lines omitted] ...")
            }
            if (sb.length >= maxChars) break
        }
        return sb.toString()
    }

    private fun classifyFailureCategory(log: String): String = when {
        log.contains("AAPT:", ignoreCase = true) || log.contains("resource ", ignoreCase = true) && log.contains("not found", ignoreCase = true) ->
            "AAPT_RESOURCE"
        log.contains("Manifest merger failed", ignoreCase = true) ->
            "MANIFEST_MERGE"
        log.contains("Could not resolve", ignoreCase = true) || log.contains("Could not find", ignoreCase = true) ->
            "GRADLE_DEPENDENCY"
        log.contains("Unresolved reference", ignoreCase = true) || log.contains("Type mismatch", ignoreCase = true) || log.contains("e: ", ignoreCase = false) ->
            "KOTLIN_COMPILE"
        log.contains("Execution failed for task ':app:ksp", ignoreCase = true) || log.contains("kapt", ignoreCase = true) ->
            "ANNOTATION_PROCESSOR"
        else -> "GRADLE_BUILD"
    }

    private fun buildPlaybookHint(
        category: String,
        failingFiles: List<String>,
        missingSymbols: List<String>
    ): String = buildString {
        append("ANTIGRAVITY ROOT-CAUSE DIAGNOSIS ($category): ")
        when (category) {
            "KOTLIN_COMPILE" -> append(
                "Fix ALL Kotlin compilation errors across ALL ${failingFiles.size.coerceAtLeast(1)} affected file(s) in ONE single pass. " +
                "Verify every import, Compose Material3 parameter name, nullability, and function signature against the attached companion definition files."
            )
            "AAPT_RESOURCE" -> append(
                "Fix all missing/invalid XML resources, drawable references, or styles in res/ and AndroidManifest.xml cleanly."
            )
            "MANIFEST_MERGE" -> append(
                "Resolve AndroidManifest.xml merger conflicts (add tools:replace or remove duplicate attributes/providers)."
            )
            "GRADLE_DEPENDENCY" -> append(
                "Fix invalid or incompatible dependency coordinates/versions in app/build.gradle.kts and ensure repositories include google() and mavenCentral()."
            )
            else -> append(
                "Identify the exact root cause from the compiler/Gradle log and output complete compilable replacement files for EVERY broken file at once."
            )
        }
        if (missingSymbols.isNotEmpty()) {
            append(" Missing/mismatched symbols detected: ${missingSymbols.joinToString(", ")}.")
        }
    }

    private fun checkKotlinStructure(code: String): String? {
        // Skip heuristic brace scan on files using raw strings or nested string templates (${...})
        val tripleQuoteMarker = Char(34).toString().repeat(3)
        val templateMarker = Char(36).toString() + Char(123).toString()
        if (code.contains(templateMarker) || code.contains(tripleQuoteMarker)) return null
        var braces = 0
        var parens = 0
        var inStr = false
        var inChar = false
        var inLineComment = false
        var inBlockComment = false
        var i = 0
        while (i < code.length) {
            val c = code[i]
            val next = if (i + 1 < code.length) code[i + 1] else '\u0000'
            when {
                inLineComment -> if (c == '\n') inLineComment = false
                inBlockComment -> if (c == '*' && next == '/') { inBlockComment = false; i++ }
                inStr -> if (c == '\\') i++ else if (c == '"') inStr = false
                inChar -> if (c == '\\') i++ else if (c == '\'') inChar = false
                else -> when {
                    c == '/' && next == '/' -> { inLineComment = true; i++ }
                    c == '/' && next == '*' -> { inBlockComment = true; i++ }
                    c == '"' -> inStr = true
                    c == '\'' -> inChar = true
                    c == '{' -> braces++
                    c == '}' -> braces--
                    c == '(' -> parens++
                    c == ')' -> parens--
                }
            }
            i++
        }
        return when {
            inStr -> "Unclosed string literal"
            braces != 0 -> "Unbalanced curly braces (delta=$braces)"
            parens != 0 -> "Unbalanced parentheses (delta=$parens)"
            else -> null
        }
    }

    private fun checkXmlValid(file: File): String? {
        return runCatching {
            val factory = DocumentBuilderFactory.newInstance()
            factory.newDocumentBuilder().parse(file)
            null
        }.getOrElse { e ->
            "Invalid XML: ${e.message?.take(120) ?: "Parse failure"}"
        }
    }
}
