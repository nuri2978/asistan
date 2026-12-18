package com.nuri.asistan.report

import com.nuri.asistan.data.ChatRepository
import com.nuri.asistan.data.Message
import com.nuri.asistan.data.Report
import com.nuri.asistan.llm.ChatMessage
import com.nuri.asistan.llm.GenParams
import com.nuri.asistan.llm.LlmEngine
import com.nuri.asistan.llm.ToolRouter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Sohbetleri Markdown rapora çevirir; model yüklüyse önce her sohbeti, sonra tümünü özetler (map-reduce). */
object ReportGenerator {
    private val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("tr"))
    private val dayFmt = SimpleDateFormat("d MMMM yyyy", Locale("tr"))

    fun toMarkdown(title: String, messages: List<Message>, summary: String? = null): String =
        buildString {
            append("# $title\n\n")
            summary?.let { append("## Özet\n\n$it\n\n") }
            append("## Sohbet\n\n")
            appendTranscript(this, messages)
        }

    private fun appendTranscript(sb: StringBuilder, messages: List<Message>) {
        messages.filter { it.role != "tool" && !it.content.startsWith("<tool>") }.forEach {
            val who = if (it.role == "user") "Sen" else "Asistan"
            sb.append("**$who** · ${fmt.format(Date(it.createdAt))}\n\n${it.content}\n\n")
        }
    }

    private fun transcriptForModel(messages: List<Message>, maxChars: Int): String {
        val text = messages.filter { it.role != "tool" && !it.content.startsWith("<tool>") }
            .joinToString("\n") { (if (it.role == "user") "Kullanıcı: " else "Asistan: ") + it.content }
        // Çok uzunsa baştan ve sondan al
        return if (text.length <= maxChars) text
        else text.take(maxChars / 2) + "\n…\n" + text.takeLast(maxChars / 2)
    }

    private suspend fun ask(engine: LlmEngine, instruction: String, content: String): String {
        val sb = StringBuilder()
        engine.chat(
            listOf(
                ChatMessage("system", "Sen düzenli ve kısa Türkçe özetler yazan bir asistansın."),
                ChatMessage("user", "$instruction\n\n---\n$content"),
            ),
            GenParams(maxTokens = 400, temperature = 0.3f),
        ).collect { sb.append(it) }
        return ToolRouter.cleanForDisplay(sb.toString())
    }

    /**
     * @param useModel false ise veya model yüklü değilse sadece döküm üretilir.
     * @param onProgress kullanıcıya gösterilecek ilerleme metni.
     */
    suspend fun build(
        repo: ChatRepository,
        engine: LlmEngine?,
        from: Long,
        to: Long,
        rangeLabel: String,
        includeTranscript: Boolean,
        onProgress: (String) -> Unit,
    ): Report {
        val convs = repo.conversationsInRange(from, to)
        val title = "Rapor · $rangeLabel"
        val summaries = mutableListOf<Pair<String, String?>>()
        val transcripts = StringBuilder()

        convs.forEachIndexed { i, c ->
            val msgs = repo.messagesInRange(c.id, from, to)
            var summary: String? = null
            if (engine?.loadedModelPath != null && msgs.isNotEmpty()) {
                onProgress("Özetleniyor (${i + 1}/${convs.size}): ${c.title}")
                summary = runCatching {
                    ask(engine, "Aşağıdaki sohbeti 2-4 madde halinde özetle. Önemli kararları, öğrenilenleri ve yapılacakları belirt.",
                        transcriptForModel(msgs, 6000))
                }.getOrNull()
            }
            summaries += c.title to summary
            if (includeTranscript) {
                transcripts.append("### ${c.title}\n\n")
                appendTranscript(transcripts, msgs)
            }
        }

        var overall: String? = null
        val withSummary = summaries.filter { it.second != null }
        if (engine?.loadedModelPath != null && withSummary.size > 1) {
            onProgress("Genel değerlendirme yazılıyor…")
            overall = runCatching {
                ask(engine, "Aşağıda kullanıcının farklı sohbetlerinin özetleri var. Bunlardan kısa bir genel değerlendirme yaz: ana konular, öne çıkanlar ve yapılacaklar listesi.",
                    withSummary.joinToString("\n\n") { "## ${it.first}\n${it.second}" }.take(8000))
            }.getOrNull()
        }

        val md = buildString {
            append("# $title\n\n")
            append("_${dayFmt.format(Date(from))} – ${dayFmt.format(Date(to))} · ${convs.size} sohbet · oluşturuldu: ${fmt.format(Date())}_\n\n")
            if (convs.isEmpty()) append("Bu aralıkta sohbet yok.\n")
            overall?.let { append("## Genel değerlendirme\n\n$it\n\n") }
            if (summaries.isNotEmpty()) {
                append("## Sohbetler\n\n")
                summaries.forEach { (t, s) -> append("### $t\n\n${s ?: "_(özet yok)_"}\n\n") }
            }
            if (includeTranscript && transcripts.isNotEmpty()) append("## Tam döküm\n\n").append(transcripts)
        }
        return Report(title = title, rangeFrom = from, rangeTo = to, markdown = md)
    }
}
