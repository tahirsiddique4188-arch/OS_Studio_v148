package com.osstudio.tahir.engine

import com.osstudio.tahir.model.AgentFilePatch
import com.osstudio.tahir.model.AgentMode
import com.osstudio.tahir.model.AiChatMode
import com.osstudio.tahir.model.LiveCodedFileProgress
import com.osstudio.tahir.model.LiveCodingTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * OsAnonymousEngine v9.1 — Unlimited Smart Self-Healing Autonomous Engine
 * - Zero artificial retry limit: keeps recovering cleanly with capped backoff until success or user Cancel
 * - Smart compiler-error pinpointing + gradle dependency awareness so fixes succeed cleanly without messy loops
 */
object OsAnonymousEngine {

    private const val BASE_URL = "https://gemini.google.com"
    private const val APP_URL = "$BASE_URL/app"
    private const val STREAM_URL = "$BASE_URL/_/BardChatUi/data/assistant.lamda.BardFrontendService/StreamGenerate"
    private const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/146.0.0.0 Safari/537.36"

    private data class AnonTokens(val snlm0e: String, val bl: String, val fSid: String, val fetchedAtMs: Long)

    @Volatile private var cachedTokens: AnonTokens? = null
    @Volatile private var sessionMeta: Triple<String, String, String>? = null
    private val reqIdCounter = AtomicInteger((100000..499999).random())

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
            .connectTimeout(45, TimeUnit.SECONDS)
            .readTimeout(300, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .callTimeout(360, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun resetSession() {
        cachedTokens = null
        sessionMeta = null
        runCatching { client.connectionPool.evictAll() }
    }

    private fun fetchAnonymousTokens(forceRefresh: Boolean): AnonTokens? {
        val now = System.currentTimeMillis()
        val existing = cachedTokens
        if (!forceRefresh && existing != null && (now - existing.fetchedAtMs) < 15 * 60 * 1000L) {
            return existing
        }

        val req = Request.Builder()
            .url(APP_URL)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Cookie", "SOCS=CAESHAgBEhJnd3NfMjAyNDAxMDEtMF9SQzIaAmVuIAEaBgiA_LCsBg")
            .get()
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.string().orEmpty()
                val snlm0e = Regex("\"SNlM0e\"\\s*[: ,]\\s*\"([^\"]+)\"").find(html)?.groupValues?.get(1)
                    ?: Regex("data-at=\"([^\"]+)\"").find(html)?.groupValues?.get(1)
                    ?: ""
                val bl = Regex("\"cfb2h\"\\s*[: ,]\\s*\"([^\"]+)\"").find(html)?.groupValues?.get(1)
                    ?: Regex("data-cfb2h=\"([^\"]+)\"").find(html)?.groupValues?.get(1)
                    ?: "boq_gemini-web-uiserver_${SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())}.00_p0"
                val fSid = Regex("\"FdrFJe\"\\s*[: ,]\\s*\"([^\"]+)\"").find(html)?.groupValues?.get(1)
                    ?: Regex("data-f-sid=\"([^\"]+)\"").find(html)?.groupValues?.get(1)
                    ?: ""
                AnonTokens(snlm0e, bl, fSid, now).also { cachedTokens = it }
            }
        }.getOrNull()
    }

    private fun extractStrings(node: Any?, out: MutableList<String>) {
        when (node) {
            is String -> {
                val s = node.trim()
                if (s.isNotEmpty() && !s.startsWith("rc_") && !s.startsWith("c_") && !s.startsWith("r_") && !s.startsWith("http")) {
                    out.add(s)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) extractStrings(node.opt(i), out)
            }
        }
    }

