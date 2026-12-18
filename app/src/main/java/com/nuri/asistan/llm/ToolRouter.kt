package com.nuri.asistan.llm

import com.nuri.asistan.search.SearchProvider

/** Model çıktısındaki <tool>search: ...</tool> çağrılarını yakalar ve çalıştırır. */
class ToolRouter(private val search: SearchProvider) {

    private val toolRegex = Regex("<tool>\\s*search:\\s*(.+?)\\s*</tool>", RegexOption.DOT_MATCHES_ALL)

    fun findSearchQuery(modelOutput: String): String? =
        toolRegex.find(modelOutput)?.groupValues?.get(1)

    suspend fun runSearch(query: String): String {
        val results = search.search(query, limit = 5)
        return buildString {
            append("<tool_result>\n")
            results.forEachIndexed { i, r ->
                append("[${i + 1}] ${r.title}\n${r.url}\n${r.snippet}\n\n")
            }
            append("</tool_result>")
        }
    }

    companion object {
        const val SYSTEM_PROMPT = """Sen kullanıcının kişisel asistanısın. Türkçe, kısa ve net cevap ver.
Güncel bilgi gerekiyorsa SADECE şunu yaz: <tool>search: arama sorgusu</tool>
Sonuçlar <tool_result> içinde gelince onları kullanarak cevapla ve kaynak numaralarını belirt."""
    }
}
