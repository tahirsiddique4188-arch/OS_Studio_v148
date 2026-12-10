package com.osstudio.tahir.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WebSearchResult(
    val title: String,
    val snippet: String,
    val url: String
)

object OsWebSearchEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun searchDuckDuckGo(query: String, maxResults: Int = 5): List<WebSearchResult> = withContext(Dispatchers.IO) {
        val clean = query.trim().take(180)
        if (clean.isBlank()) return@withContext emptyList()
        runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val req = Request.Builder()
                .url("https://html.duckduckgo.com/html/?q=$encoded")
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val html = resp.body?.string().orEmpty()
                parseHtmlResults(html, maxResults)
            }
        }.getOrDefault(emptyList())
    }

    private fun parseHtmlResults(html: String, maxResults: Int): List<WebSearchResult> {
        val out = mutableListOf<WebSearchResult>()
        val titleRegex = Regex("<a[^>]*class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val snippetRegex = Regex("<a[^>]*class=\"result__snippet\"[^>]*>(.*?)</a>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        val titles = titleRegex.findAll(html).toList()
        val snippets = snippetRegex.findAll(html).toList()

        for (i in titles.indices) {
            if (out.size >= maxResults) break
            val rawUrl = titles[i].groupValues[1]
            val title = stripTags(titles[i].groupValues[2])
            val snippet = snippets.getOrNull(i)?.groupValues?.get(1)?.let { stripTags(it) }.orEmpty()
            val cleanUrl = extractDirectUrl(rawUrl)
            if (title.isNotBlank()) {
                out.add(WebSearchResult(title = title, snippet = snippet.take(240), url = cleanUrl))
            }
        }
        return out
    }

    private fun extractDirectUrl(raw: String): String {
        val uddgMatch = Regex("uddg=([^&]+)").find(raw)?.groupValues?.get(1)
        return if (!uddgMatch.isNullOrBlank()) {
            runCatching { java.net.URLDecoder.decode(uddgMatch, "UTF-8") }.getOrDefault(raw)
        } else {
            raw
        }
    }

    private fun stripTags(input: String): String {
        return input
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#x27;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun formatForPrompt(results: List<WebSearchResult>): String {
        if (results.isEmpty()) return ""
        return buildString {
            appendLine("\nLive DuckDuckGo Web Search Context:")
            results.forEachIndexed { idx, r ->
                appendLine("${idx + 1}. ${r.title} (${r.url})")
                if (r.snippet.isNotBlank()) appendLine("   ${r.snippet}")
            }
        }
    }
}
