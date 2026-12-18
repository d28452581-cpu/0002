package com.localhub.app.data

import android.content.Context
import com.localhub.app.core.AppLog
import com.localhub.app.core.TextExtractor
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.File
import kotlin.math.min

/** 文本型 PDF 抽取；扫描件没有文字层时返回空，不伪装成 OCR。 */
class PdfTextExtractor(context: Context) : TextExtractor {
    private val appContext = context.applicationContext

    override fun supports(mime: String?, name: String): Boolean {
        val n = name.lowercase()
        return mime?.lowercase() == "application/pdf" || n.endsWith(".pdf")
    }

    override fun extract(file: File): Result<String> = runCatching {
        if (!file.exists() || file.length() > 80L * 1024 * 1024) return@runCatching ""
        PDFBoxResourceLoader.init(appContext)
        PDDocument.load(file).use { doc ->
            if (doc.numberOfPages <= 0) return@runCatching ""
            val stripper = PDFTextStripper().apply {
                startPage = 1
                endPage = min(doc.numberOfPages, 300)
                sortByPosition = true
            }
            stripper.getText(doc).take(400_000)
        }
    }.onFailure { AppLog.w("Extract", "PDF 抽取失败: ${file.name}", it) }
}
