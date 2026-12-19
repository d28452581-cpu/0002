package com.localhub.app.data

import android.database.sqlite.SQLiteDatabase
import com.localhub.app.core.AppLog

/**
 * 搜索核心。中文按字切分写入 FTS5，查询时组成短语，解决 unicode61 不分词的问题。
 * FTS5 不可用或查询异常时自动退回 LIKE，不崩溃。
 */
object SearchEngine {

    fun expandForIndex(text: String): String {
        if (text.isEmpty()) return text
        val sb = StringBuilder(text.length + 32)
        for (ch in text) {
            if (isCjk(ch)) {
                if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                sb.append(ch).append(' ')
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun buildMatch(query: String): String? {
        val terms = mutableListOf<String>()
        val cjkRun = StringBuilder()
        val word = StringBuilder()
        fun flushCjk() {
            if (cjkRun.isNotEmpty()) {
                if (cjkRun.length == 1) terms.add(cjkRun.toString()) else {
                    val phrase = cjkRun.map { it.toString() }.joinToString(" ")
                    terms.add("\"$phrase\"")
                }
                cjkRun.clear()
            }
        }
        fun flushWord() {
            if (word.isNotEmpty()) {
                val w = word.toString().replace("\"", "")
                if (w.isNotBlank()) terms.add("$w*")
                word.clear()
            }
        }
        for (ch in query) {
            when {
                isCjk(ch) -> { flushWord(); cjkRun.append(ch) }
                ch.isLetterOrDigit() || ch == '_' -> { flushCjk(); word.append(ch) }
                else -> { flushCjk(); flushWord() }
            }
        }
        flushCjk(); flushWord()
        return terms.take(12).joinToString(" ").ifBlank { null }
    }

    private fun isCjk(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x4E00..0x9FFF) || (code in 0x3400..0x4DBF) ||
            (code in 0x3040..0x30FF) || (code in 0xAC00..0xD7AF) ||
            (code in 0xF900..0xFAFF)
    }

    fun search(db: HubDatabase?, query: String, limit: Int = 300): List<Long> {
        val q = query.trim()
        if (q.isEmpty() || db == null) return emptyList()
        val match = buildMatch(q)
        if (db.ftsAvailable && match != null) {
            val ids = runCatching {
                db.readableDatabase.rawQuery(
                    "SELECT entry_id FROM entry_fts WHERE entry_fts MATCH ? LIMIT $limit",
                    arrayOf(match)
                ).use { c ->
                    buildList { while (c.moveToNext()) add(c.getLong(0)) }
                }
            }.onFailure { AppLog.w("Search", "FTS 查询失败，退回 LIKE", it) }.getOrNull()
            if (ids != null && ids.isNotEmpty()) return ids
        }
        return runCatching {
            val like = "%${q.replace("%", "").replace("_", "")}%"
            db.readableDatabase.rawQuery(
                "SELECT id FROM entries WHERE deleted_at IS NULL AND is_private = 0 AND (title LIKE ? OR content LIKE ? OR tags LIKE ? OR description LIKE ? OR category LIKE ? OR source_url LIKE ? OR remark LIKE ?) ORDER BY updated_at DESC LIMIT $limit",
                arrayOf(like, like, like, like, like, like, like)
            ).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }
        }.onFailure { AppLog.w("Search", "LIKE 查询失败", it) }.getOrDefault(emptyList())
    }
}
