package com.localhub.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.localhub.app.core.AppLog
import com.localhub.app.core.ExtensionRegistry
import com.localhub.app.core.PrivacyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong

data class SearchResult(
    val items: List<Entry>,
    val totalCount: Int,
    val indexedCount: Int,
    val query: String,
)

data class HubStatus(
    val total: Int,
    val byType: Map<String, Int>,
    val indexed: Int,
    val dbBytes: Long,
    val storageBytes: Long,
    val freeBytes: Long,
    val trash: Int,
    val publicMode: Boolean,
    val ftsAvailable: Boolean,
)

data class ImportOutcome(val id: Long, val duplicate: Boolean, val error: String? = null)

/**
 * 唯一数据入口。所有读写都包在 runCatching 中，失败写日志并返回安全结果，
 * 保证单个模块异常不会向上传播导致整个应用崩溃。
 */
object Repository {
    private lateinit var context: Context
    lateinit var db: HubDatabase
        private set
    lateinit var storage: StorageManager
        private set
    val version = MutableStateFlow(0L)
    private val lastIndexAt = AtomicLong(0)
    @Volatile var initialized = false
        private set

    fun init(ctx: Context) {
        if (initialized) return
        context = ctx.applicationContext
        db = HubDatabase(context)
        storage = StorageManager(context)
        runCatching { db.writableDatabase }
            .onFailure { AppLog.e("Repo", "数据库打开失败，应用将进入只读/降级模式", it) }
        initialized = true
    }

    private fun bump() { version.value = version.value + 1 }

    private fun index(entry: Entry) {
        if (!db.ftsAvailable) return
        if (entry.isPrivate) {
            removeIndex(entry.id)
            return
        }
        runCatching {
            val body = SearchEngine.expandForIndex(
                listOf(entry.title, entry.content, entry.tags, entry.description, entry.category,
                    entry.sourceUrl, entry.remark, entry.filePath?.let { File(it).name } ?: "").joinToString("\n")
            )
            db.writableDatabase.apply {
                delete("entry_fts", "entry_id = ?", arrayOf(entry.id.toString()))
                insert("entry_fts", null, ContentValues().apply {
                    put("body", body)
                    put("entry_id", entry.id)
                })
            }
            lastIndexAt.set(System.currentTimeMillis())
        }.onFailure { AppLog.w("Repo", "索引条目 ${entry.id} 失败", it) }
    }

    private fun removeIndex(id: Long) {
        runCatching { db.writableDatabase.delete("entry_fts", "entry_id = ?", arrayOf(id.toString())) }
    }

