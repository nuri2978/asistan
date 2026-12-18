package com.nuri.asistan.llm

import com.nuri.asistan.search.PageReader
import com.nuri.asistan.search.SearchProvider
import com.nuri.asistan.search.SearchResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Model çıktısındaki <tool>search: ...</tool> çağrılarını yakalar ve çalıştırır. */
class ToolRouter(private val search: SearchProvider?, private val freshSearch: SearchProvider? = search) {

    val enabled get() = search != null

    fun findSearchQuery(modelOutput: String): String? =
        TOOL_REGEX.find(modelOutput)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    /** Üretim sırasında: araç çağrısı tamamlandı mı? (tamamlandıysa üretimi durdururuz) */
    fun isToolCallComplete(partial: String) = enabled && partial.contains("</tool>")

    /**
     * Güncel bilgi isteyen sorularda Wikipedia'yı atlayan sağlayıcıyı kullanır ve ilk sayfaların içeriğini okur.
     * (Wikipedia "Fenerbahçe" araması "Beşiktaş–Fenerbahçe rekabeti" maddesi döndürür; model bunu bugünkü maç sanır.)
     */
    suspend fun runSearch(query: String, fresh: Boolean = needsFreshInfo(query)): List<SearchResult> {
        val provider = (if (fresh) freshSearch else search) ?: return emptyList()
        val results = provider.search(query, limit = 6)
        return PageReader.enrich(results, query)
    }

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
                        "Arama sonuçları <tool_result> içinde gelince SADECE oradaki bilgiyi kullanarak cevap ver ve " +
                        "kaynakları [1], [2] gibi numaralarla belirt. Sonuçlarda cevap açıkça yoksa tahmin etme, " +
                        "'arama sonuçlarında bulamadım' de. Tarihlere dikkat et: eski tarihli haberleri bugünün bilgisi sanma.",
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

        private val FRESH_WORDS = listOf(
            "bugün", "bu akşam", "bu gece", "yarın", "dün", "şu an", "şimdi", "güncel", "son dakika", "haber",
            "maç", "skor", "fikstür", "puan durumu", "kim kazandı", "kaç kaç", "transfer",
            "hava durumu", "hava nasıl", "fiyat", "kaç tl", "dolar", "euro", "altın", "borsa", "bitcoin", "kur",
            "seçim", "deprem", "nöbetçi", "vizyondaki", "bu hafta", "bu ay", "en son", "yeni çıkan",
        )

        /** Soru güncel bilgi gerektiriyor mu? (Küçük modeller arama yapmayı çoğu zaman atladığı için kodla karar veriyoruz.) */
        fun needsFreshInfo(text: String): Boolean {
            val low = text.lowercase(Locale("tr"))
            return FRESH_WORDS.any { low.contains(it) } || Regex("\\b20[2-9]\\d\\b").containsMatchIn(low)
        }

        /** "bugün/yarın" gibi göreli ifadeleri arama motorunun anlayacağı tarihe çevirir. */
        fun datedQuery(text: String): String {
            val cal = java.util.Calendar.getInstance()
            val low = text.lowercase(Locale("tr"))
            when {
                low.contains("yarın") -> cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
                low.contains("dün") -> cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
            }
            val date = SimpleDateFormat("d MMMM yyyy", Locale("tr")).format(cal.time)
            val q = text.replace(Regex("[?!.]+$"), "").take(150)
            return if (needsFreshInfo(text)) "$q $date" else q
        }

        fun formatResults(query: String, results: List<SearchResult>, error: String? = null): String = buildString {
            val today = SimpleDateFormat("d MMMM yyyy EEEE", Locale("tr")).format(Date())
            append("<tool_result>\nBugünün tarihi: $today\nSorgu: $query\n")
            if (error != null) append("Arama hatası: $error\n")
            if (results.isEmpty()) append("Sonuç bulunamadı.\n")
            results.forEachIndexed { i, r ->
                append("[${i + 1}] ${r.title}\n${r.url}\n${r.snippet.take(300)}\n")
                if (r.content.isNotBlank()) append("Sayfadan: ${r.content}\n")
                append('\n')
            }
            append("</tool_result>\n")
            append("Sadece yukarıdaki sonuçlara dayanarak cevapla; sonuçlarda yoksa bulamadığını söyle.")
        }

        /** Qwen3'ün <think> bloklarını ve araç etiketlerini kullanıcıya gösterilecek metinden ayıklar. */
        fun cleanForDisplay(text: String): String = text.replace(THINK_REGEX, "")
            .replace(REMEMBER_REGEX, "").replace(REMEMBER_PARTIAL, "").trim()
    }
}
