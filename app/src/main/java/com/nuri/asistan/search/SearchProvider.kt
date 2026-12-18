package com.nuri.asistan.search

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup

data class SearchResult(val title: String, val url: String, val snippet: String)

interface SearchProvider {
    suspend fun search(query: String, limit: Int = 5): List<SearchResult>
}

private val http = OkHttpClient()
private const val UA = "Mozilla/5.0 (Android 14; Mobile) OfflineAiAsistan/0.1"

private fun get(url: String): String =
    http.newCall(Request.Builder().url(url).header("User-Agent", UA).build())
        .execute().use { it.body?.string().orEmpty() }

/** Kendi PC'nde çalışan SearXNG (format=json açık olmalı). */
class SearxngSearch(private val baseUrl: String) : SearchProvider {
    override suspend fun search(query: String, limit: Int) = withContext(Dispatchers.IO) {
        val url = "$baseUrl/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query).addQueryParameter("format", "json").build()
        val arr = JSONObject(get(url.toString())).getJSONArray("results")
        (0 until minOf(limit, arr.length())).map {
            val o = arr.getJSONObject(it)
            SearchResult(o.optString("title"), o.optString("url"), o.optString("content"))
        }
    }
}

/** DuckDuckGo HTML sürümünü parse eder — anahtarsız ama sayfa yapısı değişirse bozulabilir. */
class DuckDuckGoSearch : SearchProvider {
    override suspend fun search(query: String, limit: Int) = withContext(Dispatchers.IO) {
        val url = "https://html.duckduckgo.com/html/".toHttpUrl().newBuilder()
            .addQueryParameter("q", query).build()
        Jsoup.parse(get(url.toString())).select("div.result").take(limit).map {
            SearchResult(
                title = it.select("a.result__a").text(),
                url = cleanDdgUrl(it.select("a.result__a").attr("href")),
                snippet = it.select(".result__snippet").text(),
            )
        }
    }
}

/** DuckDuckGo linkleri "//duckduckgo.com/l/?uddg=<gerçek adres>" biçiminde gelir. */
private fun cleanDdgUrl(href: String): String {
    val full = if (href.startsWith("//")) "https:$href" else href
    return runCatching { full.toHttpUrl().queryParameter("uddg") }.getOrNull() ?: full
}

/** Wikipedia arama API'si (anahtarsız). */
class WikipediaSearch(private val lang: String = "tr") : SearchProvider {
    override suspend fun search(query: String, limit: Int) = withContext(Dispatchers.IO) {
        val url = "https://$lang.wikipedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query").addQueryParameter("list", "search")
            .addQueryParameter("srsearch", query).addQueryParameter("format", "json")
            .addQueryParameter("srlimit", limit.toString()).build()
        val arr = JSONObject(get(url.toString())).getJSONObject("query").getJSONArray("search")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val title = o.getString("title")
            SearchResult(
                title,
                "https://$lang.wikipedia.org/wiki/${title.replace(' ', '_')}",
                Jsoup.parse(o.optString("snippet")).text(),
            )
        }
    }
}

/** Sırayla dener; ilk boş olmayan sonucu döner (ör. DuckDuckGo bozulursa Wikipedia). */
class FallbackSearch(private vararg val providers: SearchProvider) : SearchProvider {
    override suspend fun search(query: String, limit: Int): List<SearchResult> {
        var lastError: Exception? = null
        for (p in providers) {
            try {
                val r = p.search(query, limit).filter { it.title.isNotBlank() }
                if (r.isNotEmpty()) return r
            } catch (e: Exception) {
                lastError = e
            }
        }
        lastError?.let { throw it }
        return emptyList()
    }
}
