package com.nuri.asistan.report

import android.content.Context
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Markdown raporu basit biçimlendirmeyle A4 PDF'e yazar. */
object PdfExporter {
    private const val W = 595
    private const val H = 842
    private const val M = 40

    suspend fun write(context: Context, uri: Uri, markdown: String) = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        var pageNo = 0
        var page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++pageNo).create())
        var y = M.toFloat()

        fun newPage() {
            doc.finishPage(page)
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++pageNo).create())
            y = M.toFloat()
        }

        for (raw in markdown.lines()) {
            val (text, size, bold) = when {
                raw.startsWith("### ") -> Triple(raw.removePrefix("### "), 13f, true)
                raw.startsWith("## ") -> Triple(raw.removePrefix("## "), 15f, true)
                raw.startsWith("# ") -> Triple(raw.removePrefix("# "), 19f, true)
                raw.startsWith("- ") || raw.startsWith("* ") -> Triple("• " + raw.drop(2), 11f, false)
                else -> Triple(raw, 11f, false)
            }
            val paint = TextPaint().apply {
                isAntiAlias = true
                textSize = size
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            val clean = text.replace("**", "").replace(Regex("(^|\\s)_(.+?)_(\\s|$)"), "$1$2$3")
            if (clean.isBlank()) { y += 6; continue }
            val layout = StaticLayout.Builder.obtain(clean, 0, clean.length, paint, W - 2 * M)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
            for (line in 0 until layout.lineCount) {
                val lh = (layout.getLineBottom(line) - layout.getLineTop(line)).toFloat()
                if (y + lh > H - M) newPage()
                val start = layout.getLineStart(line)
                val end = layout.getLineEnd(line)
                page.canvas.drawText(clean, start, end, M.toFloat(), y - layout.getLineTop(line) + layout.getLineBaseline(line), paint)
                y += lh
            }
            y += if (bold) 6 else 3
        }
        doc.finishPage(page)
        context.contentResolver.openOutputStream(uri)!!.use { doc.writeTo(it) }
        doc.close()
    }
}
