package com.osstudio.tahir.engine

import android.util.Base64
import com.osstudio.tahir.model.DeviceAuthSession
import com.osstudio.tahir.model.GitHubRepoInfo
import com.osstudio.tahir.model.WorkflowRunInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

class GitHubCloudEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(45, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val apiBase = "https://api.github.com"

    // Standard open-source GitHub CLI public OAuth Device Flow client ID (same flow as Termux `gh auth login`)
    private val ghDeviceClientId = "178c6fc778ccc68e1d6a"

    suspend fun startDeviceAuth(): Result<DeviceAuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            val body = FormBody.Builder()
                .add("client_id", ghDeviceClientId)
                .add("scope", "repo workflow delete_repo")
                .build()
            val req = Request.Builder()
                .url("https://github.com/login/device/code")
                .header("Accept", "application/json")
                .header("User-Agent", "OsStudio-Android-v9.3")
                .post(body)
                .build()

            client.newCall(req).execute().use { resp ->
                val txt = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Device auth init failed (${resp.code}): $txt")
                val obj = JSONObject(txt)
                DeviceAuthSession(
                    deviceCode = obj.getString("device_code"),
                    userCode = obj.getString("user_code"),
                    verificationUri = obj.optString("verification_uri", "https://github.com/login/device"),
                    intervalSec = obj.optInt("interval", 5).coerceAtLeast(5)
                )
            }
        }
    }

    suspend fun pollDeviceToken(deviceCode: String): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val body = FormBody.Builder()
                .add("client_id", ghDeviceClientId)
                .add("device_code", deviceCode)
                .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                .build()
            val req = Request.Builder()
                .url("https://github.com/login/oauth/access_token")
                .header("Accept", "application/json")
                .header("User-Agent", "OsStudio-Android-v9.3")
                .post(body)
                .build()

            client.newCall(req).execute().use { resp ->
                val txt = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Token poll failed (${resp.code})")
                val obj = JSONObject(txt)
                if (obj.has("access_token")) {
                    obj.getString("access_token")
                } else {
                    val err = obj.optString("error", "")
                    if (err == "authorization_pending" || err == "slow_down") {
                        null
                    } else {
                        error("GitHub login error: $err")
                    }
                }
            }
        }
    }

    private fun authRequest(url: String, token: String): Request.Builder {
        return Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "OsStudio-Android-v9.3")
    }

    suspend fun getAuthenticatedUser(token: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = authRequest("$apiBase/user", token).get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("GitHub auth failed (${resp.code})")
                JSONObject(body).getString("login")
            }
        }
    }

    suspend fun listRepositories(token: String): Result<List<GitHubRepoInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = authRequest("$apiBase/user/repos?sort=updated&per_page=60", token).get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Failed to list repos (${resp.code})")
                val arr = JSONArray(body)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        add(
                            GitHubRepoInfo(
                                name = o.getString("name"),
                                fullName = o.getString("full_name"),
                                isPrivate = o.optBoolean("private", true),
                                defaultBranch = o.optString("default_branch", "main"),
                                updatedAt = o.optString("updated_at", "").take(10)
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun updateRepoVisibility(token: String, owner: String, repo: String, makePrivate: Boolean): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().put("private", makePrivate)
            val req = authRequest("$apiBase/repos/$owner/$repo", token)
                .patch(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Visibility update failed (${resp.code})")
                JSONObject(body).optBoolean("private", makePrivate)
            }
        }
    }

    suspend fun deleteRepository(token: String, owner: String, repo: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val req = authRequest("$apiBase/repos/$owner/$repo", token).delete().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 204) error("Delete failed (${resp.code})")
            }
        }
    }


    suspend fun downloadAnyRepoByUrl(token: String, rawUrlOrSlug: String): Result<Pair<String, ByteArray>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = rawUrlOrSlug.trim()
                .removeSuffix("/")
                .removeSuffix(".git")
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .trimStart('/')
            val parts = cleaned.split("/").filter { it.isNotBlank() }
            if (parts.size < 2) error("Invalid GitHub URL. Use https://github.com/owner/repo or owner/repo")
            val owner = parts[0]
            val repo = parts[1]

            // Discover default branch via GitHub API (works with or without token for public repos)
            val metaReqBuilder = Request.Builder()
                .url("$apiBase/repos/$owner/$repo")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "OsStudio-Android-v9.3")
            if (token.isNotBlank()) metaReqBuilder.header("Authorization", "Bearer $token")

            var defaultBranch = "main"
            runCatching {
                client.newCall(metaReqBuilder.get().build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        defaultBranch = JSONObject(resp.body?.string().orEmpty()).optString("default_branch", "main")
                    }
                }
            }

            // Try downloading zipball via API (works for private + public repos), fallback to codeload
            val zipReqBuilder = Request.Builder()
                .url("$apiBase/repos/$owner/$repo/zipball/$defaultBranch")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "OsStudio-Android-v9.3")
            if (token.isNotBlank()) zipReqBuilder.header("Authorization", "Bearer $token")

            val bytes = client.newCall(zipReqBuilder.get().build()).execute().use { resp ->
                if (resp.isSuccessful) {
                    resp.body?.bytes() ?: error("Empty archive")
                } else {
                    // Fallback public direct archive
                    val pubReq = Request.Builder()
                        .url("https://github.com/$owner/$repo/archive/refs/heads/$defaultBranch.zip")
                        .header("User-Agent", "OsStudio-Android-v9.3")
                        .get()
                        .build()
                    client.newCall(pubReq).execute().use { pubResp ->
                        if (!pubResp.isSuccessful) error("Could not clone $owner/$repo (HTTP ${pubResp.code})")
                        pubResp.body?.bytes() ?: error("Empty public archive")
                    }
                }
            }
            Pair(repo, bytes)
        }
    }

    suspend fun downloadRepoZip(token: String, owner: String, repo: String, branch: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val req = authRequest("$apiBase/repos/$owner/$repo/zipball/$branch", token).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Repo download failed (${resp.code})")
                resp.body?.bytes() ?: error("Empty zip response")
            }
        }
    }

    suspend fun ensureRepoExists(token: String, owner: String, repoName: String, isPrivate: Boolean): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val checkReq = authRequest("$apiBase/repos/$owner/$repoName", token).get().build()
            client.newCall(checkReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    return@runCatching obj.optString("default_branch", "main")
                }
            }
            val payload = JSONObject().apply {
                put("name", repoName)
                put("private", isPrivate)
                put("auto_init", true)
                put("description", "Managed by OS Studio v9.1")
            }
            val createReq = authRequest("$apiBase/user/repos", token)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(createReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Create repo failed (${resp.code}): $body")
                JSONObject(body).optString("default_branch", "main")
            }
        }
    }

    suspend fun pushProjectAtomic(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        projectDir: File,
        files: List<File>,
        commitMessage: String,
        onProgress: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val refReq = authRequest("$apiBase/repos/$owner/$repo/git/ref/heads/$branch", token).get().build()
            val headSha = client.newCall(refReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Branch ref error (${resp.code})")
                JSONObject(body).getJSONObject("object").getString("sha")
            }

            val treeArray = JSONArray()
            var uploadedCount = 0
            files.chunked(6).forEach { batch ->
                val batchResults = coroutineScope {
                    batch.map { file ->
                        async(Dispatchers.IO) {
                            val relPath = file.relativeTo(projectDir).path.replace("\\", "/")
                            val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                            val blobPayload = JSONObject().put("content", b64).put("encoding", "base64").toString()
                            var blobSha = ""
                            var lastErr = ""
                            for (attempt in 0..2) {
                                try {
                                    val blobReq = authRequest("$apiBase/repos/$owner/$repo/git/blobs", token)
                                        .post(blobPayload.toRequestBody(jsonMedia))
                                        .build()
                                    client.newCall(blobReq).execute().use { resp ->
                                        val body = resp.body?.string().orEmpty()
                                        if (resp.isSuccessful) {
                                            blobSha = JSONObject(body).getString("sha")
                                        } else {
                                            lastErr = "HTTP ${resp.code}"
                                        }
                                    }
                                } catch (e: Exception) {
                                    lastErr = e.message ?: "network error"
                                }
                                if (blobSha.isNotBlank()) break
                                delay(1000L * (attempt + 1))
                            }
                            if (blobSha.isBlank()) error("Blob failed for $relPath ($lastErr)")
                            Pair(relPath, blobSha)
                        }
                    }.awaitAll()
                }
                batchResults.forEach { (relPath, blobSha) ->
                    uploadedCount++
                    treeArray.put(JSONObject().apply {
                        put("path", relPath)
                        put("mode", if (relPath.endsWith("gradlew")) "100755" else "100644")
                        put("type", "blob")
                        put("sha", blobSha)
                    })
                }
                onProgress("Synced $uploadedCount/${files.size} files to GitHub...")
            }

            val treeReq = authRequest("$apiBase/repos/$owner/$repo/git/trees", token)
                .post(JSONObject().put("tree", treeArray).toString().toRequestBody(jsonMedia))
                .build()
            val newTreeSha = client.newCall(treeReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Create tree failed (${resp.code})")
                JSONObject(body).getString("sha")
            }

            val commitPayload = JSONObject().apply {
                put("message", commitMessage)
                put("tree", newTreeSha)
                put("parents", JSONArray().put(headSha))
            }
            val commitReq = authRequest("$apiBase/repos/$owner/$repo/git/commits", token)
                .post(commitPayload.toString().toRequestBody(jsonMedia))
                .build()
            val newCommitSha = client.newCall(commitReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Create commit failed (${resp.code})")
                JSONObject(body).getString("sha")
            }

            val patchPayload = JSONObject().put("sha", newCommitSha).put("force", true)
            val patchReq = authRequest("$apiBase/repos/$owner/$repo/git/refs/heads/$branch", token)
                .patch(patchPayload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(patchReq).execute().use { resp ->
                if (!resp.isSuccessful) error("Update ref failed (${resp.code})")
            }
            newCommitSha
        }
    }

    suspend fun listWorkflowRuns(token: String, owner: String, repo: String): Result<List<WorkflowRunInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = authRequest("$apiBase/repos/$owner/$repo/actions/runs?per_page=10", token).get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("List runs failed (${resp.code})")
                val arr = JSONObject(body).optJSONArray("workflow_runs") ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        val r = arr.getJSONObject(i)
                        add(
                            WorkflowRunInfo(
                                id = r.getLong("id"),
                                name = r.optString("name", "Build"),
                                status = r.optString("status", "unknown"),
                                conclusion = if (r.isNull("conclusion")) null else r.optString("conclusion"),
                                createdAt = r.optString("created_at", "").replace("T", " ").take(16),
                                htmlUrl = r.optString("html_url", ""),
                                headSha = r.optString("head_sha", "")
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun cancelWorkflowRun(token: String, owner: String, repo: String, runId: Long): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val req = authRequest("$apiBase/repos/$owner/$repo/actions/runs/$runId/cancel", token)
                .post("{}".toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 202) error("Cancel failed (${resp.code})")
            }
        }
    }

    suspend fun fetchRunFailureLogs(token: String, owner: String, repo: String, runId: Long): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val jobsReq = authRequest("$apiBase/repos/$owner/$repo/actions/runs/$runId/jobs", token).get().build()
            val failedJobId = client.newCall(jobsReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Failed to fetch jobs (${resp.code})")
                val jobs = JSONObject(body).optJSONArray("jobs") ?: JSONArray()
                var targetId: Long? = null
                for (i in 0 until jobs.length()) {
                    val job = jobs.getJSONObject(i)
                    if (job.optString("conclusion") == "failure") {
                        targetId = job.getLong("id")
                        break
                    }
                }
                targetId ?: if (jobs.length() > 0) jobs.getJSONObject(0).getLong("id") else error("No jobs found")
            }

            val logReq = authRequest("$apiBase/repos/$owner/$repo/actions/jobs/$failedJobId/logs", token).get().build()
            client.newCall(logReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Log download failed (${resp.code})")
                val ansiRegex = Regex("\u001B\\[[;\\d]*m")
                val tsRegex = Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d+Z\\s*")
                val allLines = raw.lines()
                    .map { tsRegex.replace(ansiRegex.replace(it, ""), "") }
                    .filterNot { l ->
                        l.contains("Node.js 20 actions are deprecated", ignoreCase = true) ||
                            l.contains("FORCE_JAVASCRIPT_ACTIONS_TO_NODE24", ignoreCase = true) ||
                            l.contains("deprecation-of-node-20", ignoreCase = true) ||
                            l.startsWith("Downloading https://") ||
                            l.startsWith("............")
                    }

                val keptIndices = linkedSetOf<Int>()
                val primaryTriggers = listOf(
                    "e: file://", "e: ", "FAILURE:", "* What went wrong:",
                    "Execution failed for task", "Unresolved reference",
                    "No value passed for parameter", "Type mismatch",
                    "Argument type mismatch", "Overload resolution ambiguity",
                    "AAPT:", "Manifest merger failed", "Could not resolve",
                    "Could not find", "Syntax error", "Expecting ",
                    "error: ", "Compilation error"
                )
                allLines.forEachIndexed { idx, line ->
                    if (primaryTriggers.any { line.contains(it, ignoreCase = true) }) {
                        val from = (idx - 2).coerceAtLeast(0)
                        val to = (idx + 5).coerceAtMost(allLines.lastIndex)
                        for (k in from..to) keptIndices.add(k)
                    }
                }
                if (keptIndices.isNotEmpty()) {
                    keptIndices.sorted().joinToString("\n") { allLines[it] }.take(8000)
                } else {
                    allLines.takeLast(80).joinToString("\n").take(6000)
                }
            }
        }
    }

    suspend fun downloadApkFromRun(token: String, owner: String, repo: String, runId: Long, outputDir: File): Result<List<File>> = withContext(Dispatchers.IO) {
        runCatching {
            val artReq = authRequest("$apiBase/repos/$owner/$repo/actions/runs/$runId/artifacts", token).get().build()
            val downloadUrl = client.newCall(artReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Artifacts fetch failed (${resp.code})")
                val arr = JSONObject(body).optJSONArray("artifacts") ?: JSONArray()
                if (arr.length() == 0) error("No APK artifacts found for run $runId")
                arr.getJSONObject(0).getString("archive_download_url")
            }

            val zipReq = authRequest(downloadUrl, token).get().build()
            val zipBytes = client.newCall(zipReq).execute().use { resp ->
                if (!resp.isSuccessful) error("Artifact zip download failed (${resp.code})")
                resp.body?.bytes() ?: error("Empty artifact archive")
            }

            val savedApks = mutableListOf<File>()
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && (entry.name.endsWith(".apk", ignoreCase = true) || entry.name.endsWith(".aab", ignoreCase = true))) {
                        val baseName = File(entry.name).name
                        val target = File(outputDir, "${repo}_run${runId}_$baseName")
                        FileOutputStream(target).use { fos -> zis.copyTo(fos) }
                        savedApks.add(target)
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            if (savedApks.isEmpty()) error("No .apk file inside artifact zip")
            savedApks
        }
    }

    suspend fun publishReleaseWithApk(
        token: String,
        owner: String,
        repo: String,
        tagName: String,
        releaseNotes: String,
        apkFile: File
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("tag_name", tagName)
                put("name", "Release $tagName")
                put("body", releaseNotes.ifBlank { "Published via OS Studio v9.1" })
                put("draft", false)
                put("prerelease", false)
            }
            val createReq = authRequest("$apiBase/repos/$owner/$repo/releases", token)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            val uploadUrlTemplate = client.newCall(createReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("Release create failed (${resp.code}): ${body.take(180)}")
                JSONObject(body).getString("upload_url")
            }
            val uploadUrl = uploadUrlTemplate.substringBefore(Char(123)) + "?name=" + java.net.URLEncoder.encode(apkFile.name, "UTF-8")
            val apkReq = Request.Builder()
                .url(uploadUrl)
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/vnd.github+json")
                .header("Content-Type", "application/vnd.android.package-archive")
                .header("User-Agent", "OsStudio-Android-v9.3")
                .post(apkFile.readBytes().toRequestBody("application/vnd.android.package-archive".toMediaType()))
                .build()
            client.newCall(apkReq).execute().use { resp ->
                if (!resp.isSuccessful) error("APK asset upload failed (${resp.code})")
            }
            tagName
        }
    }


    suspend fun enableGitHubPages(
        token: String,
        owner: String,
        repo: String,
        branch: String = "main"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val fallbackUrl = "https://$owner.github.io/$repo/"
            val sourceObj = JSONObject()
                .put("branch", branch)
                .put("path", "/")
            val payload = JSONObject().put("source", sourceObj).toString()

            val postReq = authRequest("$apiBase/repos/$owner/$repo/pages", token)
                .post(payload.toRequestBody(jsonMedia))
                .build()
            client.newCall(postReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    return@runCatching JSONObject(body).optString("html_url", fallbackUrl).ifBlank { fallbackUrl }
                }
                if (resp.code != 409 && resp.code != 422) {
                    error("GitHub Pages enable failed (${resp.code}): ${body.take(180)}")
                }
            }

            // Already enabled -> fetch live URL
            val getReq = authRequest("$apiBase/repos/$owner/$repo/pages", token).get().build()
            client.newCall(getReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    return@runCatching JSONObject(body).optString("html_url", fallbackUrl).ifBlank { fallbackUrl }
                }
            }
            fallbackUrl
        }
    }

}
