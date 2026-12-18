package com.nuri.asistan.report

import com.nuri.asistan.data.Message
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Sohbetleri Markdown rapora çevirir. Model ile özetleme adımı sonra eklenecek. */
object ReportGenerator {
    private val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("tr"))

    fun toMarkdown(title: String, messages: List<Message>, summary: String? = null): String =
        buildString {
            append("# $title\n\n")
            summary?.let { append("## Özet\n\n$it\n\n") }
            append("## Sohbet\n\n")
            messages.filter { it.role != "tool" }.forEach {
                val who = if (it.role == "user") "Sen" else "Asistan"
                append("**$who** · ${fmt.format(Date(it.createdAt))}\n\n${it.content}\n\n")
            }
        }
}
