package com.osstudio.tahir.engine

import android.content.Context
import com.osstudio.tahir.model.OtaReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

object OsOtaUpdater {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun getInstalledVersionName(context: Context): String {
        return runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "9.1.0"
        }.getOrDefault("9.1.0")
    }

    suspend fun checkLatestRelease(
        context: Context,
        repoSlug: String,
        githubToken: String
    ): Result<OtaReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = repoSlug.trim().removePrefix("https://github.com/").trim('/')
            if (!cleanRepo.contains("/")) error("Invalid update repo format. Use owner/repo")

            val reqBuilder = Request.Builder()
                .url("https://api.github.com/repos/$cleanRepo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "OsStudio-OTA-v9.1")
            if (githubToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $githubToken")
            }

            client.newCall(reqBuilder.get().build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code == 404) error("No GitHub Release published yet in $cleanRepo")
                if (!resp.isSuccessful) error("Update check failed (HTTP ${resp.code})")

                val obj = JSONObject(body)
                val tag = obj.optString("tag_name", "v9.1.0")
                val name = obj.optString("name", tag)
                val notes = obj.optString("body", "Bug fixes and improvements.")
                val assets = obj.optJSONArray("assets")

                var apkUrl = ""
                var apkName = "OsStudio_$tag.apk"
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        val n = a.optString("name", "")
                        if (n.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url", "")
                            apkName = n
                            break
                        }
                    }
                }
                if (apkUrl.isBlank()) error("Latest release ($tag) has no .apk asset attached.")

                val currentVer = getInstalledVersionName(context)
                val isNewer = compareVersions(tag, currentVer) > 0
                OtaReleaseInfo(tag, name, notes, apkUrl, apkName, isNewer)
            }
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        release: OtaReleaseInfo,
        githubToken: String,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val outDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "OsStudio_Updates").apply { mkdirs() }
            val outFile = File(outDir, release.apkFileName)

            val reqBuilder = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("User-Agent", "OsStudio-OTA-v9.1")
            if (githubToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer $githubToken")
            }

            client.newCall(reqBuilder.get().build()).execute().use { resp ->
                if (!resp.isSuccessful) error("APK download failed (HTTP ${resp.code})")
                val body = resp.body ?: error("Empty APK response")
                val total = body.contentLength()
                var downloaded = 0L
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buf = ByteArray(16384)
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0) {
                                onProgress(((downloaded * 100) / total).toInt().coerceIn(0, 100))
                            }
                        }
                    }
                }
            }
            outFile
        }
    }

    private fun compareVersions(remoteTag: String, localVer: String): Int {
        val r = remoteTag.lowercase().removePrefix("v").split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val l = localVer.lowercase().removePrefix("v").split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(r.size, l.size)
        for (i in 0 until maxLen) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv.compareTo(lv)
        }
        return 0
    }
}
