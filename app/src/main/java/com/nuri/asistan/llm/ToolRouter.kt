package com.nuri.asistan.llm

import com.nuri.asistan.search.SearchProvider
import com.nuri.asistan.search.SearchResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Model çıktısındaki <tool>search: ...</tool> çağrılarını yakalar ve çalıştırır. */
class ToolRouter(private val search: SearchProvider?) {

    val enabled get() = search != null

    fun findSearchQuery(modelOutput: String): String? =
        TOOL_REGEX.find(modelOutput)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    /** Üretim sırasında: araç çağrısı tamamlandı mı? (tamamlandıysa üretimi durdururuz) */
    fun isToolCallComplete(partial: String) = enabled && partial.contains("</tool>")

    suspend fun runSearch(query: String): List<SearchResult> = search?.search(query, limit = 5).orEmpty()

    fun systemPrompt(memories: List<String> = emptyList()): String {
        val today = SimpleDateFormat("d MMMM yyyy, EEEE", Locale("tr")).format(Date())
        return buildString {
            append("Sen kullanıcının telefonunda çalışan kişisel asistanısın. Bugün: $today.\n")
            append("Kullanıcıyla Türkçe konuş. Kısa, net ve doğru cevap ver. Bilmediğin şeyi uydurma.\n")
            if (memories.isNotEmpty()) {
                append("\nKullanıcı hakkında bildiklerin:\n")
                memories.forEach { append("- ").append(it).append('\n') }
                append('\n')
            }
            append(
                "Kullanıcı kendisi hakkında kalıcı bir bilgi (adı, işi, ailesi, tercihleri, hedefleri gibi) " +
                    "paylaşırsa veya bir şeyi hatırlamanı isterse, cevabının en sonuna kısa bir cümleyle şunu ekle:\n" +
                    "<remember>öğrendiğin bilgi</remember>\n",
            )
            if (enabled) {
                append(
                    "Güncel bilgi (haberler, fiyatlar, hava, yeni olaylar) veya emin olmadığın bir bilgi " +
                        "gerekiyorsa başka hiçbir şey yazmadan SADECE şunu yaz:\n" +
                        "<tool>search: arama sorgusu</tool>\n" +
                        "Arama sonuçları <tool_result> içinde gelince onları kullanarak cevap ver ve " +
                        "kullandığın kaynakları [1], [2] gibi numaralarla belirt.",
                )
            }
        }
    }

    companion object {
        private val TOOL_REGEX = Regex("<tool>\\s*search\\s*:\\s*(.+?)\\s*</tool>", RegexOption.DOT_MATCHES_ALL)
        private val REMEMBER_REGEX = Regex("<remember>(.+?)</remember>", RegexOption.DOT_MATCHES_ALL)
        private val REMEMBER_PARTIAL = Regex("<remember>.*$", RegexOption.DOT_MATCHES_ALL)
        private val USER_REMEMBER = Regex(
            "^\\s*(hatırla|unutma|aklında tut|not al)\\s*[:,!-]?\\s*(.{3,})$",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )

        /** Model çıktısındaki <remember> bilgileri. */
        fun findMemories(text: String): List<String> =
            REMEMBER_REGEX.findAll(text).map { it.groupValues[1].trim() }.filter { it.isNotEmpty() }.toList()

        /** "Hatırla: ..." ile başlayan kullanıcı mesajı. */
        fun explicitMemory(userText: String): String? = USER_REMEMBER.find(userText)?.groupValues?.get(2)?.trim()

        private val THINK_REGEX = Regex("<think>.*?(</think>|$)", RegexOption.DOT_MATCHES_ALL)

        fun formatResults(query: String, results: List<SearchResult>): String = buildString {
            append("<tool_result>\nSorgu: $query\n")
            if (results.isEmpty()) append("Sonuç bulunamadı.\n")
            results.forEachIndexed { i, r ->
                append("[${i + 1}] ${r.title}\n${r.url}\n${r.snippet.take(400)}\n\n")
            }
            append("</tool_result>\nBu sonuçlara göre kullanıcının sorusunu cevapla.")
        }

        /** Qwen3'ün <think> bloklarını ve araç etiketlerini kullanıcıya gösterilecek metinden ayıklar. */
        fun cleanForDisplay(text: String): String = text.replace(THINK_REGEX, "")
            .replace(REMEMBER_REGEX, "").replace(REMEMBER_PARTIAL, "").trim()
    }
}
