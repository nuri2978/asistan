package com.nuri.asistan.search

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

/** [content]: sayfanın kendisinden alınmış, sorguyla ilgili metin parçaları (snippet'ten daha güvenilir). */
data class SearchResult(val title: String, val url: String, val snippet: String, val content: String = "")

interface SearchProvider {
    suspend fun search(query: String, limit: Int = 5): List<SearchResult>
}

class SearchException(message: String) : Exception(message)

private val http = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(10, TimeUnit.SECONDS)
    .followRedirects(true)
    .build()

private const val UA = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

private fun Request.Builder.browserHeaders() = header("User-Agent", UA)
    .header("Accept-Language", "tr-TR,tr;q=0.9,en;q=0.6")
    .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")

private fun get(url: String): String =
    http.newCall(Request.Builder().url(url).browserHeaders().build()).execute().use {
        if (!it.isSuccessful) throw SearchException("HTTP ${it.code}: ${url.substringBefore('?')}")
        it.body?.string().orEmpty()
    }

/** Kendi PC'nde çalışan SearXNG (format=json açık olmalı). */
class SearxngSearch(private val baseUrl: String) : SearchProvider {
    override suspend fun search(query: String, limit: Int) = withContext(Dispatchers.IO) {
        val url = "$baseUrl/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query).addQueryParameter("format", "json")
            .addQueryParameter("language", "tr-TR").build()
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
        // POST + Türkiye bölgesi (kl=tr-tr): GET isteklerine bot engeli daha sık geliyor
        val body = FormBody.Builder().add("q", query).add("kl", "tr-tr").build()
        val html = http.newCall(
            Request.Builder().url("https://html.duckduckgo.com/html/").post(body).browserHeaders()
                .header("Referer", "https://html.duckduckgo.com/").build(),
        ).execute().use { it.body?.string().orEmpty() }
        val doc = Jsoup.parse(html)
        val results = doc.select("div.result:not(.result--ad)").take(limit).map {
            SearchResult(
                title = it.select("a.result__a").text(),
                url = cleanDdgUrl(it.select("a.result__a").attr("href")),
                snippet = it.select(".result__snippet").text(),
            )
        }.filter { it.title.isNotBlank() && it.url.startsWith("http") }
        if (results.isEmpty()) {
            val blocked = html.contains("anomaly", true) || html.contains("captcha", true)
            throw SearchException(if (blocked) "DuckDuckGo aramayı engelledi (bot koruması)" else "DuckDuckGo sonuç döndürmedi")
        }
        results
    }
}

/** DuckDuckGo linkleri "//duckduckgo.com/l/?uddg=<gerçek adres>" biçiminde gelir. */
private fun cleanDdgUrl(href: String): String {
    val full = if (href.startsWith("//")) "https:$href" else href
    return runCatching { full.toHttpUrl().queryParameter("uddg") }.getOrNull() ?: full
}

/** Wikipedia arama API'si (anahtarsız). Ansiklopedik bilgi için iyi, GÜNCEL olaylar için uygun değil. */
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

/** Sırayla dener; ilk boş olmayan sonucu döner. Hepsi başarısızsa hataları birlikte bildirir. */
class FallbackSearch(private vararg val providers: SearchProvider) : SearchProvider {
    override suspend fun search(query: String, limit: Int): List<SearchResult> {
        val errors = mutableListOf<String>()
        for (p in providers) {
            try {
                val r = p.search(query, limit).filter { it.title.isNotBlank() }
                if (r.isNotEmpty()) return r
            } catch (e: Exception) {
                errors += e.message ?: e.javaClass.simpleName
            }
        }
        if (errors.isNotEmpty()) throw SearchException(errors.joinToString("; "))
        return emptyList()
    }
}

/**
 * İlk sonuçların sayfalarını açıp sorgu kelimelerini içeren paragrafları çıkarır.
 * Arama snippet'leri çoğu zaman eski/genel olduğundan (ör. "Fenerbahçe - Beşiktaş derbisi" haberi)
 * modelin sayfanın kendisini görmesi doğruluğu ciddi artırır.
 */
object PageReader {
    private val STOP = setOf("bugün", "yarın", "dün", "kim", "kiminle", "ne", "nedir", "nasıl", "mı", "mi", "mu", "mü",
        "ile", "ve", "bir", "bu", "şu", "için", "kaç", "hangi", "zaman", "saat", "olacak", "yapacak")

    suspend fun enrich(results: List<SearchResult>, query: String, pages: Int = 3, maxChars: Int = 1500): List<SearchResult> =
        coroutineScope {
            val words = query.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 && it !in STOP }
            results.mapIndexed { i, r ->
                async(Dispatchers.IO) {
                    if (i >= pages || r.url.endsWith(".pdf")) return@async r
                    val text = withTimeoutOrNull(7000) { runCatching { extract(r.url, words, maxChars) }.getOrNull() }
                    if (text.isNullOrBlank()) r else r.copy(content = text)
                }
            }.awaitAll()
        }

    private fun extract(url: String, words: List<String>, maxChars: Int): String {
        val doc = Jsoup.parse(get(url).take(800_000), url)
        doc.select("script, style, nav, footer, header, aside, form, noscript, iframe").remove()
        val blocks = doc.select("p, li, td, th, h1, h2, h3, time, span.date, div.match, div.fixture")
            .map { it.ownText().ifBlank { it.text() }.trim() }
            .filter { it.length in 15..600 }
            .distinct()
        val scored = blocks.mapIndexed { idx, b ->
            val low = b.lowercase()
            Triple(idx, b, words.count { low.contains(it) } + if (Regex("\\d{1,2}[:.]\\d{2}|\\d{1,2} \\p{L}+ 20\\d\\d").containsMatchIn(b)) 1 else 0)
        }.filter { it.third > 0 }.sortedByDescending { it.third }
        val picked = scored.take(12).sortedBy { it.first }.map { it.second }
        return buildString {
            for (p in picked) {
                if (length + p.length > maxChars) break
                append(p).append('\n')
            }
        }.trim()
    }
}