    suspend fun addNote(
        title: String,
        content: String,
        tags: String = "",
        type: String = Entry.TYPE_NOTE,
        source: String = "手写",
    ): Long = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val finalTitle = title.ifBlank { content.lineSequence().firstOrNull { it.isNotBlank() }?.take(40) ?: "未命名" }
            val entry = Entry(type = type, title = finalTitle, content = content, createdAt = now,
                updatedAt = now, accessedAt = now, source = source, tags = normalizeTags(tags),
                addedAt = now, storedAt = now)
            val id = db.writableDatabase.insert("entries", null, entry.toValues())
            val saved = entry.copy(id = id)
            index(saved)
            bump()
            id
        }.onFailure { AppLog.e("Repo", "新建笔记失败", it) }.getOrDefault(-1L)
    }

    suspend fun saveNote(id: Long, title: String, content: String, tags: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val old = get(id) ?: return@runCatching false
                db.writableDatabase.beginTransaction()
                try {
                    if (old.content != content) {
                        db.writableDatabase.insert("note_versions", null, ContentValues().apply {
                            put("entry_id", id)
                            put("content", old.content)
                            put("saved_at", System.currentTimeMillis())
                        })
                        db.writableDatabase.execSQL(
                            "DELETE FROM note_versions WHERE entry_id = ? AND id NOT IN (SELECT id FROM note_versions WHERE entry_id = ? ORDER BY saved_at DESC LIMIT 50)",
                            arrayOf(id, id)
                        )
                    }
                    val now = System.currentTimeMillis()
                    val finalTitle = title.ifBlank { content.lineSequence().firstOrNull { it.isNotBlank() }?.take(40) ?: "未命名" }
                    val values = ContentValues().apply {
                        put("title", finalTitle)
                        put("content", content)
                        put("tags", normalizeTags(tags))
                        put("updated_at", now)
                    }
                    db.writableDatabase.update("entries", values, "id = ?", arrayOf(id.toString()))
                    db.writableDatabase.setTransactionSuccessful()
                    val updated = old.copy(title = finalTitle, content = content, tags = normalizeTags(tags), updatedAt = now)
                    index(updated)
                    bump()
                    true
                } finally {
                    runCatching { db.writableDatabase.endTransaction() }
                }
            }.onFailure { AppLog.e("Repo", "保存笔记失败 id=$id", it) }.getOrDefault(false)
        }

    suspend fun importUri(
        uri: Uri,
        source: String = "导入",
        description: String = "",
        tags: String = "",
        category: String = "",
        sourceUrl: String = "",
        remark: String = "",
    ): ImportOutcome = withContext(Dispatchers.IO) {
        runCatching {
            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            val nameHint = queryDisplayName(uri) ?: "导入"
            val type = EntryTypes.fromMime(mime, nameHint)
            val imported = storage.importUri(uri, mime, source).getOrThrow()
            val existing = findByHash(imported.hash)
            if (existing != null) {
                storage.deleteFile(imported.file.absolutePath)
                AppLog.i("Repo", "重复文件已跳过: ${imported.displayName}")
                return@runCatching ImportOutcome(existing.id, true)
            }
            val finalMime = mime ?: guessMime(imported.file.name)
            val extracted = ExtensionRegistry.extract(imported.file, finalMime, imported.displayName).orEmpty()
            val now = System.currentTimeMillis()
            val exifTime = if (type == Entry.TYPE_IMAGE) readExifTime(imported.file) else null
            val entry = Entry(
                type = type,
                title = imported.displayName,
                content = extracted.take(200_000),
                filePath = imported.file.absolutePath,
                mime = finalMime,
                size = imported.size,
                hash = imported.hash,
                createdAt = exifTime ?: now,
                updatedAt = now,
                accessedAt = now,
                source = source,
                tags = normalizeTags(tags),
                description = description,
                category = normalizeCategory(category),
                sourceUrl = sourceUrl.trim(),
                remark = remark,
                addedAt = now,
                storedAt = now,
                extra = if (exifTime != null) "{\"exifTime\":$exifTime}" else "",
            )
            val id = db.writableDatabase.insert("entries", null, entry.toValues())
            index(entry.copy(id = id))
            bump()
            AppLog.i("Repo", "入库 #$id ${entry.title} 类型=${entry.type}")
            ImportOutcome(id, false)
        }.onFailure { AppLog.e("Repo", "导入 URI 失败", it) }
            .getOrElse { ImportOutcome(-1, false, it.message ?: it.javaClass.simpleName) }
    }

    suspend fun importSharedText(text: String, subject: String? = null): Long =
        addNote(title = subject?.take(60) ?: text.lineSequence().firstOrNull()?.take(40) ?: "分享内容",
            content = text, source = "分享", tags = "分享")

    suspend fun importSharedFile(uri: Uri): ImportOutcome = importUri(uri, "分享")

    /** 应用内部生成的文件（如录音）直接入仓，不再复制。 */
    suspend fun ingestFile(file: File, type: String, source: String = "应用生成"): ImportOutcome =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists()) return@runCatching ImportOutcome(-1, false)
                val hash = storage.sha256(file)
                findByHash(hash)?.let { existing ->
                    storage.deleteFile(file.absolutePath)
                    return@runCatching ImportOutcome(existing.id, true)
                }
                val mime = guessMime(file.name)
                val now = System.currentTimeMillis()
                val entry = Entry(
                    type = type, title = file.name, filePath = file.absolutePath, mime = mime,
                    size = file.length(), hash = hash, createdAt = now, updatedAt = now,
                    accessedAt = now, source = source, addedAt = now, storedAt = now,
                )
                val id = db.writableDatabase.insert("entries", null, entry.toValues())
                index(entry.copy(id = id))
                bump()
                ImportOutcome(id, false)
            }.onFailure { AppLog.e("Repo", "内部文件入仓失败", it) }.getOrElse { ImportOutcome(-1, false) }
        }

    suspend fun addScannedFiles(onProgress: (Int) -> Unit = {}): Int = withContext(Dispatchers.IO) {
        if (!storage.hasAllFilesAccess()) return@withContext 0
        runCatching {
            val roots = listOf("DCIM", "Pictures", "Download", "Documents", "Movies", "Music")
                .map { File(android.os.Environment.getExternalStorageDirectory(), it) }
                .filter { it.exists() }
            val existing = mutableSetOf<String>()
            db.readableDatabase.rawQuery("SELECT file_path FROM entries WHERE file_path IS NOT NULL", null).use { c ->
                while (c.moveToNext()) c.getString(0)?.let { existing.add(it) }
            }
            var added = 0
            val now = System.currentTimeMillis()
            for (root in roots) {
                val files = root.walkTopDown().onEnter { !it.name.startsWith(".") }
                    .filter { it.isFile && it.length() > 0 && it.length() < 2L * 1024 * 1024 * 1024 }
                    .take(3000).toList()
                for (f in files) {
                    if (added >= 500) break
                    if (f.absolutePath in existing) continue
                    val mime = guessMime(f.name)
                    val type = EntryTypes.fromMime(mime, f.name)
                    if (type == Entry.TYPE_FILE && !f.name.contains('.')) continue
                    val entry = Entry(type = type, title = f.name, filePath = f.absolutePath, mime = mime,
                        size = f.length(), createdAt = f.lastModified(), updatedAt = now, accessedAt = now,
                        source = "公共目录扫描", addedAt = now, storedAt = now)
                    val id = db.writableDatabase.insert("entries", null, entry.toValues())
                    if (id > 0) {
                        if (type == Entry.TYPE_DOCUMENT && f.length() < 5 * 1024 * 1024) {
                            ExtensionRegistry.extract(f, mime, f.name)?.let { text ->
                                db.writableDatabase.update("entries", ContentValues().apply { put("content", text.take(100_000)) },
                                    "id = ?", arrayOf(id.toString()))
                                index(entry.copy(id = id, content = text.take(100_000)))
                            }
                        }
                        existing.add(f.absolutePath)
                        added++
                        if (added % 25 == 0) onProgress(added)
                    }
                }
            }
            bump()
            AppLog.i("Repo", "公共目录扫描完成，新增 $added 条")
            added
        }.onFailure { AppLog.e("Repo", "公共目录扫描失败", it) }.getOrDefault(0)
    }

    suspend fun list(
        type: String? = null,
        trash: Boolean = false,
        limit: Int = 500,
        privateOnly: Boolean = false,
        category: String? = null,
    ): List<Entry> =
        withContext(Dispatchers.IO) {
            runCatching {
                val where = StringBuilder(if (privateOnly) "is_private = 1" else "is_private = 0")
                where.append(if (trash) " AND deleted_at IS NOT NULL" else " AND deleted_at IS NULL")
                val args = mutableListOf<String>()
                if (type != null) { where.append(" AND type = ?"); args.add(type) }
                val rows = queryEntries(where.toString(), args.toTypedArray(), "pinned DESC, updated_at DESC",
                    if (category != null) maxOf(limit, 5000) else limit)
                if (category == null) rows
                else rows.filter { Taxonomy.matches(it.categoryPath, category) }.take(limit)
            }.onFailure { AppLog.w("Repo", "列表查询失败", it) }.getOrDefault(emptyList())
        }

    suspend fun privateEntries(limit: Int = 500): List<Entry> = list(limit = limit, privateOnly = true)

    suspend fun recent(limit: Int = 20): List<Entry> = withContext(Dispatchers.IO) {
        runCatching { queryEntries("deleted_at IS NULL AND is_private = 0", emptyArray(), "pinned DESC, accessed_at DESC", limit) }
            .getOrDefault(emptyList())
    }

    suspend fun search(query: String, type: String? = null, tag: String? = null,
                       from: Long? = null, to: Long? = null): SearchResult = withContext(Dispatchers.IO) {
        runCatching {
            val ids = SearchEngine.search(db, query, 400)
            val order = ids.withIndex().associate { it.value to it.index }
            val entries = if (ids.isEmpty()) emptyList() else queryEntries(
                "deleted_at IS NULL AND is_private = 0 AND id IN (${ids.joinToString(",")})", emptyArray(), null, ids.size
            )
            val filtered = entries.filter { e ->
                (type == null || e.type == type) &&
                    (tag == null || e.tagList.any { Taxonomy.matches(it, tag) }) &&
                    (from == null || e.createdAt >= from) &&
                    (to == null || e.createdAt <= to)
            }.sortedBy { order[it.id] ?: Int.MAX_VALUE }
            val total = count("deleted_at IS NULL AND is_private = 0")
            SearchResult(filtered.take(300), total, countFts(), query)
        }.onFailure { AppLog.e("Repo", "搜索失败", it) }
            .getOrElse { SearchResult(emptyList(), 0, 0, query) }
    }

    /** 标签页直接进入时没有关键词，按标签列出内容。 */
    suspend fun byTag(tag: String, type: String? = null): SearchResult = withContext(Dispatchers.IO) {
        runCatching {
            val candidates = queryEntries(
                "deleted_at IS NULL AND is_private = 0 AND tags != ''", emptyArray(), "updated_at DESC", 5000
            )
            val filtered = candidates.filter {
                it.tagList.any { value -> Taxonomy.matches(value, tag) } && (type == null || it.type == type)
            }
            SearchResult(filtered.take(300), count("deleted_at IS NULL AND is_private = 0"), countFts(), "")
        }.onFailure { AppLog.e("Repo", "标签查询失败", it) }
            .getOrElse { SearchResult(emptyList(), 0, 0, "") }
    }

    suspend fun get(id: Long): Entry? = withContext(Dispatchers.IO) {
        runCatching {
            db.readableDatabase.rawQuery("SELECT * FROM entries WHERE id = ?", arrayOf(id.toString())).use { c ->
                if (c.moveToFirst()) c.toEntry() else null
            }
        }.onFailure { AppLog.w("Repo", "读取条目 $id 失败", it) }.getOrNull()
    }

    suspend fun toggleFavorite(id: Long) = withContext(Dispatchers.IO) {
        runCatching {
            val e = get(id) ?: return@runCatching
            db.writableDatabase.update("entries", ContentValues().apply { put("favorite", if (e.favorite) 0 else 1) },
                "id = ?", arrayOf(id.toString()))
            bump()
        }.onFailure { AppLog.w("Repo", "收藏切换失败", it) }
        Unit
    }

    suspend fun recordAccess(id: Long) = withContext(Dispatchers.IO) {
        runCatching {
            db.writableDatabase.execSQL(
                "UPDATE entries SET accessed_at = ?, access_count = access_count + 1 WHERE id = ?",
                arrayOf(System.currentTimeMillis(), id)
            )
        }
    }

    suspend fun saveProgress(id: Long, progress: Float) = withContext(Dispatchers.IO) {
        runCatching {
            db.writableDatabase.update("entries", ContentValues().apply {
                put("progress", progress.coerceIn(0f, 1f)); put("accessed_at", System.currentTimeMillis())
            }, "id = ?", arrayOf(id.toString()))
        }
        Unit
    }

    suspend fun updateInfo(
        id: Long,
        title: String,
        description: String,
        tags: String,
        category: String,
        sourceUrl: String,
        remark: String,
        addedAt: Long,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val e = get(id) ?: return@runCatching false
            val finalTitle = title.trim().ifBlank { e.title }
            val normalizedTags = normalizeTags(tags)
            val normalizedCategory = normalizeCategory(category)
            val finalAddedAt = if (addedAt > 0L) addedAt else e.effectiveAddedAt
            val changed = db.writableDatabase.update("entries", ContentValues().apply {
                put("title", finalTitle)
                put("description", description)
                put("tags", normalizedTags)
                put("category", normalizedCategory)
                put("source_url", sourceUrl.trim())
                put("remark", remark)
                put("added_at", finalAddedAt)
                put("updated_at", System.currentTimeMillis())
            }, "id = ?", arrayOf(id.toString()))
            if (changed <= 0) return@runCatching false
            index(e.copy(
                title = finalTitle,
                description = description,
                tags = normalizedTags,
                category = normalizedCategory,
                sourceUrl = sourceUrl.trim(),
                remark = remark,
                addedAt = finalAddedAt,
            ))
            bump()
            true
        }.onFailure { AppLog.w("Repo", "更新条目信息失败 id=$id", it) }.getOrDefault(false)
    }

    suspend fun updateMetadata(
        id: Long,
        description: String,
        tags: String,
        category: String,
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val e = get(id) ?: return@runCatching false
            updateInfo(id, e.title, description, tags, category, e.sourceUrl, e.remark, e.effectiveAddedAt)
        }.getOrDefault(false)
    }

    suspend fun updateTags(id: Long, tags: String) = withContext(Dispatchers.IO) {
        runCatching {
            val e = get(id) ?: return@runCatching
            updateInfo(e.id, e.title, e.description, tags, e.category, e.sourceUrl, e.remark, e.effectiveAddedAt)
        }
        Unit
    }

    /** 移入/移出隐私空间；文件会放入应用私有 vault，普通搜索和备份都看不到。 */
    suspend fun setPrivate(id: Long, private: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (private && !PrivacyManager.hasPin()) error("请先设置隐私空间 PIN")
            val e = get(id) ?: return@runCatching false
            if (e.isPrivate == private) return@runCatching true
            var path = e.filePath
            if (private) {
                if (path != null && File(path).exists()) {
                    path = PrivacyManager.moveIntoVault(File(path))?.absolutePath
                        ?: error("移入隐私目录失败")
                }
            } else if (path != null && File(path).exists()) {
                path = PrivacyManager.moveOutOfVault(File(path), storage.dirFor(e.type))?.absolutePath
                    ?: error("移出隐私目录失败")
            }
            val values = ContentValues().apply {
                put("is_private", if (private) 1 else 0)
                put("file_path", path)
                if (private) putNull("reminder_at")
            }
            val changed = db.writableDatabase.update("entries", values, "id = ?", arrayOf(id.toString()))
            if (changed <= 0) error("更新隐私状态失败")
            if (private) removeIndex(id) else index(e.copy(isPrivate = false, filePath = path))
            bump()
            AppLog.i("Privacy", "条目 #$id 隐私状态=${if (private) "移入" else "移出"}")
            true
        }.onFailure { AppLog.w("Privacy", "切换隐私状态失败 id=$id", it) }.getOrDefault(false)
    }

    suspend fun setReminder(id: Long, at: Long?): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            db.writableDatabase.update("entries", ContentValues().apply { put("reminder_at", at) },
                "id = ?", arrayOf(id.toString())).let { it > 0 }
        }.getOrDefault(false)
    }

    suspend fun moveToTrash(id: Long) = withContext(Dispatchers.IO) {
        runCatching {
            db.writableDatabase.update("entries", ContentValues().apply { put("deleted_at", System.currentTimeMillis()) },
                "id = ?", arrayOf(id.toString()))
            bump()
        }
        Unit
    }

    suspend fun restore(id: Long) = withContext(Dispatchers.IO) {
        runCatching {
            db.writableDatabase.update("entries", ContentValues().apply { putNull("deleted_at") },
                "id = ?", arrayOf(id.toString()))
            bump()
        }
        Unit
    }

    suspend fun purge(id: Long) = withContext(Dispatchers.IO) {
        runCatching {
            val e = get(id)
            storage.deleteFile(e?.filePath)
            db.writableDatabase.delete("note_versions", "entry_id = ?", arrayOf(id.toString()))
            db.writableDatabase.delete("entries", "id = ?", arrayOf(id.toString()))
            removeIndex(id)
            bump()
        }.onFailure { AppLog.w("Repo", "彻底删除失败", it) }
        Unit
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        runCatching {
            val list = list(trash = true, limit = 5000)
            list.forEach { purge(it.id) }
            list.size
        }.getOrDefault(0)
    }

    suspend fun versions(id: Long): List<NoteVersion> = withContext(Dispatchers.IO) {
        runCatching {
            db.readableDatabase.rawQuery(
                "SELECT id, entry_id, content, saved_at FROM note_versions WHERE entry_id = ? ORDER BY saved_at DESC LIMIT 50",
                arrayOf(id.toString())
            ).use { c ->
                buildList {
                    while (c.moveToNext()) add(NoteVersion(c.getLong(0), c.getLong(1), c.getString(2), c.getLong(3)))
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun allTags(): List<Pair<String, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            val map = mutableMapOf<String, Int>()
            db.readableDatabase.rawQuery("SELECT tags FROM entries WHERE deleted_at IS NULL AND is_private = 0 AND tags != ''", null).use { c ->
                while (c.moveToNext()) {
                    Taxonomy.normalizeTagList(c.getString(0).orEmpty()).forEach {
                        map[it] = (map[it] ?: 0) + 1
                    }
                }
            }
            map.entries.sortedByDescending { it.value }.map { it.key to it.value }
        }.getOrDefault(emptyList())
    }

    suspend fun allCategories(): List<Pair<String, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            val map = mutableMapOf<String, Int>()
            db.readableDatabase.rawQuery(
                "SELECT category FROM entries WHERE deleted_at IS NULL AND is_private = 0 AND category != ''",
                null,
            ).use { c ->
                while (c.moveToNext()) {
                    val path = Taxonomy.normalizePath(c.getString(0).orEmpty())
                    if (path.isNotEmpty()) map[path] = (map[path] ?: 0) + 1
                }
            }
            map.entries.sortedByDescending { it.value }.map { it.key to it.value }
        }.getOrDefault(emptyList())
    }

    suspend fun timeline(limit: Int = 200): List<Entry> = withContext(Dispatchers.IO) {
        runCatching { queryEntries("deleted_at IS NULL AND is_private = 0", emptyArray(), "created_at DESC", limit) }
            .getOrDefault(emptyList())
    }

    suspend fun resurface(): Entry? = withContext(Dispatchers.IO) {
        runCatching {
            db.readableDatabase.rawQuery(
                "SELECT * FROM entries WHERE deleted_at IS NULL AND is_private = 0 AND access_count > 0 AND accessed_at < ? ORDER BY accessed_at ASC LIMIT 1",
                arrayOf((System.currentTimeMillis() - 3L * 24 * 3600 * 1000).toString())
            ).use { c -> if (c.moveToFirst()) c.toEntry() else null }
        }.getOrNull()
    }

    suspend fun status(): HubStatus = withContext(Dispatchers.IO) {
        runCatching {
            val total = count("deleted_at IS NULL AND is_private = 0")
            val byType = mutableMapOf<String, Int>()
            db.readableDatabase.rawQuery("SELECT type, COUNT(*) FROM entries WHERE deleted_at IS NULL AND is_private = 0 GROUP BY type", null).use { c ->
                while (c.moveToNext()) byType[c.getString(0)] = c.getInt(1)
            }
            val dbFile = context.getDatabasePath(HubDatabase.NAME)
            val dbBytes = (if (dbFile.exists()) dbFile.length() else 0) +
                runCatching { File(dbFile.path + "-wal").length() }.getOrDefault(0)
            HubStatus(
                total = total,
                byType = byType,
                indexed = countFts(),
                dbBytes = dbBytes,
                storageBytes = storage.totalUsed(),
                freeBytes = storage.freeSpace(),
                trash = count("deleted_at IS NOT NULL AND is_private = 0"),
                publicMode = storage.isPublicActive(),
                ftsAvailable = db.ftsAvailable,
            )
        }.onFailure { AppLog.e("Repo", "状态统计失败", it) }.getOrElse {
            HubStatus(0, emptyMap(), 0, 0, 0, 0, 0, false, false)
        }
    }

    suspend fun rebuildIndex(): Int = withContext(Dispatchers.IO) {
        runCatching {
            if (!db.ftsAvailable) return@runCatching 0
            db.writableDatabase.beginTransaction()
            try {
                db.writableDatabase.delete("entry_fts", null, null)
                var n = 0
                db.readableDatabase.rawQuery("SELECT * FROM entries WHERE deleted_at IS NULL AND is_private = 0", null).use { c ->
                    while (c.moveToNext()) {
                        val e = c.toEntry()
                        val body = SearchEngine.expandForIndex(listOf(
                            e.title, e.content, e.tags, e.description, e.category, e.sourceUrl, e.remark
                        ).joinToString("\n"))
                        db.writableDatabase.insert("entry_fts", null, ContentValues().apply {
                            put("body", body); put("entry_id", e.id)
                        })
                        n++
                    }
                }
                db.writableDatabase.setTransactionSuccessful()
                lastIndexAt.set(System.currentTimeMillis())
                bump()
                AppLog.i("Repo", "重建索引完成 $n 条")
                n
            } finally {
                runCatching { db.writableDatabase.endTransaction() }
            }
        }.onFailure { AppLog.e("Repo", "重建索引失败", it) }.getOrDefault(0)
    }

    suspend fun exportNote(entry: Entry, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { w ->
                w.write("# ${entry.title}\n\n")
                w.write(entry.content)
            } != null
        }.onFailure { AppLog.w("Repo", "导出笔记失败", it) }.getOrDefault(false)
    }

    suspend fun exportFile(file: File, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            } != null
        }.onFailure { AppLog.w("Repo", "导出文件失败", it) }.getOrDefault(false)
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun guessMime(name: String): String? {
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: when (ext) {
            "md" -> "text/markdown"; "pdf" -> "application/pdf"; "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "epub" -> "application/epub+zip"; else -> null
        }
    }

    private fun readExifTime(file: File): Long? = runCatching {
        val exif = androidx.exifinterface.media.ExifInterface(file)
        val raw = exif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL) ?: return null
        java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", java.util.Locale.getDefault()).parse(raw)?.time
    }.getOrNull()

    private fun findByHash(hash: String): Entry? = runCatching {
        db.readableDatabase.rawQuery("SELECT * FROM entries WHERE hash = ? AND deleted_at IS NULL AND is_private = 0 LIMIT 1", arrayOf(hash)).use { c ->
            if (c.moveToFirst()) c.toEntry() else null
        }
    }.getOrNull()

    private fun count(where: String): Int = runCatching {
        db.readableDatabase.rawQuery("SELECT COUNT(*) FROM entries WHERE $where", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    }.getOrDefault(0)

    private fun countFts(): Int = runCatching {
        if (!db.ftsAvailable) 0 else db.readableDatabase.rawQuery("SELECT COUNT(*) FROM entry_fts", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    }.getOrDefault(0)

    private fun queryEntries(where: String, args: Array<String>, order: String?, limit: Int): List<Entry> {
        val sql = buildString {
            append("SELECT * FROM entries WHERE ").append(where)
            if (order != null) append(" ORDER BY ").append(order)
            append(" LIMIT ").append(limit)
        }
        return db.readableDatabase.rawQuery(sql, args).use { c ->
            buildList { while (c.moveToNext()) add(c.toEntry()) }
        }
    }

    /** 只在需要展示时生成视频首帧；失败由预览层降级，不影响条目。 */
    suspend fun thumbnail(entry: Entry): File? = withContext(Dispatchers.IO) {
        runCatching { ThumbnailStore.existing(context, entry) }
            .onFailure { AppLog.w("Repo", "读取缩略图失败 #${entry.id}", it) }
            .getOrNull()
    }

    suspend fun updateCustomFields(id: Long, fields: List<Pair<String, String>>): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val entry = get(id) ?: return@runCatching false
                val extra = EntryExtra.withCustomFields(entry.extra, fields)
                val changed = db.writableDatabase.update(
                    "entries",
                    ContentValues().apply {
                        put("extra", extra)
                        put("updated_at", System.currentTimeMillis())
                    },
                    "id = ?",
                    arrayOf(id.toString()),
                )
                if (changed > 0) {
                    index(entry.copy(extra = extra))
                    bump()
                }
                changed > 0
            }.onFailure { AppLog.w("Repo", "更新自定义信息失败 id=$id", it) }.getOrDefault(false)
        }

    suspend fun updateCoverPath(id: Long, path: String?): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val entry = get(id) ?: return@runCatching false
            val extra = EntryExtra.withCoverPath(entry.extra, path)
            val changed = db.writableDatabase.update(
                "entries",
                ContentValues().apply { put("extra", extra); put("updated_at", System.currentTimeMillis()) },
                "id = ?",
                arrayOf(id.toString()),
            )
            if (changed > 0) bump()
            changed > 0
        }.onFailure { AppLog.w("Repo", "更新封面失败 id=$id", it) }.getOrDefault(false)
    }

    suspend fun updateIconKey(id: Long, key: String?): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val entry = get(id) ?: return@runCatching false
            val extra = EntryExtra.withIconKey(entry.extra, key)
            val changed = db.writableDatabase.update(
                "entries",
                ContentValues().apply { put("extra", extra); put("updated_at", System.currentTimeMillis()) },
                "id = ?",
                arrayOf(id.toString()),
            )
            if (changed > 0) bump()
            changed > 0
        }.onFailure { AppLog.w("Repo", "更新图标失败 id=$id", it) }.getOrDefault(false)
    }

    /** 合集只保存成员关系，不复制也不删除成员文件；成员仍可独立浏览。 */
    suspend fun createCollection(
        title: String,
        ids: List<Long>,
        description: String = "",
        tags: String = "",
        category: String = "",
        coverPath: String? = null,
    ): Long = withContext(Dispatchers.IO) {
        runCatching {
            if (ids.isEmpty()) return@runCatching -1L
            val now = System.currentTimeMillis()
            var extra = EntryExtra.withGroupIds("", ids)
            if (!coverPath.isNullOrBlank()) extra = EntryExtra.withCoverPath(extra, coverPath)
            val entry = Entry(
                type = Entry.TYPE_COLLECTION,
                title = title.trim().ifBlank { "未命名合集" },
                content = "",
                createdAt = now,
                updatedAt = now,
                accessedAt = now,
                source = "合集",
                tags = normalizeTags(tags),
                description = description,
                category = normalizeCategory(category),
                addedAt = now,
                storedAt = now,
                extra = extra,
            )
            val id = db.writableDatabase.insert("entries", null, entry.toValues())
            if (id > 0) {
                index(entry.copy(id = id))
                bump()
            }
            id
        }.onFailure { AppLog.e("Repo", "创建合集失败", it) }.getOrDefault(-1L)
    }

    /** 从系统文件选择器复制封面，避免只保留临时 content:// 权限。 */
    suspend fun setCoverFromUri(id: Long, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val entry = get(id) ?: return@runCatching false
            val dir = File(context.filesDir, "covers").apply { mkdirs() }
            val target = File(dir, "cover_${entry.id}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return@runCatching false
            if (target.length() <= 0L) return@runCatching false
            updateCoverPath(entry.id, target.absolutePath)
        }.onFailure { AppLog.w("Repo", "设置封面失败 id=$id", it) }.getOrDefault(false)
    }

    /** 按播放位置抽帧作封面；失败不影响视频本身。 */
    suspend fun saveVideoFrameAsCover(id: Long, timeMs: Long): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val entry = get(id) ?: return@runCatching false
            if (entry.type != Entry.TYPE_VIDEO) return@runCatching false
            val frame = ThumbnailStore.frame(context, entry, timeMs) ?: return@runCatching false
            updateCoverPath(entry.id, frame.absolutePath)
        }.onFailure { AppLog.w("Repo", "保存视频取帧失败 id=$id", it) }.getOrDefault(false)
    }

    /** 视频条目可直接使用已经生成的首帧作为封面。 */
    suspend fun useThumbnailAsCover(id: Long): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val entry = get(id) ?: return@runCatching false
            val thumb = thumbnail(entry) ?: return@runCatching false
            updateCoverPath(entry.id, thumb.absolutePath)
        }.onFailure { AppLog.w("Repo", "使用缩略图作封面失败 id=$id", it) }.getOrDefault(false)
    }

    suspend fun collectionItems(collection: Entry): List<Entry> = withContext(Dispatchers.IO) {
        runCatching {
            val ids = collection.groupIds
            if (ids.isEmpty()) return@runCatching emptyList()
            val order = ids.withIndex().associate { it.value to it.index }
            queryEntries(
                "id IN (${ids.joinToString(",")}) AND deleted_at IS NULL AND is_private = 0",
                emptyArray(),
                null,
                ids.size,
            ).sortedBy { order[it.id] ?: Int.MAX_VALUE }
        }.onFailure { AppLog.w("Repo", "读取合集成员失败 #${collection.id}", it) }.getOrDefault(emptyList())
    }

    suspend fun addToCollection(collectionId: Long, ids: List<Long>): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val collection = get(collectionId) ?: return@runCatching false
            if (!collection.isCollection) return@runCatching false
            val merged = (collection.groupIds + ids).distinct()
            val extra = EntryExtra.withGroupIds(collection.extra, merged)
            val changed = db.writableDatabase.update(
                "entries",
                ContentValues().apply { put("extra", extra); put("updated_at", System.currentTimeMillis()) },
                "id = ?",
                arrayOf(collectionId.toString()),
            )
            if (changed > 0) bump()
            changed > 0
        }.onFailure { AppLog.w("Repo", "追加合集成员失败", it) }.getOrDefault(false)
    }

    private fun normalizeCategory(category: String): String = Taxonomy.normalizePath(category)

    fun normalizeTags(tags: String): String = Taxonomy.normalizeTagList(tags).joinToString(",")
}
