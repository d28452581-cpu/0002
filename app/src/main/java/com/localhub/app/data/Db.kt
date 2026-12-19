package com.localhub.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.localhub.app.core.AppLog

class HubDatabase(context: Context) : SQLiteOpenHelper(context, NAME, null, VERSION) {

    @Volatile var ftsAvailable = false
        private set

    override fun onConfigure(db: SQLiteDatabase) {
        runCatching { db.enableWriteAheadLogging() }
        runCatching { db.setForeignKeyConstraintsEnabled(true) }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE entries(
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              type TEXT NOT NULL,
              title TEXT NOT NULL,
              content TEXT NOT NULL DEFAULT '',
              file_path TEXT,
              mime TEXT,
              size INTEGER NOT NULL DEFAULT 0,
              hash TEXT,
              created_at INTEGER NOT NULL,
              updated_at INTEGER NOT NULL,
              accessed_at INTEGER NOT NULL,
              access_count INTEGER NOT NULL DEFAULT 0,
              favorite INTEGER NOT NULL DEFAULT 0,
              source TEXT NOT NULL DEFAULT '',
              tags TEXT NOT NULL DEFAULT '',
              description TEXT NOT NULL DEFAULT '',
              category TEXT NOT NULL DEFAULT '',
              source_url TEXT NOT NULL DEFAULT '',
              remark TEXT NOT NULL DEFAULT '',
              added_at INTEGER NOT NULL DEFAULT 0,
              stored_at INTEGER NOT NULL DEFAULT 0,
              extra TEXT NOT NULL DEFAULT '',
              progress REAL NOT NULL DEFAULT 0,
              reminder_at INTEGER,
              deleted_at INTEGER,
              pinned INTEGER NOT NULL DEFAULT 0,
              is_private INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_entries_type ON entries(type)")
        db.execSQL("CREATE INDEX idx_entries_updated ON entries(updated_at DESC)")
        db.execSQL("CREATE INDEX idx_entries_hash ON entries(hash)")
        db.execSQL(
            "CREATE TABLE note_versions(id INTEGER PRIMARY KEY AUTOINCREMENT, entry_id INTEGER NOT NULL, content TEXT NOT NULL, saved_at INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX idx_versions_entry ON note_versions(entry_id, saved_at DESC)")
        createFts(db)
    }

    private fun createFts(db: SQLiteDatabase) {
        ftsAvailable = runCatching {
            db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS entry_fts USING fts5(body, entry_id UNINDEXED, tokenize='unicode61')")
            true
        }.getOrElse {
            AppLog.w("DB", "FTS5 不可用，将退回 LIKE 搜索", it)
            false
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        runCatching {
            db.rawQuery("SELECT name FROM sqlite_master WHERE name='entry_fts'", null).use { it.moveToFirst() }
        }.onSuccess { has ->
            ftsAvailable = has
            if (!has) createFts(db)
        }.onFailure { AppLog.w("DB", "检查 FTS 表失败", it) }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // 结构迁移入口：以后逐版本追加，失败由上层捕获并展示，不阻塞启动。
        AppLog.i("DB", "数据库升级 $oldVersion -> $newVersion")
        if (oldVersion < 1) {
            onCreate(db)
            return
        }
        if (oldVersion < 2) {
            runCatching {
                db.execSQL("ALTER TABLE entries ADD COLUMN is_private INTEGER NOT NULL DEFAULT 0")
            }.onFailure { AppLog.e("DB", "隐私字段迁移失败", it) }
        }
        if (oldVersion < 3) {
            runCatching {
                db.execSQL("ALTER TABLE entries ADD COLUMN description TEXT NOT NULL DEFAULT ''")
            }.onFailure { AppLog.e("DB", "描述字段迁移失败", it) }
            runCatching {
                db.execSQL("ALTER TABLE entries ADD COLUMN category TEXT NOT NULL DEFAULT ''")
            }.onFailure { AppLog.e("DB", "分类字段迁移失败", it) }
        }
        if (oldVersion < 4) {
            runCatching {
                db.execSQL("ALTER TABLE entries ADD COLUMN source_url TEXT NOT NULL DEFAULT ''")
            }.onFailure { AppLog.e("DB", "来源链接字段迁移失败", it) }
            runCatching {
                db.execSQL("ALTER TABLE entries ADD COLUMN remark TEXT NOT NULL DEFAULT ''")
            }.onFailure { AppLog.e("DB", "备注字段迁移失败", it) }
            runCatching {
                db.execSQL("ALTER TABLE entries ADD COLUMN added_at INTEGER NOT NULL DEFAULT 0")
            }.onFailure { AppLog.e("DB", "添加时间字段迁移失败", it) }
            runCatching {
                db.execSQL("ALTER TABLE entries ADD COLUMN stored_at INTEGER NOT NULL DEFAULT 0")
            }.onFailure { AppLog.e("DB", "入库时间字段迁移失败", it) }
            runCatching {
                db.execSQL("UPDATE entries SET added_at = created_at WHERE added_at = 0")
                db.execSQL("UPDATE entries SET stored_at = created_at WHERE stored_at = 0")
            }.onFailure { AppLog.e("DB", "时间字段回填失败", it) }
            runCatching {
                db.execSQL("UPDATE entries SET category = REPLACE(REPLACE(TRIM(category), ' / ', '/'), '／', '/') WHERE category != ''")
            }.onFailure { AppLog.w("DB", "旧分类路径规范化失败", it) }
        }
    }

    companion object {
        const val NAME = "hub.db"
        const val VERSION = 4
    }
}

fun Cursor.toEntry(): Entry {
    fun col(name: String) = getColumnIndexOrThrow(name)
    return Entry(
        id = getLong(col("id")),
        type = getString(col("type")),
        title = getString(col("title")),
        content = getString(col("content")).orEmpty(),
        filePath = getString(col("file_path")),
        mime = getString(col("mime")),
        size = getLong(col("size")),
        hash = getString(col("hash")),
        createdAt = getLong(col("created_at")),
        updatedAt = getLong(col("updated_at")),
        accessedAt = getLong(col("accessed_at")),
        accessCount = getInt(col("access_count")),
        favorite = getInt(col("favorite")) != 0,
        source = getString(col("source")).orEmpty(),
        tags = getString(col("tags")).orEmpty(),
        description = getString(col("description")).orEmpty(),
        category = getString(col("category")).orEmpty(),
        sourceUrl = getString(col("source_url")).orEmpty(),
        remark = getString(col("remark")).orEmpty(),
        addedAt = getLong(col("added_at")),
        storedAt = getLong(col("stored_at")),
        extra = getString(col("extra")).orEmpty(),
        progress = getFloat(col("progress")),
        reminderAt = if (isNull(col("reminder_at"))) null else getLong(col("reminder_at")),
        deletedAt = if (isNull(col("deleted_at"))) null else getLong(col("deleted_at")),
        pinned = getInt(col("pinned")) != 0,
        isPrivate = getInt(col("is_private")) != 0,
    )
}

fun Entry.toValues(): ContentValues = ContentValues().apply {
    put("type", type)
    put("title", title)
    put("content", content)
    put("file_path", filePath)
    put("mime", mime)
    put("size", size)
    put("hash", hash)
    put("created_at", createdAt)
    put("updated_at", updatedAt)
    put("accessed_at", accessedAt)
    put("access_count", accessCount)
    put("favorite", if (favorite) 1 else 0)
    put("source", source)
    put("tags", tags)
    put("description", description)
    put("category", category)
    put("source_url", sourceUrl)
    put("remark", remark)
    put("added_at", addedAt)
    put("stored_at", storedAt)
    put("extra", extra)
    put("progress", progress)
    put("reminder_at", reminderAt)
    put("deleted_at", deletedAt)
    put("pinned", if (pinned) 1 else 0)
    put("is_private", if (isPrivate) 1 else 0)
}
