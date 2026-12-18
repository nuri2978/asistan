package com.nuri.asistan.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/** Başlık, madde, **kalın** ve _italik_ destekleyen küçük Markdown gösterici. */
@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier) {
    SelectionContainer(modifier) {
        Column {
            markdown.lines().forEach { line ->
                when {
                    line.startsWith("### ") -> Text(inline(line.drop(4)), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                    line.startsWith("## ") -> Text(inline(line.drop(3)), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                    line.startsWith("# ") -> Text(inline(line.drop(2)), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 6.dp))
                    line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") ->
                        Text(inline("•  " + line.trimStart().drop(2)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp, top = 2.dp))
                    line.isBlank() -> Text("", style = MaterialTheme.typography.bodySmall)
                    else -> Text(inline(line), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

private val INLINE = Regex("\\*\\*(.+?)\\*\\*|(?<![\\w])_(.+?)_(?![\\w])")

private fun inline(text: String): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in INLINE.findAll(text)) {
        append(text.substring(last, m.range.first))
        val bold = m.groups[1]
        if (bold != null) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold.value) }
        else withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(m.groupValues[2]) }
        last = m.range.last + 1
    }
    append(text.substring(last))
}
