package com.localhub.app.data

import com.localhub.app.core.AppLog
import com.localhub.app.core.TextExtractor
import java.io.File
import java.util.zip.ZipFile

/** 内置文本抽取：纯文本直接读，Office/EPUB 从 zip 容器里抽 XML 正文。 */
class BasicTextExtractor : TextExtractor {
    override fun supports(mime: String?, name: String): Boolean {
        val n = name.lowercase()
        val m = mime?.lowercase().orEmpty()
        return m.startsWith("text/") || n.endsWith(".txt") || n.endsWith(".md") || n.endsWith(".csv") ||
            n.endsWith(".json") || n.endsWith(".xml") || n.endsWith(".docx") || n.endsWith(".pptx") ||
            n.endsWith(".xlsx") || n.endsWith(".epub")
    }

    override fun extract(file: File): Result<String> = runCatching {
        if (!file.exists() || file.length() > 80L * 1024 * 1024) return@runCatching ""
        val name = file.name.lowercase()
        when {
            name.endsWith(".docx") -> zipXml(file, "word/document.xml")
            name.endsWith(".pptx") -> zipXml(file) { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
            name.endsWith(".xlsx") -> zipXml(file) { it == "xl/sharedStrings.xml" }
            name.endsWith(".epub") -> zipXml(file) { (it.endsWith(".xhtml") || it.endsWith(".html")) && !it.contains("toc") }
            else -> file.readText().take(400_000)
        }.take(400_000)
    }.onFailure { AppLog.w("Extract", "抽取文本失败: ${file.name}", it) }

    private fun zipXml(file: File, entry: String): String = ZipFile(file).use { zip ->
        val e = zip.getEntry(entry) ?: return ""
        zip.getInputStream(e).bufferedReader().use { stripXml(it.readText()) }
    }

    private fun zipXml(file: File, predicate: (String) -> Boolean): String = ZipFile(file).use { zip ->
        zip.entries().asSequence().filter { predicate(it.name) }.sortedBy { it.name }.take(60).joinToString("\n") { entry ->
            runCatching { zip.getInputStream(entry).bufferedReader().use { stripXml(it.readText()) } }.getOrDefault("")
        }
    }

    private fun stripXml(xml: String): String {
        return xml
            .replace(Regex("</(w:p|a:p|text:p|p|div|br|si)>"), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&apos;", "'").replace("&#160;", " ")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }
}