    private fun parseWrbFrLine(line: String): String {
        val trimmed = line.trim()
        if (!trimmed.startsWith("[")) return ""
        var best = ""
        try {
            val outer = JSONArray(trimmed)
            for (i in 0 until outer.length()) {
                val item = outer.optJSONArray(i) ?: continue
                if (item.optString(0) == "wrb.fr") {
                    val payloadStr = item.optString(2, "")
                    if (payloadStr.isNotBlank()) {
                        val inner = JSONArray(payloadStr)
                        val convArr = inner.optJSONArray(1)
                        val cid = convArr?.optString(0, "").orEmpty()
                        val rid = convArr?.optString(1, "").orEmpty()
                        val candidates = inner.optJSONArray(4)
                        val rcid = candidates?.optJSONArray(0)?.optString(0, "").orEmpty()
                        if (cid.startsWith("c_") && rid.startsWith("r_") && rcid.startsWith("rc_")) {
                            sessionMeta = Triple(cid, rid, rcid)
                        }
                        if (candidates != null && candidates.length() > 0) {
                            val cand = candidates.optJSONArray(0)
                            val textParts = cand?.optJSONArray(1)
                            if (textParts != null && textParts.length() > 0) {
                                val t = textParts.optString(0, "").trim()
                                if (t.length > best.length) best = t
                            }
                            if (best.isEmpty()) {
                                val fallback = mutableListOf<String>()
                                extractStrings(cand, fallback)
                                val longest = fallback.maxByOrNull { it.length }.orEmpty()
                                if (longest.length > best.length) best = longest
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return best
    }

    fun extractHighSignalErrorLog(rawLog: String): String {
        val lines = rawLog.lines()
        val important = lines.filter { l ->
            l.contains("e: ", ignoreCase = true) ||
                l.contains("error:", ignoreCase = true) ||
                l.contains("FAILURE:", ignoreCase = true) ||
                l.contains("Unresolved reference", ignoreCase = true) ||
                l.contains("Type mismatch", ignoreCase = true) ||
                l.contains("Exception", ignoreCase = true) ||
                l.contains("Execution failed", ignoreCase = true) ||
                l.contains("What went wrong", ignoreCase = true)
        }
        val selected = if (important.isNotEmpty()) important.takeLast(80) else lines.takeLast(60)
        return selected.joinToString("\n").take(5500)
    }

    fun detectFailingRelativePath(rawLog: String): String? {
        val match = Regex("(app/src/main/[^\\s:]+\\.(?:kt|java|xml)|lib/[^\\s:]+\\.dart|app/build\\.gradle(?:\\.kts)?)").find(rawLog)
        return match?.groupValues?.getOrNull(1)
    }

    suspend fun runAgentPrompt(
        userTask: String,
        languageName: String,
        agentMode: AgentMode,
        chatMode: AiChatMode = AiChatMode.AGENT,
        recentHistorySummary: String = "",
        extraContextFiles: Map<String, String> = emptyMap(),
        projectFileList: List<String>,
        activeFilePath: String?,
        activeFileContent: String?,
        buildErrorLog: String?,
        webSearchContext: String = "",
        onStatusUpdate: ((String) -> Unit)? = null,
        onStreamUpdate: ((String) -> Unit)? = null
    ): Result<Pair<String, List<AgentFilePatch>>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedCode = activeFileContent?.let {
                if (it.length > 9000) it.take(4500) + "\n// ... [middle omitted for speed] ...\n" + it.takeLast(4000)
                else it
            }.orEmpty()

            val fullPrompt = buildString {
                appendLine("You are OS Studio Antigravity-Grade Autonomous Android/Flutter AI Engineer.")
                appendLine("IMPORTANT: Always reply and explain in $languageName.")
                when (chatMode) {
                    AiChatMode.CHAT -> {
                        appendLine("MODE: CHAT ONLY. Answer clearly and conversationally. Do NOT output FILE: blocks unless explicitly asked.")
                    }
                    AiChatMode.BUILDER -> {
                        appendLine("MODE: FULL MULTI-FILE PROJECT BUILDER. Architect a clean modular project with ALL needed folders & files (Manifest, Gradle, Models, ViewModel, Theme, Screens, MainActivity) using FILE: <relative/path> blocks.")
                    }
                    AiChatMode.AGENT -> {
                        appendLine("MODE: AUTONOMOUS AGENT (BUILD + COMPILE + SELF-HEAL). Architect & fix ALL needed files cleanly so the APK compiles with zero errors. Never leave unresolved references, missing imports, or broken Compose Material3 APIs.")
                    }
                }
                if (recentHistorySummary.isNotBlank()) {
                    appendLine("\nConversation Context:")
                    appendLine(recentHistorySummary.take(1800))
                }
                appendLine("Output EACH created/updated file using this exact format:")
                appendLine("FILE: relative/path/to/File.kt")
                appendLine("```kotlin")
                appendLine("// complete compilable file content with zero placeholders")
                appendLine("```")
                if (projectFileList.isNotEmpty()) {
                    appendLine("\nProject Files: ${projectFileList.take(30).joinToString(", ")}")
                }
                if (!activeFilePath.isNullOrBlank() && trimmedCode.isNotBlank()) {
                    appendLine("\nActive File ($activeFilePath):")
                    appendLine("```")
                    appendLine(trimmedCode)
                    appendLine("```")
                }
                extraContextFiles.forEach { (relPath, content) ->
                    if (content.isNotBlank()) {
                        appendLine("\nTarget / Context File ($relPath):")
                        appendLine("```")
                        appendLine(content.take(12000))
                        appendLine("```")
                    }
                }
                if (webSearchContext.isNotBlank()) {
                    appendLine(webSearchContext.take(2800))
                }
                if (!buildErrorLog.isNullOrBlank()) {
                    appendLine("\nCompiler / Build Errors (Fix the EXACT root cause cleanly):")
                    appendLine(extractHighSignalErrorLog(buildErrorLog))
                }
                appendLine("\nUser Request: $userTask")
            }

            var finalReply = ""
            var attempt = 0

            // Unlimited smart recovery loop until valid reply OR coroutine cancelled by user!
            while (currentCoroutineContext().isActive && finalReply.isBlank()) {
                if (attempt > 0) {
                    val waitMs = (attempt * 1500L).coerceAtMost(8000L)
                    onStatusUpdate?.invoke("Smart auto-recovery (Attempt #${attempt + 1})...")
                    resetSession()
                    delay(waitMs)
                }

                val tokens = fetchAnonymousTokens(forceRefresh = attempt > 0)
                if (tokens == null) {
                    attempt++
                    continue
                }

                val usePrevMeta = (attempt == 0 && fullPrompt.length < 4000)
                val prev = if (usePrevMeta) sessionMeta else null
                val innerArr = JSONArray().apply {
                    put(JSONArray().put(fullPrompt))
                    put(JSONObject.NULL)
                    if (prev != null) {
                        put(JSONArray().put(prev.first).put(prev.second).put(prev.third))
                    } else {
                        put(JSONObject.NULL)
                    }
                }
                val fReq = JSONArray().put(JSONObject.NULL).put(innerArr.toString()).toString()
                val formBuilder = FormBody.Builder().add("f.req", fReq)
                if (tokens.snlm0e.isNotBlank()) formBuilder.add("at", tokens.snlm0e)

                val reqId = reqIdCounter.addAndGet(100000)
                val postUrl = buildString {
                    append(STREAM_URL)
                    append("?bl=").append(URLEncoder.encode(tokens.bl, "UTF-8"))
                    if (tokens.fSid.isNotBlank()) append("&f.sid=").append(URLEncoder.encode(tokens.fSid, "UTF-8"))
                    append("&hl=en&_reqid=").append(reqId).append("&rt=c")
                }

                val postReq = Request.Builder()
                    .url(postUrl)
                    .header("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8")
                    .header("Origin", BASE_URL)
                    .header("Referer", APP_URL)
                    .header("X-Same-Domain", "1")
                    .header("User-Agent", DESKTOP_UA)
                    .header("Cookie", "SOCS=CAESHAgBEhJnd3NfMjAyNDAxMDEtMF9SQzIaAmVuIAEaBgiA_LCsBg")
                    .post(formBuilder.build())
                    .build()

                try {
                    client.newCall(postReq).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            resetSession()
                            return@use
                        }
                        val stream = resp.body?.byteStream() ?: return@use
                        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                            var line: String? = null
                            while (currentCoroutineContext().isActive && reader.readLine().also { line = it } != null) {
                                val parsed = parseWrbFrLine(line ?: continue)
                                if (parsed.length > finalReply.length) {
                                    finalReply = parsed
                                    onStreamUpdate?.invoke(finalReply)
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                    resetSession()
                }

                attempt++
            }

            if (finalReply.isBlank()) error("Cancelled by user.")
            val patches = parseFilePatches(finalReply, activeFilePath)
            Pair(finalReply, patches)
        }
    }

    fun parseLiveTelemetry(partialText: String, phase: String, webQuery: String = ""): LiveCodingTelemetry {
        val fileRegex = Regex("""(?m)^(?:\*\*|#\s*)?FILE:\s*([^\r\n*`]+)""" )
        val matches = fileRegex.findAll(partialText).toList()
        val files = mutableListOf<LiveCodedFileProgress>()
        for (i in matches.indices) {
            val path = matches[i].groupValues[1].trim()
            val start = matches[i].range.last + 1
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else partialText.length
            val chunk = partialText.substring(start, end)
            val lines = chunk.lines().count { l ->
                val t = l.trim()
                t.isNotEmpty() && !t.startsWith("```")
            }
            val isLast = (i == matches.lastIndex) && !chunk.trimEnd().endsWith("```")
            files.add(LiveCodedFileProgress(path = path, lineCount = lines, isWriting = isLast))
        }
        val activePhase = when {
            files.isNotEmpty() && files.last().isWriting ->
                "Coding ${files.last().path.substringAfterLast("/")} (${files.last().lineCount} lines)..."
            files.isNotEmpty() ->
                "Generated ${files.size} file(s) — finalizing..."
            else -> phase
        }
        val snippet = partialText.lines()
            .filter { it.isNotBlank() && !it.trim().startsWith("```") }
            .takeLast(8)
            .joinToString("\n")
            .take(480)
        return LiveCodingTelemetry(
            phase = activePhase,
            webQuery = webQuery,
            files = files,
            liveSnippet = snippet
        )
    }

    fun parseFilePatches(replyText: String, fallbackPath: String?): List<AgentFilePatch> {
        val patches = mutableListOf<AgentFilePatch>()
        val multiRegex = Regex("FILE:\\s*([^\\n`]+)\\s*\\n```[a-zA-Z0-9_-]*\\n([\\s\\S]*?)```")
        multiRegex.findAll(replyText).forEach { m ->
            val path = m.groupValues[1].trim().trimStart('/')
            val code = m.groupValues[2].trim()
            if (path.isNotBlank() && code.isNotBlank() && isCodeBalanced(path, code)) {
                patches.add(AgentFilePatch(path, code))
            }
        }
        if (patches.isEmpty() && !fallbackPath.isNullOrBlank()) {
            val singleRegex = Regex("```[a-zA-Z0-9_-]*\\n([\\s\\S]*?)```")
            val code = singleRegex.find(replyText)?.groupValues?.getOrNull(1)?.trim()
            if (!code.isNullOrBlank() && isCodeBalanced(fallbackPath, code)) {
                patches.add(AgentFilePatch(fallbackPath, code))
            }
        }
        return patches
    }

    private fun isCodeBalanced(path: String, code: String): Boolean {
        if (!path.endsWith(".kt") && !path.endsWith(".java") && !path.endsWith(".dart")) return true
        return code.count { it == '{' } == code.count { it == '}' }
    }
}
